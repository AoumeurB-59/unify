# Runbook d'exploitation — environnement de développement

Ce runbook couvre l'environnement local Docker Compose du lot 1 (socle technique). Il n'existe pas
encore d'environnement de production : le choix d'hébergement, le relais SMTP, le domaine et TLS
seront traités au lot déploiement (ADR 0024, 0029, 0034).

## Services et ports

| Service         | Image / build                      | Port(s) hôte         | Health check                                                          |
| --------------- | ---------------------------------- | -------------------- | --------------------------------------------------------------------- |
| `postgres`      | `postgres:17-alpine`               | `5432`               | `pg_isready -U $POSTGRES_USER -d $POSTGRES_DB`                        |
| `keycloak`      | `quay.io/keycloak/keycloak:26.8.3` | `8180` → `8080`      | HTTP `GET /health/ready` sur le port de management interne `9000`     |
| `mailpit`       | `axllent/mailpit:v1.35.1`          | `8025`, `1025`       | HTTP `GET /readyz` sur `http://127.0.0.1:8025`                        |
| `backend`       | `backend/Dockerfile`               | `8080`               | `wget http://127.0.0.1:8080/actuator/health/readiness`                |
| `worker`        | `worker/Dockerfile`                | `8081`               | `wget http://127.0.0.1:8081/actuator/health/readiness`                |
| `web`           | `web/Dockerfile` (nginx)           | `5173` → `80`        | `wget http://127.0.0.1/healthz`                                       |
| `otel-collector`| `otel/opentelemetry-collector-contrib:0.167.0` | `4317` (gRPC), `4318` (HTTP) | Pas de healthcheck Docker (image distroless) ; endpoints OTLP |
| `tempo`         | `grafana/tempo:3.1.2`              | `3200`               | Pas de healthcheck Docker (image distroless) ; HTTP `GET /ready`      |
| `loki`          | `grafana/loki:3.7.11`              | `3100`               | Pas de healthcheck Docker (image distroless) ; HTTP `GET /ready`      |
| `prometheus`    | `prom/prometheus:v3.17.0`          | `9090`               | HTTP `GET /-/healthy`                                                 |
| `grafana`       | `grafana/grafana:13.4.0`           | `3000`               | HTTP `GET /api/health`                                                |

Tous les services partagent le réseau bridge dédié `unify_app` et ont une politique de
redémarrage `restart: unless-stopped`. Le backend et Keycloak attendent `postgres` en état
`service_healthy` (`depends_on`) ; Grafana attend `prometheus` (`service_healthy`) puis `tempo` et
`loki` (`service_started`). Tous les ports publiés sont liés à `127.0.0.1`.

Le backend et le worker sont compilés sur **JDK 25** dans l'image `maven:3.9-eclipse-temurin-25`
et s'exécutent sur **JRE 25 Alpine** (`eclipse-temurin:25-jre-alpine`) avec l'utilisateur non root
`app` (ADR 0037).

## Variables d'environnement

Les variables sont lues par Docker Compose depuis le fichier `.env` à la racine (non versionné).
Partir de `.env.example` :

```bash
cp .env.example .env
```

| Variable                   | Rôle                                                  | Requise | Valeur d'exemple locale |
| -------------------------- | ----------------------------------------------------- | ------- | ----------------------- |
| `POSTGRES_USER`            | Utilisateur PostgreSQL (base applicative et Keycloak) | non (défaut `unify`) | `unify` |
| `POSTGRES_PASSWORD`        | Mot de passe PostgreSQL                               | **oui** | `change-me-local-dev`   |
| `POSTGRES_DB`              | Nom de la base applicative                            | non (défaut `unify`) | `unify` |
| `KEYCLOAK_ADMIN_USERNAME`  | Administrateur initial de la console Keycloak         | non (défaut `admin`) | `admin` |
| `KEYCLOAK_ADMIN_PASSWORD`  | Mot de passe de l'administrateur Keycloak initial     | **oui** | `change-me-local-dev`   |
| `GRAFANA_ADMIN_USER`       | Administrateur initial de Grafana                     | non (défaut `admin`) | `admin` |
| `GRAFANA_ADMIN_PASSWORD`   | Mot de passe de l'administrateur Grafana initial      | **oui** | `change-me-local-dev`   |

Variables lues par les applications et injectées par Compose (non exposées dans `.env.example`) :

- `backend` : `SPRING_DATASOURCE_URL` (`jdbc:postgresql://postgres:5432/<POSTGRES_DB>`),
  `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD`, `OTEL_EXPORTER_OTLP_ENDPOINT`
  (`http://otel-collector:4318`) ; le port d'écoute `SERVER_PORT` (défaut `8080`) est défini dans
  `application.yml`, pas dans Compose.
