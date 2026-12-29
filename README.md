# Unify

Unify est une application privée de gestion associative (adhérents, élèves, familles, activités, finances, pédagogie, événements…). Ce dépôt est un **monorepo** qui démarre par le lot 1 : socle technique, identité, authentification déléguée à Keycloak et autorisations.

> État actuel : **socle monorepo exécutable, Docker Compose, CI bloquante, observabilité OpenTelemetry, authentification Keycloak (realm en code, thème FR/AR/EN avec arabe RTL et anglais LTR, MFA TOTP, SPA OIDC Authorization Code + PKCE, API resource server), module Personne minimal (création, consultation, recherche paginée et modification par l'Administrateur via `/api/v1/persons`, changement d'e-mail administré `PUT`/`DELETE /api/v1/persons/{id}/email` avec cas direct sans Compte utilisateur et cas différé vérifié), cœur Identité / Autorisations (Comptes utilisateur, **Profils intégrés et personnalisés administrables en base** via `/api/v1/profiles` avec garde-fous et suppression, catalogue et **matrice dynamique** de permissions, contrôle d'accès serveur, `GET /api/v1/me` exposant les codes de Profils, les **permissions effectives** et les métadonnées d'affichage des Profils, édition self-service du profil `PUT /api/v1/me/person` et demande de changement d'e-mail vérifiée `PUT`/`DELETE /api/v1/me/email` avec envoi SMTP par le worker en français, arabe ou anglais), commande d'amorçage idempotente du premier Administrateur, journal d'audit append-only à chaîne de hachage (`GET /api/v1/audit-log`), modification historisée et auditée de la matrice des permissions (`/api/v1/permission-matrix`), invitation d'un Compte utilisateur avec activation par l'invité, gestion des Profils et du cycle de vie du Compte utilisateur (suppression RGPD comprise), anonymisation RGPD d'une Personne (`/api/v1/persons/{personId}/account`, `/api/v1/persons/{id}/anonymize`), **anglais comme troisième langue complète** (Web, Keycloak, e-mails techniques, langue des demandes de changement d'e-mail), **MFA obligatoire porté par les métadonnées des Profils** et jeux de données fictifs de démonstration en développement/test sur Java 25 et Spring Boot 4.2.1**. Les modules métier arrivent dans les tickets suivants (voir `docs/specs/lot-1-identite-autorisations.md`).
> Un `UNIFY_AUDIT_PSEUDONYM_KEY`, un `APP_DB_PASSWORD` et un `UNIFY_AUTH_EVENTS_SECRET` non vides sont requis dans `.env` (voir `.env.example`).

## Stack

| Composant     | Technologies                                                                                                                      |
| ------------- | --------------------------------------------------------------------------------------------------------------------------------- |
| Backend       | Java 25, Spring Boot 4.2.1, Maven multi-modules, architecture hexagonale, JPA/Hibernate, Flyway, PostgreSQL 17, springdoc OpenAPI |
| Worker        | Java 25, Spring Boot 4.2.1 (traitements asynchrones et périodiques, port 8081)                                                    |
| Web           | React 19, TypeScript 5.9, Vite 7, Tailwind CSS 4, shadcn/ui, Vitest, ESLint, Prettier, Playwright                                   |
| Mobile        | React Native 0.89 + TypeScript (squelette uniquement au lot 1)                                                                    |
| Identité      | Keycloak 26 (auto-hébergé, base PostgreSQL dédiée)                                                                                |
| E-mails (dev) | Mailpit (capture SMTP locale, aucun envoi réel)                                                                                   |
| Observabilité | OpenTelemetry (traces, métriques, logs OTLP), OTel Collector, Grafana 13, Loki 3, Tempo 3, Prometheus 3                           |
| Infra locale  | Docker Compose                                                                                                                    |
| CI            | GitHub Actions (bloquante, seuils qualité ADR 0025)                                                                               |

Les décisions structurantes sont consignées dans les ADR `docs/adr/` (0001 à 0044) et le vocabulaire métier dans `GLOSSARY.md`.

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

Au premier démarrage, Keycloak importe automatiquement le realm `unify` défini en code dans
`infra/keycloak/realm-unify.json` (durées de session, politique de mots de passe, MFA TOTP,
codes de secours, thème français, arabe RTL et anglais LTR, clients OIDC et relais SMTP par variables
d'environnement). Le compte administrateur initial de la console Keycloak est
`KEYCLOAK_ADMIN_USERNAME` / `KEYCLOAK_ADMIN_PASSWORD` ; les comptes applicatifs sont créés via
l'API Admin (tickets suivants).

| Service         | URL / port                                                                                                                                                        |
| --------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Web             | http://localhost:5173                                                                                                                                             |
| Backend (santé) | http://localhost:8080/api/v1/health                                                                                                                               |
| OpenAPI runtime | http://localhost:8080/v3/api-docs (contrat versionné : `docs/api/openapi.yaml` ; Swagger UI non embarquée, webjar `swagger-ui` 5.36.0 vulnérable CVE-2026-144292) |
| Worker (santé)  | http://localhost:8081/actuator/health/readiness                                                                                                                   |
| Keycloak        | http://localhost:8180 (console admin ; realm `unify` : http://localhost:8180/realms/unify)                                                                        |
| Compte Keycloak | http://localhost:8180/realms/unify/account/ (profil, langue, MFA, codes de secours)                                                                               |
| Mailpit         | http://localhost:8025 (SMTP sur le port 1025)                                                                                                                     |
| Grafana         | http://localhost:3000 (identifiants `GRAFANA_ADMIN_USER` / `GRAFANA_ADMIN_PASSWORD` dans `.env`)                                                                  |
| Prometheus      | http://localhost:9090 (métriques OTLP collectées par l'OTel Collector)                                                                                            |
| Tempo           | http://localhost:3200 (traces OTLP)                                                                                                                               |
| Loki            | http://localhost:3100 (logs OTLP)                                                                                                                                 |
| OTel Collector  | `localhost:4317` (gRPC) et `localhost:4318` (HTTP)                                                                                                                |
| PostgreSQL      | `localhost:5432` (base applicative + base `keycloak`)                                                                                                             |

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

### Authentification Keycloak (ADR 0034)

- **Realm unique `unify` configuré comme code** : `infra/keycloak/realm-unify.json` est importé au
  démarrage (`start-dev --import-realm`). Auto-inscription désactivée, aucune fédération
  d'identité, connexion par courriel et mot de passe.
- **Sessions et mots de passe** : jeton d'accès 15 min, session inactive 30 jours, session
  maximale 90 jours, rotation des refresh tokens, lien de réinitialisation valable 1 heure à usage
  unique, verrouillage temporaire après 5 échecs, mot de passe de 12 caractères minimum haché en
  Argon2id, liste locale de mots de passe compromis
  (`infra/keycloak/password-blacklists/compromised-passwords.txt`).
- **MFA TOTP et codes de secours** : flux de connexion `unify-browser` avec TOTP ou code de
  secours à usage unique ; l'action `CONFIGURE_TOTP` déclenche la génération des codes de secours
  (affichés une seule fois, régénérables depuis le compte Keycloak). La règle de MFA obligatoire
  est portée par les métadonnées `mfaRequired` des **Profils** en base (vraie pour Administrateur
  et Personnel administratif dans le seed, paramétrable pour tout Profil) ; `MfaPolicy` dans
  `identity` évalue l'union des Profils du compte et le port `IdentityProviderPort` exige le TOTP
  et révoque les sessions via l'API Admin à l'attribution d'un Profil exigeant le MFA, à
  l'invitation et au passage de `mfaRequired` de `false` à `true` sur un Profil existant.
- **Clients OIDC publics** : `unify-web` (SPA React, Authorization Code + PKCE S256) et
  `unify-mobile` (squelette React Native, Authorization Code + PKCE S256), sans secret embarqué.
  `unify-backend` est un client confidentiel de service pour l'API Admin Keycloak (secret fourni
  par `KEYCLOAK_BACKEND_CLIENT_SECRET`).
- **Thème personnalisé** : `infra/keycloak/themes/unify/` (nom et logo Unify, français, arabe
  RTL et anglais LTR pour connexion, MFA et mots de passe, e-mails techniques FR/AR/EN), aligné
  statiquement sur les défauts du design system Web ; ni la surcharge `design-system.json`, ni les
  thèmes et polices administrés de la SPA ne s'y appliquent (voir `docs/design-system.md`). Le realm
  déclare `supportedLocales` = `fr`, `ar`, `en` (`defaultLocale` = `fr`) ; sur un realm existant,
  la mise à jour se fait par l'API Admin selon la procédure `docs/operations/runbook.md`
  (« Mise à jour d'un realm existant »).
- **API resource server** : Spring Security valide les JWT Keycloak (émetteur et clé publique via
  `KEYCLOAK_ISSUER_URI` et `KEYCLOAK_JWK_SET_URI`). Les endpoints publics sont `/api/v1/health`,
  `/api/v1/design-system/catalog`, `/api/v1/design-system/fonts/*/file`,
  `/api/v1/email-changes/confirm`, les sondes `/actuator/health/**` et la documentation OpenAPI ;
  tous les autres exigent un jeton valide (401 sinon). Les origines CORS autorisées pour la SPA
  sont configurables par `UNIFY_CORS_ALLOWED_ORIGINS` (défaut `WEB_BASE_URL`).
- **E-mails techniques** : émis par Keycloak via un relais SMTP configuré uniquement par variables
  d'environnement (`SMTP_HOST`, `SMTP_PORT`, `SMTP_FROM`, `SMTP_FROM_DISPLAY_NAME`, `SMTP_REPLY_TO`,
  `SMTP_AUTH`, `SMTP_USER`, `SMTP_PASSWORD`, `SMTP_STARTTLS`, `SMTP_SSL`) ; Mailpit capture tous les e-mails
  en développement (http://localhost:8025). Les e-mails de vérification d'un changement d'e-mail et
  la notification à l'ancienne adresse sont émis par le **worker** via le même relais SMTP
  (`SMTP_*` et `WEB_BASE_URL` pour construire le lien `/confirmer-email?token=...`), cf. ADR 0029 et
  ADR 0040.
- **Événements** : les événements d'authentification et d'administration Keycloak sont activés
  côté serveur en secours ; le listener SPI vers le journal d'audit applicatif arrive au ticket 12.

Validation manuelle complète du parcours : `docs/operations/ticket-03-validation-manuelle.md`.

### Personne minimale (ADR 0001, ADR 0022)

L'entité **Personne** porte l'identité civile (nom, prénom, date de naissance) et les coordonnées
(e-mail, téléphone), sans aucune qualité stockée, et existe indépendamment d'un Compte utilisateur.
Le module `backend/person` suit l'architecture hexagonale (`domain` pur, `application` avec ports
et cas d'usage, `infrastructure` JPA et REST) ; le schéma est créé par la migration
`V2__create_person.sql`.

| Endpoint                              | Rôle                                                                                              |
| ------------------------------------- | ------------------------------------------------------------------------------------------------- |
| `POST /api/v1/persons`                | Créer une Personne (`201` + en-tête `Location`), e-mail normalisé et unique (`409` sinon)         |
| `GET /api/v1/persons`                 | Liste paginée (`page`, `size` de 1 à 100) et recherche `search` sur nom, prénom ou e-mail         |
| `GET /api/v1/persons/{id}`            | Fiche détaillée d'une Personne (`404` si introuvable), avec `pendingEmail` et `pendingEmailExpiresAt` (nullables) |
| `PUT /api/v1/persons/{id}`            | Modifie les seuls nom, prénom, date de naissance et téléphone d'une Personne (`200`, fiche actualisée, avec `pendingEmail` et `pendingEmailExpiresAt`) ; e-mail, identifiant, Compte utilisateur et Profils inchangés ; `409 PERSON_ANONYMIZED` si anonymisée |
| `PUT /api/v1/persons/{id}/email`      | Change l'e-mail d'une Personne (`{email, language?}` avec `language` = `fr`, `ar` ou `en`, `fr` par défaut, permission `person/person/UPDATE`) : Compte utilisateur présent → demande différée `202` (`pendingEmail`, `pendingEmailExpiresAt`) ou no-op `204` si adresse identique ; sans Compte utilisateur → mise à jour directe `200` (fiche actualisée) ; `400`, `401`, `403`, `404 PERSON_NOT_FOUND`, `409 PERSON_EMAIL_ALREADY_EXISTS`/`PERSON_ANONYMIZED`, `503 IDENTITY_PROVIDER_UNAVAILABLE` |
| `DELETE /api/v1/persons/{id}/email`   | Annule la demande de changement d'e-mail en attente d'une Personne (`204` idempotent, permission `person/person/UPDATE`) ; `PERSON_EMAIL_CHANGE_CANCELLED` seulement si une demande existait |
| `POST /api/v1/persons/{id}/anonymize` | Anonymisation irréversible des données personnelles sur demande RGPD (`200`, Personne anonymisée) |

Les endpoints exigent un jeton Keycloak valide (`401` sinon) et la permission `person/person/READ`,
`person/person/CREATE`, `person/person/UPDATE` ou `person/person/DELETE` (`403 ACCESS_DENIED` sinon),
détenues par défaut par le seul Profil Administrateur (la permission `UPDATE` est attribuable et retirable
via la matrice des permissions). Les erreurs exposent des codes stables (`VALIDATION_ERROR` avec
`details[].code` : `REQUIRED`, `TOO_LONG`, `INVALID_EMAIL`, `INVALID_LANGUAGE`, `INVALID_BIRTH_DATE`, `OUT_OF_RANGE` ;
`INVALID_REQUEST` ; `ACCESS_DENIED` ; `ACCOUNT_NOT_FOUND` ; `PERSON_NOT_FOUND` ;
`PERSON_EMAIL_ALREADY_EXISTS` ; `PERSON_ANONYMIZED` ; `IDENTITY_PROVIDER_UNAVAILABLE`), les messages étant localisés côté client.
Contrat complet : `docs/api/openapi.yaml`.

La modification d'une Personne par l'Administrateur (`PUT /api/v1/persons/{id}`, permission
`person/person/UPDATE`, migration `V16__seed_person_update_permission.sql`) accepte le corps
`{lastName, firstName, birthDate, phone}` et applique les mêmes règles de validation que la création
(`birthDate` obligatoire, ISO `yyyy-MM-dd`, au plus la date du jour, sans borne d'ancienneté). Un
no-op renvoie `200` sans écriture ni audit ; une modification effective écrit `PERSON_UPDATED` dans la
même transaction (acteur, Personne pseudonymisée, noms des champs modifiés seulement). L'écran « Fiche
de la Personne » propose l'édition en français, en arabe RTL et en anglais ainsi qu'une section e-mail dédiée
(demande différée avec état en attente, renvoi et annulation si la Personne a un Compte utilisateur ;
édition directe sinon).

Le changement d'e-mail par l'Administrateur (`PUT`/`DELETE /api/v1/persons/{id}/email`, permission
existante `person/person/UPDATE`, aucune nouvelle **Permission** déclarée ni ajoutée à la matrice)
réutilise le circuit du changement d'e-mail vérifié (ADR 0040). Si la Personne possède un **Compte
utilisateur** (actif, désactivé ou invitation en attente), la demande est enregistrée dans
`email_change_requests` avec le canal `ADMINISTRATION` et le sujet administrateur comme demandeur,
publie les jobs outbox de vérification et de notification et renvoie `202` avec `pendingEmail` et
`pendingEmailExpiresAt` (24 h) ; une adresse égale à l'adresse actuelle est un no-op `204`, une
nouvelle demande remplace la précédente, `DELETE` annule (`204` idempotent) et la confirmation
publique met à jour `Personne.email` et synchronise Keycloak sans changer le statut du compte (un
compte désactivé reste désactivé). Le journal d'audit trace `PERSON_EMAIL_CHANGE_REQUESTED`
(`details.channel=ADMINISTRATION`, uniquement création ou changement d'adresse cible) et
`PERSON_EMAIL_CHANGE_CANCELLED` (acteur administrateur, annulation effective uniquement) ; la
confirmation écrit `PERSON_UPDATED` (`fields=email`) au nom du demandeur d'origine, sans jamais
consigner de valeur d'adresse. Si la Personne n'a pas de **Compte utilisateur**, `PUT` met
directement à jour `Personne.email` et renvoie `200` avec la fiche actualisée (ou `200` sans
changement si identique), sans demande en attente, jeton ni job, avec `PERSON_UPDATED`
(`fields=email`) dans la même transaction ; `DELETE` est un no-op `204`. La validation et l'unicité
(autre Personne, autre demande en attente, utilisateur Keycloak, `409 PERSON_EMAIL_ALREADY_EXISTS`)
et l'anonymisation (`409 PERSON_ANONYMIZED`) sont identiques aux autres chemins.

Validation manuelle (ticket 04, antérieure au contrôle par permission) :
`docs/operations/ticket-04-validation-manuelle.md`.

### Comptes utilisateur, Profils et autorisations (ADR 0021, ADR 0035)

Le module `backend/identity` porte le **Compte utilisateur** rattaché à une **Personne** (au plus un
compte par Personne, contrainte unique en base), lié au sujet Keycloak `sub`, avec état
`ACTIVE`/`DISABLED`, date de création et invitation `PENDING`/`ACCEPTED`. Le domaine `UserAccount`
garantit le cumul des **Profils** du catalogue (les cinq Profils intégrés et les Profils
personnalisés) et l'attribution automatique et irrévocable du Profil self-service « Élève /
Adhérent » ; aucune qualité n'est stockée sur la Personne. Le schéma est créé par la migration
`V3__create_user_accounts.sql` ; la migration `V20__create_profiles_and_profile_permissions.sql`
crée la table `profiles`, seede les cinq Profils intégrés (codes conservés), remplace les
contraintes `CHECK` de codes par des clés étrangères vers `profiles(code)` (`RESTRICT` pour
`user_account_profiles`, `CASCADE` pour `profile_permissions`, aucune pour
`permission_matrix_changes`), ajoute les permissions `identity/profile/*` et étend les types
d'événements d'audit (`PROFILE_CREATED`, `PROFILE_UPDATED`, `PROFILE_DELETED`).

Le **catalogue des permissions** (`module`, `fonctionnalité`, action parmi `READ`, `CREATE`,
`UPDATE`, `DELETE`, `VALIDATE`, `EXPORT`) est déclaré dans le code de chaque module
(`IdentityPermissions`, `PersonPermissions`) ; la **matrice Profil → permissions** est stockée dans
`profile_permissions` (migration `V4__create_profile_permissions.sql`) et un test d'intégration
vérifie que le seed correspond exactement au catalogue, sans permission fantôme. Les permissions
nécessaires au module identité (`identity/*`, marquées `removable=false`), dont les nouvelles
`identity/profile/READ`, `CREATE`, `UPDATE` et `DELETE`, sont protégées (non retirables) et
attribuées par `V20` au seul Profil Administrateur, mais peuvent être accordées à tout autre
Profil via la matrice. Les droits effectifs d'un compte sont l'union des permissions de ses
Profils, chacune bornée à son module ; ils sont vérifiés côté serveur dans chaque cas d'usage (403
explicite `ACCESS_DENIED` sinon). ArchUnit interdit toute dépendance directe entre contextes
métier et tout usage d'une permission déclarée hors du contexte appelant.

| Endpoint         | Rôle                                                                                                                                                                                          |
| ---------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `GET /api/v1/me` | Profil de l'utilisateur authentifié : identité (nom, prénom, date de naissance), e-mail, téléphone facultatif (`phone`, nullable), demande de changement d'e-mail en attente (`pendingEmail`, `pendingEmailExpiresAt`, nullables), **codes des Profils cumulés** (`profiles`), **permissions effectives** (`effectivePermissions`, union triée `{module, feature, action}`) et **métadonnées d'affichage des Profils** (`profileDetails` : `code`, noms et descriptions FR/AR/EN, `color`) (`403` si compte désactivé, `404 ACCOUNT_NOT_FOUND` si aucun compte pour le sujet) |
| `PUT /api/v1/me/person` | Modifie les seuls nom, prénom, date de naissance et téléphone de la Personne liée au Compte utilisateur actif (`200` avec le profil actualisé) ; aucun identifiant de Personne n'est accepté, l'e-mail reste inchangé ; `birthDate` obligatoire (ISO `yyyy-MM-dd`, non future) ; `400 VALIDATION_ERROR` (`REQUIRED`, `TOO_LONG`, `INVALID_BIRTH_DATE`)/`INVALID_REQUEST`, `401`, `403 ACCESS_DENIED`, `404 ACCOUNT_NOT_FOUND`, `409 PERSON_ANONYMIZED` |
| `PUT /api/v1/me/email` | Demande le changement de son adresse e-mail (`{email, language?}` : `fr` par défaut, `ar` RTL ou `en` ; validation `REQUIRED`/`TOO_LONG`/`INVALID_EMAIL`/`INVALID_LANGUAGE`) : `202` avec `pendingEmail` et `pendingEmailExpiresAt` (24 h) après publication des jobs outbox, `204` sans écriture si l'adresse est l'adresse actuelle, `409 PERSON_EMAIL_ALREADY_EXISTS` si déjà utilisée ou ciblée, `409 PERSON_ANONYMIZED`, `401`/`403 ACCESS_DENIED`/`404 ACCOUNT_NOT_FOUND`, `503 IDENTITY_PROVIDER_UNAVAILABLE` |
| `DELETE /api/v1/me/email` | Annule la demande en attente (`204` idempotent) ; `PERSON_EMAIL_CHANGE_CANCELLED` seulement si une demande existait ; `401`/`403 ACCESS_DENIED`/`404 ACCOUNT_NOT_FOUND` |
| `POST /api/v1/email-changes/confirm` | Endpoint **public** sans authentification (`{token}`) : consomme la demande correspondant à l'empreinte SHA-256 du jeton et bascule l'adresse. `204` après mise à jour de `Personne.email`, synchronisation Keycloak (`email`, `username`, `emailVerified=true`), révocation de toutes les sessions et renvoi de l'activation si l'invitation est en attente ; `400 INVALID_EMAIL_CHANGE_TOKEN` (jeton inconnu, expiré ou déjà utilisé) ou `VALIDATION_ERROR`/`INVALID_REQUEST`, `409 PERSON_EMAIL_ALREADY_EXISTS`/`PERSON_ANONYMIZED`, `503 IDENTITY_PROVIDER_UNAVAILABLE` (aucune écriture, jeton conservé) |

L'édition self-service (`PUT /api/v1/me/person`) n'exige aucune permission de la matrice de
permissions : un jeton valide et un **Compte utilisateur** actif suffisent, la cible étant toujours
la **Personne** du compte du sujet. Les règles de validation sont celles de la création (nom et
prénom obligatoires, trim, 200 caractères ; téléphone facultatif, trim, 40 caractères ; absent,
`null` ou vide efface le téléphone). Une modification sans changement réel renvoie `200` sans
écriture ni entrée d'audit ; une modification effective est tracée dans le journal d'audit
(`PERSON_UPDATED`, migration `V15__add_person_anonymization_marker_and_update_audit_event.sql`)
dans la même transaction, avec l'acteur et la **Personne** référencée par identifiant pseudonymisé,
et pour seul détail la liste stable des noms des champs modifiés (`fields`, jamais les valeurs). Une
**Personne** anonymisée (colonne `persons.anonymized`) est refusée en `409 PERSON_ANONYMIZED` sans
écriture ni audit. L'application expose aussi `phone` sur `GET /api/v1/me` et l'écran « Mon profil »
permet l'édition (nom, prénom, date de naissance, téléphone ; e-mail en lecture seule) en
français, en arabe RTL et en anglais.

Le **changement d'e-mail vérifié** (ADR 0040, migration
`V17__create_email_change_requests_and_audit_events.sql`) suit un flux différé en deux temps, sans
aucune nouvelle **Permission** : la demande self-service (`PUT /api/v1/me/email`, jeton valide et
Compte utilisateur actif suffisent) enregistre une demande en attente dans `email_change_requests`
(au plus une par Personne, adresse normalisée, langue `fr`/`ar`/`en`, sujet demandeur, canal
`SELF_SERVICE`, empreinte SHA-256 du jeton nullable, expiration à 24 h) et publie dans la même
transaction deux jobs outbox (`EMAIL_CHANGE_VERIFICATION`, `EMAIL_CHANGE_NOTIFICATION`) dont la
charge utile ne contient que l'identifiant de la demande — ni adresse e-mail ni jeton. Une adresse
identique à l'adresse actuelle est un no-op `204` sans écriture ni audit ; toute nouvelle demande
remplace la précédente (nouvel identifiant, jeton précédent invalidé, échéance recalculée) et permet
de renvoyer l'e-mail ; `DELETE /api/v1/me/email` annule la demande (`204` idempotent). Rien ne
change dans `persons.email` ni dans Keycloak tant que la nouvelle adresse n'est pas confirmée ;
l'ancienne adresse reçoit une notification informative sans lien et le worker envoie à la nouvelle
adresse un lien vers `/confirmer-email?token=...` (jeton aléatoire de 256 bits généré par le
worker, seule son empreinte SHA-256 est stockée).

La confirmation passe par l'endpoint **public** `POST /api/v1/email-changes/confirm` (`{token}`,
sans jeton d'authentification), alimenté par la page publique Web `/confirmer-email?token=...`
(accessible sans session ni garde d'authentification, états chargement/succès/erreurs localisés en
français, arabe RTL et anglais, aucune divulgation d'adresse). La demande est consommée atomiquement (un seul
clic concurrent réussit) après revérification que la Personne n'est pas anonymisée et que l'adresse
est toujours disponible (`409 PERSON_EMAIL_ALREADY_EXISTS` sinon, sans modification). Les appels
Keycloak précèdent toute écriture en base : mise à jour de l'identité de connexion (`email`,
`username`, `emailVerified=true`), renvoi de l'activation par le mécanisme Keycloak existant si
l'invitation du **Compte utilisateur** est encore en attente, révocation de toutes les sessions. Une
indisponibilité Keycloak renvoie `503 IDENTITY_PROVIDER_UNAVAILABLE` sans écriture et laisse le jeton
utilisable ; un jeton inconnu, expiré ou déjà consommé renvoie le même code générique `400
INVALID_EMAIL_CHANGE_TOKEN` sans écriture ni audit. Après succès Keycloak, `Personne.email`, la
suppression de la demande, la révocation enregistrée (jetons antérieurs refusés immédiatement en
`401`) et l'audit `PERSON_UPDATED` (`fields=email`, acteur = demandeur d'origine, aucune valeur
d'adresse, chaîne vérifiable) sont dans la même transaction. Les demandes expirées sont supprimées
par purge opportuniste et par `PURGE_RETENTION` ; l'**Anonymisation** d'une Personne supprime sa
demande en attente et rend son jeton invalide. Le journal d'audit trace aussi
`PERSON_EMAIL_CHANGE_REQUESTED` (création ou changement d'adresse cible uniquement, détails
`{channel}` sans aucune valeur d'adresse) et `PERSON_EMAIL_CHANGE_CANCELLED` (annulation explicite
effective) ; l'écran « Mon profil » propose l'action dédiée « Modifier l'e-mail », affiche l'état en
attente et permet le renvoi et l'annulation en français, en arabe RTL et en anglais. L'administration dispose des
mêmes actions depuis la fiche **Personne** (`PUT`/`DELETE /api/v1/persons/{id}/email`, avec le canal
`ADMINISTRATION`) et d'une édition directe sans vérification pour une **Personne** sans **Compte
utilisateur**.

Par défaut, seul le Profil Administrateur détient les permissions de gestion des comptes
`identity/account/*`, des Personnes `person/person/{READ,CREATE,UPDATE,DELETE}` et des Profils
`identity/profile/{READ,CREATE,UPDATE,DELETE}` ; ces permissions protégées peuvent être accordées
à tout autre Profil (intégré ou personnalisé) via la matrice des permissions. Un Profil
personnalisé créé ne détient aucune permission jusqu'à son attribution explicite dans la matrice.

Validation manuelle : `docs/operations/ticket-05-validation-manuelle.md`.

### Amorçage du premier Administrateur (ADR 0032)

Aucun compte ni mot de passe n'est codé en dur en production. La commande d'initialisation,
idempotente, crée la **Personne** de l'administrateur, crée l'utilisateur dans Keycloak via l'API
Admin **sans mot de passe** avec les actions requises de définition du mot de passe et de
vérification de l'e-mail, impose le MFA TOTP, déclenche l'e-mail d'action à usage unique puis crée
le **Compte utilisateur** lié par `sub` avec les Profils `ADMINISTRATEUR` et `ÉLÈVE / ADHÉRENT`.
Relancée alors qu'un Compte Administrateur existe, elle ne crée aucun doublon et signale l'état
existant.

Avec la pile démarrée (`docker compose up -d postgres keycloak mailpit`), lancer depuis Git Bash :

```bash
docker compose run --rm backend \
  --unify.bootstrap.enabled=true \
  --unify.bootstrap.email=admin.premier@example.test \
  --unify.bootstrap.last-name=Admin \
  --unify.bootstrap.first-name=Premier \
  --unify.bootstrap.birth-date=1980-01-01 \
  --unify.bootstrap.phone="+33 6 00 00 00 00"
```

Les mêmes paramètres sont disponibles par variables d'environnement
(`UNIFY_BOOTSTRAP_ENABLED`, `UNIFY_BOOTSTRAP_EMAIL`, `UNIFY_BOOTSTRAP_LAST_NAME`,
`UNIFY_BOOTSTRAP_FIRST_NAME`, `UNIFY_BOOTSTRAP_BIRTH_DATE`, `UNIFY_BOOTSTRAP_PHONE`) : `Compose`
les transmet au service `backend` (`UNIFY_BOOTSTRAP_ENABLED=true`, comme dans `e2e.env`) et
l'amorçage idempotent s'exécute alors au démarrage du serveur Web. Pour une exécution ponctuelle
en **mode commande** (aucun serveur HTTP, le processus se termine après avoir journalisé l'état
créé ou déjà initialisé), passer explicitement l'argument `--unify.bootstrap.enabled=true` (ou la
propriété système `-Dunify.bootstrap.enabled=true`) : `UNIFY_BOOTSTRAP_ENABLED=true` seul démarre
le serveur et exécute le runner d'amorçage. Si une Personne ou un utilisateur Keycloak existe déjà
avec cet e-mail, la commande le réutilise sans créer de doublon (reprise après échec côté
Keycloak). Les identifiants du client de service Keycloak (`KEYCLOAK_ADMIN_CLIENT_ID`,
`KEYCLOAK_ADMIN_CLIENT_SECRET`, ce dernier issu de `KEYCLOAK_BACKEND_CLIENT_SECRET` dans `.env`)
proviennent uniquement de l'environnement. L'administrateur ouvre ensuite le lien reçu dans
Mailpit, définit son mot de passe, active le MFA TOTP à la première connexion puis accède aux
endpoints réservés à son Profil.

Validation manuelle : `docs/operations/ticket-06-validation-manuelle.md`.

### Données de démonstration (développement et test uniquement, ADR 0032)

En développement et en test, le backend charge au démarrage un jeu de données **entièrement
fictif** (Personnes, Comptes utilisateur et Profils couvrant les cinq Profils) afin de disposer
immédiatement d'un compte de chaque type sans jamais mettre de données réelles dans le dépôt. Ce
chargement est piloté par le profil Spring `dev` ou `test` et la propriété `unify.demo.enabled`
(`false` par défaut hors profils de démonstration) : il est **impossible en production** (profil
`prod` ou absent), même si la propriété était activée par erreur. Docker Compose active le profil
`dev` par défaut pour le backend (`SPRING_PROFILES_ACTIVE=dev`) ; poser `UNIFY_DEMO_ENABLED=false`
désactive le jeu de données dans ces profils. Les e-mails et téléphones utilisent le domaine
réservé `example.test` et des numéros fictifs (`+33 6 00 00 00 0X`).

| Compte fictif (e-mail)             | Profils attribués                                    |
| ---------------------------------- | ---------------------------------------------------- |
| `admin.demo@example.test`          | `ADMINISTRATEUR`, `ELEVE_ADHERENT` (self-service)    |
| `personnel.demo@example.test`      | `PERSONNEL_ADMINISTRATIF`, `ELEVE_ADHERENT`          |
| `intervenant.demo@example.test`    | `INTERVENANT`, `ELEVE_ADHERENT`                      |
| `eleve.demo@example.test`          | `ELEVE_ADHERENT`                                     |
| `parent.demo@example.test`         | `PARENT_RESPONSABLE_LEGAL`, `ELEVE_ADHERENT`         |

Le chargement est **idempotent et rejouable** : chaque entrée déjà rattachée à un Compte
utilisateur est ignorée sans nouvel appel Keycloak ; une reprise après échec réutilise la Personne
et l'utilisateur Keycloak retrouvés par e-mail avant de créer le Compte manquant. Les comptes
fictifs suivent exactement le parcours d'invitation : utilisateurs Keycloak créés **sans mot de
passe** via l'API Admin, MFA TOTP imposé pour `ADMINISTRATEUR` et `PERSONNEL_ADMINISTRATIF`,
e-mail d'action (`UPDATE_PASSWORD`, `VERIFY_EMAIL`) envoyé dans Mailpit — aucun mot de passe ni
secret n'est donc codé dans le dépôt. En développement, ouvrir http://localhost:8025, suivre le
lien d'action du compte fictif choisi, définir son mot de passe, activer le MFA TOTP si requis,
puis se connecter à la SPA. Si le lien d'action a expiré (12 h) ou si le volume Mailpit a été
recréé, utiliser « Mot de passe oublié ? » sur l'écran Keycloak pour le compte fictif ou
réinitialiser l'environnement local (`docker compose down -v`). En mode commande (amorçage du
premier Administrateur ou vérification de la chaîne d'audit), le chargement de démonstration est
ignoré ; en production, utiliser la commande d'amorçage du premier Administrateur ci-dessus.

Validation manuelle : `docs/operations/ticket-19-validation-manuelle.md`.

### Journal d'audit append-only à chaîne de hachage (ADR 0027, ADR 0030)

Le journal d'audit (`audit_logs`, migration `V5__create_audit_log.sql`) trace les actions sensibles
de façon inaltérable : amorçage du premier Administrateur (`FIRST_ADMINISTRATOR_BOOTSTRAPPED`),
refus d'accès significatifs (`ACCESS_DENIED` : sujet sans compte, compte désactivé ou permission
manquante), anonymisation RGPD (`PERSON_ANONYMIZED`) et modification d'une Personne, self-service
ou administration (`PERSON_UPDATED`, détails limités aux noms des champs modifiés). Chaque entrée porte l'acteur, la date, le type d'événement, la Personne référencée par
un identifiant pseudonymisé (HMAC-SHA256 de son `id` avec `UNIFY_AUDIT_PSEUDONYM_KEY`, stable pour
le filtrage et non réversible sans la clé), l'identifiant de corrélation (`trace_id` OpenTelemetry
ou identifiant généré) et le hachage SHA-256 chaîné à l'entrée précédente. Les ajouts sont
sérialisés par un verrou consultatif PostgreSQL dans la transaction afin que la chaîne ne bifurque
jamais.

