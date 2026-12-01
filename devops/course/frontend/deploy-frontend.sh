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
cd /opt/course/frontend
kubectl -n "$ns" get service course-app
kubectl -n "$ns" get secret course-registry -o name
kubectl -n "$ns" rollout status deployment/course-app --timeout=120s
sed "s|REPLACE_FRONTEND_IMAGE|$FRONTEND_IMAGE|" deployment.yaml > "$work/deployment.yaml"
kubectl apply -f "$work/deployment.yaml" -f service.yaml
kubectl -n "$ns" rollout status deployment/course-frontend --timeout=300s || { kubectl -n "$ns" get pods -o wide; kubectl -n "$ns" get events --sort-by=.lastTimestamp; exit 1; }
kubectl -n "$ns" get deployment,pods,svc -o wide
kubectl -n "$ns" port-forward svc/course-frontend 14200:8080 > "$work/forward.log" 2>&1 &
pid=$!
for i in $(seq 1 20); do
  if curl -fsS --max-time 5 http://127.0.0.1:14200/ > "$work/index.html" && grep -q '<app-root' "$work/index.html" && curl -fsS --max-time 5 http://127.0.0.1:14200/student/courses > "$work/courses.json" && jq -e 'type == "array"' "$work/courses.json" >/dev/null; then
    echo 'FRONTEND PASSED: Angular index and proxied Course API reachable.'; exit 0
  fi
  sleep 2
done
cat "$work/forward.log"
exit 1
