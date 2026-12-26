FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build

COPY docker/maven-settings.xml /root/.m2/settings.xml
COPY pom.xml .
RUN mvn -B -s /root/.m2/settings.xml --no-transfer-progress -DskipTests dependency:go-offline

COPY src/main src/main
RUN mvn -B -s /root/.m2/settings.xml --no-transfer-progress -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --uid 10001 --create-home appuser
COPY --from=build --chown=10001:10001 /build/target/*.jar /app/app.jar
USER 10001:10001
EXPOSE 8081
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