L'application se connecte avec le rôle **`unify_app`** (non superutilisateur, créé par
`infra/postgres/init/02-app-role.sh` avec `APP_DB_PASSWORD`) tandis que Flyway applique les
migrations avec le rôle propriétaire (`POSTGRES_USER`). Sur `audit_logs`, `unify_app` ne dispose que
de `SELECT` et `INSERT` : toute tentative d'`UPDATE`, de `DELETE` ou de `TRUNCATE` échoue au niveau
des droits PostgreSQL.

| Endpoint                | Rôle                                                                                                                                                                                                                                               |
| ----------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `GET /api/v1/audit-log` | Journal d'audit trié par séquence décroissante, filtres `from`/`to` (période ISO 8601, `from` inclus / `to` exclu), `eventType`, `personId`, pagination `page`/`size` ; exige `identity/audit/READ` (Profil Administrateur) et renvoie `403` sinon |

Vérification de l'intégrité de la chaîne (signale une chaîne valide ou l'entrée altérée, avec code
de sortie non nul en cas d'altération), en mode commande sans serveur HTTP :

```bash
docker compose run --rm backend --unify.audit.verify.enabled=true
# ou dans l'environnement du processus : UNIFY_AUDIT_VERIFY_ENABLED=true
```

Attendu : `Chaîne d'audit valide : N entrées vérifiées.` ; en cas d'altération :
`Chaîne d'audit invalide : entrée altérée à la séquence S (id=..., ...).` et échec du processus.
Un volume PostgreSQL créé avant le ticket 07 ne contient pas le rôle `unify_app` : réinitialiser
l'environnement local (`docker compose down -v`, puis `docker compose up -d --build`) ou créer le
rôle manuellement. Validation manuelle : `docs/operations/ticket-07-validation-manuelle.md`.

