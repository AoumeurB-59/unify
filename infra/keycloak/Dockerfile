# syntax=docker/dockerfile:1
# Image Keycloak auto-hébergée avec le listener SPI d'événements d'authentification Unify (ADR 0034).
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

COPY backend/keycloak-spi/src backend/keycloak-spi/src
COPY config/checkstyle/checkstyle.xml config/checkstyle/checkstyle.xml

RUN mvn -B -q -DskipTests -pl backend/keycloak-spi -am package

FROM quay.io/keycloak/keycloak:26.8.3
COPY --from=build /workspace/backend/keycloak-spi/target/keycloak-spi-*.jar /opt/keycloak/providers/keycloak-spi.jar
