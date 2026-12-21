# Validation manuelle — ticket 07 (journal d'audit append-only à chaîne de hachage)

Mode opératoire pour tester le journal d'audit protégé contre l'altération (ADR 0027, ADR 0030) :
table en ajout seul dont le rôle PostgreSQL applicatif `unify_app` ne peut ni modifier ni
supprimer les lignes, entrées chaînées par hachage SHA-256, actions sensibles existantes tracées
(amorçage du premier Administrateur, refus d'accès significatifs), consultation filtrée par
l'Administrateur et commande de vérification de la chaîne. Toutes les commandes sont à lancer depuis
**Git Bash** à la racine du dépôt (`unify`).

## 0. Prérequis

1. Docker Desktop démarré (`docker info --format '{{.ServerVersion}}'`).
2. Java 25.
3. Environnement local : `cp .env.example .env` (valeurs de développement uniquement ; contient
   `APP_DB_PASSWORD` et `UNIFY_AUDIT_PSEUDONYM_KEY`).
4. Volume PostgreSQL **initialisé avec le ticket 07** (le rôle `unify_app` est créé au premier
   démarrage). Pour repartir d'un état neuf : `docker compose down -v`.

## 1. Vérifications automatisées

```bash
./mvnw -B verify
```

Attendu — en plus des tests des tickets précédents :

- `AuditEntryTest` : hachage SHA-256 canonique à valeur de référence connue, chaînage au hachage
  précédent, insensibilité à l'ordre des détails, détection de la modification de chaque champ ;
- `RecordAuditEntryUseCaseTest`, `ListAuditEntriesUseCaseTest`, `VerifyAuditChainUseCaseTest` :
  écriture pseudonymisée/corrélée/chaînée, permission `identity/audit/READ` exigée avant requête,
  filtres et validation de pagination/période, détection de l'entrée altérée ou du lien rompu ;
- `IdentityAuthorizationServiceTest`, `GetMyProfileUseCaseTest`,
  `BootstrapFirstAdministratorUseCaseTest` : chaque refus significatif (sans compte, compte
  désactivé, permission manquante, non authentifié) et l'amorçage créé produisent l'événement
  d'audit attendu ; un accès autorisé ou une relance idempotente n'en produit pas ;
- `HmacPersonPseudonymizerTest`, `TraceContextCorrelationIdAdapterTest` : pseudonyme HMAC-SHA256
  stable et dépendant de la clé, corrélation depuis la trace/MDC ou repli UUID ;
- `AuditVerificationRunnerTest`, `UnifyApplicationTest` : mode commande sans serveur HTTP pour
  `unify.audit.verify.enabled`, journalisation d'une chaîne valide ou de l'entrée altérée avec
  échec ;
- `AuditLogIntegrationTest` (PostgreSQL Testcontainers, connexion applicative `unify_app` non
  superutilisateur) : schéma et droits (`SELECT`/`INSERT` seulement), échec `permission denied`
  des `UPDATE`/`DELETE`/`TRUNCATE`, entrée d'audit de l'amorçage (une seule en cas de relance),
  entrées pour les refus d'accès via l'API, filtres période/type/Personne/pagination et erreurs
  `400`, `403` non Administrateur, `401` sans jeton, chaîne valide sous ajouts concurrents ;
- `AuditLogTamperingIntegrationTest` : `UPDATE`/`DELETE` impossibles avec `unify_app`, altération
  provoquée par un superutilisateur détectée par `VerifyAuditChainUseCase` et par la commande
  (séquence et identifiant de l'entrée altérée signalés).

## 2. Démarrer la pile et créer le premier Administrateur

```bash
docker compose up -d --build
docker compose ps
```

Attendre que `postgres`, `keycloak`, `mailpit` et `backend` soient `healthy`, puis exécuter la
commande d'amorçage du ticket 06 :

```bash
docker compose run --rm backend \
  --unify.bootstrap.enabled=true \
  --unify.bootstrap.email=admin.premier@example.test \
  --unify.bootstrap.last-name=Admin \
  --unify.bootstrap.first-name=Premier \
  --unify.bootstrap.birth-date=1980-01-01 \
  --unify.bootstrap.phone="+33 6 00 00 00 00"
```

## 3. Vérifier les droits append-only et l'entrée d'amorçage

```bash
docker compose exec -T postgres psql -U unify -d unify -c \
  "SELECT grantee, privilege_type FROM information_schema.role_table_grants \
   WHERE table_name = 'audit_logs' ORDER BY grantee, privilege_type"
```

Attendu : pour `unify_app`, uniquement `INSERT` et `SELECT` (aucun `UPDATE`, `DELETE` ou
`TRUNCATE`).

Tenter une modification et une suppression avec le rôle applicatif (doivent échouer avec
`permission denied`) :

```bash
docker compose exec -T postgres psql -U unify_app -d unify -c \
  "UPDATE audit_logs SET actor = 'intrus' WHERE sequence = 1"
# attendu : ERROR: permission denied for table audit_logs
docker compose exec -T postgres psql -U unify_app -d unify -c \
  "DELETE FROM audit_logs WHERE sequence = 1"
# attendu : ERROR: permission denied for table audit_logs
```

Vérifier l'entrée d'amorçage :

```bash
docker compose exec -T postgres psql -U unify -d unify -c \
  "SELECT sequence, actor, event_type, person_pseudonym, correlation_id, previous_hash, entry_hash \
   FROM audit_logs ORDER BY sequence"
```

Attendu : une entrée `actor = system`, `event_type = FIRST_ADMINISTRATOR_BOOTSTRAPPED`,
`person_pseudonym` de 64 caractères hexadécimaux différent de l'UUID de la Personne,
`correlation_id` non vide, `previous_hash` nul pour la première entrée, `entry_hash` de 64
hexadécimaux.

## 4. Produire un refus d'accès significatif

Définir son mot de passe via Mailpit (voir ticket 06), se connecter, activer le MFA si demandé, puis
récupérer le jeton de l'Administrateur dans la console du navigateur (`TOKEN`).

Créer une Personne et un accès non Administrateur côté base (ou utiliser un futur compte invité),
puis appeler un endpoint réservé :

```bash
# Exemple : un sujet authentifié sans Compte utilisateur provoque un refus NO_ACCOUNT
curl -sS -o /dev/null -w "%{http_code}\n" \
  -H "Authorization: Bearer $TOKEN_INCONNU" http://localhost:8080/api/v1/persons
# attendu : 403
```

Vérifier qu'une entrée `ACCESS_DENIED` avec le motif (`details.reason`) a été ajoutée :

```bash
docker compose exec -T postgres psql -U unify -d unify -c \
  "SELECT sequence, actor, event_type, person_pseudonym, details FROM audit_logs ORDER BY sequence"
```

## 5. Consulter le journal via l'API (Administrateur)

```bash
TOKEN='<jeton Administrateur>'
# 200 : page du journal, entrées les plus récentes d'abord
curl -sS -H "Authorization: Bearer $TOKEN" "http://localhost:8080/api/v1/audit-log?page=0&size=20"
# 200 : filtre par type d'événement
curl -sS -H "Authorization: Bearer $TOKEN" \
  "http://localhost:8080/api/v1/audit-log?eventType=FIRST_ADMINISTRATOR_BOOTSTRAPPED"
# 200 : filtre par période (from inclus, to exclu)
curl -sS -H "Authorization: Bearer $TOKEN" \
  "http://localhost:8080/api/v1/audit-log?from=2026-01-01T00:00:00Z&to=2027-01-01T00:00:00Z"
# 200 : filtre par Personne (UUID ; la réponse expose l'identifiant pseudonymisé)
curl -sS -H "Authorization: Bearer $TOKEN" \
  "http://localhost:8080/api/v1/audit-log?personId=<uuid-personne>"
# 400 : période inversée (VALIDATION_ERROR, details[].code=INVALID_PERIOD)
curl -sS -H "Authorization: Bearer $TOKEN" \
  "http://localhost:8080/api/v1/audit-log?from=2027-01-01T00:00:00Z&to=2026-01-01T00:00:00Z"
# 401 sans jeton
curl -s -o /dev/null -w "%{http_code}\n" http://localhost:8080/api/v1/audit-log
```

Avec un jeton valide d'un compte non Administrateur, l'endpoint répond `403 ACCESS_DENIED`.

## 6. Vérifier l'intégrité de la chaîne

```bash
docker compose run --rm backend --unify.audit.verify.enabled=true
```

Attendu : `Chaîne d'audit valide : N entrées vérifiées.` et code de sortie `0`.

## 7. Simuler une altération hors application et vérifier la détection

Avec un rôle propriétaire/superutilisateur (hors application), modifier une entrée, puis relancer la
vérification (opération de test uniquement sur une base de développement) :

```bash
docker compose exec -T postgres psql -U unify -d unify -c \
  "UPDATE audit_logs SET actor = 'intrus' WHERE sequence = 2"
docker compose run --rm backend --unify.audit.verify.enabled=true
# attendu : code de sortie non nul et log
# « Chaîne d'audit invalide : entrée altérée à la séquence 2 (id=..., entry_hash ne correspond pas au contenu de l'entrée). »
```

Réinitialiser ensuite l'environnement de développement : `docker compose down -v`.
