#!/bin/sh
set -eu
umask 077
mode=${1:?Missing action}
: "${BUILD_NUMBER:?Missing plan identifier}"
case "$BUILD_NUMBER" in 900000[0-9]*) ;; *) exit 2;; esac
case "$BUILD_NUMBER" in *[!0-9]*) exit 2;; esac
# Never initialize an empty state volume accidentally in the demo.
test -s /state/account && test -s /state/config/terraform.tfstate || { echo 'Missing existing Terraform state. Use the dedicated cloud pipeline first.'; exit 2; }
account=$(aws sts get-caller-identity --query Account --output text)
[ "$account" = "$(cat /state/account)" ] || { echo 'Account mismatch.'; exit 2; }
plan="/state/plan-$BUILD_NUMBER.tfplan"
inspect_plan() {
    test -s "$plan"
    tmp=$(mktemp)
    trap 'rm -f "$tmp"' EXIT
    (cd /state/config && terraform show -json "$plan") > "$tmp"
    jq -e '[.resource_changes[]? | select(.change.actions | index("delete"))] | length == 0' "$tmp" >/dev/null || { echo 'Destructive or replacement plan rejected.'; exit 2; }
    jq -e '[.resource_changes[]? | select(.type == "aws_eks_node_group" and (.change.actions | index("update")))] | length == 0' "$tmp" >/dev/null || { echo 'Node group update rejected: could replace local MySQL storage.'; exit 2; }
}
case "$mode" in
    plan)
        /opt/course/cloud-run.sh plan
        inspect_plan
        echo 'Terraform plan verified: no deletes/replacements or node group updates.'
        ;;
    reuse)
        inspect_plan
        jq -e '[.resource_changes[]? | select(.change.actions != ["no-op"] and .change.actions != ["read"])] | length == 0' "$tmp" >/dev/null || { echo 'Plan contains changes. Review before approved apply; reuse mode stopped.'; exit 2; }
        rm -f "$plan"
        echo 'Terraform no-change plan verified; existing infrastructure reused.'
        ;;
    apply)
        inspect_plan
        /opt/course/cloud-run.sh apply
        ;;
    preflight)
        [ "$(aws eks describe-cluster --name course-eks --region us-east-1 --query cluster.status --output text)" = ACTIVE ]
        [ "$(aws eks describe-nodegroup --cluster-name course-eks --nodegroup-name course-node-group --region us-east-1 --query nodegroup.status --output text)" = ACTIVE ]
        work=$(mktemp -d)
        trap 'rm -rf "$work"' EXIT
        export KUBECONFIG="$work/kubeconfig"
        aws eks update-kubeconfig --region us-east-1 --name course-eks --kubeconfig "$KUBECONFIG" >/dev/null
        node=$(kubectl get nodes -l eks.amazonaws.com/nodegroup=course-node-group -o json | jq -er '[.items[] | select(any(.status.conditions[]; .type=="Ready" and .status=="True"))] | if length == 1 then .[0].metadata.labels["kubernetes.io/hostname"] else error("Expected exactly one Ready worker") end')
        pv=$(kubectl get pv course-mysql-local-pv --ignore-not-found -o json)
        test -n "$pv" || { echo 'Existing MySQL PV missing. Run recovery explicitly before demo.'; exit 2; }
        old=$(printf '%s' "$pv" | jq -er '.spec.nodeAffinity.required.nodeSelectorTerms[0].matchExpressions[0].values[0]')
        [ "$old" = "$node" ] || { echo 'Stale MySQL node affinity. Run course-db-recovery.ps1 -Mode Recover on Windows.'; exit 2; }
        kubectl -n course-management wait --for=jsonpath='{.status.phase}'=Bound pvc/course-mysql-pvc --timeout=120s
        kubectl -n course-management rollout status deployment/course-mysql --timeout=180s
        echo 'EKS and MySQL storage preflight passed.'
        ;;
    *) exit 2;;
esac
