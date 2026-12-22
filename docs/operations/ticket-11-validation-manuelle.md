# Validation manuelle — ticket 11 (suppression de Compte utilisateur et anonymisation RGPD)

Mode opératoire pour tester les actions RGPD de l'**Administrateur** (ADR 0027, ADR 0030) :
suppression définitive d'un **Compte utilisateur** dans l'application et dans Keycloak, anonymisation
irréversible des données personnelles d'une **Personne** (et de l'éventuel Compte utilisateur
rattaché dans Keycloak), lisibilité du journal d'audit grâce à l'identifiant pseudonymisé, ajout
d'entrées d'audit sans altération des entrées existantes et refus `403` pour tout Profil non
Administrateur. Toutes les commandes sont à lancer depuis **Git Bash** à la racine du dépôt
(`unify`).

## 0. Prérequis

1. Docker Desktop démarré (`docker info --format '{{.ServerVersion}}'`).
2. Java 25 et `.env` créé depuis `.env.example` (valeurs de développement uniquement).
3. Base recréée avec la migration du ticket 11 (`V11`) : en cas de doute, `docker compose down -v`.

## 1. Vérifications automatisées

```bash
./mvnw -B -q -pl backend/identity,backend/person -am test
./mvnw -B -q -pl backend/app -am test \
  -Dtest=PersonIntegrationTest,UserAccountLifecycleIntegrationTest,PermissionMatrixIntegrationTest,IdentityIntegrationTest \
  -Dsurefire.failIfNoSpecifiedTests=false
./mvnw -B -q spotless:check
```

Attendu — en plus des tests des tickets précédents :

- `DeleteUserAccountUseCaseTest` : permission `identity/account/DELETE`, suppression Keycloak puis
  application, événement `ACCOUNT_DELETED` (Profils dans les détails), aucun état ni audit modifié
  si Keycloak échoue ;
- `AnonymizePersonUseCaseTest`, `PersonTest` : anonymisation irréversible (identité, date de
  naissance, e-mail aléatoire unique, téléphone `NULL`), délégation à l'anonymisation du Compte
  utilisateur lié, événement `PERSON_ANONYMIZED`, aucun changement si l'anonymisation du compte
  échoue ;
- `KeycloakAdminAdapterTest` : suppression (`DELETE /users/{id}`, `404` toléré) et anonymisation de
  l'identité (`PUT /users/{id}` avec nom d'utilisateur, e-mail, nom et prénom anonymes) ;
- `PersonControllerTest`, `UserAccountControllerTest` : statuts `200`/`204`/`403`/`404`/`503` et
  codes stables (`ACCESS_DENIED`, `ACCOUNT_NOT_FOUND`, `PERSON_NOT_FOUND`,
  `IDENTITY_PROVIDER_UNAVAILABLE`) ;
- `PersonIntegrationTest` : `POST /api/v1/persons/{id}/anonymize` (admin `200`, non-admin `403`),
  données d'origine absentes en base, autres Personnes intactes, entrée `PERSON_ANONYMIZED`
  pseudonymisée, journal relisible par `GET /api/v1/audit-log?personId=...`, chaîne valide ;
- `UserAccountLifecycleIntegrationTest` : `DELETE /api/v1/persons/{personId}/account` (`204`),
  utilisateur supprimé dans Keycloak, Compte et Profils supprimés, jeton cible refusé ensuite
  (`403`/`404`), `409`/`404`/`503` selon les cas, entrées d'audit existantes inchangées, chaîne
  valide, anonymisation d'une Personne ayant un Compte causant aussi l'anonymisation de
  l'identité Keycloak ;
- `PermissionMatrixIntegrationTest`, `IdentityIntegrationTest` : catalogue et seed à 10 permissions
  avec `person/person/DELETE` pour le seul Profil Administrateur ;
- `HexagonalArchitectureTest`, `PermissionDeclarationRuleTest` : frontières des contextes
  respectées.

## 2. Démarrer la pile et disposer d'un Administrateur, d'une Personne et d'un compte cible

```bash
docker compose up -d --build
docker compose ps
```

Créer le premier Administrateur s'il n'existe pas encore (voir
`docs/operations/ticket-06-validation-manuelle.md`), puis récupérer son jeton (`TOKEN_ADMIN`).
Créer une Personne cible, inviter son Compte utilisateur et l'activer (voir
`docs/operations/ticket-09-validation-manuelle.md`), puis récupérer son jeton (`TOKEN_CIBLE`) :

