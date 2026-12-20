# Validation manuelle — ticket 01 (socle monorepo, Docker Compose et CI)

Mode opératoire complet pour tester manuellement le ticket 01. Toutes les commandes sont à lancer
depuis **Git Bash** à la racine du dépôt (`unify`).

> La pile Docker est arrêtée par défaut après une session d'implémentation : l'étape 2 la redémarre.

## 0. Prérequis

1. **Docker Desktop démarré** (les tests Testcontainers en ont aussi besoin) :

   ```bash
   docker info --format '{{.ServerVersion}}'
   # attendu : 29.9.2
   ```

2. Vérifier Java, Node, Git :

   ```bash
   java -version    # 25 (le build cible Java 25)
   node --version   # v24.x
   npm --version    # 11.x
   ```

## 1. Vérifier le dépôt et les commits

```bash
git log --oneline -2
git status
```

- Attendu : l'historique des tickets de la migration (dont `09eb049`, `9173ddb` et `d34897a`) et un arbre propre.
- Vérifier que le wrapper Maven est exécutable dans Git (requis par la CI Linux) :

  ```bash
  git ls-tree HEAD mvnw
  # attendu : 100755 blob ... mvnw
  ```

- Vérifier qu'aucun fichier local/généré n'est suivi :

  ```bash
  git ls-files | grep -E '(^|/)(\.env$|node_modules|target/|dist/|coverage/|settings\.local|\.scratch)' || echo "OK rien d'interdit"
  # attendu : OK rien d'interdit
  ```

## 2. Démarrer la pile Docker Compose

```bash
cp .env.example .env
docker compose up -d --build
```

- Le **premier build** est long (téléchargement des dépendances Maven/npm dans les images :
  plusieurs minutes). Les suivants sont rapides.
- Les images `backend` et `worker` sont construites sur **JDK 25** (`maven:3.9-eclipse-temurin-25`)
  et s'exécutent sur **JRE 25 Alpine** (`eclipse-temurin:25-jre-alpine`) en utilisateur non root
  `app` (ADR 0037).
- Vérifier l'état :

  ```bash
  docker compose ps
  ```

- Attendu : **6 services `healthy`** : `postgres`, `keycloak`, `mailpit`, `backend`, `worker`, `web`.
  - `keycloak` peut mettre **1 à 2 minutes** à passer `healthy` (démarrage + schéma base) : c'est normal.
  - Les ports doivent être liés à `127.0.0.1` uniquement (ex. `127.0.0.1:8080->8080/tcp`).
- En cas de souci, suivre les journaux :

  ```bash
  docker compose logs -f backend
  docker compose logs -f keycloak
  ```

**Test optionnel — mot de passe requis** : si `.env` est absent, Compose doit refuser explicitement :

```bash
mv .env .env.bak && docker compose config     # attendu : erreur "POSTGRES_PASSWORD est requis dans .env"
mv .env.bak .env
```

## 3. Tester chaque composant dans le navigateur

| Quoi | URL | Résultat attendu |
|---|---|---|
| **Web** | http://localhost:5173 | Page avec le titre « Unify » et « Socle technique — espace en construction. » |
| **Web (fallback SPA)** | http://localhost:5173/une/route/inconnue | La même page s'affiche (pas de 404 nginx) |
| **Backend santé** | http://localhost:8080/api/v1/health | `{"status":"UP"}` |
| **Backend readiness** | http://localhost:8080/actuator/health/readiness | `{"status":"UP"}` |
| **Swagger UI** | http://localhost:8080/swagger-ui.html | Interface OpenAPI avec l'opération `GET /api/v1/health` |
| **OpenAPI JSON** | http://localhost:8080/v3/api-docs | `"openapi":"3.1.0"`, `"title":"API Unify"`, `"operationId":"getHealth"` |
| **Worker** | http://localhost:8081/actuator/health/readiness | `{"status":"UP"}` |
| **Mailpit** | http://localhost:8025 | Interface Mailpit vide (aucun e-mail envoyé à ce stade, c'est normal) |
| **Keycloak** | http://localhost:8180 | Redirection vers la console admin ; se connecter avec `admin` / `change-me-local-dev` (valeurs de `.env`) |

