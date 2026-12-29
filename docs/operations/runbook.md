# Runbook d'exploitation — environnement de développement

Ce runbook couvre l'environnement local Docker Compose du lot 1 (socle technique). Il n'existe pas
encore d'environnement de production : le choix d'hébergement, le relais SMTP, le domaine et TLS
seront traités au lot déploiement (ADR 0024, 0029, 0034).

## Services et ports

| Service         | Image / build                      | Port(s) hôte         | Health check                                                          |
| --------------- | ---------------------------------- | -------------------- | --------------------------------------------------------------------- |
| `postgres`      | `postgres:17-alpine`               | `5432`               | `pg_isready -U $POSTGRES_USER -d $POSTGRES_DB`                        |
| `keycloak`      | `infra/keycloak/Dockerfile` (base `quay.io/keycloak/keycloak:26.8.3` + SPI `backend/keycloak-spi`) | `8180` → `8080`      | HTTP `GET /health/ready` sur le port de management interne `9000` ; importe le realm `unify` au démarrage |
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
redémarrage `restart: unless-stopped`. Le backend attend `postgres` puis Keycloak (nécessaire au
chargement des données de démonstration en développement) en état `service_healthy`, et Keycloak
attend `postgres` (`service_healthy`) ; Grafana attend `prometheus` (`service_healthy`) puis
`tempo` et `loki` (`service_started`). Tous les ports publiés sont liés à `127.0.0.1`.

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
| `APP_DB_PASSWORD`          | Mot de passe du rôle applicatif non superutilisateur `unify_app` (ADR 0030) | **oui** | `change-me-local-dev` |
| `UNIFY_AUDIT_PSEUDONYM_KEY`| Clé HMAC-SHA256 de pseudonymisation des Personnes dans le journal d'audit (obligatoire, à changer en production ; la modifier change les pseudonymes donc le filtrage par Personne des entrées antérieures) | **oui** | `change-me-local-dev` |
| `UNIFY_AUTH_EVENTS_SECRET` | Secret de service partagé entre le listener SPI Keycloak et l'endpoint interne des événements d'authentification (ADR 0034, hors code source) | **oui** | `change-me-local-dev` |
| `KEYCLOAK_ADMIN_USERNAME`  | Administrateur initial de la console Keycloak         | non (défaut `admin`) | `admin` |
| `KEYCLOAK_ADMIN_PASSWORD`  | Mot de passe de l'administrateur Keycloak initial     | **oui** | `change-me-local-dev`   |
| `KEYCLOAK_BACKEND_CLIENT_SECRET` | Secret du client de service `unify-backend` (API Admin) | **oui** | `change-me-local-dev` |
| `KEYCLOAK_PUBLIC_URL`      | URL publique de Keycloak (émetteur des jetons)         | non (défaut `http://localhost:8180`) | `http://localhost:8180` |
| `WEB_BASE_URL`             | URL publique de la SPA (redirections OIDC et CORS)     | non (défaut `http://localhost:5173`) | `http://localhost:5173` |
| `MOBILE_REDIRECT_URI`      | URI de retour du client mobile public                 | non (défaut `unifymobile://auth/callback`) | `unifymobile://auth/callback` |
| `SMTP_HOST`                | Relais SMTP des e-mails techniques (Keycloak et worker) | **oui** | `mailpit` |
| `SMTP_PORT`                | Port du relais SMTP                                   | **oui** | `1025` |
| `SMTP_FROM`                | Adresse expéditrice des e-mails techniques             | **oui** | `no-reply@unify.local` |
| `SMTP_FROM_DISPLAY_NAME`   | Nom affiché de l'expéditeur                           | non (défaut `Unify`) | `Unify` |
| `SMTP_REPLY_TO`            | Adresse de réponse                                     | non (vide) | `no-reply@unify.local` |
| `SMTP_AUTH`                | Authentification SMTP (`true`/`false`)                 | non (défaut `false`) | `false` |
| `SMTP_USER` / `SMTP_PASSWORD` | Identifiants SMTP (si `SMTP_AUTH=true`)             | non (vides) | — |
| `SMTP_STARTTLS`            | Activation STARTTLS (`true`/`false`)                  | non (défaut `false`) | `false` |
| `SMTP_SSL`                 | Connexion SMTP implicite TLS (`true`/`false`)         | non (défaut `false`) | `false` |
| `GRAFANA_ADMIN_USER`       | Administrateur initial de Grafana                     | non (défaut `admin`) | `admin` |
| `GRAFANA_ADMIN_PASSWORD`   | Mot de passe de l'administrateur Grafana initial      | **oui** | `change-me-local-dev`   |
| `SPRING_PROFILES_ACTIVE`   | Profils Spring actifs pour le backend (`dev` par défaut dans Compose ; `prod` en production) | non (défaut `dev`) | `dev` |
| `UNIFY_DEMO_ENABLED`       | Chargement des données fictives de démonstration sous profils `dev`/`test` uniquement (jamais en production) | non (défaut `true` en dev/test) | `true` |

