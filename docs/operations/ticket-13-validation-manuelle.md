# Validation manuelle — ticket 13 (outbox, worker et traitements périodiques)

Mode opératoire pour vérifier l'infrastructure asynchrone du lot 1 (ADR 0019, ADR 0027, ADR 0036) :
publication d'événements de domaine par l'outbox PostgreSQL dans la même transaction que l'écriture
métier, consommation par le worker Spring Boot séparé (port 8081) d'une file de jobs stockée dans
PostgreSQL (idempotence, reprise après erreur, tentatives bornées, anti-doublon), et traitements
périodiques : purge de l'historique des connexions et des journaux techniques de plus de 6 mois,
vérification de l'intégrité de la chaîne de hachage du journal d'audit. Aucun broker externe n'est
introduit. Toutes les commandes sont à lancer depuis **Git Bash** à la racine du dépôt (`unify`).

## 0. Prérequis

1. Docker Desktop démarré (`docker info --format '{{.ServerVersion}}'`).
2. Java 25.
3. Environnement local : `cp .env.example .env` (valeurs de développement uniquement).
4. Base recréée avec la migration du ticket 13 (`V13`) : en cas de doute, `docker compose down -v`.

## 1. Vérifications automatisées

```bash
./mvnw -B -q -pl backend/shared -am test
./mvnw -B -q -pl backend/app -am test -Dtest=OutboxIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false
./mvnw -B -q -pl worker -am test
```

Attendu — en plus des tests des tickets précédents :

- `JdbcOutboxAdapterTest` et `OutboxConfigurationTest` : écriture de l'événement dans la
  transaction active, rollback commun, doublon `(type, clé d'idempotence)` ignoré, publication
  hors transaction refusée, configuration invalide rejetée ;
- `OutboxIntegrationTest` (Testcontainers PostgreSQL) : migration `V13` (tables `jobs`,
  `connection_history`, `technical_logs`), écriture métier et événement outbox dans la même
  transaction (commit et rollback provoqués), doublon écrit une seule fois, refus hors
  transaction ;
- `PeriodicJobSchedulerTest` : créneau d'idempotence aligné sur l'intervalle configuré, intervalle
  nul ou négatif rejeté ;
- `WorkerApplicationTest` : worker démarré avec le rôle applicatif `unify_app`, migrations Flyway
  appliquées, endpoint de santé et export OTLP ;
- `WorkerIntegrationTest` (Testcontainers PostgreSQL) : un seul job par type périodique et par
  créneau (`PURGE_RETENTION`, `VERIFY_AUDIT_CHAIN`), purge idempotente au-delà de 6 mois en
  conservant les données récentes, doublon d'événement de domaine → un seul job, reprise après
  erreur transitoire jusqu'au succès, arrêt définitif après `max_attempts` (`FAILED`), type
  inconnu échoué après épuisement des tentatives, reprise d'un job laissé `RUNNING` après crash ou
  verrou expiré, revendication concurrente impossible, vérification d'une chaîne d'audit valide et
  signalement d'une altération.

## 2. Démarrer la pile

```bash
docker compose up -d --build
docker compose ps
```

Attendre que `postgres`, `keycloak`, `mailpit`, `backend`, `worker` et `web` soient `healthy`.
Vérifier les tables créées par la migration `V13` et la file de jobs :

```bash
docker compose exec -T postgres psql -U unify -d unify -c "\dt"
docker compose exec -T postgres psql -U unify -d unify -c \
  "SELECT type, status, attempts, max_attempts, idempotency_key FROM jobs ORDER BY type, created_at"
```

Attendu : les tables `jobs`, `connection_history` et `technical_logs` existent ; les événements de
domaine publiés par le backend (par exemple `FIRST_ADMINISTRATOR_BOOTSTRAPPED` et les événements
`ACCOUNT_*` du chargement de démonstration) sont dans `jobs`, avec la contrainte d'unicité
`uq_jobs_type_idempotency_key`.

## 3. Traitements périodiques et enfilement idempotent

Le worker enfile les traitements périodiques toutes les 60 s (créneau de 86 400 s par défaut) et
consomme les jobs toutes les 5 s. Suivre les logs :

```bash
docker compose logs -f worker
```

Attendu :

- les jobs `PURGE_RETENTION` puis `VERIFY_AUDIT_CHAIN` passent de `PENDING` à `RUNNING` puis
  `SUCCEEDED` ;
