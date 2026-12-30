# Dictionnaire de données

> État au ticket 13 (outbox, worker et traitements périodiques). Les autres tables métier sont
> ajoutées par les tickets suivants, chacune dans sa propre migration Flyway, et seront documentées
> ici.

## SGBD et schéma

- **SGBD** : PostgreSQL 17 (image `postgres:17-alpine` en développement).
- **Bases** : une instance PostgreSQL porte deux bases créées au premier démarrage du conteneur :
  - `unify` (ou la valeur de `POSTGRES_DB`) : base applicative utilisée par le backend et par le worker (files de jobs asynchrones) ;
  - `keycloak` : base dédiée à Keycloak (ADR 0034), créée par `infra/postgres/init/01-keycloak-database.sql`.
- **Schéma applicatif** : `public` (schéma par défaut).
- **Encodage** : UTF-8 ; les dates/heures sont stockées en UTC (`timestamptz` pour les horodatages).

## Migrations Flyway

- **Emplacement** : `backend/app/src/main/resources/db/migration`.
- **Nommage** : `V<numéro>__<description_en_snake_case>.sql` (ex. `V2__create_person.sql`), numérotation
  strictement croissante et jamais réutilisée. Une migration livrée n'est jamais modifiée : toute
  évolution passe par une nouvelle migration.
- **Exécution** : automatique au démarrage du backend (`spring.flyway.enabled=true`, `ddl-auto: validate`
  pour JPA). Le backend doit démarrer sur une base vide.
- **Suivi** : Flyway crée et maintient la table `flyway_schema_history`.

### Migration baseline