En ligne de commande, pour tout vérifier d'un coup :

```bash
curl -fsS http://localhost:8080/api/v1/health; echo
curl -fsS http://localhost:8080/actuator/health/readiness; echo
curl -fsS http://localhost:8081/actuator/health/readiness; echo
curl -fsS http://localhost:5173/healthz; echo        # attendu : ok
curl -s -o /dev/null -w '%{http_code}\n' http://localhost:8025/readyz   # attendu : 200
curl -s -o /dev/null -w '%{http_code}\n' http://localhost:8180/         # attendu : 302
curl -sI http://localhost:5173/ | grep -iE 'x-content-type|x-frame|referrer-policy|permissions-policy'
# attendu : nosniff, DENY, strict-origin-when-cross-origin, Permissions-Policy
```

> **À noter** : aucune connexion applicative Keycloak (realm, clients OIDC, écrans de login, envoi
> SMTP vers Mailpit) n'est encore configurée — cela relève des tickets 03 et suivants. Ici on
> vérifie seulement que Keycloak démarre et répond.

## 4. Vérifier PostgreSQL et Flyway

```bash
# Migration appliquée sur la base vide
docker compose exec postgres psql -U unify -d unify \
  -c "select version, description, success from flyway_schema_history;"
# attendu : 1 | baseline | t

# Les deux bases existent (applicative + base dédiée Keycloak)
docker compose exec postgres psql -U unify -d postgres \
  -c "select datname from pg_database where datname in ('unify','keycloak');"
# attendu : unify, keycloak

# Extension pgcrypto créée par la baseline
docker compose exec postgres psql -U unify -d unify \
  -c "select extname from pg_extension;"
# attendu : plpgsql, pgcrypto
```

Pour tester le **démarrage sur base vide** de bout en bout :

```bash
docker compose down -v          # supprime le volume PostgreSQL
docker compose up -d            # réapplique V1__baseline.sql automatiquement
docker compose ps               # backend redevient healthy
docker compose exec postgres psql -U unify -d unify \
  -c "select version, success from flyway_schema_history;"
# attendu : 1 | t
```

> Rappel : `down -v` est irrécupérable (sauvegardes hors MVP, ADR 0033) ; c'est sans risque en dev.

## 5. Vérifier les healthchecks et redémarrages contrôlés

```bash
# Politique de redémarrage de chaque conteneur
docker inspect --format '{{.Name}} restart={{.HostConfig.RestartPolicy.Name}}' $(docker compose ps -q)
# attendu : restart=unless-stopped pour les 6 services

# Détail des sondes (dernier résultat)
docker inspect --format '{{json .State.Health.Status}}' $(docker compose ps -q backend)
# attendu : "healthy"

# Arrêt brutal d'un conteneur → Docker doit le relancer tout seul
docker kill $(docker compose ps -q worker)
sleep 5
docker compose ps worker        # attendu : Up ... (relancé)

# Redémarrage propre
docker compose restart backend
docker compose logs --tail=20 backend
```

## 6. Simuler la CI localement (commandes des jobs GitHub Actions)

### 6.1 Job `backend` (équivalent de `./mvnw -B verify -Psecurity` sans le profil OWASP)

```bash
./mvnw -B verify
```

- Attendu : **BUILD SUCCESS** sur les 6 modules, ~3 minutes, avec :
  - tests Testcontainers (`SocleApplicationTest`, nécessite Docker) ;
  - ArchUnit (`HexagonalArchitectureTest`) ;
  - Spotless + Checkstyle (0 violation) ;
  - JaCoCo ≥ 80 % lignes/branches ;
  - 0 échec.

**Test optionnel — prouver que la CI bloquerait une violation d'architecture** :
créer temporairement un fichier
`backend/identity/src/main/java/fr/unify/identity/domain/TestViolation.java` contenant :

```java
package fr.unify.identity.domain;
import org.springframework.stereotype.Component;
@Component
public class TestViolation {}
```

