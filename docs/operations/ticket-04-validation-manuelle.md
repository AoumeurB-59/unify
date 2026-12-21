# Validation manuelle — ticket 04 (Personne minimale)

Mode opératoire pour tester manuellement l'entité **Personne** : migration Flyway, création,
consultation, liste paginée, recherche et codes d'erreur stables. Toutes les commandes sont à
lancer depuis **Git Bash** à la racine du dépôt (`unify`).

## 0. Prérequis

1. Docker Desktop démarré (`docker info --format '{{.ServerVersion}}'`).
2. Java 25.
3. Environnement local : `cp .env.example .env` (valeurs de développement uniquement).

## 1. Vérifications automatisées

```bash
./mvnw -B verify
```

Attendu — en plus des tests des tickets précédents :

- `PersonTest` (domaine sans Spring ni base) : champs obligatoires, normalisation de l'e-mail,
  e-mail invalide, date de naissance future, longueurs maximales, téléphone facultatif ;
- `CreatePersonUseCaseTest`, `GetPersonUseCaseTest`, `ListPersonsUseCaseTest` (ports simulés) :
  unicité de l'e-mail normalisé, introuvable, pagination et recherche ;
- `PersonIntegrationTest` (Testcontainers PostgreSQL + API) : migration `V2` et contraintes,
  persistance JPA, `201`/`200`/`400`/`404`/`409`, pagination, recherche, `401` sans jeton valide ;
- `HexagonalArchitectureTest` : `domain` sans Spring/JPA, indépendance entre contextes ;
- Spotless, Checkstyle, JaCoCo ≥ 80 %, OpenAPI runtime sur `/v3/api-docs`.

## 2. Démarrer la pile

```bash
docker compose up -d --build
docker compose logs backend | grep -E "Successfully applied|Migrating schema"
```

Attendu : la migration `V2__create_person.sql` est appliquée au démarrage du backend.

## 3. Obtenir un jeton d'accès

Depuis le ticket 05, les endpoints Personne exigent la permission `person/person/*` détenue par le
seul Profil Administrateur : un jeton valide renvoie `403 ACCESS_DENIED` sans Compte Administrateur
rattaché à son sujet. Pour la validation manuelle complète (rattachement d'un compte et contrôle
des permissions), suivre `docs/operations/ticket-05-validation-manuelle.md`.

```bash
TOKEN=$(curl -fsS -X POST http://localhost:8180/realms/unify/protocol/openid-connect/token \
  -d grant_type=client_credentials -d client_id=unify-backend \
  -d client_secret=change-me-local-dev \
  | python -c "import sys,json; print(json.load(sys.stdin)['access_token'])")
```

## 4. Créer, consulter et rechercher une Personne

> Depuis le ticket 05, l'exécution de cette section suppose un Compte Administrateur rattaché au
> sujet du jeton (voir `docs/operations/ticket-05-validation-manuelle.md` §3) ; sans ce compte,
> les endpoints Personne répondent `403 ACCESS_DENIED`.

```bash
# 401 sans jeton
curl -s -o /dev/null -w "sans jeton=%{http_code}\n" http://localhost:8080/api/v1/persons

# 201 : création (e-mail normalisé en minuscules, en-tête Location)
curl -sS -D - -o /tmp/person.json -X POST http://localhost:8080/api/v1/persons \
  -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  -d '{"lastName":" Dupont ","firstName":"Marie","birthDate":"1990-05-12",
       "email":" Marie.Dupont@Example.TEST ","phone":"+33 6 12 34 56 78"}'
cat /tmp/person.json
PERSON_ID=$(python -c "import json; print(json.load(open('/tmp/person.json'))['id'])")

# 200 : fiche détaillée
curl -sS -H "Authorization: Bearer $TOKEN" "http://localhost:8080/api/v1/persons/$PERSON_ID"

# 409 : e-mail en double (insensible à la casse)
curl -sS -X POST http://localhost:8080/api/v1/persons \
  -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  -d '{"lastName":"Autre","firstName":"Personne","birthDate":"1985-03-02",
       "email":"MARIE.DUPONT@example.test"}'
# attendu : {"code":"PERSON_EMAIL_ALREADY_EXISTS",...}

# 400 : champs invalides (codes stables REQUIRED / INVALID_BIRTH_DATE / INVALID_EMAIL)
curl -sS -X POST http://localhost:8080/api/v1/persons \
  -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  -d '{"lastName":"","firstName":"Marie","birthDate":"2999-01-01","email":"pas-un-email"}'

# 200 : liste paginée et recherche par nom, prénom ou e-mail
curl -sS -H "Authorization: Bearer $TOKEN" \
  "http://localhost:8080/api/v1/persons?page=0&size=20&search=dupont"

# 404 : introuvable ; 400 INVALID_REQUEST : identifiant mal formé
curl -sS -H "Authorization: Bearer $TOKEN" \
  "http://localhost:8080/api/v1/persons/00000000-0000-0000-0000-000000000404"
curl -sS -H "Authorization: Bearer $TOKEN" "http://localhost:8080/api/v1/persons/pas-un-uuid"
```

Attendu :

- l'e-mail créé vaut `marie.dupont@example.test` et les noms sont débarrassés des espaces ;
- la réponse de liste contient `items`, `page`, `size`, `totalElements` et `totalPages` ;
- `search` filtre sans distinction de casse sur le nom, le prénom ou l'e-mail ;
- les erreurs exposent `code`, `message`, `details[].field` et `details[].code`.

## 5. Contrôler le schéma PostgreSQL

```bash
docker compose exec postgres psql -U unify -d unify -c '\d persons'
```

Attendu : colonnes `id`, `last_name`, `first_name`, `birth_date`, `email`, `phone`, `created_at` ;
contraintes `pk_persons`, `uq_persons_email`, `ck_persons_*` ; index
`ix_persons_last_name_first_name`.
