FROM eclipse-temurin:17-jre-alpine
WORKDIR /app
RUN addgroup -S app && adduser -S app -G app && mkdir logs && chown app:app logs
COPY target/student-management-*.jar app.jar
USER app
EXPOSE 8089
ENTRYPOINT ["java", "-jar", "app.jar"]
