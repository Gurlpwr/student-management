FROM eclipse-temurin:17-jre-jammy
WORKDIR /app
RUN mkdir -p /app/logs && chown -R 10001:10001 /app
COPY --chown=10001:10001 app.jar /app/app.jar
ENV COURSE_LOG_DIR=/app/logs
EXPOSE 8089
USER 10001:10001
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