### Événements d'authentification Keycloak et historique des connexions (ADR 0030, ADR 0034)

Un **listener SPI Keycloak** du monorepo (`backend/keycloak-spi`, fournisseur `unify-auth-events`,
embarqué dans l'image Keycloak `infra/keycloak/Dockerfile`) transmet les événements d'authentification
retenus — connexions réussies et échouées, activation et désactivation du MFA, utilisation d'un code
de secours et réinitialisation du mot de passe — à l'endpoint interne
`POST /api/v1/internal/auth-events`. Cet endpoint est protégé par le secret de service
`UNIFY_AUTH_EVENTS_SECRET` (en-tête `X-Unify-Service-Secret`, fourni par l'environnement et partagé
entre Keycloak et le backend) ; toute requête sans secret ou avec un mauvais secret est refusée en
`401`. Les événements sont écrits dans le journal d'audit append-only (acteur `keycloak`, Personne
référencée pseudonymisée via `sub`) et restent parallèlement activés côté Keycloak
(`jboss-logging`) en secours.

En développement, le secret circule sur le réseau Docker interne (`http://backend:8080`) ; hors
développement, il devra être protégé par TLS ou mTLS. L'historique des connexions et le journal
d'audit étant conservés dans la même table append-only, la purge à 6 mois de l'historique des
connexions (ADR 0027) relève du ticket 13 et devra préserver l'intégrité de la chaîne de hachage.