- log « Chaîne d'audit valide : N entrées vérifiées. » ;
- un seul job par type et par créneau : la clé d'idempotence est le début du créneau (minuit UTC
  pour l'intervalle de 86 400 s) et le couple `(type, idempotency_key)` est unique.

```bash
docker compose restart worker
# après ~1 min : aucun doublon créé pour le même créneau, les jobs restent SUCCEEDED
docker compose exec -T postgres psql -U unify -d unify -c \
  "SELECT type, count(*) FROM jobs WHERE type IN ('PURGE_RETENTION','VERIFY_AUDIT_CHAIN') GROUP BY type"
```

## 4. Purge de rétention à 6 mois

Insérer des données anciennes (plus de 6 mois) et récentes, puis relancer un passage du traitement
périodique :

```bash
docker compose exec -T postgres psql -U unify -d unify -c "
INSERT INTO connection_history (occurred_at, actor, event_type, correlation_id) VALUES
  (now() - interval '7 months', 'keycloak', 'LOGIN_SUCCEEDED', 'validation-ancienne'),
  (now(), 'keycloak', 'LOGIN_SUCCEEDED', 'validation-recente');
INSERT INTO technical_logs (occurred_at, level, logger, message) VALUES
  (now() - interval '7 months', 'INFO', 'fr.unify.validation', 'validation-ancienne'),
  (now(), 'INFO', 'fr.unify.validation', 'validation-recente');"
# Libère le créneau courant pour un nouveau passage idempotent, puis redémarre le worker
docker compose exec -T postgres psql -U unify -d unify -c \
  "DELETE FROM jobs WHERE type IN ('PURGE_RETENTION','VERIFY_AUDIT_CHAIN')"
docker compose restart worker
```

Après environ une minute :

```bash
docker compose exec -T postgres psql -U unify -d unify -c "
SELECT correlation_id FROM connection_history WHERE correlation_id LIKE 'validation-%';
SELECT message FROM technical_logs WHERE logger = 'fr.unify.validation';"
docker compose logs --tail=50 worker | grep -i "PURGE_RETENTION\|purge"
```

Attendu : seules les lignes récentes (`validation-recente`) subsistent dans les deux tables ; le
job `PURGE_RETENTION` est `SUCCEEDED` et le log indique les compteurs purgés ; redémarrer de
nouveau le worker ne crée aucun doublon pour le même créneau.

## 5. Vérification de la chaîne d'audit et altération

Le job `VERIFY_AUDIT_CHAIN` exécute la même vérification que la commande du ticket 07
(`docker compose run --rm backend --unify.audit.verify.enabled=true`). Sans altération, il se
termine `SUCCEEDED` et le log indique le nombre d'entrées vérifiées.

L'altération de la chaîne est couverte par `WorkerIntegrationTest` et
`AuditLogTamperingIntegrationTest` (la table `audit_logs` est protégée en écriture par la base) :
en cas d'altération constatée, le job est en échec avec le message d'erreur dans `jobs.last_error`
et dans `docker compose logs worker`.

## 6. Bornage des tentatives et reprise après erreur

- Variables du worker documentées dans `docs/operations/runbook.md` : `UNIFY_JOBS_MAX_ATTEMPTS`
  (`5`), `UNIFY_WORKER_JOB_BATCH_SIZE` (`10`), `UNIFY_WORKER_JOB_LOCK_DURATION_SECONDS` (`120`),
  `UNIFY_WORKER_JOB_RETRY_DELAY_SECONDS` (`30`), `UNIFY_WORKER_POLLING_INTERVAL_MS` (`5000`),
  `UNIFY_WORKER_PERIODIC_INTERVAL_SECONDS` (`86400`),
  `UNIFY_WORKER_PERIODIC_ENQUEUE_INTERVAL_MS` (`60000`), `UNIFY_WORKER_SCHEDULING_ENABLED`
  (`true`).
- Un job en échec redevient `PENDING` avec `scheduled_at` repoussé (reprise), puis `FAILED`
  définitivement après `max_attempts` avec `last_error` renseigné ; un job laissé `RUNNING` dont le
  verrou a expiré est repris, ou clôturé s'il a épuisé ses tentatives.
- Pour observer ces cas sans attendre, se référer aux tests ciblés de la section 1 (horloge
  contrôlée).

## 7. Absence de broker externe

```bash
docker compose config --services
```

Attendu : aucune trace de Kafka, RabbitMQ ou Redis ; la file et l'outbox sont portées par
PostgreSQL (`jobs`), conformément à l'ADR 0019.