Variables lues par les applications et injectées par Compose (non exposées dans `.env.example`) :

- `backend` : `SPRING_PROFILES_ACTIVE` (`dev` par défaut dans Compose), `UNIFY_DEMO_ENABLED`
  (`true` par défaut, effectif uniquement sous profils `dev`/`test`), `SPRING_DATASOURCE_URL` (`jdbc:postgresql://postgres:5432/<POSTGRES_DB>`),
  `SPRING_DATASOURCE_USERNAME=unify_app`, `SPRING_DATASOURCE_PASSWORD` (depuis `APP_DB_PASSWORD`),
  `SPRING_FLYWAY_USER` (depuis `POSTGRES_USER`) et `SPRING_FLYWAY_PASSWORD` (depuis
  `POSTGRES_PASSWORD`) pour que Flyway migre avec le rôle propriétaire superutilisateur tandis que
  l'application utilise le rôle non superutilisateur `unify_app` (ADR 0030),
  `UNIFY_AUDIT_PSEUDONYM_KEY` (pseudonymisation du journal d'audit),
  `UNIFY_AUTH_EVENTS_SECRET` (secret de service du canal interne des événements d'authentification),
  `OTEL_EXPORTER_OTLP_ENDPOINT`
  (`http://otel-collector:4318`), `KEYCLOAK_ISSUER_URI`
  (`<KEYCLOAK_PUBLIC_URL>/realms/unify`), `KEYCLOAK_JWK_SET_URI`
  (`http://keycloak:8080/realms/unify/protocol/openid-connect/certs`), `KEYCLOAK_ADMIN_URL`
  (`http://keycloak:8080`), `KEYCLOAK_REALM=unify`, `KEYCLOAK_ADMIN_CLIENT_ID=unify-backend`,
  `KEYCLOAK_ADMIN_CLIENT_SECRET` (depuis `KEYCLOAK_BACKEND_CLIENT_SECRET`) et
  `UNIFY_CORS_ALLOWED_ORIGINS` (depuis `WEB_BASE_URL`) et `UNIFY_JOBS_MAX_ATTEMPTS` (défaut `5`,
  limite de tentatives des jobs écrits dans l'outbox) ; le port d'écoute `SERVER_PORT` (défaut
  `8080`) est défini dans `application.yml`, pas dans Compose.
- `postgres` : `POSTGRES_USER`, `POSTGRES_PASSWORD`, `POSTGRES_DB` et `APP_DB_PASSWORD` (utilisé
  par `infra/postgres/init/02-app-role.sh` à la première initialisation du volume pour créer le
  rôle `unify_app LOGIN` non superutilisateur).
- `worker` : `WORKER_SERVER_PORT` (défaut `8081`, injecté par Compose à `8081`),
  `OTEL_EXPORTER_OTLP_ENDPOINT` (`http://otel-collector:4318`), `SPRING_DATASOURCE_URL`
  (`jdbc:postgresql://postgres:5432/<POSTGRES_DB>`), `SPRING_DATASOURCE_USERNAME=unify_app` et
  `SPRING_DATASOURCE_PASSWORD` (depuis `APP_DB_PASSWORD`) pour consommer la file de jobs PostgreSQL
  (l'outbox et les jobs sont créés par les migrations Flyway du backend, d'où l'attente de la
  santé du backend). Le worker réutilise aussi le relais SMTP (`SMTP_HOST`, `SMTP_PORT`,
  `SMTP_FROM`, `SMTP_FROM_DISPLAY_NAME`, `SMTP_REPLY_TO`, `SMTP_AUTH`, `SMTP_USER`,
  `SMTP_PASSWORD`, `SMTP_STARTTLS`, `SMTP_SSL`) et `WEB_BASE_URL` pour les e-mails de changement
  d'e-mail (vérification avec lien `/confirmer-email?token=...` et notification à l'ancienne
  adresse). Variables optionnelles du worker (valeurs par défaut dans `application.yml`) :
  `UNIFY_JOBS_MAX_ATTEMPTS` (`5`), `UNIFY_WORKER_SCHEDULING_ENABLED` (`true`),
  `UNIFY_WORKER_POLLING_INTERVAL_MS` (`5000`), `UNIFY_WORKER_PERIODIC_INTERVAL_SECONDS`
  (`86400`), `UNIFY_WORKER_PERIODIC_ENQUEUE_INTERVAL_MS` (`60000`),
  `UNIFY_WORKER_JOB_BATCH_SIZE` (`10`), `UNIFY_WORKER_JOB_LOCK_DURATION_SECONDS` (`120`) et
  `UNIFY_WORKER_JOB_RETRY_DELAY_SECONDS` (`30`).
- `keycloak` : `KC_DB=postgres`, `KC_DB_URL=jdbc:postgresql://postgres:5432/keycloak`, `KC_DB_USERNAME`,
  `KC_DB_PASSWORD` (réutilise les variables PostgreSQL), `KC_BOOTSTRAP_ADMIN_USERNAME/PASSWORD`,
  `KC_HEALTH_ENABLED=true`, `KC_HOSTNAME` (depuis `KEYCLOAK_PUBLIC_URL`), `SMTP_*` (voir tableau
  ci-dessus), `WEB_BASE_URL`, `MOBILE_REDIRECT_URI`, `KEYCLOAK_BACKEND_CLIENT_SECRET`,
  `UNIFY_AUTH_EVENTS_ENDPOINT` (`http://backend:8080/api/v1/internal/auth-events`) et
  `UNIFY_AUTH_EVENTS_SECRET` (secret de service du listener SPI) ; ces
  variables sont résolues par le remplacement `${...}` du JSON du realm à l'import. Le realm,
  le thème et la blacklist sont montés en lecture seule dans
  `/opt/keycloak/data/import`, `/opt/keycloak/themes/unify` et
  `/opt/keycloak/data/password-blacklists`.
- `web` : arguments de build `VITE_OIDC_ISSUER` (`<KEYCLOAK_PUBLIC_URL>/realms/unify`) et
  `VITE_OIDC_CLIENT_ID` (`unify-web`), lus par Vite à la compilation.
- `grafana` : `GF_SECURITY_ADMIN_USER/PASSWORD` (depuis `GRAFANA_ADMIN_*`), désactivation des
  rapports d'usage (`GF_ANALYTICS_REPORTING_ENABLED=false`), vérifications de mises à jour
  (`GF_ANALYTICS_CHECK_FOR_UPDATES=false`, `GF_ANALYTICS_CHECK_FOR_PLUGIN_UPDATES=false`), liens de
  retour (`GF_ANALYTICS_FEEDBACK_LINKS_ENABLED=false`) et flux d'actualités
  (`GF_NEWS_NEWS_FEED_ENABLED=false`).

Variables optionnelles de l'amorçage lues par le backend (valeurs par défaut dans
`application.yml`) : `UNIFY_BOOTSTRAP_ENABLED` (`false`), `UNIFY_BOOTSTRAP_EMAIL`,
`UNIFY_BOOTSTRAP_LAST_NAME`, `UNIFY_BOOTSTRAP_FIRST_NAME`, `UNIFY_BOOTSTRAP_BIRTH_DATE` (ISO
`AAAA-MM-JJ`) et `UNIFY_BOOTSTRAP_PHONE` (vide par défaut). Lorsque `UNIFY_BOOTSTRAP_ENABLED=true`
est fourni par l'environnement du conteneur `backend` (cas de la pile Compose/`e2e.env`),
l'amorçage idempotent s'exécute au démarrage du serveur ; pour une exécution ponctuelle en mode
commande sans serveur HTTP, utiliser l'argument `--unify.bootstrap.enabled=true` (ou la propriété
système `-Dunify.bootstrap.enabled=true`). Variables du journal d'audit :
`UNIFY_AUDIT_PSEUDONYM_KEY` (clé HMAC de pseudonymisation, **obligatoire** : le backend refuse de
démarrer si elle est vide ; renseignée dans `.env`) et `UNIFY_AUDIT_VERIFY_ENABLED` (`false` par
défaut ; `true` active la commande de vérification de la chaîne de hachage).

