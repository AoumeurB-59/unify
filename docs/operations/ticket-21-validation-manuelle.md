# Validation manuelle — ticket 21 (sécurité, performance et documentation)

Mode opératoire pour vérifier les contrôles transverses de clôture du lot 1 (ADR 0025, 0026, 0038) :
tests de sécurité de l'API sur Testcontainers mutualisés et Keycloak réel, charge k6 et mesure
d'affichage Web à la demande, workflows CI (PR rapide, validations manuelles, dépendances
planifiées) et documentation versionnée. Toutes les commandes sont à lancer depuis **Git Bash** à
la racine du dépôt (`unify`).

## 0. Prérequis

1. Docker Desktop démarré, Java 25, Node 24 et npm 11.
2. Dépendances Web : `cd web && npm ci && npx playwright install chromium && cd ..`.
3. Aucun autre `docker compose up` en cours pour les étapes de performance (ports fixes `5432`,
   `8180`, `8025`, `1025`, `8080`, `8081`, `5173`). Le fichier `e2e.env` ne contient que des
   valeurs jetables locales.

## 1. Sécurité et accélération des tests backend

```bash
./mvnw -B verify
```

Attendu — en plus des contrôles existants (Spotless, Checkstyle, ArchUnit, JaCoCo ≥ 80 %,
couverture) :

- **Tests de sécurité** (`SecurityIntegrationTest`, pile Testcontainers mutualisée) :
  en-têtes de sécurité (`X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Cache-Control:
  no-store`, `Pragma: no-cache`, `Expires: 0`, `WWW-Authenticate: Bearer` en `401`) ; CORS
  (préflight et requête depuis `http://localhost:5173` acceptés, origine étrangère refusée `403`) ;
  porteur sans état / CSRF (aucun `Set-Cookie`, mutation sans jeton refusée `401` même avec cookie
  forgé, mutation avec jeton acceptée sans jeton CSRF) ; validation des entrées (`400` et codes
  stables `INVALID_REQUEST` / `VALIDATION_ERROR` / `details[].code` sur UUID, dates, e-mails,
  longueurs, pagination, sans fuite interne) ; IDOR (Profil non Administrateur → `403 ACCESS_DENIED`
  sur Personnes, Comptes, Journal d'audit et Matrice ; `/api/v1/me` et historique des connexions
  bornés au sujet du jeton malgré paramètres/en-têtes d'usurpation ; identifiant inconnu ou sujet
  sans compte → `404`/`403` sans fuite).
- **Anti-force brute réel** (`KeycloakRealmIntegrationTest`) : après cinq échecs de connexion sur
  un compte créé dans le Keycloak réel (Testcontainers), la connexion suivante avec le bon mot de
  passe est refusée et l'état brute-force Keycloak indique `disabled=true` (verrouillage
  temporaire, `permanentLockout=false`).
- **Pile Testcontainers mutualisée** (ADR 0038) : `SharedTestInfrastructure` démarre une seule
  fois par exécution le PostgreSQL (rôle `unify_app` + migrations Flyway), le serveur d'identité
  de test, le collecteur OTLP et le stub d'API Admin Keycloak ; `SharedKeycloakInfrastructure`
  partage Keycloak + Mailpit réels pour les tests concernés ; le contexte Spring est réutilisé
  entre classes de configuration identique et Surefire est configuré avec `forkCount=1` /
  `reuseForks=true`. Chaque classe réinitialise les données et la matrice de permissions dans son
  `@BeforeEach` (isolation préservée). La durée de `./mvnw -B verify` doit être nettement
  inférieure aux ~20 min mesurées avant mutualisation (mesurer avec `/usr/bin/time` ou l'horloge
  Maven).
- **Analyse OWASP** : hors `verify` PR ; vérifier localement avec
  `./mvnw -B -Psecurity verify -DskipTests` (clé `NVD_API_KEY` optionnelle mais recommandée).

## 2. Performance (à la demande)

