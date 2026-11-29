FROM eclipse-temurin:17-jdk AS buildjdk
FROM docker:29.2.0-cli AS dockercli
FROM jenkins/jenkins:lts-jdk21
USER root
COPY --from=buildjdk /opt/java/openjdk /opt/jdk17
COPY --from=dockercli /usr/local/bin/docker /usr/local/bin/docker
USER jenkins
COPY plugins.txt /usr/share/jenkins/ref/plugins.txt
RUN jenkins-plugin-cli --plugin-file /usr/share/jenkins/ref/plugins.txt