- `worker` : `WORKER_SERVER_PORT` (défaut `8081`, injecté par Compose à `8081`),
  `OTEL_EXPORTER_OTLP_ENDPOINT` (`http://otel-collector:4318`).
- `keycloak` : `KC_DB=postgres`, `KC_DB_URL=jdbc:postgresql://postgres:5432/keycloak`, `KC_DB_USERNAME`,
  `KC_DB_PASSWORD` (réutilise les variables PostgreSQL), `KC_BOOTSTRAP_ADMIN_USERNAME/PASSWORD`,
  `KC_HEALTH_ENABLED=true`.
- `grafana` : `GF_SECURITY_ADMIN_USER/PASSWORD` (depuis `GRAFANA_ADMIN_*`), désactivation des
  rapports d'usage (`GF_ANALYTICS_REPORTING_ENABLED=false`), vérifications de mises à jour
  (`GF_ANALYTICS_CHECK_FOR_UPDATES=false`, `GF_ANALYTICS_CHECK_FOR_PLUGIN_UPDATES=false`), liens de
  retour (`GF_ANALYTICS_FEEDBACK_LINKS_ENABLED=false`) et flux d'actualités
  (`GF_NEWS_NEWS_FEED_ENABLED=false`).

Variables OTLP optionnelles lues par les applications (valeurs par défaut dans `application.yml`) :
`OTEL_EXPORTER_OTLP_ENDPOINT` (défaut `http://localhost:4318`), `OTEL_TRACES_SAMPLING_PROBABILITY`
(défaut `1.0` en développement via `management.tracing.sampling.probability`) et
`DEPLOYMENT_ENVIRONMENT` (attribut de ressource `deployment.environment.name`, défaut `development`).

En CI, `NVD_API_KEY` (optionnel mais recommandé) est fourni via les secrets GitHub Actions pour
l'analyse OWASP des dépendances (`./mvnw -B verify -Psecurity`).

## Démarrage, arrêt, supervision

```bash
# Démarrer / reconstruire après un changement de code ou de Dockerfile
docker compose up -d --build

# État et santé de chaque service
docker compose ps

# Suivre les journaux (tous les services ou un seul)
docker compose logs -f
docker compose logs -f backend

# Redémarrer un service
docker compose restart backend

# Arrêter en conservant les données (volumes postgres-data et volumes d'observabilité)
docker compose down

# Arrêter et réinitialiser complètement (supprime les volumes postgres-data, tempo-data,
# loki-data, prometheus-data et grafana-data)
docker compose down -v
```

Après un démarrage, vérifier les sondes :

```bash
curl -fsS http://localhost:8080/api/v1/health
curl -fsS http://localhost:8080/actuator/health/readiness
curl -fsS http://localhost:8081/actuator/health/readiness
curl -fsS http://localhost:5173/healthz
curl -fsS http://localhost:8025/readyz
curl -fsS http://localhost:3000/api/health
curl -fsS http://localhost:9090/-/healthy
curl -fsS http://localhost:3200/ready
curl -fsS http://localhost:3100/ready
```

## Observabilité

Le backend et le worker sont instrumentés avec **OpenTelemetry** (Spring Boot Starter OpenTelemetry,
registre Micrometer OTLP, pont Micrometer Tracing OpenTelemetry et appender Logback OpenTelemetry) :

- **traces** : spans HTTP automatiques (Micrometer Observation) exportés en OTLP HTTP vers
  l'OTel Collector, puis vers Tempo ;
- **métriques** : métriques Micrometer (HTTP, JVM, processus) exportées toutes les 15 s en OTLP vers
  le Collector, exposées par celui-ci en Prometheus et scrapées par Prometheus ;
- **logs** : logs Logback (console + appender OpenTelemetry) exportés en OTLP vers le Collector, puis
  vers Loki, avec les identifiants `trace_id`/`span_id` en métadonnées structurées lorsqu'un span est
  actif ; le format console inclut `[traceId-spanId]` grâce à la corrélation Micrometer ;
- **attributs de ressource** : `service.name` (`unify-backend`/`unify-worker`) et
  `deployment.environment.name` (`development` par défaut).

