# Versions de référence : Java 25 LTS et Spring Boot 4.2.1

Le socle technique du monorepo (ADR 0018) cible **Java 25 (LTS)** et **Spring Boot 4.2.1** pour tous les modules Maven du backend (`shared`, `identity`, `person`, `app`) et du worker. Le parent Maven unique `spring-boot-starter-parent` 4.2.1 fixe les versions gérées (Spring Framework 7.1.x, Hibernate 7.4.x, Flyway 12.x, Jackson 3.x, JUnit 6.x, Testcontainers 2.x) ; springdoc OpenAPI 3.x assure la génération de `/v3/api-docs`. Le build local requiert un JDK 25 et la CI GitHub Actions installe Temurin 25. Les images Docker de build reposent sur `maven:3.9-eclipse-temurin-25` et celles d'exécution sur `eclipse-temurin:25-jre-alpine`, avec l'utilisateur non root `app`. Les seuils qualité de l'ADR 0025 et l'architecture hexagonale de l'ADR 0035 restent inchangés.

## Considered Options

- **Rester sur Java 21 et Spring Boot 3.5** : écarté — Spring Boot 3.5 arrive en fin de support open source ; la migration est moins coûteuse maintenant, sur un socle minimal, qu'après l'arrivée des modules métier.
- **Java 21 avec Spring Boot 4** : écarté — ne règle pas la durée de vie du JDK et imposerait deux versions de référence.
- **Une version par module** : écarté — un parent Maven unique garantit que le backend et le worker partagent les mêmes versions.

## Consequences

- Le build local, la CI et les images Docker compilent et s'exécutent sur Java 25 ; un JDK 25 local suffit pour développer et tester.
- Les futures mises à jour de dépendances se font en changeant le parent Maven et les images Docker, sans modifier les modules.
- Le contrat API, le schéma de données et les règles ArchUnit ne sont pas affectés par cette décision.
