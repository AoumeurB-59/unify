# Ticket 02 — Migration du socle vers Java 25 et Spring Boot 4.2.1

> **Statut :** implémentée le 20/12/2026 (tickets 01 à 03) — migration depuis Java 21 / Spring Boot 3.5.16 vers Java 25 / Spring Boot 4.2.1 (décision consignée dans l'ADR 0037).
>
> **Périmètre :** backend, worker, packaging Docker, CI et documentation du socle. Aucun changement fonctionnel de l'API ni du modèle de données.

## Problem Statement

Le socle technique d'Unify (ticket 01) est construit sur Java 21 et Spring Boot 3.5.16. Spring Boot 3.5 est la dernière branche 3.x et sa fenêtre de support open source arrive à échéance ; rester sur cette version expose le projet à l'absence de correctifs de sécurité. Par ailleurs, le produit n'en est qu'à ses débuts : poursuivre le développement métier sur des versions en fin de vie rendrait la migration de plus en plus coûteuse à mesure que les modules métier (identité, autorisations, personnes, JPA, sécurité, outbox) s'ajouteront.

Les développeurs, les agents IA et la CI doivent travailler sur une base technique supportée à long terme, avec le JDK local déjà installé (Java 25), sans régression fonctionnelle ni affaiblissement des contrôles qualité.

## Solution

Migrer le socle du monorepo vers **Java 25 (LTS)** et **Spring Boot 4.2.1** :

- tous les modules Maven du backend et du worker compilent et s'exécutent sur Java 25 avec Spring Boot 4.2.1 ;
- les tests d'intégration, les contrôles qualité bloquants (Spotless, Checkstyle, ArchUnit, JaCoCo, OWASP) et la CI fonctionnent sur JDK 25 ;
- les images Docker de build et d'exécution utilisent Java 25 ;
- le comportement observable du socle reste identique : endpoints de santé, readiness, migrations Flyway, spécification OpenAPI ;
- la documentation de référence reflète les nouvelles versions.

## User Stories

1. En tant que développeur du projet, je veux compiler et tester l'ensemble du monorepo avec Java 25, afin de travailler sur une version LTS supportée à long terme.
2. En tant que développeur du projet, je veux que Spring Boot soit en version 4.2.1, afin de bénéficier des correctifs de sécurité et du support de la branche courante.
3. En tant que développeur du projet, je veux que mon JDK local (Java 25) soit suffisant pour lancer build et tests sans installer une seconde JDK, afin de simplifier mon environnement.
4. En tant que mainteneur, je veux que le parent Maven du monorepo cible Java 25 et Spring Boot 4.2.1, afin que tous les modules héritent de la même configuration.
5. En tant que développeur du backend, je veux que les modules `shared`, `identity`, `person` et `app` compilent sous Java 25 avec Spring Boot 4.2.1, afin de garder le découpage hexagonal existant.
6. En tant que développeur du worker, je veux que le module worker compile et démarre sous Java 25 avec Spring Boot 4.2.1, afin que les futurs traitements asynchrones partent sur la même base.
7. En tant que développeur, je veux que la génération de documentation OpenAPI (springdoc) reste fonctionnelle et compatible avec Spring Boot 4, afin que le contrat `/v3/api-docs` continue d'être produit automatiquement.
8. En tant que consommateur de l'API, je veux que `GET /api/v1/health` renvoie toujours `200` avec `status: UP`, afin de ne constater aucune rupture de contrat.
9. En tant que consommateur de l'API, je veux que `GET /actuator/health/readiness` renvoie toujours `200` avec `status: UP`, afin que les sondes d'orchestration restent valides.
10. En tant que consommateur de l'API, je veux que `GET /v3/api-docs` expose toujours une spécification OpenAPI 3.1 avec le titre `API Unify`, l'opération `getHealth` et le chemin `/api/v1/health`, afin que la documentation générée reste exploitable.
11. En tant qu'exploitant, je veux que les migrations Flyway s'appliquent toujours automatiquement sur une base PostgreSQL vide au démarrage, afin de conserver le comportement du socle.
12. En tant qu'exploitant, je veux que le worker expose toujours son endpoint de santé Actuator, afin de surveiller son démarrage.
13. En tant que développeur, je veux que les tests d'architecture ArchUnit continuent de vérifier les frontières entre contextes métier et l'architecture hexagonale, afin que la migration ne contourne aucune règle.
14. En tant que responsable qualité, je veux que Spotless et Checkstyle s'exécutent toujours en phase de vérification sur Java 25, afin de conserver le formatage et les règles de style bloquants.
15. En tant que responsable qualité, je veux que JaCoCo continue de produire son rapport et d'appliquer les seuils de couverture existants, afin que la migration ne réduise pas la couverture mesurée.
16. En tant que responsable sécurité, je veux que l'analyse OWASP dependency-check s'exécute toujours dans la CI sur le nouveau socle, afin de détecter les vulnérabilités critiques des dépendances.
17. En tant que mainteneur de la CI, je veux que le workflow d'intégration continue utilise JDK 25 pour le job backend, afin que la CI reflète l'environnement cible du projet.
18. En tant qu'exploitant, je veux que l'image Docker de build backend utilise une image Maven avec JDK 25, afin de construire l'artefact dans les mêmes conditions que la CI.
19. En tant qu'exploitant, je veux que l'image d'exécution du backend utilise un JRE 25 et conserve l'exécution en utilisateur non root, afin de préserver la posture de sécurité.
20. En tant qu'exploitant, je veux que les images Docker du worker suivent la même cible Java 25, afin d'aligner tous les composants Java du monorepo.
21. En tant qu'exploitant, je veux que `docker compose up --build` démarre la pile complète avec les images migrées, afin que le guide de validation manuelle reste exécutable.
22. En tant que mainteneur, je veux que la configuration Docker Compose reste valide (`docker compose config`), afin que le job CI de validation continue de passer.
23. En tant que développeur, je veux que les tests unitaires et d'intégration existants du backend et du worker passent sans modification de leurs assertions métier, afin de garantir l'absence de régression comportementale.
24. En tant que développeur frontend, je veux que les tests Vitest et Playwright existants restent verts, afin de confirmer que la migration backend n'affecte pas le parcours Web.
25. En tant que nouveau contributeur, je veux que le README documente Java 25 et Spring Boot 4.2.1 dans la stack et les prérequis, afin de disposer des bonnes versions dès l'onboarding.
26. En tant qu'exploitant, je veux que le runbook et le guide de validation manuelle mentionnent Java 25, afin que les procédures restent exactes.
27. En tant que décideur technique, je veux que le choix Java 25 LTS / Spring Boot 4.2.1 soit tracé dans la documentation d'architecture, afin d'éviter les ambiguïtés sur les versions de référence.
28. En tant qu'agent IA intervenant sur le dépôt, je veux que les commandes documentées (`./mvnw -B verify -Psecurity`, build Docker, Compose) fonctionnent telles quelles sur le nouveau socle, afin de suivre les procédures sans adaptation.
29. En tant que mainteneur, je veux qu'aucun affaiblissement des contrôles qualité ne soit nécessaire pour faire passer la migration, afin que les seuils de l'ADR 0025 restent applicables.
30. En tant que mainteneur, je veux pouvoir revenir en arrière simplement en revertant la branche de migration, sans migration de données ni changement de schéma, afin de limiter le risque.

## Implementation Decisions

- **Versions cibles** : Java 25 (LTS) et Spring Boot 4.2.1 comme parent unique de tous les modules Maven du monorepo (`shared`, `identity`, `person`, `app`, `worker`). Spring Framework 7.1.x, Hibernate 7.4.x, Flyway 12.x, Jackson 3.x et JUnit 6.x sont ceux gérés par Spring Boot 4.2.1.
- **Documentation OpenAPI** : springdoc passe à la branche 3.x compatible Spring Boot 4 (dernière version stable vérifiée : 3.3.0, alignée sur le parent Spring Boot 4.2.0). Les annotations Swagger (`swagger-annotations-jakarta`) sont alignées sur la version attendue par springdoc 3.x (3.0.0) ou laissées à la gestion de Spring Boot/springdoc si elle existe.
- **Tests d'intégration** : Testcontainers passe en 2.x (version gérée par Spring Boot 4.2.1, 2.0.5 au moment de la rédaction). Les coordonnées d'artefacts renommées en 2.x et les éventuels changements d'API de test (test starter modularisé de Spring Boot 4) sont adaptés sans changer le comportement testé.
- **Comportement préservé** : contrat API inchangé (`/api/v1/health`, `/actuator/health`, `/actuator/health/readiness`, `/v3/api-docs`), titre OpenAPI `API Unify`, opération `getHealth`, OpenAPI 3.1. Base PostgreSQL et utilisateur par défaut `unify`, projet Compose `unify`, réseau Compose inchangés. Aucune migration SQL ni changement de schéma.
- **Architecture** : les paquets `fr.unify` et les règles ArchUnit existantes (dépendances vers l'intérieur, indépendance entre contextes `identity` et `person`, indépendance du socle `shared`) sont conservées à l'identique.
- **Outils de qualité** : Spotless, Checkstyle, ArchUnit, JaCoCo et OWASP dependency-check restent actifs et bloquants avec les seuils existants (ADR 0025). Leurs versions ne sont augmentées que si une incompatibilité Java 25 / Spring Boot 4 l'exige, et sans réduire les contrôles. La configuration Checkstyle existante est conservée.
- **Packaging Docker** : images de build Maven passant de `eclipse-temurin-21` à `eclipse-temurin-25` ; images d'exécution passant de `eclipse-temurin:21-jre-alpine` à `eclipse-temurin:25-jre-alpine` ; création et utilisation de l'utilisateur non root conservées. Les chemins de copie des POM et sources restent valides.
- **CI** : le workflow GitHub Actions installe Temurin 25 pour le job backend ; le reste des jobs (frontend, e2e, mobile, validation Compose) et leurs étapes restent inchangés. La vérification backend complète (`verify -Psecurity`) reste bloquante.
- **Documentation** : mettre à jour les mentions de Java 21 / Spring Boot 3.5 dans le README (stack, prérequis), le runbook, le guide de validation manuelle et les specs/ADR concernés. Consigner le choix Java 25 LTS + Spring Boot 4.2.1 dans la documentation d'architecture (mise à jour de l'ADR socle et/ou nouvel ADR dédié).
- **Changement de code fonctionnel** : aucun nouveau module, aucune nouvelle interface publique, aucun nouvel endpoint. Seules les adaptations imposées par les ruptures Spring Boot 3 → 4 (imports Jackson 3, starters modularisés, API de test, springdoc) sont faites dans les classes existantes du socle.
- **Frontend Web et Mobile** : inchangés sauf mise à jour documentaire si nécessaire ; ils servent uniquement de filet de non-régression.

## Testing Decisions

- **Principe** : ne tester que le comportement observable externe (endpoints, statut de santé, migrations appliquées, spécification OpenAPI générée, règles d'architecture, respect des seuils de qualité), pas les détails d'implémentation ni les versions internes des bibliothèques. Les assertions métier existantes ne doivent pas être affaiblies pour faire passer la migration ; seules les adaptations d'API de test imposées par Spring Boot 4 / JUnit 6 / Testcontainers 2 sont acceptées.
- **Coutures retenues** (validées avec l'utilisateur, aucune nouvelle couture de test) :
  1. **Pipeline Maven de vérification complet** : `./mvnw -B verify -Psecurity` sur JDK 25. Il couvre les tests d'intégration du socle Spring Boot avec PostgreSQL Testcontainers (démarrage sur base vide, `/api/v1/health`, readiness Actuator, migrations Flyway, spécification OpenAPI), le test MockMvc du contrôleur de santé, le test de démarrage du worker, les règles ArchUnit, ainsi que Spotless, Checkstyle, JaCoCo et OWASP dependency-check. C'est la couture principale, la plus haute, et elle doit rester bloquante en CI.
  2. **Docker Compose et images** : `docker compose config` en CI pour la validité de la configuration, puis construction des images backend et worker et démarrage de la pile conformément au guide de validation manuelle du ticket 01 pour vérifier l'exécution réelle sur JRE 25.
  3. **Filet frontend** : tests Vitest (dont le test du composant Web) et tests E2E Playwright existants, inchangés, pour confirmer l'absence de régression du parcours Web.
- **Prior art** : les tests d'intégration du socle et du worker, le test MockMvc, les tests d'architecture ArchUnit, les tests Vitest et le smoke test Playwright existants constituent le prior art ; la migration ne crée pas de nouvelle catégorie de test.
- **Critère d'acceptation** : la CI (backend, frontend, e2e, mobile, compose) est verte sur JDK 25 et la validation manuelle Docker Compose du guide du ticket 01 passe avec les images Java 25.

## Out of Scope

- Toute évolution fonctionnelle ou nouveau module métier (identité, autorisations, personnes, etc.).
- Changement de contrat d'API, de schéma de base de données ou de migration Flyway.
- Migration des stacks frontend Web et Mobile (React, Vite, React Native, Node.js) et de leurs dépendances.
- Mise à niveau des images d'infrastructure non Java (Keycloak, PostgreSQL, Mailpit) sauf incompatibilité bloquante démontrée.
- Passage à Gradle, Maven 4 ou refonte de l'architecture Maven.
- Adoption de fonctionnalités Java 25 (preview ou non) dans le code existant : la migration vise la compatibilité, pas une réécriture stylistique.
- Réduction, report ou assouplissement des contrôles qualité de l'ADR 0025.
- Mise à jour de dépendances non requise par la compatibilité Spring Boot 4.2.1.

## Further Notes

- **Justification du timing** : le projet est au ticket 01 (socle minimal : endpoint de santé, worker, CI). Le coût de migration est aujourd'hui très faible ; il augmentera avec l'arrivée des modules métier du lot 1. Spring Boot 3.5 étant en fin de support OSS, la migration est recommandée maintenant.
- **Risque** : faible à modéré, concentré sur les ruptures Spring Boot 3 → 4 (Spring Framework 7, Jackson 3, JUnit 6, Testcontainers 2, starters de test modularisés, springdoc 3). Rollback simple par revert de branche, sans impact sur les données.
- **Publication** : l'issue tracker du projet et le vocabulaire de labels de triage ne sont pas configurés dans cet environnement ; cette spec est enregistrée dans le dépôt et devra être publiée avec le label `ready-for-agent` après configuration (commande `/setup-matt-pocock-skills`).
