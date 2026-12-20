# Runbook d'exploitation — environnement de développement

Ce runbook couvre l'environnement local Docker Compose du lot 1 (socle technique). Il n'existe pas
encore d'environnement de production : le choix d'hébergement, le relais SMTP, le domaine et TLS
seront traités au lot déploiement (ADR 0024, 0029, 0034).

## Services et ports

| Service    | Image / build                  | Port(s) hôte     | Health check                                                          |
| ---------- | ------------------------------ | ---------------- | --------------------------------------------------------------------- |
| `postgres` | `postgres:17-alpine`           | `5432`           | `pg_isready -U $POSTGRES_USER -d $POSTGRES_DB`                        |
| `keycloak` | `quay.io/keycloak/keycloak:26.8.3` | `8180` → `8080` | HTTP `GET /health/ready` sur le port de management interne `9000`     |
| `mailpit`  | `axllent/mailpit:v1.35.1`      | `8025`, `1025`   | HTTP `GET /readyz` sur `http://127.0.0.1:8025`                        |
| `backend`  | `backend/Dockerfile`           | `8080`           | `wget http://127.0.0.1:8080/actuator/health/readiness`                |
| `worker`   | `worker/Dockerfile`            | `8081`           | `wget http://127.0.0.1:8081/actuator/health/readiness`                |
| `web`      | `web/Dockerfile` (nginx)       | `5173` → `80`    | `wget http://127.0.0.1/healthz`                                       |

Tous les services partagent le réseau bridge dédié `unify_app` et ont une politique de
redémarrage `restart: unless-stopped`. Le backend et Keycloak attendent `postgres` en état
`service_healthy` (`depends_on`).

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

Variables lues par les applications et injectées par Compose (non exposées dans `.env.example`) :

- `backend` : `SPRING_DATASOURCE_URL` (`jdbc:postgresql://postgres:5432/<POSTGRES_DB>`),
  `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` ; le port d'écoute `SERVER_PORT`
  (défaut `8080`) est défini dans `application.yml`, pas dans Compose.
- `worker` : `WORKER_SERVER_PORT` (défaut `8081`, injecté par Compose à `8081`).
- `keycloak` : `KC_DB=postgres`, `KC_DB_URL=jdbc:postgresql://postgres:5432/keycloak`, `KC_DB_USERNAME`,
  `KC_DB_PASSWORD` (réutilise les variables PostgreSQL), `KC_BOOTSTRAP_ADMIN_USERNAME/PASSWORD`,
  `KC_HEALTH_ENABLED=true`.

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

# Arrêter en conservant les données (volume postgres-data)
docker compose down

# Arrêter et réinitialiser complètement (supprime le volume PostgreSQL)
docker compose down -v
```

Après un démarrage, vérifier les sondes :

```bash
curl -fsS http://localhost:8080/api/v1/health
curl -fsS http://localhost:8080/actuator/health/readiness
curl -fsS http://localhost:8081/actuator/health/readiness
curl -fsS http://localhost:5173/healthz
curl -fsS http://localhost:8025/readyz
```

## Dépannage

| Symptôme                                              | Pistes                                                                                   |
| ----------------------------------------------------- | ---------------------------------------------------------------------------------------- |
| `POSTGRES_PASSWORD est requis dans .env` au démarrage | `.env` absent ou incomplet : `cp .env.example .env`.                                     |
| Port déjà utilisé (`5432`, `8080`, `8081`, `5173`, `8025`, `1025`, `8180`) | Arrêter le processus local concerné ou adapter le port hôte dans `compose.yaml`. |
| `keycloak` reste `starting` longtemps                 | Premier démarrage (augmentation Quarkus + schéma) : compter 1 à 2 minutes ; suivre `docker compose logs -f keycloak`. |
| `backend` ne démarre pas                              | Vérifier `docker compose logs backend` : base accessible (`postgres` healthy), migrations Flyway valides. |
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
