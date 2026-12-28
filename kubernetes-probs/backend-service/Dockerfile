FROM gradle:8.14.1-jdk21 AS build

WORKDIR /workspace
COPY --chown=gradle:gradle . .
RUN ./gradlew --no-daemon clean bootJar

FROM eclipse-temurin:21-jre

WORKDIR /app
COPY --from=build /workspace/build/libs/kubernetes-probs-*.jar application.jar

EXPOSE 8080
ENTRYPOINT ["java", "-jar", "application.jar"]