| Endpoint                            | Rôle                                                                                                                                              |
| ----------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------- |
| `POST /api/v1/internal/auth-events` | Endpoint interne du listener SPI Keycloak, authentifié par `X-Unify-Service-Secret` ; écrit l'événement dans le journal d'audit                   |
| `GET /api/v1/me/login-history`      | Historique paginé des événements d'authentification de l'utilisateur authentifié (périmètre déduit du jeton, aucun autre utilisateur consultable) |

### Matrice des permissions : modification historisée et auditée (ADR 0021, ADR 0043)

L'**Administrateur** (ou tout Profil autorisé via `identity/permission-matrix/READ`/`UPDATE`)
consulte la matrice Profil → permissions (`profile_permissions`, migrée par `V4`, `V6`, `V8` et
`V20`) et les droits effectifs de chaque Profil (intégrés dans l'ordre canonique puis Profils
personnalisés par date de création), puis attribue ou retire une permission à tout Profil du
catalogue (intégré ou personnalisé) sans changer son code. Toute permission manipulée doit
appartenir au catalogue déclaré par les modules (une permission inconnue est refusée en `400
VALIDATION_ERROR` / `UNKNOWN_PERMISSION`, un code de Profil inconnu en `404 PROFILE_NOT_FOUND`) et
une permission nécessaire au fonctionnement du module identité (`identity/*`, marquée
`removable=false`, dont `identity/profile/{READ,CREATE,UPDATE,DELETE}`) ne peut pas être retirée
(`409 PROTECTED_PERMISSION`). Chaque modification est historisée dans `permission_matrix_changes`
(état avant/après, auteur, date, table en ajout seul pour le rôle applicatif `unify_app`) et tracée
dans le journal d'audit (`PERMISSION_MATRIX_UPDATED`) dans la même transaction ; elle prend effet
sur le contrôle d'accès des appels suivants, sans cache. L'historique est conservé après suppression
d'un Profil personnalisé : les réponses exposent son code technique et l'interface affiche ce code
à la place du libellé.

