# Validation manuelle — ticket 12 (événements d'authentification Keycloak et historique des connexions)

Mode opératoire pour vérifier le flux entrant d'audit d'authentification (ADR 0030, ADR 0034) :
listener SPI Keycloak `unify-auth-events` → `POST /api/v1/internal/auth-events` authentifié par
secret de service → journal d'audit append-only, et consultation par chaque utilisateur de son
propre historique via `GET /api/v1/me/login-history`. Toutes les commandes sont à lancer depuis
**Git Bash** à la racine du dépôt (`unify`).

## 0. Prérequis

1. Docker Desktop démarré (`docker info --format '{{.ServerVersion}}'`).
2. Java 25 et `.env` créé depuis `.env.example` (valeurs de développement uniquement), contenant
   `UNIFY_AUTH_EVENTS_SECRET` (secret de service partagé Keycloak ↔ backend, hors code source).
3. Base recréée avec les migrations du ticket 12 (`V12`) : en cas de doute, `docker compose down -v`.

## 1. Vérifications automatisées

```bash
./mvnw -B -q -pl backend/keycloak-spi -am test
./mvnw -B -q -pl backend/identity -am test
./mvnw -B -q -pl backend/app -am test \
  -Dtest=AuthenticationEventsIntegrationTest,AuditLogIntegrationTest,KeycloakRealmConfigurationTest \
  -Dsurefire.failIfNoSpecifiedTests=false
./mvnw -B -q spotless:check
```

Attendu :

- `AuthEventMapperTest`, `UnifyAuthEventsListenerProviderTest`, `HttpAuthEventSenderTest` :
  traduction des événements Keycloak (`LOGIN`, `LOGIN_ERROR`, `UPDATE_TOTP`, `REMOVE_TOTP`,
  `UPDATE_PASSWORD`, connexion par code de secours), envoi JSON avec l'en-tête
  `X-Unify-Service-Secret`, tolérance aux indisponibilités du backend ;
- `RecordAuthenticationEventUseCaseTest`, `ListMyLoginHistoryUseCaseTest`,
  `LoginHistoryControllerTest`, `AuthenticationEventControllerTest`,
  `ServiceSecretAuthenticationFilterTest` : écriture d'audit (acteur `keycloak`, Personne
  pseudonymisée), validation des types, périmètre self-service et refus du canal interne ;
- `AuthenticationEventsIntegrationTest` : `POST /api/v1/internal/auth-events` accepté (`202`) avec
  le bon secret et écrit dans `audit_logs`, refusé (`401`) sans secret, avec un mauvais secret ou
  avec un simple jeton utilisateur ; `GET /api/v1/me/login-history` ne renvoie que les événements
  de l'utilisateur authentifié ;
- `KeycloakRealmConfigurationTest` : `eventsEnabled` reste `true` et `eventsListeners` contient
  `jboss-logging` (secours) et `unify-auth-events`.

## 2. Démarrer la pile et vérifier le listener Keycloak

```bash
docker compose up -d --build
docker compose ps
```

Keycloak est construit depuis `infra/keycloak/Dockerfile`, qui embarque le jar
`backend/keycloak-spi` dans `/opt/keycloak/providers/`. Vérifier l'absence d'erreur de fournisseur :

```bash
docker compose logs keycloak | grep -i "unify-auth-events\|provider"
```

## 3. Événements d'authentification et historique des connexions

1. Connecter un utilisateur via la SPA (`http://localhost:5173`) avec un mot de passe erroné puis
   un mot de passe correct ; activer/désactiver le MFA, utiliser un code de secours et réinitialiser
   le mot de passe.
2. Vérifier le journal d'audit (Administrateur) :

```bash
curl -sS "http://localhost:8080/api/v1/audit-log?eventType=LOGIN_SUCCEEDED" \
  -H "Authorization: Bearer $TOKEN_ADMIN"
```

Attendu : entrées d'acteur `keycloak` pour `LOGIN_SUCCEEDED`, `LOGIN_FAILED`, `MFA_ENABLED`,
`MFA_DISABLED`, `RECOVERY_CODE_USED` et `PASSWORD_RESET`, avec la Personne pseudonymisée et les
détails techniques (`clientId`, `ipAddress`, `error`, `authMethod`, `credentialType`, `eventId`).

3. Consulter son propre historique avec le jeton de l'utilisateur :

```bash
curl -sS "http://localhost:8080/api/v1/me/login-history" \
  -H "Authorization: Bearer $TOKEN_UTILISATEUR"
```

Attendu : uniquement ses propres événements, du plus récent au plus ancien ; le jeton d'un autre
utilisateur ne donne accès qu'à son propre historique.

## 4. Refus du canal interne non authentifié

```bash
# Sans secret → 401
curl -sS -o /dev/null -w '%{http_code}\n' -X POST http://localhost:8080/api/v1/internal/auth-events \
  -H "Content-Type: application/json" \
  -d '{"eventType":"LOGIN_SUCCEEDED","subject":"sujet-test"}'

# Mauvais secret → 401
curl -sS -o /dev/null -w '%{http_code}\n' -X POST http://localhost:8080/api/v1/internal/auth-events \
  -H "Content-Type: application/json" -H "X-Unify-Service-Secret: mauvais" \
  -d '{"eventType":"LOGIN_SUCCEEDED","subject":"sujet-test"}'

# Bon secret → 202 et entrée d'audit écrite
curl -sS -o /dev/null -w '%{http_code}\n' -X POST http://localhost:8080/api/v1/internal/auth-events \
  -H "Content-Type: application/json" -H "X-Unify-Service-Secret: $UNIFY_AUTH_EVENTS_SECRET" \
  -d '{"eventId":"validation-manuelle-1","eventType":"LOGIN_SUCCEEDED","subject":"sujet-test"}'
```

Si le backend est momentanément indisponible, le listener SPI journalise un avertissement sans
bloquer Keycloak et les événements restent consultables côté Keycloak (`jboss-logging`).