```bash
curl -sS -X POST http://localhost:8080/api/v1/persons \
  -H "Authorization: Bearer $TOKEN_ADMIN" -H "Content-Type: application/json" \
  -d '{"lastName":"Dupont","firstName":"Marie","birthDate":"1992-04-15","email":"marie.dupont@example.test","phone":"0612345678"}'
# récupérer PERSON_ID puis :
curl -sS -X POST "http://localhost:8080/api/v1/persons/$PERSON_ID/account" \
  -H "Authorization: Bearer $TOKEN_ADMIN" -H "Content-Type: application/json" \
  -d '{"profiles":["INTERVENANT"]}'
```

## 3. Refus `403` pour un Profil non Administrateur

```bash
curl -sS -o /dev/null -w '%{http_code}\n' -X POST \
  "http://localhost:8080/api/v1/persons/$PERSON_ID/anonymize" \
  -H "Authorization: Bearer $TOKEN_CIBLE"
# 403 ; la Personne reste inchangée

curl -sS -o /dev/null -w '%{http_code}\n' -X DELETE \
  "http://localhost:8080/api/v1/persons/$PERSON_ID/account" \
  -H "Authorization: Bearer $TOKEN_CIBLE"
# 403 ; le Compte utilisateur reste présent
```

Le journal d'audit contient les refus (`ACCESS_DENIED`) avec la permission manquante
(`person/person/DELETE` ou `identity/account/DELETE`).

## 4. Anonymiser une Personne (et le Compte utilisateur lié)

Avant l'appel, noter le pseudonyme de la Personne dans le journal d'audit (colonne
`person_pseudonym`) :

```bash
curl -sS "http://localhost:8080/api/v1/audit-log?personId=$PERSON_ID" \
  -H "Authorization: Bearer $TOKEN_ADMIN"
```

Puis anonymiser :

```bash
curl -sS -X POST "http://localhost:8080/api/v1/persons/$PERSON_ID/anonymize" \
  -H "Authorization: Bearer $TOKEN_ADMIN"
# 200 : lastName/firstName = Anonymisé, birthDate = 1900-01-01, phone = null,
#       email = anonyme-<uuid>@anonyme.invalid
```

Vérifier :

- `GET /api/v1/persons/$PERSON_ID` renvoie les valeurs anonymes ; l'e-mail d'origine n'existe plus
  en base (`SELECT` sur `persons`) et aucune valeur d'origine ne subsiste ;
- dans Keycloak (console d'administration, utilisateurs), l'utilisateur du Compte lié porte le
  nouvel e-mail anonyme comme nom d'utilisateur et comme e-mail, et `Anonymisé` en nom/prénom ;
- le journal d'audit contient une nouvelle entrée `PERSON_ANONYMIZED` (acteur = sujet de
  l'Administrateur, `details` vide) ; les entrées antérieures sont inchangées ;
- `GET /api/v1/audit-log?personId=$PERSON_ID` (avec l'UUID d'origine) retourne toujours les entrées
  de la Personne via son identifiant pseudonymisé (dont `PERSON_ANONYMIZED`) : le journal reste
  lisible après anonymisation ;

  ```bash
  docker compose exec postgres psql -U unify -d unify -c \
    "SELECT sequence, event_type, person_pseudonym FROM audit_logs ORDER BY sequence DESC LIMIT 5"
  ```

## 5. Supprimer définitivement un Compte utilisateur

Tester d'abord l'indisponibilité simulée n'est pas nécessaire en manuel ; s'assurer que Keycloak
est démarré, puis supprimer :

```bash
curl -sS -o /dev/null -w '%{http_code}\n' -X DELETE \
  "http://localhost:8080/api/v1/persons/$PERSON_ID/account" \
  -H "Authorization: Bearer $TOKEN_ADMIN"
# 204
```

Vérifier :

- l'utilisateur n'existe plus dans Keycloak (console d'administration) et son jeton ne donne plus
  accès : `GET /api/v1/persons` renvoie `403`, `GET /api/v1/me` renvoie `404 ACCOUNT_NOT_FOUND` ;
- `GET /api/v1/persons/$PERSON_ID/account` renvoie `404 ACCOUNT_NOT_FOUND` et une seconde
  suppression renvoie également `404 ACCOUNT_NOT_FOUND` ;
- le journal d'audit contient une entrée `ACCOUNT_DELETED` (Profils dans `details`) sans altération
  des entrées existantes ; la chaîne d'audit reste valide :

  ```bash
  docker compose run --rm backend --unify.audit.verify.enabled=true
  ```

- les tables `user_accounts` et `user_account_profiles` ne contiennent plus de ligne pour cette
  Personne, tandis que la Personne et ses entrées d'audit pseudonymisées sont conservées.
