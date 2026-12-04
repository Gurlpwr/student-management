ARG BASE_IMAGE
FROM ${BASE_IMAGE}
COPY metrics-service.yaml prometheus.yaml grafana.yaml dashboard.json deploy-monitoring.sh /opt/course/monitoring/
RUN chmod 0755 /opt/course/monitoring/deploy-monitoring.sh
ENTRYPOINT ["/opt/course/monitoring/deploy-monitoring.sh"]
