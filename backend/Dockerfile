# Build stage
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
# Use Google's mirror of Maven Central: repo.maven.apache.org rate-limits
# Render's IPs with HTTP 429, which fails the build while downloading jars.
RUN mkdir -p /root/.m2 && printf '%s\n' \
  '<settings><mirrors><mirror>' \
  '<id>google-maven-central</id>' \
  '<name>Google Maven Central mirror</name>' \
  '<url>https://maven-central.storage-download.googleapis.com/maven2</url>' \
  '<mirrorOf>*</mirrorOf>' \
  '</mirror></mirrors></settings>' > /root/.m2/settings.xml
COPY pom.xml .
RUN mvn -q -DskipTests dependency:go-offline || true
COPY src ./src
RUN for i in 1 2 3; do mvn -q -DskipTests package && break || sleep 20; done; test -f target/*.jar || ls target

# Run stage
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
# Render/Railway give the port in PORT; our app reads SERVER_PORT
ENV SERVER_PORT=8080
EXPOSE 8080
CMD ["sh", "-c", "SERVER_PORT=${PORT:-8080} java -jar app.jar"]