Variables OTLP optionnelles lues par les applications (valeurs par défaut dans `application.yml`) :
`OTEL_EXPORTER_OTLP_ENDPOINT` (défaut `http://localhost:4318`), `OTEL_TRACES_SAMPLING_PROBABILITY`
(défaut `1.0` en développement via `management.tracing.sampling.probability`) et
`DEPLOYMENT_ENVIRONMENT` (attribut de ressource `deployment.environment.name`, défaut `development`).

En CI, `NVD_API_KEY` (optionnel mais recommandé) est fourni via les secrets GitHub Actions pour le
workflow planifié/manuel des dépendances (`./mvnw -B -Psecurity verify -DskipTests`).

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

## Authentification Keycloak

Le realm unique `unify` est défini en code dans `infra/keycloak/realm-unify.json` et importé par
Keycloak (`start-dev --import-realm`) lorsque le realm n'existe pas dans la base `keycloak`.

| Élément | Valeur configurée |
| ------- | ----------------- |
| Inscription / fédération | Auto-inscription désactivée ; aucune fédération d'identité ; connexion par courriel et mot de passe |
| Sessions / jetons | Access Token 15 min (900 s), SSO idle 30 jours (2 592 000 s), SSO max 90 jours (7 776 000 s), rotation des refresh tokens (`revokeRefreshToken=true`, `refreshTokenMaxReuse=0`) |
| Réinitialisation | Lien valable 1 heure (`actionTokenGeneratedByUserLifespan=3600`), à usage unique |
| Anti-force brute | `bruteForceProtected=true`, verrouillage temporaire après 5 échecs (4 s min, paliers 60 s, max 900 s), pas de verrouillage permanent |
| Mot de passe | `length(12)`, `hashAlgorithm(argon2)` (Argon2id, paramètres par défaut Keycloak équivalents OWASP : m=7168 Kio, t=5, p=1), `passwordBlacklist(compromised-passwords.txt)` local, pas d'expiration périodique |
| MFA | TOTP (6 chiffres, 30 s, HmacSHA1), codes de secours générés par l'action `CONFIGURE_TOTP` (`add-recovery-codes=true`) ; flux `unify-browser` acceptant TOTP **ou** code de secours |
| Thèmes | `loginTheme=unify`, `emailTheme=unify` (nom/logo Unify, français, arabe RTL et anglais LTR ; e-mails FR/AR/EN selon la langue de l'utilisateur ; `locales=fr,ar,en` et messages personnalisés FR/AR/EN) |
| Langues | `fr` (défaut), `ar` (RTL) et `en` (LTR) |
| Événements | `eventsEnabled=true`, `adminEventsEnabled=true`, listeners `jboss-logging` (secours) et `unify-auth-events` (SPI `backend/keycloak-spi` qui transmet les événements à l'endpoint interne) |
| Clients | `unify-web` (public, Authorization Code + PKCE S256, redirection `<WEB_BASE_URL>/*`), `unify-mobile` (public, PKCE S256, redirection `<MOBILE_REDIRECT_URI>`), `unify-backend` (confidentiel, service account, rôles `realm-management` `manage-users`, `view-users`, `query-users`, portée `kc-admin-api`) |

URLs utiles :

- Découverte OIDC : `http://localhost:8180/realms/unify/.well-known/openid-configuration`
- Console du compte (profil, langue, MFA, codes de secours) :
  `http://localhost:8180/realms/unify/account/`
- Console d'administration : `http://localhost:8180/admin/` (identifiants
  `KEYCLOAK_ADMIN_USERNAME` / `KEYCLOAK_ADMIN_PASSWORD`)

Vérifier le realm et la politique de mot de passe via l'API Admin (le jeton `master` de
l'administrateur bootstrap) :

```bash
KC_ADMIN_TOKEN=$(curl -fsS -X POST http://localhost:8180/realms/master/protocol/openid-connect/token \
  -d grant_type=password -d client_id=admin-cli \
  -d username=admin -d password=change-me-local-dev \
  | python -c "import sys,json; print(json.load(sys.stdin)['access_token'])")
curl -fsS -H "Authorization: Bearer $KC_ADMIN_TOKEN" http://localhost:8180/admin/realms/unify \
  | python -c "import sys,json; r=json.load(sys.stdin); print({k:r[k] for k in ['realm','passwordPolicy','accessTokenLifespan','ssoSessionIdleTimeout','ssoSessionMaxLifespan','revokeRefreshToken','actionTokenGeneratedByUserLifespan','bruteForceProtected','eventsEnabled','loginTheme','emailTheme','supportedLocales','defaultLocale']})"
```

### Mise à jour d'un realm existant

`--import-realm` n'importe un realm que s'il est absent : modifier `infra/keycloak/realm-unify.json`
ne met pas à jour un realm déjà présent dans la base `keycloak`. Pour activer l'anglais
(`supportedLocales` = `fr`, `ar`, `en`, `defaultLocale` = `fr`) sur un environnement existant sans
perdre les comptes ni les données, mettre à jour le realm via l'API Admin puis redémarrer Keycloak
pour recharger les messages du thème montés en lecture seule :

```bash
curl -fsS -H "Authorization: Bearer $KC_ADMIN_TOKEN" http://localhost:8180/admin/realms/unify \
  | python -c "import sys,json; r=json.load(sys.stdin); r['internationalizationEnabled']=True; r['supportedLocales']=['fr','ar','en']; r['defaultLocale']='fr'; r['loginTheme']='unify'; r['emailTheme']='unify'; print(json.dumps(r))" \
  | curl -fsS -X PUT -H "Authorization: Bearer $KC_ADMIN_TOKEN" \
      -H "Content-Type: application/json" --data-binary @- \
      http://localhost:8180/admin/realms/unify
docker compose restart keycloak
```

Vérifier ensuite que `supportedLocales` contient `en` et que `defaultLocale` vaut `fr` (commande
ci-dessus), puis ouvrir la page de connexion avec `ui_locales=en` pour contrôler `lang="en"`,
`dir="ltr"` et les libellés anglais (`Sign in to Unify`), ainsi qu'un e-mail technique (activation,
réinitialisation ou action requise) en anglais. Sur une pile de développement sans données à
conserver, l'alternative destructrice est `docker compose down -v` puis
`docker compose up -d --build`, qui réimporte le realm depuis le code. Les messages personnalisés
anglais proviennent des fichiers `messages_en.properties` des thèmes montés dans
`/opt/keycloak/themes/unify` : ils doivent être déployés avec le thème avant le redémarrage.

