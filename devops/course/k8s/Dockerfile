ARG BASE_IMAGE
FROM ${BASE_IMAGE}
COPY . /opt/course/k8s/
RUN chmod 0755 /opt/course/k8s/deploy-course.sh
ENTRYPOINT ["/opt/course/k8s/deploy-course.sh"]
