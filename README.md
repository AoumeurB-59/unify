# Unify

Unify est une application privée de gestion associative (adhérents, élèves, familles, activités, finances, pédagogie, événements…). Ce dépôt est un **monorepo** qui démarre par le lot 1 : socle technique, identité, authentification déléguée à Keycloak et autorisations.

> État actuel : **socle monorepo exécutable, Docker Compose, CI bloquante et observabilité OpenTelemetry migrés sur Java 25 et Spring Boot 4.2.1**. Les modules métier arrivent dans les tickets suivants (voir `docs/specs/lot-1-identite-autorisations.md`).

## Stack

| Composant        | Technologies                                                                 |
| ---------------- | ---------------------------------------------------------------------------- |
| Backend          | Java 25, Spring Boot 4.2.1, Maven multi-modules, architecture hexagonale, JPA/Hibernate, Flyway, PostgreSQL 17, springdoc OpenAPI |
| Worker           | Java 25, Spring Boot 4.2.1 (traitements asynchrones et périodiques, port 8081) |
| Web              | React 19, TypeScript 5.9, Vite 7, Vitest, ESLint, Prettier, Playwright       |
| Mobile           | React Native 0.89 + TypeScript (squelette uniquement au lot 1)               |
| Identité         | Keycloak 26 (auto-hébergé, base PostgreSQL dédiée)                            |
| E-mails (dev)    | Mailpit (capture SMTP locale, aucun envoi réel)                               |
| Observabilité    | OpenTelemetry (traces, métriques, logs OTLP), OTel Collector, Grafana 13, Loki 3, Tempo 3, Prometheus 3 |
| Infra locale     | Docker Compose                                                                |
| CI               | GitHub Actions (bloquante, seuils qualité ADR 0025)                           |

Les décisions structurantes sont consignées dans les ADR `docs/adr/` (0018 à 0037 pour le lot 1) et le vocabulaire métier dans `GLOSSARY.md`.

## Prérequis

- Docker 29+ avec Docker Compose (v2+) pour la pile complète et les tests Testcontainers
- JDK 25 (le build cible Java 25 ; Maven est fourni par le wrapper `./mvnw`)
- Node.js 24 et npm 11 (Web et Mobile)
- Git

## Démarrage rapide

```bash
cp .env.example .env
# Adapter éventuellement les valeurs locales dans .env (jamais de secret réel dans le dépôt)
docker compose up -d --build
```

| Service         | URL / port                                                              |
| --------------- | ----------------------------------------------------------------------- |
| Web             | http://localhost:5173                                                   |
| Backend (santé) | http://localhost:8080/api/v1/health                                     |
| OpenAPI runtime | http://localhost:8080/v3/api-docs · Swagger UI http://localhost:8080/swagger-ui.html |
| Worker (santé)  | http://localhost:8081/actuator/health/readiness                         |
| Keycloak        | http://localhost:8180 (console admin, identifiants dans `.env`)         |
| Mailpit         | http://localhost:8025 (SMTP sur le port 1025)                           |
| Grafana         | http://localhost:3000 (identifiants `GRAFANA_ADMIN_USER` / `GRAFANA_ADMIN_PASSWORD` dans `.env`) |
| Prometheus      | http://localhost:9090 (métriques OTLP collectées par l'OTel Collector)  |
| Tempo           | http://localhost:3200 (traces OTLP)                                     |
| Loki            | http://localhost:3100 (logs OTLP)                                       |
| OTel Collector  | `localhost:4317` (gRPC) et `localhost:4318` (HTTP)                       |
| PostgreSQL      | `localhost:5432` (base applicative + base `keycloak`)                   |

Vérifier l'état de tous les services :

```bash
docker compose ps
docker compose logs -f backend
docker compose down          # arrêter sans perdre les données
docker compose down -v       # arrêter et réinitialiser les volumes PostgreSQL et d'observabilité
```

### Observabilité

Le backend et le worker exportent leurs **traces, métriques et logs** en OTLP vers l'OTel Collector
(`OTEL_EXPORTER_OTLP_ENDPOINT=http://otel-collector:4318` dans Compose). Le Collector route les
traces vers Tempo, les logs vers Loki et les métriques vers Prometheus ; Grafana est pré-provisionné
avec les trois sources de données et la corrélation trace ↔ logs (`trace_id`).

Pour observer un appel API :

```bash
curl -fsS http://localhost:8080/api/v1/health
# Ouvrir Grafana → Explore → Tempo : chercher service.name=unify-backend
# Puis « Logs for this trace » (ou Loki : {service_name="unify-backend"} | trace_id="<traceId>")
```

Aucune donnée d'observabilité ne sort de la pile locale : les ports sont liés à `127.0.0.1`, le
Collector n'exporte que vers Tempo, Loki et Prometheus, et les rapports d'usage/télémétrie Grafana,
Loki et Tempo sont désactivés. Procédure complète : `docs/operations/ticket-02-validation-manuelle.md`.

Procédures détaillées : `docs/operations/runbook.md`.

## Développement local (hors conteneurs)

### Backend

```bash
./mvnw -B verify                     # compile, tests, Spotless, Checkstyle, JaCoCo, ArchUnit (Docker requis)
./mvnw -B verify -Psecurity          # ajoute l'analyse de vulnérabilités OWASP (NVD_API_KEY recommandé)

# API sur http://localhost:8080 (PostgreSQL local requis : docker compose up -d postgres)
./mvnw -B -pl backend/app -am install -DskipTests
./mvnw -B -pl backend/app spring-boot:run

# Worker sur http://localhost:8081
./mvnw -B -pl worker spring-boot:run
```

