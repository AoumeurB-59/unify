# Validation manuelle — ticket 10 (gestion des Profils et cycle de vie du Compte utilisateur)

Mode opératoire pour tester la gestion par l'**Administrateur** des **Profils** et du cycle de vie
d'un **Compte utilisateur** (ADR 0021, ADR 0030, ADR 0034) : attribution et retrait d'un Profil
(le Profil « Élève / Adhérent » n'est jamais retiré, les droits effectifs suivent immédiatement, le
MFA TOTP obligatoire s'applique si un Profil à privilèges est attribué), désactivation dans
Keycloak et dans l'application, réactivation, révocation immédiate des sessions actives via l'API
Admin Keycloak, trace dans le journal d'audit et refus `403` pour tout Profil non Administrateur.
Toutes les commandes sont à lancer depuis **Git Bash** à la racine du dépôt (`unify`).

## 0. Prérequis

1. Docker Desktop démarré (`docker info --format '{{.ServerVersion}}'`).
2. Java 25.
3. Environnement local : `cp .env.example .env` (valeurs de développement uniquement).
4. Volume PostgreSQL recréé avec la migration du ticket 10 (`V10`) : en cas de doute,
   `docker compose down -v`.

## 1. Vérifications automatisées

```bash
./mvnw -B verify
```

Attendu — en plus des tests des tickets précédents :

- `UserAccountTest` : attribution/retrait de Profils (Profil self-service jamais retiré),
  désactivation et réactivation idempotentes sans changer identité ni Profils ;
- `AssignProfileUseCaseTest`, `RemoveProfileUseCaseTest` : permission
  `identity/account/UPDATE` exigée, attribution/retrait avec événement d'audit
  `ACCOUNT_PROFILES_CHANGED` (avant/après, sens `ASSIGNED`/`REMOVED`), refus des doublons,
  refus du retrait d'Élève / Adhérent, exigence du MFA TOTP pour un Profil à privilèges, aucun
  état modifié si l'API Admin Keycloak échoue ;
- `DeactivateAccountUseCaseTest`, `ReactivateAccountUseCaseTest`,
  `RevokeAccountSessionsUseCaseTest` : permission `identity/account/UPDATE`, désactivation
  (`ACCOUNT_DISABLED`), réactivation (`ACCOUNT_REACTIVATED`), révocation des sessions
  (`ACCOUNT_SESSIONS_REVOKED`), refus des transitions invalides, aucun état ni audit modifié si
  Keycloak est indisponible ;
- `CreateUserAccountUseCaseTest`, `InviteUserAccountUseCaseTest` : création tracée par
  `ACCOUNT_CREATED` ;
- `KeycloakAdminAdapterTest` : désactivation (`enabled=false` + `logout`) et réactivation
  (`enabled=true`) via l'API Admin, erreurs enveloppées en `IDENTITY_PROVIDER_UNAVAILABLE` ;
- `UserAccountControllerTest` : réponses JSON, statuts `200`/`204`/`400`/`403`/`404`/`409`/`503`
  et codes stables (`PROFILE_ALREADY_ASSIGNED`, `PROFILE_NOT_ASSIGNED`,
  `SELF_SERVICE_PROFILE_REQUIRED`, `ACCOUNT_ALREADY_DISABLED`, `ACCOUNT_ALREADY_ACTIVE`) ;
- `UserAccountLifecycleIntegrationTest` (PostgreSQL Testcontainers + API Admin Keycloak simulée +
  jeton Keycloak signé) : migration `V10`, attribution/retrait de Profils avec effet immédiat sur
  les droits effectifs (`GET /api/v1/persons` autorisé puis refusé), MFA `CONFIGURE_TOTP` ajouté
  seulement pour un Profil à privilèges, désactivation appliquée dans Keycloak et dans
  l'application (jeton encore valide refusé en `403`), réactivation, révocation des sessions via
  `logout`, `401`/`403`/`404`, chaîne d'audit valide, documentation OpenAPI à l'exécution.

## 2. Démarrer la pile et disposer d'un Administrateur et d'un compte cible

```bash
docker compose up -d --build
docker compose ps
```

Attendre que `postgres`, `keycloak`, `mailpit` et `backend` soient `healthy`, créer le premier
Administrateur s'il n'existe pas encore (voir `docs/operations/ticket-06-validation-manuelle.md`),
puis récupérer son jeton (`TOKEN_ADMIN`). Créer une Personne cible et l'inviter avec le Profil
`INTERVENANT` (voir `docs/operations/ticket-09-validation-manuelle.md`) :

```bash
curl -sS -X POST http://localhost:8080/api/v1/persons \
  -H "Authorization: Bearer $TOKEN_ADMIN" -H "Content-Type: application/json" \
  -d '{"lastName":"Dupont","firstName":"Marie","birthDate":"1992-04-15","email":"marie.dupont@example.test"}'
# récupérer PERSON_ID puis :
curl -sS -X POST "http://localhost:8080/api/v1/persons/$PERSON_ID/account" \
  -H "Authorization: Bearer $TOKEN_ADMIN" -H "Content-Type: application/json" \
  -d '{"profiles":["INTERVENANT"]}'
```

Activer le compte de Marie (lien Mailpit, mot de passe, connexion) et récupérer son jeton
(`TOKEN_MARIE`). Marie n'a aucune permission au lot 1 : `GET /api/v1/persons` renvoie `403`.

## 3. Attribuer un Profil, vérifier les droits effectifs et le MFA

```bash
# 200 : ADMINISTRATEUR attribué ; profils = ADMINISTRATEUR, INTERVENANT, ELEVE_ADHERENT
curl -sS -X POST "http://localhost:8080/api/v1/persons/$PERSON_ID/account/profiles" \
  -H "Authorization: Bearer $TOKEN_ADMIN" -H "Content-Type: application/json" \
  -d '{"profile":"ADMINISTRATEUR"}'

# Marie dispose immédiatement des droits de l'Administrateur : 200
curl -sS -H "Authorization: Bearer $TOKEN_MARIE" http://localhost:8080/api/v1/persons

# 409 PROFILE_ALREADY_ASSIGNED
curl -sS -o /tmp/assigned.json -w "%{http_code}\n" -X POST \
  "http://localhost:8080/api/v1/persons/$PERSON_ID/account/profiles" \
  -H "Authorization: Bearer $TOKEN_ADMIN" -H "Content-Type: application/json" \
  -d '{"profile":"INTERVENANT"}'
```

Attendu : le journal d'audit contient `ACCOUNT_PROFILES_CHANGED` (acteur = Administrateur,
`profile=ADMINISTRATEUR`, `change=ASSIGNED`, `before`/`after`) ; dans Keycloak, l'utilisateur
porte l'action requise `CONFIGURE_TOTP` (MFA TOTP obligatoire pour un Profil à privilèges) et ses
sessions actives sont révoquées afin que le MFA s'applique dès la connexion suivante.