| Version | Fichier                               | Contenu                                              |
| ------- | ------------------------------------- | ---------------------------------------------------- |
| `V1`    | `V1__baseline.sql`                    | `CREATE EXTENSION IF NOT EXISTS pgcrypto;` (UUID via `gen_random_uuid()`). Aucune table métier à ce stade. |
| `V2`    | `V2__create_person.sql`               | Table `persons` : identité civile et coordonnées d'une Personne, sans aucune qualité stockée. |
| `V3`    | `V3__create_user_accounts.sql`        | Tables `user_accounts` (Comptes utilisateur liés à une Personne et au sujet Keycloak `sub`) et `user_account_profiles` (Profils cumulables). |
| `V4`    | `V4__create_profile_permissions.sql`  | Table `profile_permissions` (matrice Profil → permissions), seedée avec les permissions du Profil Administrateur. |
| `V5`    | `V5__create_audit_log.sql`            | Table `audit_logs` append-only à chaîne de hachage et rôle applicatif `unify_app` non superutilisateur (SELECT/INSERT uniquement sur `audit_logs`). |
| `V6`    | `V6__seed_audit_read_permission.sql`  | Ajout de `identity/audit/READ` au Profil Administrateur. |
| `V7`    | `V7__create_permission_matrix_changes.sql` | Table `permission_matrix_changes` (historique des modifications de la matrice, avant/après, auteur, date) et ajout de `PERMISSION_MATRIX_UPDATED` aux types d'événements d'audit. |
| `V8`    | `V8__seed_permission_matrix_permissions.sql` | Ajout de `identity/permission-matrix/{READ,UPDATE}` au Profil Administrateur. |
| `V9`    | `V9__add_invitation_audit_events.sql` | Ajout des types d'événements d'audit `INVITATION_SENT`, `INVITATION_RESENT` et `INVITATION_ACCEPTED`. |
| `V10`   | `V10__add_account_lifecycle_audit_events.sql` | Ajout des types d'événements d'audit du cycle de vie du Compte utilisateur : `ACCOUNT_CREATED`, `ACCOUNT_PROFILES_CHANGED`, `ACCOUNT_DISABLED`, `ACCOUNT_REACTIVATED`, `ACCOUNT_SESSIONS_REVOKED`. |
| `V11`   | `V11__add_rgpd_audit_events_and_person_permission.sql` | Ajout des types d'événements d'audit `ACCOUNT_DELETED` (suppression définitive d'un Compte utilisateur) et `PERSON_ANONYMIZED` (anonymisation RGPD d'une Personne), et de la permission `person/person/DELETE` au Profil Administrateur. |
| `V12`   | `V12__add_authentication_audit_events.sql` | Ajout des types d'événements d'authentification Keycloak `LOGIN_SUCCEEDED`, `LOGIN_FAILED`, `MFA_ENABLED`, `MFA_DISABLED`, `RECOVERY_CODE_USED`, `PASSWORD_RESET` et de l'index `ix_audit_logs_person_event_type` (historique des connexions par Personne). |
| `V13`   | `V13__create_jobs_and_retention_tables.sql` | Tables `jobs` (outbox transactionnelle et file de jobs du worker), `connection_history` et `technical_logs` soumises à la rétention de 6 mois. |
| `V14`   | `V14__create_session_revocations.sql` | Table `session_revocations` : instant de la dernière révocation des sessions par sujet Keycloak, pour refuser immédiatement (`401`) les jetons d'accès émis avant. |
| `V15`   | `V15__add_person_anonymization_marker_and_update_audit_event.sql` | Colonne `anonymized` sur `persons` (marqueur d'anonymisation persistant, avec reprise des Personnes déjà anonymisées) et ajout du type d'événement d'audit `PERSON_UPDATED` (modification self-service du profil). |
| `V16`   | `V16__seed_person_update_permission.sql` | Ajout de la permission `person/person/UPDATE` (modification des informations d'une Personne par l'Administrateur) au seul Profil Administrateur. |
| `V17`   | `V17__create_email_change_requests_and_audit_events.sql` | Table `email_change_requests` (demandes de changement d'e-mail en attente de vérification, au plus une par Personne, adresse cible unique, empreinte SHA-256 du jeton nullable, expiration à 24 h) et ajout des types d'événements d'audit `PERSON_EMAIL_CHANGE_REQUESTED` et `PERSON_EMAIL_CHANGE_CANCELLED`. Aucune nouvelle permission. |
| `V20`   | `V20__create_profiles_and_profile_permissions.sql` | Table `profiles` (Profils intégrés et personnalisés : noms et descriptions trilingues, couleur parmi six variantes, `mfa_required`, unicité des noms par langue insensible à la casse et aux espaces), seed des cinq Profils intégrés, remplacement des `CHECK` limitant `profile` par des clés étrangères (`RESTRICT` pour `user_account_profiles`, `CASCADE` pour `profile_permissions`, aucune pour `permission_matrix_changes`), seed des permissions protégées `identity/profile/{READ,CREATE,UPDATE,DELETE}` à l'Administrateur et ajout des événements d'audit `PROFILE_CREATED`, `PROFILE_UPDATED`, `PROFILE_DELETED` (ADR 0043). |
| `V21`   | `V21__extend_email_change_requests_language_to_english.sql` | Extension de la contrainte `ck_email_change_requests_language` de `email_change_requests` à la langue `en` (`fr`, `ar`, `en`) pour les e-mails techniques du changement d'e-mail (ADR 0044). |

### Table technique `flyway_schema_history`

Table gérée par Flyway (ne pas modifier manuellement) :

| Colonne           | Type          | Rôle                                                       |
| ----------------- | ------------- | ---------------------------------------------------------- |
| `installed_rank`  | `int` (PK)    | Ordre d'application                                        |
| `version`         | `varchar`     | Numéro de version de la migration                          |
| `description`     | `varchar`     | Description de la migration                                |
| `type`            | `varchar`     | Type (`SQL`, `BASELINE`, …)                                |
| `script`          | `varchar`     | Nom du fichier de migration                                |
| `checksum`        | `int`         | Empreinte du script (détecte les migrations modifiées)     |
| `installed_by`    | `varchar`     | Utilisateur ayant appliqué la migration                    |
| `installed_on`    | `timestamp`   | Date/heure d'application                                   |
| `execution_time`  | `int`         | Durée d'exécution en millisecondes                         |
| `success`         | `boolean`     | Succès de l'application                                    |

## Base Keycloak

Les identifiants, mots de passe hachés (Argon2id), secrets TOTP, codes de secours et sessions
d'authentification vivent dans la **base PostgreSQL dédiée `keycloak`**, schéma géré par Keycloak
(ADR 0034) : ils ne font pas partie du schéma applicatif et ne sont jamais dupliqués dans la base
`unify`. Le **Compte utilisateur** applicatif stocke uniquement le sujet Keycloak `sub` comme clé
de liaison stable.

## Conventions de nommage

- **Langage** : identifiants SQL en anglais (`snake_case`), vocabulaire métier aligné sur `GLOSSARY.md`
  (ex. Personne → `person`, Compte utilisateur → `user_account`, Profil → `profile`).
- **Tables** : pluriel, `snake_case` (ex. `persons`, `user_accounts`).
- **Colonnes** : singulier, `snake_case` ; clé primaire `id` ; clés étrangères `<entité>_id` ;
  horodatages suffixés `_at` (`created_at`, `updated_at`).
- **Contraintes et index** : préfixes `pk_`, `fk_`, `uq_`, `ck_`, `ix_` suivis du nom de table.
- **Clés primaires** : `uuid` généré par `gen_random_uuid()` (extension `pgcrypto` activée par la
  baseline) pour les entités métier, afin de ne pas exposer d'identifiants séquentiels.
- **Énumérations** : `varchar` + contrainte `CHECK` (ou table de référence) plutôt que types enum
  PostgreSQL, pour faciliter les évolutions.
- **Rôles PostgreSQL** : le rôle de migration/propriétaire (`POSTGRES_USER`, superutilisateur en
  développement) applique les migrations Flyway ; l'application se connecte avec le rôle
  **`unify_app`** (non superutilisateur, créé avec `LOGIN` par `infra/postgres/init/02-app-role.sh`
  et mot de passe `APP_DB_PASSWORD`). Le rôle applicatif dispose du DML complet sur les tables
  métier, mais seulement de `SELECT` et `INSERT` sur `audit_logs` et `permission_matrix_changes`
  (ni `UPDATE`, ni `DELETE`, ni `TRUNCATE`) — ADR 0030.
- **Journal d'audit** : table append-only — le rôle applicatif ne dispose ni de `UPDATE` ni de `DELETE`
  (ADR 0030, migration `V5`). L'historique des modifications de la matrice est également en ajout
  seul pour le rôle applicatif (migration `V7`).
- **Données de démonstration** : uniquement fictives (domaine réservé `example.test`), chargées au
  démarrage par le backend sous les profils `dev`/`test` uniquement (jamais en production) et de
  façon idempotente et rejouable (ticket 19) ; aucune donnée réelle dans le dépôt.

## Table `persons`

Identité civile unique suivie par l'association (ADR 0001, ADR 0022). La table ne porte **aucune
qualité** (pas de booléen Adhérent / Élève / Intervenant / Responsable légal) : les qualités
découlent des relations métier (Adhésion, Inscription, Rattachement…). Une Personne existe
indépendamment d'un **Compte utilisateur** (ticket 05).

| Colonne       | Type           | Contraintes                              | Rôle |
| ------------- | -------------- | ---------------------------------------- | ---- |
| `id`          | `uuid`         | `pk_persons`, défaut `gen_random_uuid()` | Identifiant stable de la Personne |
| `last_name`   | `varchar(200)` | `not null`, `ck_persons_last_name_not_blank` | Nom de famille (espaces de début/fin retirés) |
| `first_name`  | `varchar(200)` | `not null`, `ck_persons_first_name_not_blank` | Prénom (espaces de début/fin retirés) |
| `birth_date`  | `date`         | `not null`                               | Date de naissance (au plus la date du jour) |
| `email`       | `varchar(320)` | `not null`, `uq_persons_email`, `ck_persons_email_normalized` | E-mail normalisé en minuscules, unique sans distinction de casse |
| `phone`       | `varchar(40)`  | nullable                                 | Téléphone facultatif ; vide stocké comme `null` ; 8 à 15 chiffres, indicatif `+` optionnel, séparateurs espace/point/tiret/parenthèses |
| `anonymized`  | `boolean`      | `not null`, défaut `false`               | Marqueur d'anonymisation persistante ; `true` interdit toute modification ultérieure |
| `created_at`  | `timestamptz`  | `not null`, défaut `now()`               | Date/heure de création (UTC) |

Index : `ix_persons_last_name_first_name` sur `(last_name, first_name)` pour le tri par défaut des
listes paginées.

**Anonymisation RGPD** (ticket 11, ADR 0027) : sur demande, l'identité civile et les coordonnées
sont remplacées de façon irréversible par des valeurs neutres (`Anonymisé`, date de naissance
`1900-01-01`, téléphone `NULL`, e-mail aléatoire unique `anonyme-<uuid>@anonyme.invalid`) et la
colonne `anonymized` passe à `true` ; seule la clé `id` est conservée pour les rattachements et la
corrélation avec le journal d'audit (`PERSON_ANONYMIZED`, référence pseudonymisée HMAC-SHA256). Si
un Compte utilisateur est rattaché, l'identité personnelle du compte dans Keycloak (nom
d'utilisateur, e-mail, nom, prénom) est remplacée par les mêmes valeurs anonymes. Aucune valeur
d'origine n'est conservée. La migration `V15` reprend les Personnes déjà anonymisées en
reconnaissant ces valeurs neutres.

**Modification self-service** (ticket 01) : les champs `last_name`, `first_name`, `birth_date` et
`phone` peuvent être modifiés par la Personne elle-même via `PUT /api/v1/me/person`, sans jamais
toucher à l'e-mail ; `birth_date` est obligatoire (au plus la date du jour, sans borne d'ancienneté)
et une Personne dont `anonymized` vaut `true` est refusée (`409 PERSON_ANONYMIZED`). Une
modification effective écrit une entrée `PERSON_UPDATED` dans `audit_logs` avec les seuls noms des
champs modifiés (`details.fields`).

**Modification par l'Administrateur** (ticket 02) : les mêmes champs `last_name`, `first_name`,
`birth_date` et `phone` peuvent être modifiés via `PUT /api/v1/persons/{id}` par un détenteur de la
permission `person/person/UPDATE` (attribuée par défaut au seul Profil `ADMINISTRATEUR`, migration
`V16`). L'e-mail, l'identifiant et l'éventuel Compte utilisateur avec ses Profils ne sont jamais
modifiés ; une Personne anonymisée est refusée (`409 PERSON_ANONYMIZED`) ; une modification
effective écrit `PERSON_UPDATED` dans la même transaction (`details.fields`), un no-op ne produit ni
écriture ni audit.

**Changement d'e-mail par l'Administrateur** (ticket 04) : `PUT /api/v1/persons/{id}/email`
(`{email, language?}`) et `DELETE /api/v1/persons/{id}/email` exigent la permission existante
`person/person/UPDATE` (aucune nouvelle permission). Pour une **Personne** avec **Compte
utilisateur** (actif, désactivé ou invitation en attente), `PUT` crée ou remplace une demande dans
`email_change_requests` (`channel=ADMINISTRATION`, `requested_by` = sujet administrateur) et
renvoie `202` (`pendingEmail`, `pendingEmailExpiresAt`), ou `204` sans écriture si l'adresse égale
l'adresse actuelle ; `DELETE` annule la demande (`204` idempotent). Pour une **Personne** sans
**Compte utilisateur**, `PUT` met directement à jour `persons.email` (`200` avec la fiche
actualisée, ou `200` sans changement si identique) sans ligne dans `email_change_requests`, sans
jeton ni job, et écrit `PERSON_UPDATED` (`details.fields=email`, acteur administrateur) dans la
même transaction ; `DELETE` est un no-op `204`. `GET /api/v1/persons/{id}` et la fiche renvoyée par
`PUT /api/v1/persons/{id}` exposent `pendingEmail` et `pendingEmailExpiresAt` (nullables).

## Table `email_change_requests`

**Demandes de changement d'e-mail en attente de vérification** (ADR 0040, tickets 02 et 04) : état
interne d'une **Personne** (aucun terme du glossaire), avec **au plus une demande par Personne** et
une adresse cible normalisée unique parmi les demandes en attente. Tant que la demande n'est pas
confirmée, `persons.email` et l'identité de connexion Keycloak restent inchangés ; l'ancienne
adresse reçoit une notification informative et la nouvelle un lien de vérification à usage unique.
La table porte les demandes différées des deux canaux : `SELF_SERVICE` (`PUT /api/v1/me/email`,
jeton valide et Compte utilisateur actif suffisent, aucune permission matricielle) et
`ADMINISTRATION` (`PUT /api/v1/persons/{id}/email`, permission existante `person/person/UPDATE`).
Une **Personne** sans **Compte utilisateur** n'utilise pas cette table : son e-mail est mis à jour
directement par l'administration sans vérification. Aucune nouvelle **Permission** n'est déclarée
pour ce flux (et aucune n'est ajoutée à `profile_permissions`).

| Colonne        | Type           | Contraintes                                              | Rôle |
| -------------- | -------------- | -------------------------------------------------------- | ---- |
| `id`           | `uuid`         | `pk_email_change_requests`, défaut `gen_random_uuid()`   | Identifiant de la demande (nouveau à chaque remplacement) |
| `person_id`    | `uuid`         | `not null`, `fk_email_change_requests_person` (`ON DELETE CASCADE`), `uq_email_change_requests_person_id` | Personne cible (au plus une demande en attente par Personne) |
| `new_email`    | `varchar(320)` | `not null`, `uq_email_change_requests_new_email`, `ck_email_change_requests_new_email_normalized` | Nouvelle adresse normalisée (minuscules, espaces retirés), unique parmi les demandes |
| `language`     | `varchar(5)`   | `not null`, `ck_email_change_requests_language` (`fr`, `ar`, `en`) | Langue des e-mails techniques (`fr` par défaut, `ar` RTL ou `en`) |
| `requested_by` | `varchar(255)` | `not null`, `ck_email_change_requests_requested_by_not_blank` | Sujet Keycloak demandeur d'origine (acteur de l'audit de la demande) |
| `channel`      | `varchar(20)`  | `not null`, `ck_email_change_requests_channel` (`SELF_SERVICE`, `ADMINISTRATION`) | Canal à l'origine de la demande |
| `token_hash`   | `char(64)`     | nullable, `ck_email_change_requests_token_hash_format` (`^[0-9a-f]{64}$`) | Empreinte SHA-256 du jeton généré par le worker ; jamais le jeton en clair |
| `created_at`   | `timestamptz`  | `not null`                                               | Date/heure de création de la demande (UTC) |
| `expires_at`   | `timestamptz`  | `not null`, `ck_email_change_requests_expires_after_created` (`expires_at > created_at`) | Échéance = création + 24 h |

Index : `ix_email_change_requests_token_hash` (résolution future d'un jeton fourni par empreinte
SHA-256), `ix_email_change_requests_expires_at` (purge par expiration).

**Cycle de vie** :
- **Création / remplacement** (`PUT /api/v1/me/email` en self-service, `PUT
  /api/v1/persons/{id}/email` avec `channel=ADMINISTRATION` pour une Personne avec Compte
  utilisateur) : une nouvelle demande valide remplace toute demande en attente de la même Personne
  (nouvel `id`, ancienne ligne supprimée donc ancien jeton invalidé, `expires_at` recalculée à
  24 h) et publie dans la même transaction deux jobs outbox `EMAIL_CHANGE_VERIFICATION` et
  `EMAIL_CHANGE_NOTIFICATION` dont la charge utile `payload` ne contient que `{requestId}` (ni
  adresse e-mail, ni jeton) et dont la clé d'idempotence est liée à cet identifiant. L'audit
  `PERSON_EMAIL_CHANGE_REQUESTED` (`details.channel`, acteur = sujet demandeur — la Personne
  elle-même ou l'administrateur) n'est écrit que lors de la création ou d'un changement d'adresse
  cible (pas pour un renvoi vers la même adresse) ; aucun e-mail n'apparaît dans les détails. Une
  adresse égale à l'adresse actuelle est un no-op `204` sans écriture ni audit.
- **Annulation** (`DELETE /api/v1/me/email` en self-service, `DELETE /api/v1/persons/{id}/email` par
  l'administration) : suppression de la ligne (`204` idempotent) et audit
  `PERSON_EMAIL_CHANGE_CANCELLED` (`details.channel`, acteur = sujet authentifié) seulement si une
  demande existait. Sans Compte utilisateur, la suppression par l'administration est un no-op
  `204` sans audit.
- **Cas direct sans Compte utilisateur** (`PUT /api/v1/persons/{id}/email`) : aucune ligne dans
  `email_change_requests`, aucun jeton ni job ; `persons.email` est mis à jour directement après
  contrôle d'unicité (autre Personne, demande en attente ou utilisateur Keycloak) et audit
  `PERSON_UPDATED` (`details.fields=email`, acteur administrateur) dans la même transaction. Une
  adresse identique renvoie `200` sans écriture ni audit ; une Personne anonymisée est refusée
  (`409 PERSON_ANONYMIZED`) ; une indisponibilité Keycloak renvoie `503
  IDENTITY_PROVIDER_UNAVAILABLE` sans écriture.
- **Confirmation publique** (`POST /api/v1/email-changes/confirm`, sans authentification) : la
  demande est résolue par l'empreinte SHA-256 du jeton (`token_hash`, verrou `FOR UPDATE`) puis
  supprimée dans la même transaction que la mise à jour de `persons.email` (`PERSON_UPDATED`,
  `details.fields=email`, acteur = `requested_by`, aucune valeur d'adresse) ; avant l'écriture, la
  Personne est vérifiée non anonymisée, l'adresse disponible et Keycloak synchronisé (`email`,
  `username`, `emailVerified=true`, révocation des sessions, renvoi de l'activation si l'invitation
  est `PENDING`). Un échec Keycloak (`503 IDENTITY_PROVIDER_UNAVAILABLE`) ne modifie rien et laisse
  la demande et son `token_hash` intacts ; un jeton inconnu, expiré ou déjà consommé renvoie `400
  INVALID_EMAIL_CHANGE_TOKEN` sans écriture ni audit. Un jeton absent ou dépassant 512 caractères
  renvoie `400 VALIDATION_ERROR` (`REQUIRED`/`TOO_LONG`).
- **Envoi par le worker** : le job de vérification relit la demande, l'ignore si elle a été
  supprimée, remplacée ou est expirée, génère un jeton aléatoire fort (256 bits), enregistre
  `token_hash` (SHA-256) puis envoie à `new_email` un lien vers `/confirmer-email?token=...` dans
  la langue demandée ; en cas de reprise, un nouveau jeton remplace l'empreinte précédente. Le job
  de notification envoie à `persons.email` (ancienne adresse) un message informatif sans lien ni
  jeton. Les jobs sont repris jusqu'à `max_attempts`.
- **Expiration et purge** : au-delà de `expires_at`, la demande n'est plus exposée (`GET /api/v1/me`
  renvoie `pendingEmail: null`) et ses jobs sont ignorés. Elle est supprimée par purge opportuniste
  (création/annulation/confirmation/worker) et par le traitement périodique `PURGE_RETENTION` du
  worker (`expires_at <= now`), afin que l'adresse en attente ne soit pas conservée au-delà de sa
  durée de vie.
- **Anonymisation RGPD** d'une **Personne** : sa demande en attente est supprimée dans la même
  transaction (`AnonymizePersonUseCase`), invalidant tout jeton éventuel.
- **Suppression du Compte utilisateur** : la suppression définitive du compte supprime sa demande
  en attente (aucune confirmation n'est possible sans compte) ; une mise à jour directe de l'e-mail
  sans **Compte utilisateur** supprime également toute demande résiduelle et purge les demandes
  expirées avant le contrôle d'unicité.

## Table `profiles`

**Profils** applicatifs stockés en base (ADR 0043, migration `V20`) : les cinq **Profils intégrés**
(`ADMINISTRATEUR`, `PERSONNEL_ADMINISTRATIF`, `INTERVENANT`, `ELEVE_ADHERENT`,
`PARENT_RESPONSABLE_LEGAL`, codes réservés et indestructibles) et les futurs **Profils
personnalisés**. Les noms sont obligatoires dans les trois langues et uniques par langue
(comparaison insensible à la casse et aux espaces de début et de fin) ; les descriptions sont
facultatives (500 caractères maximum) ; la couleur appartient aux six variantes de badge du design
system ; la règle MFA est portée par le Profil (vraie pour `ADMINISTRATEUR` et
`PERSONNEL_ADMINISTRATIF`, fausse pour les trois autres).

| Colonne          | Type           | Contraintes                                                              | Rôle |
| ---------------- | -------------- | ------------------------------------------------------------------------ | ---- |
| `code`           | `varchar(50)`  | `pk_profiles`, `ck_profiles_code_format` (`A-Z0-9_`)                     | Code technique immuable ; clé primaire |
| `name_fr`        | `varchar(80)`  | `not null`, `ck_profiles_name_fr_not_blank`, index unique `uq_profiles_name_fr_norm` sur `lower(btrim(name_fr))` | Nom français obligatoire |
| `name_ar`        | `varchar(80)`  | `not null`, `ck_profiles_name_ar_not_blank`, index unique `uq_profiles_name_ar_norm` sur `lower(btrim(name_ar))` | Nom arabe obligatoire |
| `name_en`        | `varchar(80)`  | `not null`, `ck_profiles_name_en_not_blank`, index unique `uq_profiles_name_en_norm` sur `lower(btrim(name_en))` | Nom anglais obligatoire |
| `description_fr` | `varchar(500)` | nullable, `ck_profiles_description_fr_not_blank`                          | Description française facultative (`NULL` si absente) |
| `description_ar` | `varchar(500)` | nullable, `ck_profiles_description_ar_not_blank`                          | Description arabe facultative (`NULL` si absente) |
| `description_en` | `varchar(500)` | nullable, `ck_profiles_description_en_not_blank`                          | Description anglaise facultative (`NULL` si absente) |
| `color`          | `varchar(20)`  | `not null`, défaut `neutral`, `ck_profiles_color` (`neutral`, `primary`, `info`, `success`, `warning`, `danger`) | Variante de badge du design system |
| `mfa_required`   | `boolean`      | `not null`, défaut `true`                                                | MFA obligatoire pour les Comptes portant ce Profil |
| `created_at`     | `timestamptz`  | `not null`, défaut `now()`                                               | Date/heure de création (UTC), ordre des Profils personnalisés |

Les cinq Profils intégrés sont seedés par `V20` avec leurs libellés FR/AR/EN, leurs couleurs et leur
règle MFA ; `builtIn` et `immutable` (vrai seul pour `ADMINISTRATEUR`) sont dérivés de leur code dans
le domaine. Le rôle applicatif `unify_app` dispose du DML sur `profiles`.

## Table `user_accounts`

**Compte utilisateur** (ADR 0021, ADR 0022) : rattaché à une **Personne** (au plus un compte par
Personne) et lié au sujet Keycloak `sub`. Aucune qualité n'est stockée sur la Personne ; le compte
porte ses Profils et son état.

| Colonne             | Type           | Contraintes                                              | Rôle |
| ------------------- | -------------- | -------------------------------------------------------- | ---- |
| `id`                | `uuid`         | `pk_user_accounts`, défaut `gen_random_uuid()`           | Identifiant stable du Compte utilisateur |
| `person_id`         | `uuid`         | `not null`, `fk_user_accounts_person`, `uq_user_accounts_person_id` | Personne rattachée (au plus un compte par Personne) |
| `subject`           | `varchar(255)` | `not null`, `uq_user_accounts_subject`, `ck_user_accounts_subject_not_blank` | Sujet Keycloak `sub` (clé de liaison stable, espaces de début/fin retirés) |
| `status`            | `varchar(20)`  | `not null`, `ck_user_accounts_status` (`ACTIVE`, `DISABLED`) | État du compte : actif ou désactivé |
| `invitation_status` | `varchar(20)`  | `not null`, `ck_user_accounts_invitation_status` (`PENDING`, `ACCEPTED`) | Invitation en attente ou acceptée (acceptée à la première connexion authentifiée de l'invité) |
| `created_at`        | `timestamptz`  | `not null`, défaut `now()`                               | Date/heure de création (UTC) |

**Invitation** (ADR 0021, ADR 0034, ticket 09) : le Compte utilisateur est créé `ACTIVE` avec une
invitation `PENDING` par l'Administrateur ; l'utilisateur Keycloak correspondant est créé sans mot
de passe et reçoit un e-mail d'action à usage unique et à durée limitée (définir le mot de passe,
vérifier l'e-mail). Les invitations envoyées, renvoyées et acceptées sont tracées dans
`audit_logs` (`ACCOUNT_CREATED`, `INVITATION_SENT`, `INVITATION_RESENT`,
`INVITATION_ACCEPTED`).

**Cycle de vie** (ticket 10) : la désactivation (`status = 'DISABLED'`) est appliquée dans
Keycloak (utilisateur désactivé, sessions révoquées) puis dans `user_accounts` ; la réactivation
rétablit `status = 'ACTIVE'` dans Keycloak puis en base. La révocation des sessions actives passe
par l'API Admin Keycloak sans modifier la ligne du compte. Ces actions, ainsi que l'attribution et
le retrait des Profils, sont tracées dans `audit_logs` (`ACCOUNT_PROFILES_CHANGED`,
`ACCOUNT_DISABLED`, `ACCOUNT_REACTIVATED`, `ACCOUNT_SESSIONS_REVOKED`).

**Suppression RGPD** (ticket 11) : l'utilisateur Keycloak est d'abord supprimé via l'API Admin puis
la ligne `user_accounts` (et ses Profils par `ON DELETE CASCADE`) est supprimée ; l'action est tracée
dans `audit_logs` (`ACCOUNT_DELETED`). La Personne et le journal d'audit (référence pseudonymisée) ne
sont pas supprimés.

## Table `user_account_profiles`

**Profils** cumulables d'un Compte utilisateur (ADR 0021, ADR 0043) : un compte porte des codes
de Profils existants du catalogue `profiles` (les cinq Profils intégrés et les Profils
personnalisés). Le Profil `ELEVE_ADHERENT` (self-service) est toujours attribué par le domaine et
jamais retirable ; un compte portant `PARENT_RESPONSABLE_LEGAL` porte donc toujours aussi
`ELEVE_ADHERENT`.

| Colonne           | Type          | Contraintes                                             | Rôle |
| ----------------- | ------------- | ------------------------------------------------------- | ---- |
| `user_account_id` | `uuid`        | `not null`, `fk_user_account_profiles_account` (`ON DELETE CASCADE`), `pk_user_account_profiles` | Compte utilisateur |
| `profile`         | `varchar(50)` | `not null`, `fk_user_account_profiles_profile` (`REFERENCES profiles(code) ON DELETE RESTRICT`), `pk_user_account_profiles` | Code du Profil applicatif (suppression d'un Profil porté refusée) |

Le Profil self-service `ELEVE_ADHERENT` est toujours présent et ne peut jamais être retiré ; les
changements de Profils sont tracés dans `audit_logs` (`ACCOUNT_PROFILES_CHANGED`, avec le Profil
concerné, le sens `ASSIGNED`/`REMOVED` et les Profils avant/après).

## Table `profile_permissions`

Matrice **Profil → permissions** (ADR 0021), stockée en base et seedée par la migration `V4`. Le
catalogue des permissions est déclaré dans le code de chaque module (`IdentityPermissions`,
`PersonPermissions`) ; un test d'intégration vérifie que le seed correspond exactement au catalogue
et qu'aucune permission fantôme n'existe.

| Colonne   | Type           | Contraintes                                                | Rôle |
| --------- | -------------- | ---------------------------------------------------------- | ---- |
| `profile` | `varchar(50)`  | `not null`, `fk_profile_permissions_profile` (`REFERENCES profiles(code) ON DELETE CASCADE`), `pk_profile_permissions` | Code du Profil bénéficiaire (permissions supprimées en cascade avec un Profil personnalisé) |
| `module`  | `varchar(100)` | `not null`, `ck_profile_permissions_module_not_blank`, `pk_profile_permissions` | Module déclarant la permission (`identity`, `person`) |
| `feature` | `varchar(100)` | `not null`, `ck_profile_permissions_feature_not_blank`, `pk_profile_permissions` | Fonctionnalité du module (`account`, `profile`, `audit`, `permission-matrix`, `person`) |
| `action`  | `varchar(20)`  | `not null`, `ck_profile_permissions_action` (`READ`, `CREATE`, `UPDATE`, `DELETE`, `VALIDATE`, `EXPORT`), `pk_profile_permissions` | Action permise |

Le seul Profil `ADMINISTRATEUR` détient, après `V20`, `identity/account/{READ,CREATE,UPDATE,DELETE}`,
`identity/profile/{READ,CREATE,UPDATE,DELETE}`, `identity/audit/READ`,
`identity/permission-matrix/{READ,UPDATE}` et `person/person/{READ,CREATE,UPDATE,DELETE}` ; aucun
autre Profil ne détient de permission initialement. Le changement d'e-mail self-service n'ajoute
aucune permission (un jeton valide et un Compte utilisateur actif suffisent). Les permissions du
module `identity` (y compris `identity/profile/*`) sont protégées : elles ne peuvent pas être
retirées de la matrice via l'API, mais peuvent être accordées à un autre Profil.

## Table `audit_logs`

Journal d'audit append-only à chaîne de hachage (ADR 0027, ADR 0030, ticket 07). Chaque entrée
représente une action sensible (amorçage du premier Administrateur, refus d'accès significatif…),
sans clé étrangère vers `persons` afin de rester lisible après purge RGPD : la Personne est
référencée par un **identifiant pseudonymisé** (HMAC-SHA256 de son `id` avec la clé secrète
`UNIFY_AUDIT_PSEUDONYM_KEY`). L'entrée contient le hachage SHA-256 de l'entrée précédente et le
sien, ce qui rend toute modification détectable par la commande de vérification. Le rôle
applicatif `unify_app` ne dispose que de `SELECT` et `INSERT`.

| Colonne            | Type           | Contraintes                                              | Rôle |
| ------------------ | -------------- | -------------------------------------------------------- | ---- |
| `id`               | `uuid`         | `pk_audit_logs`, défaut `gen_random_uuid()`               | Identifiant stable de l'entrée |
| `sequence`         | `bigint`       | `not null`, `uq_audit_logs_sequence`, `GENERATED ALWAYS AS IDENTITY` | Ordre strictement croissant dans la chaîne |
| `occurred_at`      | `timestamptz`  | `not null`                                               | Date/heure de l'événement (UTC, microseconde) |
| `actor`            | `varchar(320)` | `not null`, `ck_audit_logs_actor_not_blank`               | Acteur : sujet Keycloak `sub`, `system`, `anonymous` ou `keycloak` |
| `event_type`       | `varchar(64)`  | `not null`, `ck_audit_logs_event_type` (`FIRST_ADMINISTRATOR_BOOTSTRAPPED`, `ACCESS_DENIED`, `PERMISSION_MATRIX_UPDATED`, `INVITATION_SENT`, `INVITATION_RESENT`, `INVITATION_ACCEPTED`, `ACCOUNT_CREATED`, `ACCOUNT_PROFILES_CHANGED`, `ACCOUNT_DISABLED`, `ACCOUNT_REACTIVATED`, `ACCOUNT_SESSIONS_REVOKED`, `ACCOUNT_DELETED`, `PERSON_ANONYMIZED`, `PERSON_UPDATED`, `PERSON_EMAIL_CHANGE_REQUESTED`, `PERSON_EMAIL_CHANGE_CANCELLED`, `LOGIN_SUCCEEDED`, `LOGIN_FAILED`, `MFA_ENABLED`, `MFA_DISABLED`, `RECOVERY_CODE_USED`, `PASSWORD_RESET`, `PROFILE_CREATED`, `PROFILE_UPDATED`, `PROFILE_DELETED`) | Type d'événement d'audit (dont `PERSON_UPDATED` : modification d'une Personne, self-service ou administration, détails limités aux noms des champs modifiés ; `PERSON_EMAIL_CHANGE_REQUESTED` / `PERSON_EMAIL_CHANGE_CANCELLED` : demande/annulation de changement d'e-mail (canaux `SELF_SERVICE` et `ADMINISTRATION`), détails `{channel}` sans aucune valeur d'adresse ; `PROFILE_CREATED` / `PROFILE_UPDATED` / `PROFILE_DELETED` : mutations de Profils, détails `{profile}` et, pour une mise à jour, les champs modifiés) |
| `person_pseudonym` | `varchar(64)`  | nullable                                                 | Identifiant pseudonymisé de la Personne référencée (hexadécimal HMAC-SHA256) |
| `correlation_id`   | `varchar(64)`  | `not null`, `ck_audit_logs_correlation_not_blank`         | Corrélation : `trace_id` OpenTelemetry ou identifiant généré |
| `details`          | `jsonb`        | `not null`, défaut `'{}'`                                | Détails structurés (motif du refus, permission manquante, `profiles` d'une invitation…) |
| `previous_hash`    | `char(64)`     | nullable, `ck_audit_logs_previous_hash_format`            | Hachage de l'entrée précédente (`NULL` pour la première) |
| `entry_hash`       | `char(64)`     | `not null`, `ck_audit_logs_entry_hash_format`             | Hachage SHA-256 canonique de l'entrée (champs + `previous_hash`) |

Index : `ix_audit_logs_occurred_at` (filtre par période), `ix_audit_logs_event_type` (filtre par type),
`ix_audit_logs_person_pseudonym` (filtre par Personne), `ix_audit_logs_person_event_type` (historique des connexions par Personne).

Limite connue de la chaîne de hachage sans ancre externe : toute modification du contenu ou
suppression d'une entrée intermédiaire est détectée, mais la suppression des dernières entrées
(troncature de la queue) n'est pas détectable par la seule vérification locale.

## Table `permission_matrix_changes`

Historique des modifications de la matrice **Profil → permissions** (ADR 0021, ticket 08). Chaque
attribution ou retrait d'une permission à un Profil y est consigné avec l'état avant/après, l'auteur
(sujet Keycloak et identifiant pseudonymisé de la Personne, jamais l'UUID brut) et la date. La
modification est tracée dans la même transaction dans `audit_logs` (`PERMISSION_MATRIX_UPDATED`).
Le rôle applicatif `unify_app` ne dispose que de `SELECT` et `INSERT` sur cette table (historique en
ajout seul).

| Colonne            | Type           | Contraintes                                              | Rôle |
| ------------------ | -------------- | -------------------------------------------------------- | ---- |
| `id`               | `uuid`         | `pk_permission_matrix_changes`, défaut `gen_random_uuid()` | Identifiant stable de l'entrée |
| `sequence`         | `bigint`       | `not null`, `uq_permission_matrix_changes_sequence`, `GENERATED ALWAYS AS IDENTITY` | Ordre strictement croissant des modifications |
| `occurred_at`      | `timestamptz`  | `not null`                                               | Date/heure de la modification (UTC, microseconde) |
| `actor`            | `varchar(320)` | `not null`, `ck_permission_matrix_changes_actor_not_blank` | Sujet Keycloak de l'auteur |
| `person_pseudonym` | `varchar(64)`  | `not null`, `ck_permission_matrix_changes_pseudonym_not_blank` | Identifiant pseudonymisé HMAC-SHA256 de la Personne auteur |
| `profile`          | `varchar(50)`  | `not null`, sans clé étrangère                           | Code du Profil concerné (conservé dans l'historique après suppression d'un Profil personnalisé) |
| `module`           | `varchar(100)` | `not null`, `ck_permission_matrix_changes_module_not_blank` | Module de la permission |
| `feature`          | `varchar(100)` | `not null`, `ck_permission_matrix_changes_feature_not_blank` | Fonctionnalité de la permission |
| `action`           | `varchar(20)`  | `not null`, `ck_permission_matrix_changes_action` (`READ`, `CREATE`, `UPDATE`, `DELETE`, `VALIDATE`, `EXPORT`) | Action de la permission |
| `granted_before`   | `boolean`      | `not null`, `ck_permission_matrix_changes_state_changed` | État avant la modification |
| `granted_after`    | `boolean`      | `not null`, `ck_permission_matrix_changes_state_changed` | État après la modification (`granted_before <> granted_after`) |

Index : `ix_permission_matrix_changes_occurred_at` (consultation chronologique),
`ix_permission_matrix_changes_profile` (filtre par Profil).

## Table `session_revocations`

Révocation à distance des sessions actives d'un Compte utilisateur (ADR 0034, ticket 20). À chaque
révocation explicite par l'Administrateur (`POST /api/v1/persons/{personId}/account/sessions/revoke`),
l'instant de révocation est enregistré pour le sujet Keycloak `subject` ; le filtre de sécurité de
l'API refuse en `401` tout jeton d'accès porteur de ce sujet émis avant ou à cet instant
(`iat <= revoked_at`), complétant la révocation des sessions et jetons de rafraîchissement opérée
dans Keycloak.

| Colonne      | Type           | Contraintes                            | Rôle |
| ------------ | -------------- | -------------------------------------- | ---- |
| `subject`    | `varchar(255)` | `not null`, `pk_session_revocations`   | Sujet Keycloak `sub` du Compte utilisateur révoqué |
| `revoked_at` | `timestamptz`  | `not null`                             | Instant de la dernière révocation (UTC) ; mis à jour lors d'une nouvelle révocation |

## Table `jobs`

Outbox transactionnelle et file de jobs du worker Spring Boot séparé (ADR 0019, ADR 0036, ticket
13). L'adaptateur outbox insère l'événement de domaine dans la même transaction que l'écriture
métier ; l'unicité de `(type, idempotency_key)` protège contre les doublons. Le worker revendique
les jobs dus avec `FOR UPDATE SKIP LOCKED`, incrémente `attempts`, pose `lock_expires_at` puis marque
le job `SUCCEEDED` ou, en cas d'erreur, le remet `PENDING` avec une reprise différée jusqu'à
`max_attempts`, au-delà duquel il passe `FAILED` avec `last_error`. Les transitions sont
conditionnées à `status = 'RUNNING'` et au nombre de `attempts` revendiqué : un worker dont le verrou
a expiré ne peut pas écraser l'état d'une tentative plus récente.

| Colonne            | Type           | Contraintes                                              | Rôle |
| ------------------ | -------------- | -------------------------------------------------------- | ---- |
| `id`               | `uuid`         | `pk_jobs`, défaut `gen_random_uuid()`                    | Identifiant du job |
| `type`             | `varchar(100)` | `not null`, `ck_jobs_type_not_blank`                     | Type de job ou d'événement (`PURGE_RETENTION`, `VERIFY_AUDIT_CHAIN`, `EMAIL_CHANGE_VERIFICATION`, `EMAIL_CHANGE_NOTIFICATION`, …) |
| `idempotency_key`  | `varchar(255)` | `not null`, `ck_jobs_idempotency_key_not_blank`, `uq_jobs_type_idempotency_key` | Clé d'idempotence anti-doublon (pour les jobs de changement d'e-mail : identifiant de la demande) |
| `payload`          | `jsonb`        | `not null`, défaut `'{}'`                                | Charge utile de l'événement (pour le changement d'e-mail : `{requestId}` uniquement, jamais d'adresse e-mail ni de jeton) |
| `status`           | `varchar(20)`  | `not null`, `ck_jobs_status` (`PENDING`, `RUNNING`, `SUCCEEDED`, `FAILED`) | Statut courant du job |
| `attempts`         | `integer`      | `not null`, défaut `0`, `ck_jobs_attempts`               | Tentatives déjà effectuées |
| `max_attempts`     | `integer`      | `not null`, défaut `5`, `ck_jobs_max_attempts`           | Limite de tentatives |
| `scheduled_at`     | `timestamptz`  | `not null`, défaut `now()`                               | Date de prochaine exécution (ou de reprise) |
| `lock_expires_at`  | `timestamptz`  | nullable                                                 | Expiration du verrou d'exécution d'un job `RUNNING` |
| `created_at`       | `timestamptz`  | `not null`, défaut `now()`                               | Date d'insertion dans l'outbox |
| `updated_at`       | `timestamptz`  | `not null`, défaut `now()`                               | Date de dernière transition |
| `completed_at`     | `timestamptz`  | nullable                                                 | Date de succès ou d'échec définitif |
| `last_error`       | `text`         | nullable                                                 | Dernier message d'erreur |

Index : `ix_jobs_status_scheduled_at` (jobs dus), `ix_jobs_type`.

## Tables `connection_history` et `technical_logs`

Tables soumises à la **rétention de 6 mois** (ADR 0027, ticket 13). Le traitement périodique
`PURGE_RETENTION` du worker supprime atomiquement les lignes dont `occurred_at` est strictement
antérieur à six mois et conserve les données récentes ; il supprime aussi les demandes de
changement d'e-mail expirées (`email_change_requests.expires_at <= now`, durée de vie 24 h) pour ne
pas conserver l'adresse en attente au-delà de son échéance (ADR 0040). Leur alimentation relève du
flux d'événements d'authentification (ticket 12, historique des connexions) et de la journalisation
technique persistée ; le job de purge ne fait que retirer les lignes expirées.

### Table `connection_history`

| Colonne            | Type           | Contraintes                                              | Rôle |
| ------------------ | -------------- | -------------------------------------------------------- | ---- |
| `id`               | `uuid`         | `pk_connection_history`, défaut `gen_random_uuid()`       | Identifiant de la connexion |
| `occurred_at`      | `timestamptz`  | `not null`                                               | Date/heure de l'événement de connexion (UTC) |
| `actor`            | `varchar(320)` | `not null`, `ck_connection_history_actor_not_blank`      | Acteur (sujet Keycloak `sub`, `system` ou `anonymous`) |
| `event_type`       | `varchar(64)`  | `not null`, `ck_connection_history_event_type_not_blank` | Type d'événement d'authentification |
| `person_pseudonym` | `varchar(64)`  | nullable                                                 | Identifiant pseudonymisé de la Personne |
| `correlation_id`   | `varchar(64)`  | `not null`, `ck_connection_history_correlation_not_blank` | Corrélation de la requête/trace |
| `details`          | `jsonb`        | `not null`, défaut `'{}'`                                | Détails structurés |

Index : `ix_connection_history_occurred_at`, `ix_connection_history_person_pseudonym`.

### Table `technical_logs`

| Colonne       | Type           | Contraintes                                  | Rôle |
| ------------- | -------------- | -------------------------------------------- | ---- |
| `id`          | `uuid`         | `pk_technical_logs`, défaut `gen_random_uuid()` | Identifiant du journal |
| `occurred_at` | `timestamptz`  | `not null`                                   | Date/heure de l'entrée (UTC) |
| `level`       | `varchar(16)`  | `not null`, `ck_technical_logs_level` (`TRACE`, `DEBUG`, `INFO`, `WARN`, `ERROR`) | Niveau de gravité |
| `logger`      | `varchar(255)` | `not null`, `ck_technical_logs_logger_not_blank` | Nom du journaliseur |
| `message`     | `text`         | `not null`, `ck_technical_logs_message_not_blank` | Message technique |
| `trace_id`    | `varchar(64)`  | nullable                                     | Identifiant de trace OpenTelemetry |
| `details`     | `jsonb`        | `not null`, défaut `'{}'`                    | Détails structurés complémentaires |

Index : `ix_technical_logs_occurred_at`.

## Données par domaine (à venir)

| Domaine                        | Tables prévues                                         | Ticket |
| ------------------------------ | ------------------------------------------------------ | ------ |
| Audit et traçabilité           | Événements d'authentification Keycloak (journal d'audit) | 12    |

Le détail de chaque table (colonnes, contraintes, index) sera ajouté dans ce document au fil des
migrations correspondantes.