E-mails techniques : en développement, Keycloak envoie vers `mailpit:1025` et tous les e-mails
sont consultables sur http://localhost:8025 (aucun envoi réel). En production, renseigner les
variables `SMTP_*` avec le relais français et le domaine expéditeur dédiés (hors code source,
ADR 0029). Les placeholders `${SMTP_*}` du realm sont résolus **une seule fois à l'import** : après
un changement de relais ou de domaine, supprimer le realm puis le réimporter (ou réinitialiser les
volumes en développement).

Liste locale de mots de passe compromis : le fichier
`infra/keycloak/password-blacklists/compromised-passwords.txt` (un mot de passe en minuscules par
ligne) est versionné dans l'infrastructure, sans appel externe (ADR 0028). Pour la mettre à jour
périodiquement, remplacer son contenu depuis une liste hors ligne et redémarrer Keycloak ou
attendre le rechargement automatique du fournisseur (intervalle de vérification 60 s par défaut) ;
en cas d'ajout d'un nouveau fichier, adapter `passwordBlacklist(<nom-fichier>)` dans le realm.

## Amorçage du premier Administrateur

Aucun compte n'est seedé en dur. Sur une base vide, la commande d'initialisation (ADR 0032)
s'exécute dans un conteneur `backend` ponctuel (aucun serveur HTTP démarré, le processus se termine
après avoir journalisé l'état) :

