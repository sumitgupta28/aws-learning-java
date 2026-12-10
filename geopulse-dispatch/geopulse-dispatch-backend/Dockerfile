FROM eclipse-temurin:21-jdk AS builder
WORKDIR /workspace
COPY gradlew settings.gradle build.gradle ./
COPY gradle ./gradle
COPY src ./src
RUN chmod +x ./gradlew && ./gradlew bootJar --no-daemon

FROM eclipse-temurin:21-jre
RUN addgroup --system spring && adduser --system --ingroup spring spring
WORKDIR /app
COPY --from=builder --chown=spring:spring /workspace/build/libs/app.jar app.jar
USER spring:spring
EXPOSE 8098
ENTRYPOINT ["java","-jar","/app/app.jar"]
