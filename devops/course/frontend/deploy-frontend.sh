#!/bin/sh
set -eu
umask 077
: "${FRONTEND_IMAGE:?Missing frontend image}"
printf '%s\n' "$FRONTEND_IMAGE" | grep -Eq '^docker\.io/yasminsbb28123/student-management-course@sha256:[0-9a-f]{64}$'
account=$(aws sts get-caller-identity --query Account --output text)
test -s /state/account
[ "$(cat /state/account)" = "$account" ] || { echo 'AWS account differs from Terraform state account.'; exit 2; }
[ "$(aws eks describe-cluster --name course-eks --region us-east-1 --query cluster.status --output text)" = ACTIVE ]
work=$(mktemp -d)
pid=''
cleanup() { if [ -n "$pid" ]; then kill "$pid" 2>/dev/null || true; fi; rm -rf "$work"; }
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
cd /opt/course/frontend
kube_check -n "$ns" get service course-app
kube_check -n "$ns" get secret course-registry -o name
kube_check -n "$ns" rollout status deployment/course-app --timeout=120s
sed "s|REPLACE_FRONTEND_IMAGE|$FRONTEND_IMAGE|" deployment.yaml > "$work/deployment.yaml"
kubectl apply -f "$work/deployment.yaml" -f service.yaml
kube_check -n "$ns" rollout status deployment/course-frontend --timeout=300s || { kube_check -n "$ns" get pods -o wide; kube_check -n "$ns" get events --sort-by=.lastTimestamp; exit 1; }
kube_check -n "$ns" get deployment,pods,svc -o wide
frontend_pod=$(ready_pod course-frontend)
kubectl -n "$ns" port-forward "pod/$frontend_pod" 14200:8080 > "$work/forward.log" 2>&1 &
pid=$!
for i in $(seq 1 20); do
  if curl -fsS --max-time 5 http://127.0.0.1:14200/ > "$work/index.html" && grep -q '<app-root' "$work/index.html" && curl -fsS --max-time 5 http://127.0.0.1:14200/student/courses > "$work/courses.json" && jq -e 'type == "array"' "$work/courses.json" >/dev/null; then
    echo 'FRONTEND PASSED: Angular index and proxied Course API reachable.'; exit 0
  fi
  sleep 2
done
cat "$work/forward.log"
exit 1
