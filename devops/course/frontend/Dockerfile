ARG BASE_IMAGE
FROM ${BASE_IMAGE}
COPY deployment.yaml service.yaml deploy-frontend.sh /opt/course/frontend/
RUN chmod 0755 /opt/course/frontend/deploy-frontend.sh
ENTRYPOINT ["/opt/course/frontend/deploy-frontend.sh"]