```bash
# Pile fraîche (démonstration désactivée, premier Administrateur amorcé par e2e.env)
docker compose --env-file e2e.env down -v --remove-orphans
docker compose --env-file e2e.env up -d --build --wait --wait-timeout 1200 \
  postgres keycloak mailpit backend worker web

# Seed dédié : 5 000 Personnes + perf.eleve (Élève / Adhérent, sans MFA) et perf.admin
node perf/seed.mjs

# Échauffement (10 s, sans seuil)
MSYS_NO_PATHCONV=1 docker run --rm --network unify_app \
  -v "$PWD/perf:/perf:ro" \
  -e API_URL=http://backend:8080 \
  -e KEYCLOAK_URL=http://keycloak:8080 \
  -e WEB_REDIRECT_URI=http://localhost:5173/auth/callback \
  grafana/k6:2.4.0 run /perf/warmup.js

# Charge bloquante : p95 < 300 ms et p99 < 1 s par endpoint critique (ADR 0026)
MSYS_NO_PATHCONV=1 docker run --rm --network unify_app \
  -v "$PWD/perf:/perf:ro" \
  -e API_URL=http://backend:8080 \
  -e KEYCLOAK_URL=http://keycloak:8080 \
  -e WEB_REDIRECT_URI=http://localhost:5173/auth/callback \
  grafana/k6:2.4.0 run /perf/load.js

# Affichage du tableau de bord < 2 s (médiane de 3 connexions réelles)
cd web && npm run test:e2e:perf && cd ..
```

Attendu :

- le seed crée 5 000 Personnes (`perf.person.00001`…`05000@example.test`) et les deux comptes prêts
  (mot de passe défini, aucune action requise en attente) sans passer par le code de production ;
- les jetons k6 sont obtenus par le vrai flux OIDC Authorization Code + PKCE (compte non privilégié
  `perf.eleve@example.test` pour `/api/v1/me`, compte `perf.admin@example.test` pour les endpoints
  d'administration) ;
- k6 échoue si un seuil `p(95)<300` ou `p(99)<1000` est dépassé sur `persons`, `persons-search`,
  `permission-matrix`, `audit-log` ou `me` ; Playwright échoue si la médiane d'affichage du tableau
  de bord atteint ou dépasse 2 000 ms ;
- en fin de vérification : `docker compose --env-file e2e.env down -v --remove-orphans` (le seed
  est jetable et ne doit jamais être joué hors développement local).

## 3. Workflows CI et documentation

```bash
ls .github/workflows
# attendu : ci.yml, e2e-complet.yml, performance.yml, dependances.yml
```

- `ci.yml` (PR/push, bloquant) : `backend` (`./mvnw -B verify` sans `-Psecurity`), `frontend`
  (dont `npm audit --audit-level=critical`), `e2e` (Playwright rapide sur build de prévisualisation
  avec API interceptée : connexion, tableau de bord, profil, arabe/RTL — sans Docker), `mobile`,
  `compose`.
- `e2e-complet.yml` : `workflow_dispatch` uniquement (aucun `push`/`pull_request`), exécute
  `npm run test:e2e:compose` et nettoie la pile en `if: always()`.
- `performance.yml` : `workflow_dispatch` uniquement, échauffement k6, seed, k6 à seuils et mesure
  Playwright de l'affichage.
- `dependances.yml` : planification hebdomadaire (`schedule`) + `workflow_dispatch`, exécute
  `./mvnw -B -Psecurity verify -DskipTests` avec `NVD_API_KEY`.
- Contrat OpenAPI (`docs/api/openapi.yaml`) : les 22 `operationId` exposés par les contrôleurs
  (hors endpoint interne `@Hidden` `/api/v1/internal/auth-events`) y figurent ; l'architecture C4,
  le dictionnaire de données (dont `session_revocations`) et le runbook (sécurité, performance,
  workflows) sont complétés. Aucun secret réel n'est versionné (`e2e.env` : valeurs jetables).
