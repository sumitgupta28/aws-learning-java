FROM eclipse-temurin:21-jdk AS build

WORKDIR /workspace

COPY gradlew .
COPY gradle gradle
COPY build.gradle settings.gradle ./
COPY bff-service/build.gradle bff-service/build.gradle
COPY order-service/build.gradle order-service/build.gradle
COPY bff-service/src bff-service/src

RUN chmod +x gradlew && ./gradlew :bff-service:bootJar

FROM eclipse-temurin:21-jre-alpine

WORKDIR /app
COPY --from=build /workspace/bff-service/build/libs/*.jar app.jar

EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
