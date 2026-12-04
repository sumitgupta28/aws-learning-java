# Build from the aws-sqs-sns root so the parent build.gradle / settings.gradle resolve:
#   docker build -f registration-service/Dockerfile .
FROM eclipse-temurin:21-jdk-alpine AS build
WORKDIR /src
COPY gradlew settings.gradle build.gradle ./
COPY gradle gradle
COPY registration-service/build.gradle registration-service/build.gradle
COPY notification-worker/build.gradle notification-worker/build.gradle
# Dependency layer: re-used until a build file changes.
RUN ./gradlew --no-daemon :registration-service:dependencies > /dev/null
COPY registration-service/src registration-service/src
RUN ./gradlew --no-daemon :registration-service:bootJar -x test

FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S app && adduser -S -G app -u 10001 app
WORKDIR /app
COPY --from=build /src/registration-service/build/libs/app.jar app.jar
USER 10001
EXPOSE 8080
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
