#!/bin/sh
set -eu
umask 077
: "${COURSE_IMAGE:?Missing image reference}"
: "${DOCKERHUB_USER:?Missing Docker Hub username}"
: "${DOCKERHUB_TOKEN:?Missing Docker Hub read token}"
: "${AWS_ACCESS_KEY_ID:?Missing AWS credentials}"
: "${AWS_SECRET_ACCESS_KEY:?Missing AWS credentials}"
: "${AWS_SESSION_TOKEN:?Missing AWS session token}"
printf '%s\n' "$COURSE_IMAGE" | grep -Eq '^docker\.io/yasminsbb28123/student-management-course(:build-[0-9]+-[0-9a-f]{12}|@sha256:[0-9a-f]{64})$' || { echo 'Use a published course image tag or digest.'; exit 2; }
account=$(aws sts get-caller-identity --query Account --output text)
test -s /state/account
[ "$(cat /state/account)" = "$account" ] || { echo 'AWS account differs from Terraform state account.'; exit 2; }
[ "$(aws eks describe-cluster --name course-eks --region us-east-1 --query cluster.status --output text)" = ACTIVE ]
[ "$(aws eks describe-nodegroup --cluster-name course-eks --nodegroup-name course-node-group --region us-east-1 --query nodegroup.status --output text)" = ACTIVE ]
work=$(mktemp -d)
forward_pid=''
cleanup() { if [ -n "$forward_pid" ]; then kill "$forward_pid" 2>/dev/null || true; fi; rm -rf "$work"; }
trap cleanup EXIT
export KUBECONFIG="$work/kubeconfig"
aws eks update-kubeconfig --region us-east-1 --name course-eks --kubeconfig "$KUBECONFIG" >/dev/null
ns=course-management
cd /opt/course/k8s
node=$(kubectl get nodes -l eks.amazonaws.com/nodegroup=course-node-group -o json | jq -er '[.items[] | select(any(.status.conditions[]; .type=="Ready" and .status=="True"))] | if length == 1 then .[0].metadata.labels["kubernetes.io/hostname"] else error("Expected exactly one ready worker") end')
printf '%s\n' "$node" | grep -Eq '^[a-zA-Z0-9.-]+$'
# Refuse to rebind an existing node-local volume to a different worker.
existing_pv=$(kubectl get pv course-mysql-local-pv --ignore-not-found -o json)
if [ -n "$existing_pv" ]; then
    old_node=$(printf '%s' "$existing_pv" | jq -er '.spec.nodeAffinity.required.nodeSelectorTerms[0].matchExpressions[0].values[0]')
    [ "$old_node" = "$node" ] || { echo 'Node-local volume belongs to another worker; stop and recover database explicitly.'; exit 2; }
fi
kubectl apply -f namespace.yaml
# Preserve initialized database credentials. Refuse to generate new credentials for an existing PVC.
if [ -z "$(kubectl -n "$ns" get secret course-db --ignore-not-found -o name)" ]; then
    [ -z "$existing_pv" ] && [ -z "$(kubectl -n "$ns" get pvc course-mysql-pvc --ignore-not-found -o name)" ] || { echo 'Storage exists without database credentials; recover the existing Secret.'; exit 2; }
    DB_PASSWORD=$(od -An -N24 -tx1 /dev/urandom | tr -d ' \n')
    DB_ROOT_PASSWORD=$(od -An -N24 -tx1 /dev/urandom | tr -d ' \n')
    export DB_PASSWORD DB_ROOT_PASSWORD
    jq -n '{apiVersion:"v1",kind:"Secret",metadata:{name:"course-db",namespace:"course-management"},type:"Opaque",stringData:{password:env.DB_PASSWORD,"root-password":env.DB_ROOT_PASSWORD}}' | kubectl create -f -
    unset DB_PASSWORD DB_ROOT_PASSWORD
fi
# Server-side apply avoids duplicating secret values in last-applied-configuration.
jq -n '{auths:{"https://index.docker.io/v1/":{username:env.DOCKERHUB_USER,password:env.DOCKERHUB_TOKEN,auth:((env.DOCKERHUB_USER+":"+env.DOCKERHUB_TOKEN)|@base64)}}}' > "$work/registry.json"
jq -n --rawfile config "$work/registry.json" '{apiVersion:"v1",kind:"Secret",metadata:{name:"course-registry",namespace:"course-management"},type:"kubernetes.io/dockerconfigjson",data:{".dockerconfigjson":($config|@base64)}}' | kubectl apply --server-side --field-manager=course-deploy -f -
rm -f "$work/registry.json"
unset DOCKERHUB_USER DOCKERHUB_TOKEN
kubectl apply -f configmap.yaml
if [ -z "$existing_pv" ]; then
    sed "s/REPLACE_NODE_HOSTNAME/$node/" mysql-pv.yaml | kubectl create -f -
fi
kubectl apply -f mysql-pvc.yaml -f mysql-service.yaml -f mysql-deployment.yaml
kubectl -n "$ns" wait --for=jsonpath='{.status.phase}'=Bound pvc/course-mysql-pvc --timeout=120s
kubectl -n "$ns" rollout status deployment/course-mysql --timeout=420s || { kubectl -n "$ns" get pods -o wide; kubectl -n "$ns" get events --sort-by=.lastTimestamp; exit 1; }
# Render the deployment with the requested image.
sed "s|^\([[:space:]]*image:[[:space:]]*\).*|\1$COURSE_IMAGE|" app-deployment.yaml > "$work/app-deployment.yaml"

test -s "$work/app-deployment.yaml"

kubectl apply -f "$work/app-deployment.yaml"
kubectl apply -f app-service.yaml
kubectl -n "$ns" rollout status deployment/course-app --timeout=420s || { kubectl -n "$ns" get pods -o wide; kubectl -n "$ns" get events --sort-by=.lastTimestamp; exit 1; }
kubectl -n "$ns" get deployments,pods,svc,pvc -o wide
kubectl -n "$ns" get pods -l app=course-app -o 'custom-columns=NAME:.metadata.name,IMAGE:.spec.containers[0].image,IMAGE_ID:.status.containerStatuses[0].imageID'
kubectl -n "$ns" port-forward svc/course-app 18089:8089 > "$work/forward.log" 2>&1 &
forward_pid=$!
for i in $(seq 1 20); do
    if curl -fsS --max-time 5 -o /dev/null http://127.0.0.1:18089/student/courses; then
        echo 'DEPLOYMENT PASSED: Course API returned HTTP 2xx; workloads ready.'
        exit 0
    fi
    sleep 2
done
cat "$work/forward.log"
exit 1
