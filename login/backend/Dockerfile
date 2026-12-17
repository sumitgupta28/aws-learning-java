FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY build/libs/login-backend-*.jar app.jar
EXPOSE 8099
ENTRYPOINT ["java", "-jar", "app.jar"]
