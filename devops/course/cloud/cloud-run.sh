#!/bin/sh
set -eu
umask 077
mode=${1:?Supply plan, apply or destroy-plan}
: "${BUILD_NUMBER:?Missing Jenkins build number}"
case "$BUILD_NUMBER" in *[!0-9]*) exit 2;; esac
: "${AWS_ACCESS_KEY_ID:?Missing access key}"
: "${AWS_SECRET_ACCESS_KEY:?Missing secret key}"
: "${AWS_SESSION_TOKEN:?Missing session token}"
mkdir -p /state/config
cd /state/config
account=$(aws sts get-caller-identity --query Account --output text)
case "$account" in ''|*[!0-9]*) echo 'Invalid account identity'; exit 2;; esac
if [ -f /state/account ]; then
    [ "$(cat /state/account)" = "$account" ] || { echo 'AWS account differs from saved state account. Stop.'; exit 2; }
else
    [ ! -f terraform.tfstate ] || { echo 'State exists without account guard. Stop.'; exit 2; }
    printf '%s\n' "$account" > /state/account
fi
plan="/state/plan-$BUILD_NUMBER.tfplan"
if [ "$mode" = apply ]; then
    test -s "$plan"
    terraform apply -input=false "$plan"
    rm -f "$plan"
    exit 0
fi
case "$mode" in plan|destroy-plan) ;; *) echo 'Unknown action'; exit 2;; esac
aws --version
terraform version
kubectl version --client
cp /opt/course/terraform/*.tf .
roles=$(aws iam list-roles --output json)
cluster_role=$(printf '%s' "$roles" | jq -er '[.Roles[].RoleName | select(contains("LabEksClusterRole"))] | if length == 1 then .[0] else error("Expected one cluster role") end')
node_role=$(printf '%s' "$roles" | jq -er '[.Roles[].RoleName | select(contains("LabEksNodeRole"))] | if length == 1 then .[0] else error("Expected one node role") end')
vpc=$(aws ec2 describe-vpcs --filters Name=is-default,Values=true --query 'Vpcs[].VpcId' --output json | jq -er 'if length == 1 then .[0] else error("Expected one default VPC") end')
subnets=$(aws ec2 describe-subnets --filters "Name=vpc-id,Values=$vpc" Name=availability-zone-id,Values=use1-az1,use1-az2 --output json | jq -ce '[.Subnets[] | select(.MapPublicIpOnLaunch and .AvailableIpAddressCount >= 16 and .State == "available")] | if length == 2 and ([.[].AvailabilityZoneId] | unique | length) == 2 then sort_by(.AvailabilityZoneId) | map(.SubnetId) else error("Expected two eligible public subnets") end')
export TF_VAR_account_id="$account" TF_VAR_cluster_role_name="$cluster_role" TF_VAR_node_role_name="$node_role" TF_VAR_subnet_ids="$subnets"
echo "Selected IAM roles: $cluster_role / $node_role"
echo "Selected subnets: $subnets"
terraform init -input=false
terraform validate
if [ "$mode" = destroy-plan ]; then
    terraform plan -destroy -input=false -out="$plan"
else
    terraform plan -input=false -out="$plan"
fi