Grafana (http://localhost:3000) est provisionné avec les sources de données **Prometheus**
(par défaut), **Loki** et **Tempo**. La corrélation est configurée dans les deux sens : champ dérivé
`trace_id` sur Loki (lien vers Tempo) et « Logs for this trace » sur Tempo (filtre Loki par
`trace_id` et `service_name`).

Vérifications rapides :

```bash
# Trace générée par un appel API (identifiant affiché dans les logs du contrôleur ou via l'API Tempo)
curl -fsS http://localhost:8080/api/v1/health
curl -fsS "http://localhost:3200/api/search?q=%7B%7D&limit=5"

# Logs corrélés dans Loki (remplacer <traceId> par l'identifiant de la trace, visible dans les
# logs du backend ou via l'API Tempo)
curl -fsS --get http://localhost:3100/loki/api/v1/query_range \
  --data-urlencode 'query={service_name="unify-backend"} | trace_id="<traceId>"'

# Métriques HTTP dans Prometheus
curl -fsS --get http://localhost:9090/api/v1/query \
  --data-urlencode 'query=http_server_requests_milliseconds_count{service_name="unify-backend"}'
```

**Souveraineté** : aucune donnée d'observabilité ne sort de l'infrastructure maîtrisée. Tous les
ports sont liés à `127.0.0.1`, le Collector n'exporte que vers `tempo:4317`, `loki:3100/otlp` et
l'endpoint Prometheus interne, et les rapports d'usage/télémétrie de Grafana (`GF_ANALYTICS_*`,
`GF_NEWS_*`) comme de Loki/Tempo (`analytics.reporting_enabled`, `usage_report.reporting_enabled`)
sont désactivés. Les configurations sont dans `infra/observability/`.

## Dépannage

| Symptôme                                              | Pistes                                                                                   |
| ----------------------------------------------------- | ---------------------------------------------------------------------------------------- |
| `POSTGRES_PASSWORD est requis dans .env` au démarrage | `.env` absent ou incomplet : `cp .env.example .env`.                                     |
| Port déjà utilisé (`5432`, `8080`, `8081`, `5173`, `8025`, `1025`, `8180`, `3000`, `3100`, `3200`, `4317`, `4318`, `9090`) | Arrêter le processus local concerné ou adapter le port hôte dans `compose.yaml`. |
| `keycloak` reste `starting` longtemps                 | Premier démarrage (augmentation Quarkus + schéma) : compter 1 à 2 minutes ; suivre `docker compose logs -f keycloak`. |
| `backend` ne démarre pas                              | Vérifier `docker compose logs backend` : base accessible (`postgres` healthy), migrations Flyway valides. |
| Aucune trace ou aucun log dans Grafana                | Vérifier `docker compose ps` et `docker compose logs otel-collector` ; `tempo` et `loki` n'ont pas de healthcheck Docker (images distroless) mais répondent sur `/ready` après quelques secondes. |
| Grafana ne démarre pas                                | Vérifier que `GRAFANA_ADMIN_PASSWORD` est défini dans `.env` (`cp .env.example .env`) et consulter `docker compose logs grafana`. |
| Logs sans identifiant de trace                        | Les logs émis hors d'un span (démarrage, initialisation) n'ont pas de `trace_id` ; appeler un endpoint API ou vérifier `DEPLOYMENT_ENVIRONMENT`/l'endpoint OTLP. |
| Schéma ou données incohérents après un changement de migration | En développement uniquement : `docker compose down -v` puis `docker compose up -d --build` (réinitialise la base). |
| Erreur Docker `read-only file system` / métadonnées  | Vérifier l'espace disque puis redémarrer Docker Desktop.                                  |
| Build backend très lent dans Docker                   | Le cache Maven du conteneur est vide au premier build : reconstruire avec le cache BuildKit ou préférer `./mvnw -B verify` en local. |

## Sauvegardes

**Aucune sauvegarde n'est mise en place pour le MVP** (ADR 0033) : le risque de perte définitive des
données de l'environnement de développement est accepté. Ne saisir aucune donnée réelle non
reproductible. Un volume Docker supprimé (`docker compose down -v`) est irrécupérable.

## Gestion des secrets

- Ne jamais committer `.env`, ni de mot de passe, jeton ou clé : `.env` est dans `.gitignore`, seul
  `.env.example` (valeurs factices) est versionné.
- Les secrets CI et de déploiement vivent dans les secrets GitHub Actions (ADR 0031).
- Les valeurs de `.env.example` sont strictement locales et ne doivent pas être réutilisées hors
  développement.
- Les identifiants de service de l'API Admin Keycloak (tickets suivants) seront fournis par
  l'environnement, hors code source.

## CI

La CI GitHub Actions (`.github/workflows/ci.yml`) s'exécute sur chaque push sur `main` et chaque pull
request, avec `permissions: contents: read`. Jobs : `backend` (Maven verify + profil `security`),
`frontend` (lint, format, typecheck, tests avec couverture, build, audit npm), `e2e` (Playwright
Chromium), `mobile` (typecheck) et `compose` (validation de la configuration Compose).