| Endpoint                                                                                      | Rôle                                                                                                      |
| --------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------- |
| `GET /api/v1/permission-matrix`                                                               | Matrice de tous les Profils, droits effectifs et catalogue complet ; exige `identity/permission-matrix/READ` |
| `GET /api/v1/permission-matrix/profiles/{profile}/effective-permissions`                      | Droits effectifs d'un Profil (`{profile}` = code technique) ; exige `identity/permission-matrix/READ`     |
| `POST /api/v1/permission-matrix/profiles/{profile}/permissions`                               | Attribue une permission du catalogue à un Profil ; exige `identity/permission-matrix/UPDATE`              |
| `DELETE /api/v1/permission-matrix/profiles/{profile}/permissions/{module}/{feature}/{action}` | Retire une permission non protégée à un Profil ; exige `identity/permission-matrix/UPDATE`                |
| `GET /api/v1/permission-matrix/history`                                                       | Historique paginé des modifications (avant/après, auteur, date, code du Profil même supprimé) ; exige `identity/permission-matrix/READ` |

Par défaut, seul le Profil Administrateur détient ces permissions ; tout autre Profil reçoit `403
ACCESS_DENIED` (refus consigné dans le journal d'audit) tant qu'elles ne lui ont pas été accordées.
Validation manuelle historique : `docs/operations/ticket-08-validation-manuelle.md` ; validation du
chantier Profils administrables : `docs/operations/profils-administrables-et-anglais-validation-manuelle.md`.

### Invitation d'un Compte utilisateur et activation par l'invité (ADR 0021, ADR 0034)

Depuis la fiche d'une **Personne**, l'**Administrateur** invite un **Compte utilisateur** en
choisissant un ou plusieurs Profils (intégrés ou personnalisés) ; le Profil self-service « Élève /
Adhérent » est ajouté automatiquement. L'application crée l'utilisateur dans Keycloak via l'API
Admin **sans mot de passe**, impose le MFA TOTP dès qu'au moins un Profil demandé porte
`mfaRequired=true` dans ses métadonnées, puis déclenche l'e-mail d'action émis par Keycloak (actions
requises `UPDATE_PASSWORD` et `VERIFY_EMAIL`, lien à usage unique et de durée limitée —
`actionTokenGeneratedByAdminLifespan` du realm, 12 heures). Un code de Profil inconnu renvoie `404
PROFILE_NOT_FOUND`. L'invité reçoit l'e-mail dans Mailpit, définit mot de passe et vérifie son
e-mail ; à sa première connexion authentifiée à l'API (par exemple `GET /api/v1/me`), l'invitation
passe de `PENDING` à `ACCEPTED` et l'événement `INVITATION_ACCEPTED` est consigné dans le journal
d'audit. Les Profils dont `mfaRequired=false` peuvent activer le MFA TOTP volontairement depuis le
compte Keycloak.

Une Personne ne peut avoir qu'un seul Compte utilisateur (`409 ACCOUNT_ALREADY_EXISTS_FOR_PERSON`
pour une seconde invitation). Une invitation non encore acceptée peut être renvoyée
(`409 INVITATION_ALREADY_ACCEPTED` après acceptation). Les invitations envoyées, renvoyées et
acceptées sont tracées dans le journal d'audit (`INVITATION_SENT`, `INVITATION_RESENT`,
`INVITATION_ACCEPTED`, migration `V9__add_invitation_audit_events.sql`) et la création du Compte
utilisateur est tracée par `ACCOUNT_CREATED` (migration `V10`). L'ordre des appels
garantit qu'aucun compte incohérent n'est laissé en base si l'API Admin Keycloak est indisponible
ou si l'envoi de l'e-mail échoue : l'erreur retournée est `503 IDENTITY_PROVIDER_UNAVAILABLE` avec
un message explicite.

| Endpoint                                                    | Rôle                                                                                                             |
| ----------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------- |
| `POST /api/v1/persons/{personId}/account`                   | Invite un Compte utilisateur avec un ou plusieurs Profils (`201` + `Location`) ; exige `identity/account/CREATE` |
| `GET /api/v1/persons/{personId}/account`                    | Consulte l'état du Compte utilisateur et de l'invitation (`PENDING`/`ACCEPTED`) ; exige `identity/account/READ`  |
| `POST /api/v1/persons/{personId}/account/invitation/resend` | Renvoie l'e-mail d'action d'une invitation en attente ; exige `identity/account/UPDATE`                          |

Par défaut, seul le Profil Administrateur détient ces permissions ; tout autre Profil reçoit `403
ACCESS_DENIED` (refus consigné dans le journal d'audit) tant que `identity/account/*` ne lui a pas
été accordée dans la matrice. Validation manuelle :
`docs/operations/ticket-09-validation-manuelle.md`.

### Gestion des Profils et cycle de vie du Compte utilisateur (ADR 0021, ADR 0030, ADR 0034, ADR 0043)

L'**Administrateur** (ou tout Profil portant `identity/account/UPDATE`) attribue ou retire un
**Profil** du catalogue (intégré ou personnalisé) à un **Compte utilisateur** ; le Profil
self-service « Élève / Adhérent » est toujours détenu et ne peut jamais être retiré (`409
SELF_SERVICE_PROFILE_REQUIRED`). Un code de Profil inconnu renvoie `404 PROFILE_NOT_FOUND`. Les
droits effectifs suivent immédiatement le changement car le contrôle d'accès relit les Profils du
compte à chaque appel. Si l'attribution rend le compte porteur d'un Profil exigeant le MFA
(`mfaRequired=true`), le MFA TOTP obligatoire est exigé dans Keycloak (`CONFIGURE_TOTP`) et les
sessions actives sont révoquées afin qu'il s'applique dès la connexion suivante.

La désactivation est appliquée d'abord dans Keycloak via l'API Admin (utilisateur désactivé et
sessions actives révoquées), puis dans l'application (`status = DISABLED`) : un jeton encore valide
est refusé (`403 ACCESS_DENIED`) sur tous les endpoints, y compris `GET /api/v1/me`. La
réactivation rétablit l'accès dans Keycloak puis dans l'application (`status = ACTIVE`). La
révocation des sessions actives coupe immédiatement l'accès via l'API Admin Keycloak
(`POST .../logout`). Si l'API Admin Keycloak est indisponible, aucun état applicatif n'est modifié
et l'erreur est `503 IDENTITY_PROVIDER_UNAVAILABLE`.

Chaque création (`ACCOUNT_CREATED`), changement de Profils (`ACCOUNT_PROFILES_CHANGED` avec Profil,
sens `ASSIGNED`/`REMOVED` et Profils avant/après), désactivation (`ACCOUNT_DISABLED`), réactivation
(`ACCOUNT_REACTIVATED`) et révocation de sessions (`ACCOUNT_SESSIONS_REVOKED`) est tracée dans le
journal d'audit append-only (migration `V10__add_account_lifecycle_audit_events.sql`).

| Endpoint                                                       | Rôle                                                                                                       |
| -------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------- |
| `POST /api/v1/persons/{personId}/account/profiles`             | Attribue un Profil supplémentaire du catalogue (intégré ou personnalisé) (`200`, Compte utilisateur mis à jour) ; exige `identity/account/UPDATE` |
| `DELETE /api/v1/persons/{personId}/account/profiles/{profile}` | Retire un Profil du catalogue (sauf Élève / Adhérent) ; exige `identity/account/UPDATE`                   |
| `POST /api/v1/persons/{personId}/account/deactivate`           | Désactive le Compte utilisateur dans Keycloak et l'application ; exige `identity/account/UPDATE`           |
| `POST /api/v1/persons/{personId}/account/reactivate`           | Réactive un Compte utilisateur désactivé ; exige `identity/account/UPDATE`                                 |
| `POST /api/v1/persons/{personId}/account/sessions/revoke`      | Révoque les sessions actives via l'API Admin Keycloak (`204`) ; exige `identity/account/UPDATE`            |

Par défaut, seul le Profil Administrateur détient `identity/account/UPDATE` ; tout autre Profil
reçoit `403 ACCESS_DENIED` (refus consigné dans le journal d'audit) tant que cette permission ne
lui a pas été accordée. Validation manuelle :
`docs/operations/ticket-10-validation-manuelle.md`.

### Suppression de Compte utilisateur et anonymisation RGPD (ADR 0027, ADR 0030)

L'**Administrateur** supprime définitivement un **Compte utilisateur** dans Keycloak via l'API Admin
(`DELETE /admin/realms/{realm}/users/{id}`) puis dans l'application (le Compte utilisateur et ses
Profils sont supprimés) : tout jeton encore valide est ensuite refusé faute de compte actif. Il peut
aussi anonymiser irréversiblement les données personnelles d'une **Personne** (nom, prénom, date de
naissance, e-mail et téléphone remplacés par des valeurs neutres non réidentifiables, e-mail
aléatoire unique, identifiant stable conservé pour les rattachements) ; si un **Compte utilisateur**
est rattaché, l'identité personnelle du compte dans Keycloak (nom d'utilisateur, e-mail, nom,
prénom) est également remplacée par ces valeurs anonymes. Chaque action produit une nouvelle entrée
dans le journal d'audit append-only sans altérer les entrées existantes ; le journal reste lisible
après anonymisation grâce à l'identifiant pseudonymisé HMAC-SHA256 de la Personne.

| Endpoint                                    | Rôle                                                                                                                                             |
| ------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------ |
| `DELETE /api/v1/persons/{personId}/account` | Supprime définitivement le Compte utilisateur dans Keycloak et l'application (`204`) ; exige `identity/account/DELETE` ; trace `ACCOUNT_DELETED` |
| `POST /api/v1/persons/{id}/anonymize`       | Anonymise irréversiblement une Personne (`200`, Personne anonymisée) ; exige `person/person/DELETE` ; trace `PERSON_ANONYMIZED`                  |

