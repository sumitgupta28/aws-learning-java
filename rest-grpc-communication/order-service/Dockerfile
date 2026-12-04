# Build from the rest-grpc-communication root so settings.gradle and proto-contracts resolve:
#   docker build -f order-service/Dockerfile -t rest-grpc/order-serviceatest .
# Build stage uses the Ubuntu (glibc) JDK, not -alpine: the protoc / protoc-gen-grpc-java binaries that
# the protobuf Gradle plugin downloads are glibc builds and crash on musl, even with gcompat.
# Only the build stage is affected; the runtime image below is still Alpine.
FROM eclipse-temurin:21-jdk AS build
WORKDIR /src
COPY gradlew settings.gradle build.gradle ./
COPY gradle gradle
COPY proto-contracts/build.gradle proto-contracts/build.gradle
COPY payment-service/build.gradle payment-service/build.gradle
COPY order-service/build.gradle order-service/build.gradle
# Dependency layer: re-used until a build file changes.
RUN ./gradlew --no-daemon :order-service:dependencies > /dev/null
COPY proto-contracts/src proto-contracts/src
COPY order-service/src order-service/src
RUN ./gradlew --no-daemon :order-service:bootJar -x test

FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S app && adduser -S -G app -u 10001 app
WORKDIR /app
COPY --from=build /src/order-service/build/libs/app.jar app.jar
USER 10001
EXPOSE 8080
ENV SERVER_PORT=8080
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
