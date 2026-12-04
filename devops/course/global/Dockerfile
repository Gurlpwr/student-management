ARG BASE_IMAGE
FROM ${BASE_IMAGE}
COPY global-cloud.sh /opt/course/global-cloud.sh
RUN chmod 0755 /opt/course/global-cloud.sh
ENTRYPOINT ["/opt/course/global-cloud.sh"]