puis relancer
`./mvnw -B -pl backend/shared,backend/identity,backend/person,backend/app -am test -Dtest=HexagonalArchitectureTest -Dsurefire.failIfNoSpecifiedTests=false`
→ doit **échouer** sur la règle `domain_depends_only_on_java_and_domain`. **Supprimer le fichier ensuite.**

### 6.2 Job `frontend`

```bash
cd web
npm ci
npm run lint
npm run format:check
npm run typecheck
npm run test:coverage      # attendu : 2 tests, couverture 100 %
npm run build              # attendu : dist/ généré
npm audit --audit-level=critical   # attendu : 0 vulnérabilité critique (code 0)
cd ..
```

### 6.3 Job `e2e` (Playwright)

```bash
cd web
npx playwright install --with-deps chromium   # inutile si déjà installé
npm run test:e2e                              # attendu : 1 passed (le build est lancé automatiquement)
cd ..
```

### 6.4 Job `mobile`

```bash
cd mobile
npm ci
npm run typecheck
cd ..
```

### 6.5 Job `compose`

```bash
cp .env.example .env && docker compose config --quiet && echo "compose OK"
```

> **Honnêteté** : le workflow `.github/workflows/ci.yml` n'a **pas encore tourné sur les runners
> GitHub** (aucun remote `git remote -v` n'est configuré). Pour le voir s'exécuter réellement :
> créer un dépôt GitHub **privé**, puis `git remote add origin <url>` et `git push -u origin main`
> (le workflow se déclenche sur `push main` et `pull_request`). Le profil `-Psecurity` (OWASP
> dependency-check) n'a pas été exécuté localement non plus — il télécharge la base NVD et utilise
> le secret `NVD_API_KEY` ; il se lancera en CI.

## 7. Vérifier la documentation et les secrets

1. Ouvrir et parcourir :
   - `README.md` (quickstart, URLs, commandes, seuils qualité, arborescence, politique secrets)
   - `docs/architecture/c4.md` (diagrammes Mermaid de contexte et conteneurs)
   - `docs/data-dictionary.md`
   - `docs/api/openapi.yaml` (OpenAPI 3.1.0, `GET /api/v1/health`)
   - `docs/operations/runbook.md`
2. Comparer le contrat `docs/api/openapi.yaml` avec http://localhost:8080/v3/api-docs : mêmes
   `openapi: 3.1.0`, titre, version, tag `Socle`, `operationId: getHealth`, endpoint `/api/v1/health`.
3. Vérifier l'absence de secrets versionnés :

   ```bash
   git grep -nEi '(password|secret|token|api[_-]?key)\s*[:=]\s*["'"'"']?[A-Za-z0-9]{12,}' -- ':!*.md' ':!*.lock' ':!package-lock.json' || echo "Aucun secret suspect"
   ```

   Et vérifier que `.env.example` ne contient que des valeurs factices (`change-me-local-dev`).

## 8. Nettoyage

```bash
docker compose down          # arrête la pile, conserve le volume postgres-data
# ou, pour repartir de zéro :
docker compose down -v
```

## Correspondance avec les critères d'acceptation du ticket

| Critère du ticket 01 | Étapes de test |
|---|---|
| Monorepo complet (backend, worker, web, mobile, infra, docs) | §1, §6 |
| Règles ArchUnit (pas de Spring/JPA dans `domain`, sens des dépendances, pas de dépendance croisée) + échec CI | §6.1 (+ test de violation optionnel) |
| `docker compose up` démarre les 6 services, healthchecks, redémarrage contrôlé | §2, §3, §5 |
| Flyway crée le schéma sur base vide | §4 |
| Endpoint de santé + spécification OpenAPI versionnée `/api/v1` | §3, §7 |
| CI bloquante : Spotless, Checkstyle, ArchUnit, JaCoCo ≥ 80 %, complexité ≤ 10, ESLint/Prettier, Vitest ≥ 80 %, vulnérabilités critiques, Playwright | §6 (à confirmer par un push GitHub pour l'exécution réelle du workflow) |
| README, C4, dictionnaire de données, OpenAPI, runbook versionnés | §7 |
| Aucun secret dans le dépôt | §1, §7 |
