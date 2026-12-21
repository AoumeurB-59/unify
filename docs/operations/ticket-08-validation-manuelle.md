# Validation manuelle — ticket 08 (matrice des permissions : modification historisée et auditée)

Mode opératoire pour tester la consultation et la modification de la matrice Profil → permissions
(ADR 0021) : consultation de la matrice, du catalogue et des droits effectifs, attribution et
retrait d'une permission avec interdiction de retirer les permissions du module identité,
historisation avant/après avec auteur et date, trace dans le journal d'audit et prise d'effet
immédiate sur le contrôle d'accès des appels suivants. Toutes les commandes sont à lancer depuis
**Git Bash** à la racine du dépôt (`unify`).

## 0. Prérequis

1. Docker Desktop démarré (`docker info --format '{{.ServerVersion}}'`).
2. Java 25.
3. Environnement local : `cp .env.example .env` (valeurs de développement uniquement ; contient
   `APP_DB_PASSWORD` et `UNIFY_AUDIT_PSEUDONYM_KEY`).
4. Volume PostgreSQL recréé avec les migrations du ticket 08 (`V7`, `V8`) : en cas de doute,
   `docker compose down -v`.

## 1. Vérifications automatisées

```bash
./mvnw -B verify
```

Attendu — en plus des tests des tickets précédents :

- `IdentityPermissionsTest`, `PermissionMatrixChangeTest` : catalogue enrichi de
  `identity/permission-matrix/{READ,UPDATE}`, protection des permissions du module `identity`,
  validation des modifications historisées (état avant ≠ après, champs obligatoires) ;
- `GetPermissionMatrixUseCaseTest`, `UpdatePermissionMatrixUseCaseTest`,
  `ListPermissionMatrixChangesUseCaseTest` : permission `READ`/`UPDATE` exigée avant toute lecture
  ou écriture, matrice des cinq Profils triée, droits effectifs, attribution/retrait avec
  historique et événement d'audit `PERMISSION_MATRIX_UPDATED`, refus des permissions inconnues,
  protégées, déjà accordées ou non accordées, validation de pagination de l'historique ;
- `JpaPermissionMatrixRepositoryAdapterTest`, `JdbcPermissionMatrixChangeRepositoryAdapterTest` :
  écriture de la matrice et persistance/pagination de l'historique sur PostgreSQL réel (migrations
  Flyway) ;
- `PermissionMatrixControllerTest` : réponses JSON, statuts `201`/`200`/`400`/`403`/`409` et codes
  stables (`UNKNOWN_PERMISSION`, `PROTECTED_PERMISSION`, `PERMISSION_ALREADY_GRANTED`,
  `PERMISSION_NOT_GRANTED`) ;
- `PermissionMatrixIntegrationTest` (PostgreSQL Testcontainers, rôle applicatif `unify_app`) :
  schéma `permission_matrix_changes`, seed des nouvelles permissions, consultation matrice/catalogue/
  droits effectifs, attribution puis retrait historisés et audités, effet immédiat sur un appel
  suivant (`person/person/READ` accordée puis retirée à un Intervenant), refus sans écriture,
  `401` sans jeton, `403` pour un non-Administrateur sur tous les endpoints, documentation OpenAPI
  à l'exécution.

## 2. Démarrer la pile et disposer d'un Administrateur

```bash
docker compose up -d --build
docker compose ps
```

Attendre que `postgres`, `keycloak`, `mailpit` et `backend` soient `healthy`, puis créer le premier
Administrateur si ce n'est pas déjà fait (voir `docs/operations/ticket-06-validation-manuelle.md`) :

```bash
docker compose run --rm backend \
  --unify.bootstrap.enabled=true \
  --unify.bootstrap.email=admin.premier@example.test \
  --unify.bootstrap.last-name=Admin \
  --unify.bootstrap.first-name=Premier \
  --unify.bootstrap.birth-date=1980-01-01 \
  --unify.bootstrap.phone="+33 6 00 00 00 00"
```

Définir son mot de passe via Mailpit, se connecter, activer le MFA si demandé, puis récupérer le
jeton d'accès de l'Administrateur (`TOKEN_ADMIN`).

Créer un accès non Administrateur de test (Personne + Compte `INTERVENANT`) côté base ou via un
futur compte invité, et récupérer son jeton (`TOKEN_INTERVENANT`).

## 3. Consulter la matrice et les droits effectifs (Administrateur)

```bash
# 200 : les cinq Profils avec permissions et effectivePermissions, et le catalogue (removable)
curl -sS -H "Authorization: Bearer $TOKEN_ADMIN" \
  http://localhost:8080/api/v1/permission-matrix
# 200 : droits effectifs d'un Profil
curl -sS -H "Authorization: Bearer $TOKEN_ADMIN" \
  http://localhost:8080/api/v1/permission-matrix/profiles/ADMINISTRATEUR/effective-permissions
# 200 : Profil sans permission
curl -sS -H "Authorization: Bearer $TOKEN_ADMIN" \
  http://localhost:8080/api/v1/permission-matrix/profiles/ELEVE_ADHERENT/effective-permissions
# 200 : historique vide au départ
curl -sS -H "Authorization: Bearer $TOKEN_ADMIN" \
  "http://localhost:8080/api/v1/permission-matrix/history?page=0&size=20"
```