## 4. Retirer un Profil et vérifier la baisse immédiate des droits

```bash
# 200 : ADMINISTRATEUR retiré ; profils = INTERVENANT, ELEVE_ADHERENT
curl -sS -X DELETE \
  "http://localhost:8080/api/v1/persons/$PERSON_ID/account/profiles/ADMINISTRATEUR" \
  -H "Authorization: Bearer $TOKEN_ADMIN"

# Marie perd immédiatement l'accès : 403
curl -sS -o /dev/null -w "%{http_code}\n" \
  -H "Authorization: Bearer $TOKEN_MARIE" http://localhost:8080/api/v1/persons

# 409 SELF_SERVICE_PROFILE_REQUIRED : le Profil Élève / Adhérent n'est jamais retiré
curl -sS -o /tmp/self-service.json -w "%{http_code}\n" -X DELETE \
  "http://localhost:8080/api/v1/persons/$PERSON_ID/account/profiles/ELEVE_ADHERENT" \
  -H "Authorization: Bearer $TOKEN_ADMIN"
cat /tmp/self-service.json
```

Attendu : entrée d'audit `ACCOUNT_PROFILES_CHANGED` avec `change=REMOVED` et Profils avant/après ;
le Profil `ELEVE_ADHERENT` reste présent en base et dans `GET .../account`.

## 5. Désactiver, vérifier le blocage, puis réactiver

```bash
# 200 : status=DISABLED (Keycloak : enabled=false + sessions révoquées)
curl -sS -X POST "http://localhost:8080/api/v1/persons/$PERSON_ID/account/deactivate" \
  -H "Authorization: Bearer $TOKEN_ADMIN"

# Même avec un jeton encore valide : 403 ACCESS_DENIED sur /api/v1/me et les autres endpoints
curl -sS -o /dev/null -w "%{http_code}\n" \
  -H "Authorization: Bearer $TOKEN_MARIE" http://localhost:8080/api/v1/me

# 409 ACCOUNT_ALREADY_DISABLED
curl -sS -o /tmp/already-disabled.json -w "%{http_code}\n" -X POST \
  "http://localhost:8080/api/v1/persons/$PERSON_ID/account/deactivate" \
  -H "Authorization: Bearer $TOKEN_ADMIN"

# 200 : status=ACTIVE ; l'accès est rétabli
curl -sS -X POST "http://localhost:8080/api/v1/persons/$PERSON_ID/account/reactivate" \
  -H "Authorization: Bearer $TOKEN_ADMIN"
curl -sS -o /dev/null -w "%{http_code}\n" \
  -H "Authorization: Bearer $TOKEN_MARIE" http://localhost:8080/api/v1/me
```

