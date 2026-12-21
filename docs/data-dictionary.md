# Dictionnaire de données

> État au ticket 04 (Personne minimale). Les autres tables métier (Compte utilisateur, Profils,
> matrice de permissions, journal d'audit, outbox, jobs…) sont ajoutées par les tickets suivants,
> chacune dans sa propre migration Flyway, et seront documentées ici.

## SGBD et schéma

- **SGBD** : PostgreSQL 17 (image `postgres:17-alpine` en développement).
- **Bases** : une instance PostgreSQL porte deux bases créées au premier démarrage du conteneur :
  - `unify` (ou la valeur de `POSTGRES_DB`) : base applicative utilisée par le backend (le worker la rejoindra pour les files de jobs asynchrones) ;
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
`unify`. À partir du ticket 05, le **Compte utilisateur** applicatif stockera uniquement le sujet
Keycloak `sub` comme clé de liaison stable.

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
- **Journal d'audit** : table append-only — le rôle applicatif ne dispose ni de `UPDATE` ni de `DELETE`
  (ADR 0030, ticket dédié).
- **Données de démonstration** : uniquement fictives, chargées en développement/test (jamais de
  données réelles dans le dépôt).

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
| `phone`       | `varchar(40)`  | nullable                                 | Téléphone facultatif ; vide stocké comme `null` |
| `created_at`  | `timestamptz`  | `not null`, défaut `now()`               | Date/heure de création (UTC) |

Index : `ix_persons_last_name_first_name` sur `(last_name, first_name)` pour le tri par défaut des
listes paginées.

## Données par domaine (à venir)

| Domaine                        | Tables prévues                                         | Ticket |
| ------------------------------ | ------------------------------------------------------ | ------ |
| Identité et autorisations      | Comptes utilisateur, Profils, matrice Profil→Permission | 05, 08 |
| Audit et traçabilité           | Journal d'audit append-only, historique des connexions | 07, 12 |
| Traitements asynchrones        | Outbox, files de jobs, règles planifiées               | 13     |

Le détail de chaque table (colonnes, contraintes, index) sera ajouté dans ce document au fil des
migrations correspondantes.
