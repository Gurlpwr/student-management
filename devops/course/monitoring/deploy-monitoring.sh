#!/bin/sh
set -eu
umask 077
account=$(aws sts get-caller-identity --query Account --output text)
test -s /state/account
[ "$(cat /state/account)" = "$account" ] || { echo 'AWS account differs from Terraform state account.'; exit 2; }
[ "$(aws eks describe-cluster --name course-eks --region us-east-1 --query cluster.status --output text)" = ACTIVE ]
work=$(mktemp -d)
pids=''
cleanup() { for pid in $pids; do kill "$pid" 2>/dev/null || true; done; rm -rf "$work"; }
trap cleanup EXIT
export KUBECONFIG="$work/kubeconfig"
aws eks update-kubeconfig --region us-east-1 --name course-eks --kubeconfig "$KUBECONFIG" >/dev/null
ns=course-management
# Retry only read-only API checks on recognized transport failures.
# Never retry authentication, RBAC, invalid resources or rollout failures.
kube_check() (
  attempt=1
  while :; do
    if command kubectl "$@" > "$work/check.out" 2> "$work/check.err"; then
      cat "$work/check.out"
      cat "$work/check.err" >&2
      return 0
    else
      rc=$?
    fi
    cat "$work/check.err" >&2
    if [ "$attempt" -ge 4 ] || ! grep -Eiq 'lookup .*: (no such host|temporary failure in name resolution|server misbehaving)|TLS handshake timeout|connection reset by peer|i/o timeout|unexpected EOF|dial tcp .*: connect: connection refused' "$work/check.err"; then
      cat "$work/check.out"
      return "$rc"
    fi
    echo "Transient Kubernetes API error; retry $attempt/3 in $((attempt * 5))s" >&2
    sleep "$((attempt * 5))"
    attempt=$((attempt + 1))
  done
)
ready_pod() {
  pods=$(kube_check -n "$ns" get pods -l "app=$1" -o json) || return $?
  printf '%s\n' "$pods" | jq -er '[.items[] | select(.metadata.deletionTimestamp == null and .status.phase == "Running" and any(.status.conditions[]?; .type == "Ready" and .status == "True"))] | if length == 1 then .[0].metadata.name else error("Expected exactly one Ready pod") end'
}
cd /opt/course/monitoring
kube_check -n "$ns" rollout status deployment/course-app --timeout=120s
kubectl apply -f metrics-service.yaml
app_pod=$(ready_pod course-app)
kubectl -n "$ns" port-forward "pod/$app_pod" 19091:9091 > "$work/metrics.log" 2>&1 &
pids="$pids $!"
ready=false
for i in $(seq 1 15); do
  if curl -fsS --max-time 5 http://127.0.0.1:19091/actuator/prometheus > "$work/metrics" && grep -q '^jvm_memory_used_bytes' "$work/metrics"; then ready=true; break; fi
  sleep 2
done
[ "$ready" = true ] || { cat "$work/metrics.log"; echo 'Metrics unavailable: rebuild backend and deploy the new backend digest first.'; exit 1; }
grafana_secret=$(kube_check -n "$ns" get secret course-grafana-admin --ignore-not-found -o name)
if [ -z "$grafana_secret" ]; then
  password=$(od -An -N24 -tx1 /dev/urandom | tr -d ' \n')
  printf '%s' "$password" > "$work/grafana-password"
  unset password
  kubectl -n "$ns" create secret generic course-grafana-admin --from-file=password="$work/grafana-password"
  rm -f "$work/grafana-password"
fi
kubectl -n "$ns" create configmap course-grafana-dashboard --from-file=dashboard.json --dry-run=client -o yaml | kubectl apply -f -
kubectl apply -f prometheus.yaml -f grafana.yaml
# ConfigMap changes require a fresh process; stable configs are also safe to restart.
kubectl -n "$ns" rollout restart deployment/course-prometheus deployment/course-grafana
for deployment in course-prometheus course-grafana; do
  kube_check -n "$ns" rollout status deployment/$deployment --timeout=300s || { kube_check -n "$ns" get pods -o wide; kube_check -n "$ns" get events --sort-by=.lastTimestamp; exit 1; }
done
prometheus_pod=$(ready_pod course-prometheus)
grafana_pod=$(ready_pod course-grafana)
kubectl -n "$ns" port-forward "pod/$prometheus_pod" 19090:9090 > "$work/prometheus.log" 2>&1 &
pids="$pids $!"
kubectl -n "$ns" port-forward "pod/$grafana_pod" 13000:3000 > "$work/grafana.log" 2>&1 &
pids="$pids $!"
for i in $(seq 1 40); do
  if curl -fsSG --max-time 5 --data-urlencode 'query=up{job="course-app"}' http://127.0.0.1:19090/api/v1/query > "$work/query.json" && jq -e '.status == "success" and (.data.result | length == 1) and .data.result[0].value[1] == "1"' "$work/query.json" >/dev/null && curl -fsS --max-time 5 http://127.0.0.1:13000/api/health | jq -e '.database == "ok"' >/dev/null; then
    kube_check -n "$ns" get deployments,pods,svc -o wide
    echo 'MONITORING PASSED: Actuator reachable, Prometheus target UP and Grafana healthy.'
    exit 0
  fi
  sleep 3
done
cat "$work/prometheus.log" "$work/grafana.log"
kube_check -n "$ns" get pods -o wide
exit 1
