# Socle technique du monorepo

Le premier lot pose un dépôt Git unique (monorepo) contenant backend, workers, frontend Web, application mobile, infrastructure, scripts et documentation. Décisions actées pour le socle : backend **Java 25 LTS avec Spring Boot 4.2.1** (ADR 0037), organisé en **Maven multi-modules** avec un module par frontière métier et une **architecture hexagonale** à l'intérieur (ADR 0035) ; persistance **Spring Data JPA / Hibernate** confirmée sur PostgreSQL ; migrations SQL versionnées par **Flyway** ; frontend Web en React + TypeScript ; application mobile en React Native + TypeScript (squelette au lot 1) ; orchestration locale par Docker Compose ; observabilité par OpenTelemetry (ADR 0023).

## Considered Options

- **Gradle** au lieu de Maven : écarté — Maven est plus simple et déterministe à lire et à faire maintenir par des agents IA.
- **Liquibase** au lieu de Flyway : écarté — PostgreSQL unique, pas de besoin de portabilité multi-SGBD ; du SQL versionné est plus lisible et plus facile à tester.
- **jOOQ** ou autre ORM à la place de Spring Data JPA/Hibernate : écarté — surcoût de complexité pour le périmètre produit.
- Microservices par module : écarté — le produit reste un monolithe modulaire (§20.1, §20.3).

## Consequences

- Les migrations sont du SQL relu en revue de code ; aucune abstraction multi-SGBD n'est entretenue.
- Les frontières de modules sont logiques et explicites dans le monorepo ; des règles de dépendance sont vérifiées automatiquement (ArchUnit, ADR 0025).
- Les requêtes complexes passent par JPQL/Criteria ou SQL natif si nécessaire, sans changer d'outil de persistance.