Si l'API Admin Keycloak est indisponible lors de la suppression ou lors de l'anonymisation d'une
Personne rattachée à un Compte utilisateur, aucun état applicatif n'est modifié et l'erreur est
`503 IDENTITY_PROVIDER_UNAVAILABLE`. Par défaut, seul le Profil Administrateur détient ces
permissions ; tout autre Profil reçoit `403 ACCESS_DENIED` (refus consigné dans le journal d'audit)
tant que ces permissions ne lui ont pas été accordées. Migration
`V11__add_rgpd_audit_events_and_person_permission.sql`. Validation manuelle :
`docs/operations/ticket-11-validation-manuelle.md`.

### Profils administrables en base (ADR 0043)

Les **Profils** ne sont plus figés en code : la migration `V20__create_profiles_and_profile_permissions.sql`
crée la table `profiles` et y seede les cinq **Profils intégrés** avec leurs codes réservés et
inchangés (`ADMINISTRATEUR`, `PERSONNEL_ADMINISTRATIF`, `INTERVENANT`, `ELEVE_ADHERENT`,
`PARENT_RESPONSABLE_LEGAL`), leurs libellés FR/AR/EN, leurs couleurs (`primary`, `warning`, `info`,
`success`, `danger`) et leur règle MFA (vraie pour Administrateur et Personnel administratif, fausse
pour les trois autres). Les contraintes `CHECK` limitant `profile` aux cinq codes sont remplacées
par des clés étrangères vers `profiles(code)` (`RESTRICT` pour `user_account_profiles`, `CASCADE`
pour `profile_permissions`, aucune pour `permission_matrix_changes` afin de conserver l'historique
après suppression d'un Profil). Un **Profil** porte un code technique immuable (`A-Z0-9_`, 50
caractères maximum, généré à la création depuis le nom français et suffixé en cas de collision),
des noms obligatoires dans les trois langues (80 caractères maximum, uniques par langue sans
distinction de casse ni espaces de bord), des descriptions facultatives dans les trois langues (500
caractères maximum), une couleur parmi les six variantes de badge (`neutral`, `primary`, `info`,
`success`, `warning`, `danger` ; `neutral` par défaut) et l'indicateur `mfaRequired` (`true` par
défaut). Un **Profil personnalisé** naît **sans aucune permission** et se configure dans la matrice
unique ; les codes des cinq Profils intégrés sont réservés et un Profil créé ne peut jamais les
recevoir.

Garde-fous : l'**Administrateur** est entièrement figé (modification refusée `409
PROFILE_IMMUTABLE`), aucun **Profil intégré** ne peut être supprimé (`409 PROFILE_UNDELETABLE`), et
un **Profil personnalisé** ne peut être supprimé que s'il est porté par zéro **Compte utilisateur**
(`409 PROFILE_ASSIGNED` sinon, avec le nombre de comptes dans le message). Un code inconnu renvoie
`404 PROFILE_NOT_FOUND` (détail, modification, suppression, attribution/retrait, matrice). La
suppression retire ses permissions en cascade mais conserve l'historique de la matrice, qui expose
alors le code technique à la place du libellé. Le Profil « Élève / Adhérent » reste attribué
automatiquement et irrévocablement à tout **Compte utilisateur**. Les champs sont validés avec
`400 VALIDATION_ERROR` et `details[].code` parmi `REQUIRED`, `TOO_LONG`, `INVALID_COLOR`,
`NAME_ALREADY_EXISTS` (`details[].field` nommant `nameFr`, `nameAr`, `nameEn`, `descriptionFr`,
`descriptionAr`, `descriptionEn`, `color`). Les mutations sont auditées dans la même transaction
(`PROFILE_CREATED`, `PROFILE_UPDATED` avec les champs modifiés, `PROFILE_DELETED`) ; une opération
refusée n'écrit aucun événement de mutation.

Les quatre permissions protégées `identity/profile/READ`, `CREATE`, `UPDATE` et `DELETE` sont
ajoutées au catalogue et attribuées par `V20` au seul Profil Administrateur ; elles sont non
retirables de la matrice mais accordables à tout autre Profil (intégré ou personnalisé). La matrice
`/api/v1/permission-matrix` liste dynamiquement tous les Profils (intégrés canoniques puis
personnalisés par date de création) et accepte tout code existant dans ses chemins ; les comptes
utilisateur et `/api/v1/me` référencent les Profils par code chaîne. `GET /api/v1/me` expose aussi
`effectivePermissions` (union triée `{module, feature, action}`) et `profileDetails` (noms et
descriptions FR/AR/EN et couleur de chaque Profil du compte).

MFA porté par le Profil : passer `mfaRequired` de `false` à `true` sur un Profil existant exige
immédiatement le TOTP dans Keycloak (`requireMfa`/`CONFIGURE_TOTP`) pour les Comptes utilisateur
actifs porteurs et révoque les sessions actives de ceux qui n'étaient pas déjà soumis au MFA ;
repasser à `false` ne force pas la suppression d'un TOTP déjà configuré. L'attribution d'un Profil
exigeant le MFA et l'invitation restent guidées par les métadonnées des Profils.

| Endpoint                         | Rôle                                                                                                                                                                                                                                                                                                                                                   |
| -------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `GET /api/v1/profiles`           | Liste tous les Profils (intégrés dans l'ordre canonique puis personnalisés par date de création) avec `code`, `nameFr`/`nameAr`/`nameEn`, `descriptionFr`/`descriptionAr`/`descriptionEn`, `color`, `mfaRequired`, `builtIn`, `immutable` et `accountCount` ; exige `identity/profile/READ`                                                                 |
| `GET /api/v1/profiles/{code}`    | Détail d'un Profil ; `404 PROFILE_NOT_FOUND` si le code est inconnu ; exige `identity/profile/READ`                                                                                                                                                                                                                                                  |
| `POST /api/v1/profiles`          | Crée un **Profil personnalisé** (`201`, code généré, sans permission) à partir de `nameFr`/`nameAr`/`nameEn`, descriptions facultatives, `color`, `mfaRequired` ; `400 VALIDATION_ERROR` avec détails par champ ; exige `identity/profile/CREATE` (permission vérifiée avant toute validation de corps)                                              |
| `PUT /api/v1/profiles/{code}`    | Modifie les champs mutables d'un Profil (`200`) ; `409 PROFILE_IMMUTABLE` pour Administrateur ; `404 PROFILE_NOT_FOUND` ; effet MFA immédiat au passage à `true` (`503 IDENTITY_PROVIDER_UNAVAILABLE` si Keycloak indisponible) ; exige `identity/profile/UPDATE`                                                                                   |
| `DELETE /api/v1/profiles/{code}` | Supprime un **Profil personnalisé** non attribué (`204`) ; `409 PROFILE_UNDELETABLE` pour un Profil intégré ; `409 PROFILE_ASSIGNED` pour un Profil encore porté ; permissions supprimées en cascade et historique conservé ; exige `identity/profile/DELETE`                                                                                        |

Côté Web, l'écran `/profils` (entrée de navigation visible avec `identity/profile/READ`) liste les
Profils avec badge, noms, couleur, MFA et nombre de comptes porteurs ; il propose la création, la
modification trilingue et la suppression avec confirmation selon `CREATE`/`UPDATE`/`DELETE`, garde
l'Administrateur en lecture seule, ne propose pas de suppression pour les Profils intégrés et
bloque un Profil personnalisé attribué. La matrice affiche une colonne dynamique par Profil (y
compris personnalisés) et l'historique affiche le code si le Profil n'existe plus ; le tableau de
bord conserve une section par Profil intégré détenu et affiche une carte générique par Profil
personnalisé détenu (titre et couleur du Profil, description dans la langue active sinon française
sinon phrase générique localisée). Contrat complet : `docs/api/openapi.yaml` ; validation manuelle :
`docs/operations/profils-administrables-et-anglais-validation-manuelle.md`.

### Anglais troisième langue (ADR 0044)

L'**anglais** est la troisième langue complète du produit, à côté du français (langue par défaut)
et de l'arabe (RTL) : l'interface Web dispose des dictionnaires complets `fr`, `ar` et `en` avec
parité de clés vérifiée par test, le sélecteur propose `Français`, `العربية` et `English`, et la
langue active met à jour `lang` et `dir` (`ar` seul est RTL, `fr` et `en` sont LTR) ainsi que la
pile typographique du design system (pile latine pour `fr` et `en`, pile arabe pour `ar`). Le choix
reste stocké dans le navigateur (`localStorage`, clé `unify.language`), transmis à Keycloak via
`ui_locales` à la connexion et joint aux demandes de changement d'e-mail ; aucune préférence n'est
persistée côté serveur et la langue par défaut reste le français quelle que soit la langue du
navigateur. Les **paramètres régionaux restent français/France dans les trois langues** : dates
`JJ/MM/AAAA`, heure sur 24 h, nombres français, devise EUR, fuseau `Europe/Paris`, calendrier
grégorien. Les champs techniques `message` des erreurs API et le contrat OpenAPI restent en
français.

Le realm Keycloak (`infra/keycloak/realm-unify.json`) déclare `supportedLocales` = `fr`, `ar`, `en`
avec `defaultLocale` = `fr` ; les thèmes de connexion et d'e-mail fournissent
`messages_{fr,ar,en}.properties` avec les mêmes clés et des modèles sans texte codé en dur hors
`msg(...)`, de sorte que la connexion, le MFA et les e-mails Keycloak (activation, réinitialisation,
actions requises) sont disponibles en anglais. Sur un realm existant, la mise à jour se fait via
l'API Admin et un redémarrage de Keycloak selon `docs/operations/runbook.md` (« Mise à jour d'un
realm existant »).

Le **worker** envoie les e-mails de changement d'e-mail (vérification et notification) en français,
arabe RTL ou anglais selon la langue de la demande. Les endpoints `PUT /api/v1/me/email` et
`PUT /api/v1/persons/{id}/email` acceptent `language` = `fr`, `ar` ou `en` (absent ou `null` =
`fr` ; toute autre valeur est refusée en `400 VALIDATION_ERROR` avec `INVALID_LANGUAGE`). La
migration `V21__extend_email_change_requests_language_to_english.sql` étend la contrainte
`ck_email_change_requests_language` à `('fr', 'ar', 'en')` sans modifier `V17`. Les libellés des
Profils sont trilingues (noms obligatoires, descriptions facultatives, repli français pour la
description puis phrase générique localisée) et les noms/descriptions saisis par l'administration
ne sont pas traduits automatiquement.

## Développement local (hors conteneurs)

### Backend

```bash
./mvnw -B clean verify               # compile, tests, Spotless, Checkstyle, JaCoCo, ArchUnit (Docker requis)
./mvnw -B clean verify -Psecurity    # ajoute l'analyse de vulnérabilités OWASP (NVD_API_KEY recommandé)

# API sur http://localhost:8080 (PostgreSQL local requis : docker compose up -d postgres)
./mvnw -B -pl backend/app -am install -DskipTests
./mvnw -B -pl backend/app spring-boot:run

