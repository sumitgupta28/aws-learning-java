FROM eclipse-temurin:21-jdk AS build

WORKDIR /workspace

COPY gradlew .
COPY gradle gradle
COPY build.gradle settings.gradle ./
COPY bff-service/build.gradle bff-service/build.gradle
COPY order-service/build.gradle order-service/build.gradle
COPY order-service/src order-service/src

RUN chmod +x gradlew && ./gradlew :order-service:bootJar

FROM eclipse-temurin:21-jre-alpine

WORKDIR /app
COPY --from=build /workspace/order-service/build/libs/*.jar app.jar

EXPOSE 8081
ENTRYPOINT ["java", "-jar", "app.jar"]
