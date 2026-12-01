FROM debian:bookworm-slim
ARG TERRAFORM_VERSION=1.14.9
ARG KUBECTL_VERSION=v1.35.0
RUN apt-get update && apt-get install -y --no-install-recommends ca-certificates curl unzip jq && rm -rf /var/lib/apt/lists/*
RUN set -eu; cd /tmp; \
    curl -fsSLo awscli.zip https://awscli.amazonaws.com/awscli-exe-linux-x86_64.zip; \
    unzip -q awscli.zip; ./aws/install; rm -rf aws awscli.zip; \
    tf="terraform_${TERRAFORM_VERSION}_linux_amd64.zip"; \
    curl -fsSLO "https://releases.hashicorp.com/terraform/${TERRAFORM_VERSION}/${tf}"; \
    curl -fsSLO "https://releases.hashicorp.com/terraform/${TERRAFORM_VERSION}/terraform_${TERRAFORM_VERSION}_SHA256SUMS"; \
    grep " ${tf}$" "terraform_${TERRAFORM_VERSION}_SHA256SUMS" | sha256sum -c -; \
    unzip -q "$tf" -d /usr/local/bin; rm -f "$tf" "terraform_${TERRAFORM_VERSION}_SHA256SUMS"; \
    curl -fsSLo kubectl "https://dl.k8s.io/release/${KUBECTL_VERSION}/bin/linux/amd64/kubectl"; \
    curl -fsSLo kubectl.sha256 "https://dl.k8s.io/release/${KUBECTL_VERSION}/bin/linux/amd64/kubectl.sha256"; \
    printf '%s  kubectl\n' "$(cat kubectl.sha256)" | sha256sum -c -; \
    install -m 0755 kubectl /usr/local/bin/kubectl; rm kubectl kubectl.sha256
COPY terraform/ /opt/course/terraform/
COPY cloud-run.sh /opt/course/cloud-run.sh
RUN chmod 0755 /opt/course/cloud-run.sh
ENV AWS_REGION=us-east-1 AWS_DEFAULT_REGION=us-east-1 AWS_PAGER="" TF_IN_AUTOMATION=1 TF_INPUT=0
ENTRYPOINT ["/opt/course/cloud-run.sh"]