# Worker sur http://localhost:8081
./mvnw -B -pl worker spring-boot:run
```

Le worker lit le relais SMTP existant (`SMTP_HOST`, `SMTP_PORT`, `SMTP_USER`, `SMTP_PASSWORD`,
`SMTP_AUTH`, `SMTP_STARTTLS`, `SMTP_SSL`, `SMTP_FROM`, `SMTP_FROM_DISPLAY_NAME`, `SMTP_REPLY_TO`)
ainsi que `WEB_BASE_URL` (base des liens de confirmation `/confirmer-email?token=...`) ; par défaut
il cible Mailpit sur `localhost:1025` et `http://localhost:5173`. Les jobs `EMAIL_CHANGE_VERIFICATION`
et `EMAIL_CHANGE_NOTIFICATION` consomment les demandes en attente, génèrent et stockent l'empreinte
du jeton, envoient les e-mails localisés FR/AR (RTL)/EN, ignorent une demande
supprimée/remplacée/expirée et reprennent après échec SMTP dans la limite de `max_attempts`. La
purge périodique `PURGE_RETENTION` supprime aussi les demandes expirées au-delà de leur durée de
vie de 24 h.

La couverture JaCoCo doit toujours refléter uniquement le dernier run : le POM parent configure
le lancement de l'agent avec `append=false`, qui remplace `target/jacoco.exec` à chaque exécution
au lieu d'y cumuler les données des runs précédents. Un `clean` reste la commande de référence
pour reproduire fidèlement la CI, et les rapports sont générés dans le dossier
`target/site/jacoco/` de chaque module.