Attendu : `ADMINISTRATEUR` possède 9 permissions (`identity/account/*`, `identity/audit/READ`,
`identity/permission-matrix/{READ,UPDATE}`, `person/person/{READ,CREATE}`), toutes marquées
`removable=false` pour le module `identity` et `removable=true` pour le module `person` ; les
autres Profils n'ont aucune permission.

## 4. Attribuer puis retirer une permission et vérifier l'effet immédiat

Sur un compte `INTERVENANT`, `GET /api/v1/persons` répond d'abord `403`.

```bash
# Avant : 403 pour l'Intervenant
curl -sS -o /dev/null -w "%{http_code}\n" \
  -H "Authorization: Bearer $TOKEN_INTERVENANT" http://localhost:8080/api/v1/persons

# 201 : attribue person/person/READ au Profil INTERVENANT
curl -sS -X POST \
  -H "Authorization: Bearer $TOKEN_ADMIN" -H "Content-Type: application/json" \
  -d '{"module":"person","feature":"person","action":"READ"}' \
  http://localhost:8080/api/v1/permission-matrix/profiles/INTERVENANT/permissions

# Après : 200 pour l'Intervenant (effet sur le contrôle d'accès suivant)
curl -sS -o /dev/null -w "%{http_code}\n" \
  -H "Authorization: Bearer $TOKEN_INTERVENANT" http://localhost:8080/api/v1/persons

# 200 : historique et modification à l'audit
curl -sS -H "Authorization: Bearer $TOKEN_ADMIN" \
  "http://localhost:8080/api/v1/permission-matrix/history?page=0&size=20"
curl -sS -H "Authorization: Bearer $TOKEN_ADMIN" \
  "http://localhost:8080/api/v1/audit-log?eventType=PERMISSION_MATRIX_UPDATED"

# 200 : retire la permission
curl -sS -X DELETE \
  -H "Authorization: Bearer $TOKEN_ADMIN" \
  http://localhost:8080/api/v1/permission-matrix/profiles/INTERVENANT/permissions/person/person/READ

# De nouveau 403 pour l'Intervenant
curl -sS -o /dev/null -w "%{http_code}\n" \
  -H "Authorization: Bearer $TOKEN_INTERVENANT" http://localhost:8080/api/v1/persons
```

Attendu : l'historique expose deux entrées triées de la plus récente à la plus ancienne
(`grantedBefore`/`grantedAfter` inversés, `actor` = sujet de l'Administrateur, `personPseudonym`
pseudonymisé, `occurredAt` daté), et le journal d'audit contient deux entrées
`PERMISSION_MATRIX_UPDATED` avec `details` (`profile`, `permission`, `change=GRANTED|REVOKED`,
`before`, `after`).

Vérification directe en base :

```bash
docker compose exec -T postgres psql -U unify -d unify -c \
  "SELECT sequence, occurred_at, actor, person_pseudonym, profile, module, feature, action, \
          granted_before, granted_after FROM permission_matrix_changes ORDER BY sequence"
```

## 5. Vérifier les refus

```bash
# 400 UNKNOWN_PERMISSION (permission absente du catalogue)
curl -sS -o /tmp/unknown.json -w "%{http_code}\n" -X POST \
  -H "Authorization: Bearer $TOKEN_ADMIN" -H "Content-Type: application/json" \
  -d '{"module":"person","feature":"person","action":"DELETE"}' \
  http://localhost:8080/api/v1/permission-matrix/profiles/INTERVENANT/permissions
cat /tmp/unknown.json

# 409 PROTECTED_PERMISSION (permission nécessaire au module identité)
curl -sS -o /tmp/protected.json -w "%{http_code}\n" -X DELETE \
  -H "Authorization: Bearer $TOKEN_ADMIN" \
  http://localhost:8080/api/v1/permission-matrix/profiles/ADMINISTRATEUR/permissions/identity/account/READ
cat /tmp/protected.json

# 409 PERMISSION_ALREADY_GRANTED
curl -sS -o /tmp/granted.json -w "%{http_code}\n" -X POST \
  -H "Authorization: Bearer $TOKEN_ADMIN" -H "Content-Type: application/json" \
  -d '{"module":"person","feature":"person","action":"READ"}' \
  http://localhost:8080/api/v1/permission-matrix/profiles/ADMINISTRATEUR/permissions

# 409 PERMISSION_NOT_GRANTED
curl -sS -o /tmp/notgranted.json -w "%{http_code}\n" -X DELETE \
  -H "Authorization: Bearer $TOKEN_ADMIN" \
  http://localhost:8080/api/v1/permission-matrix/profiles/INTERVENANT/permissions/person/person/READ

# 403 ACCESS_DENIED pour un Profil non Administrateur
curl -sS -o /dev/null -w "%{http_code}\n" \
  -H "Authorization: Bearer $TOKEN_INTERVENANT" http://localhost:8080/api/v1/permission-matrix
curl -sS -o /dev/null -w "%{http_code}\n" -X POST \
  -H "Authorization: Bearer $TOKEN_INTERVENANT" -H "Content-Type: application/json" \
  -d '{"module":"person","feature":"person","action":"READ"}' \
  http://localhost:8080/api/v1/permission-matrix/profiles/INTERVENANT/permissions

# 401 sans jeton
curl -s -o /dev/null -w "%{http_code}\n" http://localhost:8080/api/v1/permission-matrix
```

Attendu : aucune de ces tentatives n'ajoute d'entrée dans `permission_matrix_changes` ni d'événement
`PERMISSION_MATRIX_UPDATED` dans le journal d'audit (les refus `403` sont, eux, consignés en
`ACCESS_DENIED`).
