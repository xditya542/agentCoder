# Build stage
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -q -DskipTests dependency:go-offline || true
COPY src ./src
RUN mvn -q -DskipTests package

# Run stage
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
# Render/Railway give the port in PORT; our app reads SERVER_PORT
ENV SERVER_PORT=8080
EXPOSE 8080
CMD ["sh", "-c", "SERVER_PORT=${PORT:-8080} java -jar app.jar"]