Attendu : la désactivation est visible dans Keycloak (`enabled=false`) et en base
(`status=DISABLED`) ; le journal d'audit contient `ACCOUNT_DISABLED` puis `ACCOUNT_REACTIVATED`,
ainsi qu'un `ACCESS_DENIED` (`reason=ACCOUNT_DISABLED`) pour la tentative avec jeton encore valide.

## 6. Révoquer les sessions actives

```bash
# 204 : sessions révoquées immédiatement via l'API Admin Keycloak (POST .../logout)
curl -sS -o /dev/null -w "%{http_code}\n" -X POST \
  "http://localhost:8080/api/v1/persons/$PERSON_ID/account/sessions/revoke" \
  -H "Authorization: Bearer $TOKEN_ADMIN"
```

Attendu : la session de Marie est coupée (son jeton de rafraîchissement ne peut plus être utilisé
pour obtenir un nouveau jeton d'accès) et le journal d'audit contient `ACCOUNT_SESSIONS_REVOKED`.

## 7. Autorisations et indisponibilité de Keycloak

```bash
# 403 ACCESS_DENIED pour un Profil non Administrateur sur chaque action
curl -sS -o /dev/null -w "%{http_code}\n" -X POST \
  "http://localhost:8080/api/v1/persons/$PERSON_ID/account/profiles" \
  -H "Authorization: Bearer $TOKEN_MARIE" -H "Content-Type: application/json" \
  -d '{"profile":"PARENT_RESPONSABLE_LEGAL"}'
curl -sS -o /dev/null -w "%{http_code}\n" -X DELETE \
  "http://localhost:8080/api/v1/persons/$PERSON_ID/account/profiles/INTERVENANT" \
  -H "Authorization: Bearer $TOKEN_MARIE"
curl -sS -o /dev/null -w "%{http_code}\n" -X POST \
  "http://localhost:8080/api/v1/persons/$PERSON_ID/account/deactivate" \
  -H "Authorization: Bearer $TOKEN_MARIE"
curl -sS -o /dev/null -w "%{http_code}\n" -X POST \
  "http://localhost:8080/api/v1/persons/$PERSON_ID/account/reactivate" \
  -H "Authorization: Bearer $TOKEN_MARIE"
curl -sS -o /dev/null -w "%{http_code}\n" -X POST \
  "http://localhost:8080/api/v1/persons/$PERSON_ID/account/sessions/revoke" \
  -H "Authorization: Bearer $TOKEN_MARIE"

# 503 IDENTITY_PROVIDER_UNAVAILABLE et état inchangé si Keycloak est arrêté
docker compose stop keycloak
curl -sS -o /tmp/keycloak-down.json -w "%{http_code}\n" -X POST \
  "http://localhost:8080/api/v1/persons/$PERSON_ID/account/deactivate" \
  -H "Authorization: Bearer $TOKEN_ADMIN"
cat /tmp/keycloak-down.json
docker compose start keycloak
```

Attendu : `403` pour Marie sur toutes les actions et entrées `ACCESS_DENIED` dans le journal
d'audit ; `503 IDENTITY_PROVIDER_UNAVAILABLE` si l'API Admin Keycloak est indisponible, le Compte
utilisateur restant `ACTIVE` en base et aucune entrée d'audit n'étant ajoutée.

## 8. Journal d'audit et intégrité de la chaîne

```bash
curl -sS -H "Authorization: Bearer $TOKEN_ADMIN" \
  "http://localhost:8080/api/v1/audit-log?size=100" \
  | python -c "import sys,json; [print(i['eventType'], i['actor'], i['details']) for i in json.load(sys.stdin)['items']]"
docker compose run --rm backend --unify.audit.verify.enabled=true
```

Attendu : les événements `ACCOUNT_CREATED`, `ACCOUNT_PROFILES_CHANGED`, `ACCOUNT_DISABLED`,
`ACCOUNT_REACTIVATED` et `ACCOUNT_SESSIONS_REVOKED` sont présents avec l'acteur et la Personne
pseudonymisée, et la chaîne d'audit est valide.