Au démarrage, l'API attend une base PostgreSQL accessible via `SPRING_DATASOURCE_URL`,
`SPRING_DATASOURCE_USERNAME` et `SPRING_DATASOURCE_PASSWORD` (défauts : `localhost:5432`,
base `unify`). Flyway applique automatiquement les migrations de
`backend/app/src/main/resources/db/migration` sur une base vide.

### Web

```bash
cd web
npm ci
npm run dev            # http://localhost:5173
npm run lint
npm run format:check
npm run typecheck
npm run test:coverage  # Vitest + seuils 80 %
npm run build
npm run test:e2e       # Playwright (lance le build puis le preview sur le port 4173)
```

### Mobile

```bash
cd mobile
npm ci
npm run typecheck
```

## Qualité et seuils bloquants

Les seuils sont définis par l'ADR 0025 et appliqués par la CI (`.github/workflows/ci.yml`) :

| Contrôle                        | Outil                                                | Seuil / règle                                         |
| ------------------------------- | ---------------------------------------------------- | ----------------------------------------------------- |
| Formatage Java                  | Spotless (google-java-format, fins de ligne UNIX)    | Échec si non conforme                                 |
| Style Java                      | Checkstyle                                           | 0 violation ; complexité cyclomatique ≤ 10            |
| Architecture                    | ArchUnit                                             | `domain` sans framework ; `infrastructure → application → domain` ; pas de dépendance croisée entre contextes |
| Couverture backend              | JaCoCo                                              | ≥ 80 % lignes et ≥ 80 % branches (hors DTO/généré)    |
| Vulnérabilités backend          | OWASP dependency-check (`-Psecurity`)                | Échec si CVSS ≥ 9                                     |
| Frontend                        | ESLint (strict type-checked) + Prettier              | 0 erreur ; complexité ≤ 10                            |
| Couverture frontend             | Vitest + `@vitest/coverage-v8`                       | ≥ 80 % lignes, branches, fonctions, instructions      |
| Vulnérabilités npm              | `npm audit --audit-level=critical`                   | Échec sur vulnérabilité critique                      |
| Bout en bout                    | Playwright (Chromium)                                | Scénario de fumée sur le build de production          |
| Configuration Compose           | `docker compose config --quiet`                      | Configuration valide                                  |

## Arborescence

```
.
├── backend/
│   ├── shared/       # socle technique (erreurs, outbox, sécurité, i18n, observabilité)
│   ├── identity/     # contexte Identité / Autorisations (comptes, profils, permissions, audit)
│   ├── person/       # contexte Personne
│   ├── app/          # application Spring Boot assemblée (API REST, migrations Flyway)
│   └── Dockerfile
├── worker/           # worker Spring Boot séparé (traitements asynchrones/périodiques)
├── web/              # SPA React + TypeScript (Vite)
├── mobile/           # squelette React Native + TypeScript
├── infra/
│   ├── observability/ # configs OTel Collector, Tempo, Loki, Prometheus, provisioning Grafana
│   ├── postgres/     # scripts d'initialisation PostgreSQL (base Keycloak)
│   └── web/          # configuration nginx (SPA, en-têtes de sécurité, /healthz)
├── config/checkstyle # règles Checkstyle partagées
├── docs/
│   ├── adr/          # décisions d'architecture (ADR 0001 à 0037)
│   ├── specs/        # spécifications de lot
│   ├── architecture/ # C4 initial (contexte + conteneurs)
│   ├── api/          # contrat OpenAPI versionné
│   └── operations/   # runbook d'exploitation et guides de validation
├── compose.yaml      # pile de développement complète
├── pom.xml           # reactor Maven (backend + worker)
├── .env.example      # variables locales attendues par Docker Compose
└── .github/workflows/ci.yml
```

Chaque contexte du backend est organisé en couches `domain` (POJO purs), `application` (cas d'usage et ports) et `infrastructure` (adaptateurs REST, JPA, Keycloak, jobs).

## Sécurité et secrets

- Aucun secret réel n'est versionné. `.env` est ignoré par Git ; seul `.env.example` (valeurs factices locales) est commité.
- Les secrets CI (`NVD_API_KEY`, secrets de déploiement) sont stockés dans les secrets GitHub Actions (ADR 0031).
- Les identifiants de développement (Keycloak, PostgreSQL) sont fournis via `.env` et ne doivent jamais être réutilisés hors développement local.
- L'application ne stocke ni mot de passe ni secret TOTP : l'authentification est déléguée à Keycloak (ADR 0034).
- En développement, tous les e-mails d'authentification sont capturés par Mailpit, sans envoi réel (ADR 0029).

## Documentation

- [Spécification du lot 1](docs/specs/lot-1-identite-autorisations.md)
- [Glossaire métier](GLOSSARY.md) et [définition produit](PRODUCT_DEFINITION.md)
- [Architecture C4 (contexte et conteneurs)](docs/architecture/c4.md)
- [Dictionnaire de données](docs/data-dictionary.md)
- [Contrat OpenAPI](docs/api/openapi.yaml)
- [Runbook d'exploitation](docs/operations/runbook.md)
- [Validation manuelle du ticket 01](docs/operations/ticket-01-validation-manuelle.md)
- [Validation manuelle du ticket 02 — observabilité](docs/operations/ticket-02-validation-manuelle.md)
- [ADR](docs/adr/) — notamment 0018 (monorepo), 0023 (observabilité OpenTelemetry et Grafana), 0025 (qualité CI), 0031 (GitHub Actions), 0035 (architecture hexagonale), 0037 (Java 25 / Spring Boot 4.2.1)

## Sauvegardes

Conformément à l'ADR 0033, les sauvegardes sont **reportées hors MVP** : la perte des données de l'environnement de mise au point est acceptée. Aucune donnée réelle ne doit être saisie dans cet environnement.