```bash
docker compose run --rm backend \
  --unify.bootstrap.enabled=true \
  --unify.bootstrap.email=admin.premier@example.test \
  --unify.bootstrap.last-name=Admin \
  --unify.bootstrap.first-name=Premier \
  --unify.bootstrap.birth-date=1980-01-01 \
  --unify.bootstrap.phone="+33 6 00 00 00 00"
```

Les paramètres sont également disponibles par variables d'environnement
(`UNIFY_BOOTSTRAP_ENABLED`, `UNIFY_BOOTSTRAP_EMAIL`, `UNIFY_BOOTSTRAP_LAST_NAME`,
`UNIFY_BOOTSTRAP_FIRST_NAME`, `UNIFY_BOOTSTRAP_BIRTH_DATE`, `UNIFY_BOOTSTRAP_PHONE`). Le fichier
`compose.yaml` les transmet au service `backend` : avec `UNIFY_BOOTSTRAP_ENABLED=true` dans
l'environnement du conteneur, l'amorçage s'exécute idempotemment au démarrage du serveur Web
(comportement utilisé par `e2e.env`). Le mode commande ponctuel (sans serveur HTTP) exige
l'argument `--unify.bootstrap.enabled=true` (ou `-Dunify.bootstrap.enabled=true`). Les identifiants
de service de l'API Admin Keycloak viennent de `KEYCLOAK_ADMIN_CLIENT_ID` et
`KEYCLOAK_ADMIN_CLIENT_SECRET` (le secret de `.env`, jamais dans le code) ; s'ils sont absents ou
vides, la commande échoue avec un message explicite avant tout appel HTTP.

Comportement attendu :

- premier passage : création de la Personne, de l'utilisateur Keycloak sans mot de passe (actions
  requises `UPDATE_PASSWORD`, `VERIFY_EMAIL`, `CONFIGURE_TOTP`), envoi de l'e-mail d'action à usage
  unique via Mailpit, puis création du Compte utilisateur lié par `sub` avec les Profils
  `ADMINISTRATEUR` et `ELEVE_ADHERENT` ; trace `Premier Administrateur créé : ...` ;
- relance alors qu'un Compte Administrateur existe : aucune création, trace
  `Un Administrateur existe déjà : aucun doublon créé (...)` ;
- si le lien n'atteint pas le destinataire alors qu'aucun Compte n'a été enregistré, la transaction
  applicative est annulée ; relancer la commande recrée la Personne au besoin, réutilise
  l'utilisateur Keycloak existant (reprise après échec) et renvoie le lien ;