Au démarrage, l'API attend une base PostgreSQL accessible via `SPRING_DATASOURCE_URL`,
`SPRING_DATASOURCE_USERNAME` et `SPRING_DATASOURCE_PASSWORD` (défauts : `localhost:5432`,
base `unify`). En conteneurs, l'application utilise le rôle non superutilisateur `unify_app`
(`SPRING_DATASOURCE_USERNAME=unify_app`, `SPRING_DATASOURCE_PASSWORD=APP_DB_PASSWORD`) et Flyway le
rôle propriétaire (`SPRING_FLYWAY_USER`/`SPRING_FLYWAY_PASSWORD`, par défaut celui des migrations).
Flyway applique automatiquement les migrations de
`backend/app/src/main/resources/db/migration` sur une base vide. Hors conteneurs, créer le rôle
`unify_app` (ou utiliser `POSTGRES_USER` pour le développement local hors périmètre append-only) et
définir `UNIFY_AUDIT_PSEUDONYM_KEY`. En développement hors conteneurs,
démarrer Keycloak (`docker compose up -d postgres keycloak`) et définir si besoin
`KEYCLOAK_ISSUER_URI` (défaut `http://localhost:8180/realms/unify`), `KEYCLOAK_JWK_SET_URI`
(défaut `<issuer>/protocol/openid-connect/certs`), `KEYCLOAK_ADMIN_URL` (défaut
`http://localhost:8180`), `KEYCLOAK_REALM` (`unify`), `KEYCLOAK_ADMIN_CLIENT_ID` (`unify-backend`)
et `KEYCLOAK_ADMIN_CLIENT_SECRET`.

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
npm run test:e2e       # Playwright rapide sans Docker : fumée + parcours API interceptée (preview 4173)
npm run test:e2e:compose # parcours complet sur pile Docker Compose fraîche (à la demande, réinitialise les volumes)
npm run test:e2e:perf  # mesure Playwright du tableau de bord (< 2 s) après seed et échauffement (à la demande)
```

### Parcours E2E sur pile réelle, sécurité et performance

La stratégie de tests étagée est décrite dans l'ADR 0038 : contrôles rapides bloquants sur chaque
PR, validations lourdes à la demande (workflows GitHub Actions manuels `e2e-complet` et
`performance`, analyse de dépendances backend planifiée/manuelle).

- **E2E réel (à la demande)** : `npm run test:e2e:compose` (dans `web/`) ou workflow manuel
  `e2e-complet` (`workflow_dispatch`) réinitialise la pile avec `e2e.env`
  (valeurs jetables locales, démonstration désactivée, premier Administrateur amorcé
  `admin.premier@example.test`), démarre les services cœur et exécute
  `web/e2e/compose/journey.spec.ts` : activation par e-mail (Mailpit), MFA TOTP Keycloak, création
  d'une Personne, invitation d'un Compte utilisateur, `200`/`403`/`401`, révocation de sessions,
  journal d'audit, arabe/RTL, historique des connexions via le SPI Keycloak, changement d'e-mail
  vérifié de bout en bout (demande depuis Mon profil, e-mail de vérification à la nouvelle adresse et
  notification sans lien à l'ancienne capturés dans Mailpit, confirmation publique
  `/confirmer-email?token=...`, session révoquée, connexion avec la nouvelle adresse et refus de
  l'ancienne, audit `PERSON_UPDATED` `fields=email`) et en-têtes nginx. La
  fumée `npm run test:e2e` ignore `compose/**` et `perf/**`.
- **Playwright rapide par PR** : `npm run test:e2e` (job `e2e`) exécute la fumée et des parcours
  sans Docker avec API interceptée (`page.route`) : écran de connexion vers l'autorisation OIDC,
  tableau de bord et profil authentifiés, bascule arabe/RTL et anglais/LTR.
- **Sécurité API** : les tests d'intégration JUnit de `SecurityIntegrationTest` et le verrouillage
  anti-force brute sur le Keycloak réel (`KeycloakRealmIntegrationTest`) font partie de
  `./mvnw -B verify` (en-têtes, CORS, porteur sans état/CSRF, validation des entrées, IDOR) sur une
  pile Testcontainers mutualisée ; aucun job CI dédié n'est nécessaire.
- **Performance (ADR 0026, à la demande)** : workflow manuel `performance` (`workflow_dispatch`) ou
  commandes locales après une pile fraîche et `node perf/seed.mjs` (5 000 Personnes et comptes de
  test hors code de production) :

  ```bash
  MSYS_NO_PATHCONV=1 docker run --rm --network unify_app -v "$PWD/perf:/perf:ro" \
    -e API_URL=http://backend:8080 \
    -e KEYCLOAK_URL=http://keycloak:8080 \
    -e WEB_REDIRECT_URI=http://localhost:5173/auth/callback \
    grafana/k6:2.4.0 run /perf/warmup.js
  MSYS_NO_PATHCONV=1 docker run --rm --network unify_app -v "$PWD/perf:/perf:ro" \
    -e API_URL=http://backend:8080 \
    -e KEYCLOAK_URL=http://keycloak:8080 \
    -e WEB_REDIRECT_URI=http://localhost:5173/auth/callback \
    grafana/k6:2.4.0 run /perf/load.js   # seuils bloquants p95 < 300 ms, p99 < 1 s
  cd web && npm run test:e2e:perf        # tableau de bord affiché en moins de 2 s
  ```

  Les jetons k6 sont obtenus par le vrai flux OIDC Authorization Code + PKCE. Détail des
  procédures et de l'interprétation : `docs/operations/runbook.md`.

Le style de la SPA repose sur **Tailwind CSS v4** (`@tailwindcss/vite`, entrée `web/src/styles.css`),
**shadcn/ui** (composants dans `web/src/components/ui`, configuration `web/components.json`) et un
design system configurable dans `web/src/design-system/` : tokens sémantiques, défauts « Papier &
Encre » versionnés (palettes claire/sombre explicites, Geist / IBM Plex Sans Arabic / Geist Mono
auto-hébergées, rayon 0,75 rem) et surcharge facultative par déploiement via `design-system.json`
à la racine du build Web (sans reconstruction, appliquée uniquement à la SPA). Les tokens shadcn
(`--background`, `--primary`, `--border`…) dérivent de ces variables ; le thème clair/sombre et la
persistance des préférences restent inchangés. Le catalogue de thèmes administré (quatre thèmes
livrés, import JSON, thème par défaut, suppression hors défaut, écran
`/administration/design-system`), la sélection locale par l'utilisateur et le catalogue de polices
administré (import `.woff2`, fichier public versionné, registre fusionné livrées + importées)
complètent ce dispositif (ADR 0041 et ADR 0042) ; la surcharge `design-system.json` reste le repli.
Référence complète : `docs/design-system.md` (ADR 0039, ADR 0041 et ADR 0042).

La SPA utilise `oidc-client-ts` en Authorization Code + PKCE (client public `unify-web`). En
développement elle cible `http://localhost:8180/realms/unify` ; surchargez au build avec
`VITE_OIDC_ISSUER`, `VITE_OIDC_CLIENT_ID` et `VITE_OIDC_SCOPE` (arguments de build Docker Compose
`VITE_OIDC_ISSUER` / `VITE_OIDC_CLIENT_ID`). Le bouton « Se connecter » redirige vers Keycloak,
le retour se fait sur `/auth/callback`, puis la session est conservée en `sessionStorage` et la
déconnexion passe par l'endpoint de fin de session Keycloak. L'expiration du jeton est gérée :
renouvellement silencieux tenté, sinon retour à l'écran de connexion avec un message dédié.

L'espace authentifié (`/` tableau de bord, `/profil` page profil, `/personnes` administration des
Personnes, `/permissions` matrice des permissions, `/profils` administration des Profils, `/audit`
journal d'audit et `/administration/design-system` design system) appelle l'API via
`VITE_API_BASE_URL` (défaut `http://localhost:8080`, surchargeable au build Docker Compose) avec
le jeton d'accès en `Authorization: Bearer`. La navigation, les routes et les actions sont pilotées
par les **permissions effectives** de `GET /api/v1/me` (et non plus par le code `ADMINISTRATEUR`) :
**Personnes** avec `person/person/READ` ou `identity/account/READ`, **Matrice** avec
`identity/permission-matrix/READ`, **Profils** avec `identity/profile/READ`, **Audit** avec
`identity/audit/READ`, **Design system** avec `identity/design-system/READ` ; les boutons d'action
ne s'affichent qu'avec la permission `CREATE`, `UPDATE` ou `DELETE` correspondante et le serveur
reste l'autorité (`403`). Il propose un tableau de bord adapté aux Profils (sections des Profils
intégrés dans l'ordre canonique, puis carte générique par Profil personnalisé détenu avec sa
description localisée), le profil (identité, e-mail, Profils attribués et leurs badges lus depuis
l'API, demande de changement d'e-mail vérifiée avec état en attente, renvoi et annulation),
l'administration des Personnes (liste paginée avec recherche par nom, prénom ou e-mail, création
via un formulaire validé, fiche détaillée avec comptes et Profils), l'administration des Profils
(liste avec nombre de porteurs, création et modification trilingues, suppression d'un Profil
personnalisé non attribué, Administrateur en lecture seule, Profils intégrés sans suppression), la
matrice des permissions (colonnes dynamiques pour tous les Profils, droits effectifs, attribution
ou retrait avec confirmation, permissions protégées présentées comme verrouillées, historique
paginé avec repli sur le code d'un Profil supprimé), le choix **français / العربية / English**
avec RTL pour l'arabe uniquement, LTR et pile latine pour le français et l'anglais (langue
transmise à Keycloak via `ui_locales`, préférence conservée dans `localStorage`, aucune persistance
serveur, français par défaut) et le thème clair/sombre (système par défaut, préférence conservée
dans `localStorage`, retour possible au suivi du système). Les formats régionaux restent
français/France dans les trois langues : date JJ/MM/AAAA, heure 24 h, nombres français, devise
EUR, fuseau `Europe/Paris`, calendrier grégorien.

### Mobile

```bash
cd mobile
npm ci
npm run typecheck
```

## Qualité et seuils bloquants

Les seuils sont définis par les ADR 0025 et 0026 et appliqués par la CI (`.github/workflows/ci.yml`)
et les workflows manuels/planifiés (ADR 0038 : `e2e-complet.yml`, `performance.yml`,
`dependances.yml`) :

| Contrôle               | Outil                                             | Seuil / règle                                                                                                 |
| ---------------------- | ------------------------------------------------- | ------------------------------------------------------------------------------------------------------------- |
| Formatage Java         | Spotless (google-java-format, fins de ligne UNIX) | Échec si non conforme                                                                                         |
| Style Java             | Checkstyle                                        | 0 violation ; complexité cyclomatique ≤ 10                                                                    |
| Architecture           | ArchUnit                                          | `domain` sans framework ; `infrastructure → application → domain` ; pas de dépendance croisée entre contextes |
| Couverture backend     | JaCoCo                                            | ≥ 80 % lignes et ≥ 80 % branches (hors DTO/généré)                                                            |
| Vulnérabilités backend | OWASP dependency-check (`-Psecurity`)             | Échec si CVSS ≥ 9 — workflow planifié + manuel `dependances` (hors PR)                                         |
| Frontend               | ESLint (strict type-checked) + Prettier           | 0 erreur ; complexité ≤ 10                                                                                    |
| Couverture frontend    | Vitest + `@vitest/coverage-v8`                    | ≥ 80 % lignes, branches, fonctions, instructions                                                              |
| Vulnérabilités npm     | `npm audit --audit-level=critical`                | Échec sur vulnérabilité critique                                                                              |
| Bout en bout (fumée)   | Playwright (Chromium)                             | Scénario de fumée + parcours rapides avec API interceptée sur le build de production (job `e2e`)              |
| Bout en bout réel      | Playwright + Docker Compose (`e2e-complet`)       | Parcours complet bloquant sur pile fraîche — workflow manuel `workflow_dispatch`                              |
| Sécurité API           | JUnit d'intégration (`./mvnw -B verify`)          | En-têtes, CORS, porteur/CSRF, anti-force brute Keycloak réel, validation des entrées, IDOR                   |
| Performance API        | k6 (`grafana/k6:2.4.0`, `perf/`)                  | p95 < 300 ms et p99 < 1 s par endpoint critique (ADR 0026) — workflow manuel `performance`                    |
| Performance Web        | Playwright (`test:e2e:perf`)                      | Tableau de bord affiché en moins de 2 s sur pile réelle — workflow manuel `performance`                       |
| Configuration Compose  | `docker compose config --quiet`                   | Configuration valide                                                                                          |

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
│   ├── keycloak/     # realm unify en code, thèmes FR/AR/EN (arabe RTL, anglais LTR), blacklist de mots de passe
│   ├── observability/ # configs OTel Collector, Tempo, Loki, Prometheus, provisioning Grafana
│   ├── postgres/     # scripts d'initialisation PostgreSQL (base Keycloak)
│   └── web/          # configuration nginx (SPA, en-têtes de sécurité, /healthz)
├── config/checkstyle # règles Checkstyle partagées
├── perf/             # seed de performance (5 000 Personnes) et scripts k6 (warmup, charge)
├── docs/
│   ├── adr/          # décisions d'architecture (ADR 0001 à 0044)
│   ├── specs/        # spécifications de lot
│   ├── architecture/ # C4 initial (contexte + conteneurs)
│   ├── api/          # contrat OpenAPI versionné
│   └── operations/   # runbook d'exploitation et guides de validation
├── compose.yaml      # pile de développement complète
├── e2e.env           # environnement E2E/performance jetable (démo désactivée, admin amorcé)
├── pom.xml           # reactor Maven (backend + worker)
├── .env.example      # variables locales attendues par Docker Compose
└── .github/workflows/ # ci.yml (PR), e2e-complet.yml et performance.yml (workflow_dispatch), dependances.yml (planifié/manuel)
```

Chaque contexte du backend est organisé en couches `domain` (POJO purs), `application` (cas d'usage et ports) et `infrastructure` (adaptateurs REST, JPA, Keycloak, jobs).

## Sécurité et secrets

- Aucun secret réel n'est versionné. `.env` est ignoré par Git ; seul `.env.example` (valeurs factices locales) est commité.
- Les secrets CI (`NVD_API_KEY`, secrets de déploiement) sont stockés dans les secrets GitHub Actions (ADR 0031).
- Les identifiants de développement (Keycloak, PostgreSQL) sont fournis via `.env` et ne doivent jamais être réutilisés hors développement local.
- L'application ne stocke ni mot de passe ni secret TOTP : l'authentification est déléguée à Keycloak (ADR 0034).
- Le secret du client de service `unify-backend` (`KEYCLOAK_BACKEND_CLIENT_SECRET`) et les variables SMTP (`SMTP_PASSWORD`, etc.) viennent de l'environnement, jamais du code versionné ; le realm ne contient que des références `${...}`.
- Les clients Web et Mobile sont publics (Authorization Code + PKCE, aucun secret embarqué) ; l'API valide les jetons Keycloak en resource server.
- En développement, tous les e-mails d'authentification sont capturés par Mailpit, sans envoi réel (ADR 0029).
- `e2e.env` ne contient que des valeurs jetables locales destinées à la pile E2E/performance ; aucun secret réel ne doit y être ajouté.

## Documentation

- [Spécification du lot 1](docs/specs/lot-1-identite-autorisations.md)
- [Glossaire métier](GLOSSARY.md) et [définition produit](PRODUCT_DEFINITION.md)
- [Architecture C4 (contexte et conteneurs)](docs/architecture/c4.md)
- [Dictionnaire de données](docs/data-dictionary.md)
- [Design system Web — référence](docs/design-system.md)
- [Contrat OpenAPI](docs/api/openapi.yaml)
- [Runbook d'exploitation](docs/operations/runbook.md)
- [Validation manuelle — design system Web](docs/operations/web-design-system-validation-manuelle.md)
- [Validation manuelle — polices et thèmes du design system](docs/operations/polices-design-system-validation-manuelle.md)
- [Validation manuelle du ticket 01](docs/operations/ticket-01-validation-manuelle.md)
- [Validation manuelle du ticket 02 — observabilité](docs/operations/ticket-02-validation-manuelle.md)
- [Validation manuelle du ticket 03 — authentification Keycloak](docs/operations/ticket-03-validation-manuelle.md)
- [Validation manuelle du ticket 04 — Personne minimale](docs/operations/ticket-04-validation-manuelle.md)
- [Validation manuelle du ticket 05 — Comptes, Profils et permissions](docs/operations/ticket-05-validation-manuelle.md)
- [Validation manuelle du ticket 06 — Amorçage du premier Administrateur](docs/operations/ticket-06-validation-manuelle.md)
- [Validation manuelle du ticket 07 — Journal d'audit append-only](docs/operations/ticket-07-validation-manuelle.md)
- [Validation manuelle du ticket 08 — Matrice des permissions](docs/operations/ticket-08-validation-manuelle.md)
- [Validation manuelle du ticket 09 — Invitation et activation d'un Compte utilisateur](docs/operations/ticket-09-validation-manuelle.md)
- [Validation manuelle du ticket 10 — Gestion des Profils et cycle de vie du Compte utilisateur](docs/operations/ticket-10-validation-manuelle.md)
- [Validation manuelle du ticket 11 — Suppression de Compte et anonymisation RGPD](docs/operations/ticket-11-validation-manuelle.md)
- [Validation manuelle du ticket 19 — Jeux de données de démonstration (dev/test)](docs/operations/ticket-19-validation-manuelle.md)
- [Validation manuelle du ticket 20 — Parcours E2E sur pile réelle](docs/operations/ticket-20-validation-manuelle.md)
- [Validation manuelle du ticket 21 — Sécurité, performance et documentation](docs/operations/ticket-21-validation-manuelle.md)
- [Validation manuelle — Profils administrables et anglais](docs/operations/profils-administrables-et-anglais-validation-manuelle.md)
- [ADR](docs/adr/) — notamment 0018 (monorepo), 0021 (permissions : catalogue et matrice), 0023 (observabilité OpenTelemetry et Grafana), 0025 (qualité CI), 0026 (objectifs performance), 0031 (GitHub Actions), 0034 (authentification déléguée Keycloak), 0035 (architecture hexagonale), 0037 (Java 25 / Spring Boot 4.2.1), 0038 (stratégie de tests : CI par PR rapide, validations à la demande), 0039 (design system Web configurable), 0040 (changement d'e-mail vérifié par l'application et le worker), 0041 (catalogue administré de thèmes du design system), 0042 (polices administrées du design system et suppression élargie des thèmes), 0043 (Profils administrables en base), 0044 (anglais comme troisième langue)

## Sauvegardes

Conformément à l'ADR 0033, les sauvegardes sont **reportées hors MVP** : la perte des données de l'environnement de mise au point est acceptée. Aucune donnée réelle ne doit être saisie dans cet environnement.
