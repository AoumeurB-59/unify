# Validation manuelle — ticket 05 (Comptes, Profils et permissions)

Mode opératoire pour tester manuellement le cœur Identité / Autorisations : schéma des Comptes
utilisateur, Profils cumulables, matrice Profil → permissions, contrôle d'accès serveur sur les
endpoints Personne et endpoint « mon profil ». Toutes les commandes sont à lancer depuis **Git
Bash** à la racine du dépôt (`unify`).

## 0. Prérequis

1. Docker Desktop démarré (`docker info --format '{{.ServerVersion}}'`).
2. Java 25.
3. Environnement local : `cp .env.example .env` (valeurs de développement uniquement).

## 1. Vérifications automatisées

```bash
./mvnw -B verify
```

Attendu — en plus des tests des tickets précédents :

- domaine `identity` sans Spring ni base : `UserAccountTest` (Profils cumulables, auto-attribution
  du Profil self-service « Élève / Adhérent », état actif/invitation en attente, unicité garantie
  par le cas d'usage), `EffectivePermissionsTest` (union des permissions, bornage par module),
  `IdentityPermissionsTest` et `PersonPermissionsTest` (catalogue par module), `PermissionTest`
  (valeur de permission) ;
- cas d'usage à ports simulés : `IdentityAuthorizationServiceTest` (union, refus, compte absent ou
  désactivé, permission d'un autre module), `GetMyProfileUseCaseTest`, `CreateUserAccountUseCaseTest`
  (un seul compte par Personne), tests d'autorisation et de refus des cas d'usage Personne ;
- adaptateurs : `MyProfileControllerTest`, `SecurityContextCurrentSubjectAdapterTest`,
  `JpaUserAccountRepositoryAdapterTest`, `JpaPermissionMatrixRepositoryAdapterTest` ;
- `IdentityIntegrationTest` (Testcontainers PostgreSQL + API) : migrations `V3` et `V4` et
  contraintes, persistance d'un compte avec Profils cumulés, unicité d'un compte par Personne et
  du sujet, seed de la matrice égal au catalogue déclaré, `GET /api/v1/me` (`200`, `401`, `403`,
  `404`), OpenAPI runtime ;
- `PersonIntegrationTest` : endpoints Personne réservés au Profil Administrateur (`201`/`200`
  pour l'Administrateur, `403 ACCESS_DENIED` pour un compte non Administrateur, sans compte ou
  désactivé) ;
- `HexagonalArchitectureTest` et `PermissionDeclarationRuleTest` : `domain` sans Spring/JPA,
  indépendance entre contextes, usage d'une permission déclarée par le contexte appelant
  uniquement ;
- Spotless, Checkstyle, JaCoCo ≥ 80 %, OpenAPI runtime sur `/v3/api-docs`.

## 2. Démarrer la pile

```bash
docker compose up -d --build
docker compose logs backend | grep -E "Successfully applied|Migrating schema"
```

Attendu : les migrations `V3__create_user_accounts.sql` et `V4__create_profile_permissions.sql`
sont appliquées au démarrage du backend.

## 3. Obtenir un jeton et rattacher un Compte Administrateur

En attendant la commande d'amorçage et l'invitation (tickets 06 et 09), on rattache manuellement un
Compte utilisateur au sujet du client de service `unify-backend` :

```bash
TOKEN=$(curl -fsS -X POST http://localhost:8180/realms/unify/protocol/openid-connect/token \
  -d grant_type=client_credentials -d client_id=unify-backend \
  -d client_secret=change-me-local-dev \
  | python -c "import sys,json; print(json.load(sys.stdin)['access_token'])")

SUB=$(TOKEN="$TOKEN" python -c "import os,json,base64; p=os.environ['TOKEN'].split('.')[1]; p+='='*(-len(p)%4); print(json.loads(base64.urlsafe_b64decode(p))['sub'])")
echo "SUB=$SUB"
```

Créer une Personne et un Compte Administrateur lié à ce sujet :

```bash
docker compose exec -T postgres psql -U unify -d unify -v ON_ERROR_STOP=1 <<SQL
WITH p AS (
  INSERT INTO persons (last_name, first_name, birth_date, email)
  VALUES ('Dupont', 'Marie', '1990-05-12', 'marie.dupont@example.test')
  RETURNING id
)
INSERT INTO user_accounts (person_id, subject, status, invitation_status)
SELECT id, '${SUB}', 'ACTIVE', 'PENDING' FROM p;

INSERT INTO user_account_profiles (user_account_id, profile)
SELECT id, 'ADMINISTRATEUR' FROM user_accounts WHERE subject = '${SUB}';
INSERT INTO user_account_profiles (user_account_id, profile)
SELECT id, 'ELEVE_ADHERENT' FROM user_accounts WHERE subject = '${SUB}';
SQL
```

## 4. Vérifier le contrôle d'accès

```bash
# 401 sans jeton
curl -s -o /dev/null -w "sans jeton=%{http_code}\n" http://localhost:8080/api/v1/me
curl -s -o /dev/null -w "personnes sans jeton=%{http_code}\n" http://localhost:8080/api/v1/persons

# 200 : mon profil (identité, e-mail, Profils triés)
curl -sS -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/v1/me

# 200 / 201 / 200 : l'Administrateur détient person/person/READ et CREATE
curl -sS -H "Authorization: Bearer $TOKEN" "http://localhost:8080/api/v1/persons?page=0&size=20"
curl -sS -X POST http://localhost:8080/api/v1/persons \
  -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  -d '{"lastName":"Martin","firstName":"Paul","birthDate":"1985-03-02","email":"paul.martin@example.test"}'

# 403 ACCESS_DENIED : retirer le Profil Administrateur (seul Élève / Adhérent reste)
docker compose exec -T postgres psql -U unify -d unify -c \
  "DELETE FROM user_account_profiles WHERE profile = 'ADMINISTRATEUR' AND user_account_id IN (SELECT id FROM user_accounts WHERE subject = '${SUB}')"
curl -sS -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/v1/persons
curl -sS -X POST http://localhost:8080/api/v1/persons \
  -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  -d '{"lastName":"Autre","firstName":"Personne","birthDate":"1990-05-12","email":"autre@example.test"}'
# mon profil reste accessible (self-service) et ne montre plus que ELEVE_ADHERENT
curl -sS -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/v1/me

# 403 ACCESS_DENIED : compte désactivé (mon profil et Personnes refusés)
docker compose exec -T postgres psql -U unify -d unify -c \
  "UPDATE user_accounts SET status = 'DISABLED' WHERE subject = '${SUB}'"
curl -sS -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/v1/me
curl -sS -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/v1/persons
```

Attendu :

- les réponses `403` portent `{"code":"ACCESS_DENIED",...}` ;
- `GET /api/v1/me` retourne `personId`, `lastName`, `firstName`, `birthDate`, `email` et
  `profiles` triés, incluant toujours `ELEVE_ADHERENT` ;
- un jeton valide sans Compte utilisateur renvoie `404 ACCOUNT_NOT_FOUND` sur `/api/v1/me`
  (couvert par les tests d'intégration).

## 5. Contrôler le schéma et le seed de la matrice

```bash
docker compose exec postgres psql -U unify -d unify -c '\d user_accounts'
docker compose exec postgres psql -U unify -d unify -c '\d user_account_profiles'
docker compose exec postgres psql -U unify -d unify \
  -c "SELECT profile, module, feature, action FROM profile_permissions ORDER BY profile, module, feature, action"
```

Attendu :

- `user_accounts` : `id`, `person_id`, `subject`, `status`, `invitation_status`, `created_at` ;
  contraintes `pk_user_accounts`, `fk_user_accounts_person`, `uq_user_accounts_person_id`,
  `uq_user_accounts_subject`, `ck_user_accounts_*` ;
- `user_account_profiles` : `user_account_id`, `profile` ; clé primaire composite et clé étrangère
  `fk_user_account_profiles_account` (`ON DELETE CASCADE`) ;
- `profile_permissions` : uniquement les six lignes du Profil `ADMINISTRATEUR` (`identity/account/*`
  et `person/person/READ|CREATE`), aucun autre Profil.
