# syntax=docker/dockerfile:1
# Contexte de build : racine du dépôt.

FROM maven:3.9-eclipse-temurin-25 AS build
WORKDIR /workspace

# POMs de tous les modules : Maven charge le reactor complet même avec -pl.
COPY pom.xml ./
COPY backend/shared/pom.xml backend/shared/
COPY backend/identity/pom.xml backend/identity/
COPY backend/person/pom.xml backend/person/
COPY backend/app/pom.xml backend/app/
COPY backend/keycloak-spi/pom.xml backend/keycloak-spi/
COPY worker/pom.xml worker/

# Sources du backend et configuration Checkstyle (lue par le plugin en verify).
COPY backend/shared/src backend/shared/src
COPY backend/identity/src backend/identity/src
COPY backend/person/src backend/person/src
COPY backend/app/src backend/app/src
COPY backend/keycloak-spi/src backend/keycloak-spi/src
COPY config/checkstyle/checkstyle.xml config/checkstyle/checkstyle.xml

RUN mvn -B -q -DskipTests -pl backend/app -am package

FROM eclipse-temurin:25-jre-alpine AS runtime
RUN addgroup -S app && adduser -S -G app app
WORKDIR /app
COPY --from=build /workspace/backend/app/target/app-*.jar app.jar
USER app
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