- consulter le lien dans Mailpit (http://localhost:8025), définir le mot de passe, activer le MFA
  TOTP à la première connexion, puis se connecter à la SPA.

Procédure détaillée et vérifications : `docs/operations/ticket-06-validation-manuelle.md`.

## Données de démonstration (développement et test uniquement)

Avec la pile de développement (`SPRING_PROFILES_ACTIVE=dev` par défaut pour le service `backend`
dans `compose.yaml`), le backend charge automatiquement au démarrage cinq Personnes et Comptes
utilisateur fictifs couvrant les cinq Profils, sans aucune donnée personnelle réelle :

| Compte fictif (e-mail)          | Profils                                            |
| ------------------------------- | -------------------------------------------------- |
| `admin.demo@example.test`       | `ADMINISTRATEUR`, `ELEVE_ADHERENT`                 |
| `personnel.demo@example.test`   | `PERSONNEL_ADMINISTRATIF`, `ELEVE_ADHERENT`        |
| `intervenant.demo@example.test` | `INTERVENANT`, `ELEVE_ADHERENT`                    |
| `eleve.demo@example.test`       | `ELEVE_ADHERENT`                                   |
| `parent.demo@example.test`      | `PARENT_RESPONSABLE_LEGAL`, `ELEVE_ADHERENT`       |

Le chargement est idempotent et rejouable (relancer le backend ne crée aucun doublon ni e-mail
supplémentaire) ; les utilisateurs Keycloak sont créés sans mot de passe et leur e-mail d'action
est consultable sur http://localhost:8025 (Mailpit). Le MFA TOTP est exigé pour les Profils
`ADMINISTRATEUR` et `PERSONNEL_ADMINISTRATIF`. En production (profil `prod` ou aucun profil
`dev`/`test`), ce jeu de données n'est jamais chargé ; `UNIFY_DEMO_ENABLED=false` (dans `.env` ou
l'environnement du conteneur) permet aussi de le désactiver en développement. Le chargement est
ignoré en mode commande (amorçage du premier Administrateur ou vérification de la chaîne d'audit).
Le détail de la validation manuelle figure dans
`docs/operations/ticket-19-validation-manuelle.md`.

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

## Journal d'audit et vérification de la chaîne

Le journal d'audit (`audit_logs`, ADR 0030) est append-only pour le rôle applicatif `unify_app`
(`SELECT` et `INSERT` uniquement). Vérifier les droits :

```bash
docker compose exec -T postgres psql -U unify -d unify -c \
  "SELECT grantee, privilege_type FROM information_schema.role_table_grants \
   WHERE table_name = 'audit_logs' ORDER BY grantee, privilege_type"
# attendu : unify_app | INSERT et unify_app | SELECT uniquement (pour unify_app)
```

Vérifier l'intégrité de la chaîne de hachage (mode commande, sans serveur HTTP) :

```bash
docker compose run --rm backend --unify.audit.verify.enabled=true
```

- Chaîne valide : log `Chaîne d'audit valide : N entrées vérifiées.` et code de sortie `0`.
- Altération détectée : log `Chaîne d'audit invalide : entrée altérée à la séquence S (id=...,
  raison).`, code de sortie non nul ; la première entrée dont le `entry_hash` ne correspond plus
  au contenu ou dont `previous_hash` rompt la chaîne est désignée.

Consulter le journal via l'API (jeton d'un Administrateur) :

```bash
curl -fsS -H "Authorization: Bearer $TOKEN" \
  "http://localhost:8080/api/v1/audit-log?page=0&size=20"
curl -fsS -H "Authorization: Bearer $TOKEN" \
  "http://localhost:8080/api/v1/audit-log?eventType=ACCESS_DENIED&from=2026-01-01T00:00:00Z"
# Recherche par nom, prénom ou UUID d'une Personne actrice ou cible :
curl -fsS -H "Authorization: Bearer $TOKEN" \
  "http://localhost:8080/api/v1/audit-log?search=Amina%20Demo"
```

Un volume PostgreSQL antérieur au ticket 07 ne contient pas le rôle `unify_app` : réinitialiser
`docker compose down -v` (développement uniquement) ou créer le rôle manuellement avec `LOGIN` et
le mot de passe `APP_DB_PASSWORD`. Validation manuelle complète :
`docs/operations/ticket-07-validation-manuelle.md`.

## Dépannage

| Symptôme                                              | Pistes                                                                                   |
| ----------------------------------------------------- | ---------------------------------------------------------------------------------------- |
| `POSTGRES_PASSWORD est requis dans .env` au démarrage | `.env` absent ou incomplet : `cp .env.example .env`.                                     |
| Port déjà utilisé (`5432`, `8080`, `8081`, `5173`, `8025`, `1025`, `8180`, `3000`, `3100`, `3200`, `4317`, `4318`, `9090`) | Arrêter le processus local concerné ou adapter le port hôte dans `compose.yaml`. |
| `keycloak` reste `starting` longtemps                 | Premier démarrage (augmentation Quarkus, schéma et import du realm) : compter 1 à 3 minutes ; suivre `docker compose logs -f keycloak`. |
| Le realm `unify` n'est pas réimporté après modification | L'import ne s'exécute que si le realm n'existe pas : supprimer le realm via l'API Admin (`DELETE /admin/realms/unify`) puis redémarrer Keycloak, ou en développement `docker compose down -v` (efface toutes les données). |
| E-mails non reçus dans Mailpit                      | Vérifier `SMTP_HOST`/`SMTP_PORT`/`SMTP_FROM` dans `.env`, `docker compose logs keycloak`, `docker compose logs worker`, et `curl -fsS http://localhost:8025/readyz`. |
| Erreur `invalidPasswordBlacklistedMessage` ou min 12 | Comportement attendu : politique de mot de passe du realm (`length(12)`, blacklist locale, Argon2id). |
| 401 sur l'API malgré un jeton                           | Vérifier `KEYCLOAK_ISSUER_URI` (doit égaler `iss` du jeton, URL publique `KEYCLOAK_PUBLIC_URL`) et `KEYCLOAK_JWK_SET_URI` (clés publiques accessibles depuis le conteneur backend). |
| `backend` ne démarre pas                              | Vérifier `docker compose logs backend` : base accessible (`postgres` healthy), migrations Flyway valides. |
| `password authentication failed for user "unify_app"` | Volume PostgreSQL antérieur au ticket 07 sans rôle `unify_app` : en développement `docker compose down -v` puis `docker compose up -d --build`, ou créer le rôle avec le mot de passe `APP_DB_PASSWORD`. |
| `Chaîne d'audit invalide`                             | Une entrée a été altérée hors application (DBA/superutilisateur) : identifier la séquence signalée, la conserver comme preuve et restaurer depuis une sauvegarde (non disponible au MVP) — ne pas modifier le journal à la main. |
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
- Les identifiants de service de l'API Admin Keycloak (`KEYCLOAK_BACKEND_CLIENT_SECRET`) et les
  variables SMTP sont fournis par l'environnement, hors code source ; le realm JSON ne contient
  que des références `${...}`.

## Sécurité (tests automatisés)

Les tests de sécurité de l'API sont des tests d'intégration JUnit exécutés par
`./mvnw -B verify` dans le job CI `backend` (aucun job dédié, aucun outil externe comme ZAP) :

- `SecurityIntegrationTest` (Testcontainers PostgreSQL + `TestIdentityServer`) :
  - **en-têtes de sécurité** des réponses API (`X-Content-Type-Options: nosniff`,
    `X-Frame-Options: DENY`, `Cache-Control: no-store`, `Pragma: no-cache`, `Expires: 0`,
    `WWW-Authenticate: Bearer` sur `401`) ;
  - **CORS** : préflight et requête réelle depuis `http://localhost:5173` acceptés
    (`Access-Control-Allow-Origin`, `Vary: Origin`), origine étrangère refusée en `403` sans
    en-tête `Access-Control-Allow-Origin` (`UNIFY_CORS_ALLOWED_ORIGINS` configure l'origine Web) ;
  - **CSRF / porteur sans état** : aucun cookie de session émis (`Set-Cookie` absent), requête
    mutante sans jeton porteur (même avec un cookie `JSESSIONID` forgé) refusée en `401`, mutation
    avec jeton porteur acceptée sans jeton CSRF ;
  - **validation des entrées** : UUID, dates, e-mails, longueurs et pagination renvoient `400` avec
    des codes stables (`INVALID_REQUEST`, `VALIDATION_ERROR`, `details[].code` =
    `REQUIRED`/`TOO_LONG`/`INVALID_EMAIL`/`INVALID_BIRTH_DATE`/`OUT_OF_RANGE`/`INVALID_PERIOD`),
    sans fuite de trace ni d'identifiant interne ;
  - **IDOR** : un Profil non Administrateur reçoit `403 ACCESS_DENIED` sur tous les endpoints
    d'administration (Personnes, Comptes, Journal d'audit, Matrice des permissions) ; `/api/v1/me`
    et `/api/v1/me/login-history` restent bornés au sujet du jeton (paramètres et en-têtes
    d'usurpation ignorés) ; identifiant inconnu ou sujet sans compte → `404`/`403` sans fuite.
- `KeycloakRealmIntegrationTest` (Keycloak réel + Mailpit, Testcontainers) : en plus des assertions
  de configuration du realm (`bruteForceProtected`, `failureFactor=5`, `permanentLockout=false`),
  enchaîne cinq échecs de connexion puis constate le verrouillage temporaire du compte (connexion
  correcte refusée, statut brute-force `disabled=true`).
- Les **en-têtes nginx** (`X-Content-Type-Options`, `X-Frame-Options`, `Referrer-Policy`,
  `Permissions-Policy`) sont vérifiés en HTTP par le parcours E2E manuel `e2e-complet`.

Interprétation d'un échec : lancer le test ciblé (`./mvnw -B -pl backend/app -am test
-Dtest=SecurityIntegrationTest` ou `KeycloakRealmIntegrationTest`) ; un échec CORS/validation signale
une régression du contrat HTTP ou de `UNIFY_CORS_ALLOWED_ORIGINS`/configuration Spring Security ;
un échec d'IDOR sur `403`/`404` indique un contournement du contrôle serveur des permissions ou une
fuite d'information. La révocation explicite des sessions invalide immédiatement les jetons émis
avant elle (`401`, table `session_revocations`).

## Performance (k6 et affichage Web)

Objectifs bloquants de l'ADR 0026 : API `p95 < 300 ms` et `p99 < 1 s` hors traitements lourds ;
affichage du tableau de bord Web `< 2 s`. La mesure est exécutable à la demande via le workflow
GitHub Actions manuel `performance` (`workflow_dispatch`) ou localement sur la pile Docker Compose
réelle après un **seed dédié hors code de production** (`perf/seed.mjs`) et un **échauffement** :

```bash
# Pile fraîche (valeurs jetables e2e.env ; réinitialise les volumes)
docker compose --env-file e2e.env down -v --remove-orphans
docker compose --env-file e2e.env up -d --build --wait --wait-timeout 1200 \
  postgres keycloak mailpit backend worker web

# Seed : 5 000 Personnes et deux comptes prêts (perf.eleve sans MFA, perf.admin administrateur ;
# ce dernier est requis au lot 1 car seul ADMINISTRATEUR détient les permissions d'administration)
node perf/seed.mjs

# Échauffement (10 s, sans seuil)
MSYS_NO_PATHCONV=1 docker run --rm --network unify_app \
  -v "$PWD/perf:/perf:ro" \
  -e API_URL=http://backend:8080 \
  -e KEYCLOAK_URL=http://keycloak:8080 \
  -e WEB_REDIRECT_URI=http://localhost:5173/auth/callback \
  grafana/k6:2.4.0 run /perf/warmup.js

# Charge bloquante (p95 < 300 ms, p99 < 1 s par endpoint : personnes paginées/recherche,
# matrice des permissions, journal d'audit, /me)
MSYS_NO_PATHCONV=1 docker run --rm --network unify_app \
  -v "$PWD/perf:/perf:ro" \
  -e API_URL=http://backend:8080 \
  -e KEYCLOAK_URL=http://keycloak:8080 \
  -e WEB_REDIRECT_URI=http://localhost:5173/auth/callback \
  grafana/k6:2.4.0 run /perf/load.js

# Affichage du tableau de bord (< 2 s, médiane de 3 connexions réelles)
cd web && npm run test:e2e:perf
```

- Les jetons k6 sont obtenus par le **vrai flux OIDC Authorization Code + PKCE** (`perf/lib/oidc.js`)
  pour les comptes seedés, sans TOTP obligatoire ; aucune instrumentation n'est ajoutée au code de
  production.
- Interprétation : un dépassement de `p(95)` ou `p(99)` fait échouer k6 avec le détail par tag
  `endpoint` (`persons`, `persons-search`, `permission-matrix`, `audit-log`, `me`). Vérifier d'abord
  que l'échauffement a bien été joué, que la pile est `healthy`, puis les métriques Prometheus
  (`http_server_requests_milliseconds`) et les traces Tempo/Loki ; un dépassement Web est visible
  dans la sortie Playwright (`Mesures d'affichage (ms) : ...`).
- Le seed est idempotent et jetable : ne jamais l'exécuter sur un environnement hors développement
  local ; les mots de passe de ces comptes de test sont des valeurs locales uniquement.

## CI et workflows à la demande

La stratégie étagée est définie par l'ADR 0038 : feedback rapide bloquant sur chaque PR, contrôles
lourds à la demande ou planifiés, sans abaisser aucun seuil.

- **`.github/workflows/ci.yml`** (push sur `main` et pull request, `permissions: contents: read`) :
  - `backend` : `./mvnw -B verify` (sans `-Psecurity`) — Spotless, Checkstyle, ArchUnit, JaCoCo,
    tests unitaires et d'intégration dont sécurité, sur pile Testcontainers mutualisée (une
    instance PostgreSQL partagée par exécution, contexte Spring réutilisé, Surefire `forkCount=1` /
    `reuseForks=true`) ;
  - `frontend` : ESLint, Prettier, TypeScript, Vitest + couverture ≥ 80 %, build et
    `npm audit --audit-level=critical` ;
  - `e2e` : Playwright Chromium sur le build de prévisualisation — fumée et parcours rapides
    sans Docker avec API interceptée (`page.route` : écran de connexion, tableau de bord, profil,
    bascule arabe/RTL) ;
  - `mobile` : typecheck ;
  - `compose` : `docker compose config --quiet`.
- **`.github/workflows/e2e-complet.yml`** (`workflow_dispatch` uniquement) : parcours E2E complet
  `npm run test:e2e:compose` (équivalent local : `cd web && npm run test:e2e:compose`, qui
  réinitialise la pile avec `e2e.env` et couvre le lot 1 ainsi que le changement d'e-mail vérifié
  via Mailpit) sur pile Docker Compose réelle fraîche, puis nettoyage
  `docker compose --env-file e2e.env down -v --remove-orphans` en `if: always()`. Jamais déclenché
  par `push` ou `pull_request`.
- **`.github/workflows/performance.yml`** (`workflow_dispatch` uniquement) : pile fraîche, seed
  `node perf/seed.mjs` (5 000 Personnes), échauffement k6, charge k6 à seuils bloquants puis
  mesure Playwright du tableau de bord (< 2 s), nettoyage en `if: always()`.
- **`.github/workflows/dependances.yml`** (planifié chaque lundi 03:00 UTC + `workflow_dispatch`) :
  OWASP Dependency-Check bloquant (`./mvnw -B -Psecurity verify -DskipTests`, CVSS ≥ 9, clé
  `NVD_API_KEY` en secret GitHub). Hors chemin PR ; `npm audit` critique reste dans `frontend`.

En cas d'échec d'un workflow manuel, le relancer localement avec les commandes ci-dessus et les
procédures de dépannage de ce runbook.
