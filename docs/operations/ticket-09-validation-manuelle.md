# Validation manuelle — ticket 09 (invitation d'un Compte utilisateur et activation par l'invité)

Mode opératoire pour tester l'invitation d'un **Compte utilisateur** depuis la fiche d'une
**Personne** (ADR 0021, ADR 0034) : création de l'utilisateur dans Keycloak via l'API Admin,
e-mail d'action à usage unique reçu dans Mailpit, définition du mot de passe et vérification de
l'e-mail, passage de l'invitation de `PENDING` à `ACCEPTED`, renvoi d'une invitation en attente,
refus d'une seconde invitation et d'un renvoi après acceptation, MFA TOTP obligatoire pour les
Profils à privilèges, trace dans le journal d'audit et comportement en cas d'indisponibilité de
l'API Admin Keycloak. Toutes les commandes sont à lancer depuis **Git Bash** à la racine du dépôt
(`unify`).

## 0. Prérequis

1. Docker Desktop démarré (`docker info --format '{{.ServerVersion}}'`).
2. Java 25.
3. Environnement local : `cp .env.example .env` (valeurs de développement uniquement).
4. Volume PostgreSQL recréé avec la migration du ticket 09 (`V9`) : en cas de doute,
   `docker compose down -v`.

## 1. Vérifications automatisées

```bash
./mvnw -B verify
```

Attendu — en plus des tests des tickets précédents :

- `UserAccountTest` : acceptation d'une invitation en attente sans changer identité ni Profils,
  acceptation idempotente ;
- `InviteUserAccountUseCaseTest` : permission `identity/account/CREATE` exigée, Profil self-service
  ajouté, refus des sélections de Profils vides ou nulles, Personne introuvable, une seule
  invitation par Personne, MFA exigé uniquement pour les Profils à privilèges, réutilisation d'un
  utilisateur Keycloak existant, conflit de sujet, aucun compte enregistré si l'e-mail d'activation
  échoue, événement d'audit `INVITATION_SENT` ;
- `ResendInvitationUseCaseTest` : permission `identity/account/UPDATE`, renvoi d'une invitation en
  attente avec `INVITATION_RESENT`, refus d'une invitation acceptée, aucun événement en cas
  d'échec Keycloak ;
- `GetUserAccountUseCaseTest`, `GetMyProfileUseCaseTest` : consultation du compte, acceptation de
  l'invitation à la première connexion authentifiée avec `INVITATION_ACCEPTED`, pas de double
  acceptation, compte désactivé refusé ;
- `KeycloakAdminAdapterTest` : enveloppement des erreurs HTTP et des indisponibilités réseau de
  l'API Admin dans `IdentityProviderException` explicite ;
- `UserAccountControllerTest` : réponses JSON, statuts `201`/`200`/`400`/`403`/`404`/`409`/`503` et
  codes stables (`VALIDATION_ERROR`, `PERSON_NOT_FOUND`, `ACCOUNT_ALREADY_EXISTS_FOR_PERSON`,
  `ACCOUNT_CONFLICT`, `INVITATION_ALREADY_ACCEPTED`, `IDENTITY_PROVIDER_UNAVAILABLE`) ;
- `UserAccountInvitationIntegrationTest` (PostgreSQL Testcontainers + API Admin Keycloak simulée +
  jeton Keycloak signé) : migration `V9`, invitation complète avec création Keycloak sans mot de
  passe, MFA `CONFIGURE_TOTP` ajouté pour `PERSONNEL_ADMINISTRATIF` seulement, e-mail d'activation
  `UPDATE_PASSWORD`/`VERIFY_EMAIL`, refus de la seconde invitation et du renvoi après acceptation,
  renvoi d'une invitation en attente, validation des requêtes, `401`/`403`, absence de compte en
  base si l'API Admin ou l'e-mail échoue, chaîne d'audit valide, documentation OpenAPI à
  l'exécution.

## 2. Démarrer la pile et disposer d'un Administrateur

```bash
docker compose up -d --build
docker compose ps
```

Attendre que `postgres`, `keycloak`, `mailpit` et `backend` soient `healthy`. Créer le premier
Administrateur s'il n'existe pas encore (voir `docs/operations/ticket-06-validation-manuelle.md`) :

```bash
docker compose run --rm backend \
  --unify.bootstrap.enabled=true \
  --unify.bootstrap.email=admin.premier@example.test \
  --unify.bootstrap.last-name=Admin \
  --unify.bootstrap.first-name=Premier \
  --unify.bootstrap.birth-date=1980-01-01 \
  --unify.bootstrap.phone="+33 6 00 00 00 00"
```

Définir son mot de passe via Mailpit, se connecter, activer le MFA TOTP, puis récupérer le jeton
d'accès de l'Administrateur (`TOKEN_ADMIN`). Créer une Personne à inviter et récupérer son
identifiant (`PERSON_ID`) :

```bash
curl -sS -X POST http://localhost:8080/api/v1/persons \
  -H "Authorization: Bearer $TOKEN_ADMIN" -H "Content-Type: application/json" \
  -d '{"lastName":"Dupont","firstName":"Marie","birthDate":"1992-04-15","email":"marie.dupont@example.test"}'
```

## 3. Inviter le Compte utilisateur

```bash
# 201 : invitation créée avec les Profils INTERVENANT + ELEVE_ADHERENT ajouté automatiquement
curl -sS -i -X POST "http://localhost:8080/api/v1/persons/$PERSON_ID/account" \
  -H "Authorization: Bearer $TOKEN_ADMIN" -H "Content-Type: application/json" \
  -d '{"profiles":["INTERVENANT"]}'

# 200 : état PENDING et Profils du compte
curl -sS -H "Authorization: Bearer $TOKEN_ADMIN" \
  "http://localhost:8080/api/v1/persons/$PERSON_ID/account"
```

Attendu :

- réponse `201 Created`, en-tête `Location: /api/v1/persons/$PERSON_ID/account`, corps avec
  `status=ACTIVE`, `invitationStatus=PENDING`, `profiles=["INTERVENANT","ELEVE_ADHERENT"]`,
  `createdAt` renseigné ;
- en base, un seul Compte utilisateur pour la Personne, `ACTIVE`, `PENDING`, lié au sujet Keycloak
  `sub` :

  ```bash
  docker compose exec -T postgres psql -U unify -d unify -c \
    "SELECT p.email, a.subject, a.status, a.invitation_status, \
            string_agg(up.profile, ',' ORDER BY up.profile) AS profils \
     FROM user_accounts a \
     JOIN persons p ON p.id = a.person_id \
     JOIN user_account_profiles up ON up.user_account_id = a.id \
     WHERE a.person_id = '$PERSON_ID' \
     GROUP BY p.email, a.subject, a.status, a.invitation_status"
  ```

- dans Keycloak, l'utilisateur existe sans mot de passe, avec les actions requises
  `UPDATE_PASSWORD` et `VERIFY_EMAIL` (et **sans** `CONFIGURE_TOTP` pour un Intervenant) :

  ```bash
  KC_ADMIN_TOKEN=$(curl -fsS -X POST http://localhost:8180/realms/master/protocol/openid-connect/token \
    -d grant_type=password -d client_id=admin-cli \
    -d username=admin -d password=change-me-local-dev \
    | python -c "import sys,json; print(json.load(sys.stdin)['access_token'])")
  USER_ID=$(curl -fsS -H "Authorization: Bearer $KC_ADMIN_TOKEN" \
    "http://localhost:8180/admin/realms/unify/users?email=marie.dupont@example.test&exact=true" \
    | python -c "import sys,json; print(json.load(sys.stdin)[0]['id'])")
  curl -fsS -H "Authorization: Bearer $KC_ADMIN_TOKEN" \
    "http://localhost:8180/admin/realms/unify/users/$USER_ID" \
    | python -c "import sys,json; u=json.load(sys.stdin); print(u.get('email'), u.get('requiredActions'), 'emailVerified=', u.get('emailVerified'))"
  curl -fsS -H "Authorization: Bearer $KC_ADMIN_TOKEN" \
    "http://localhost:8180/admin/realms/unify/users/$USER_ID/credentials"
  # attendu : [] (aucun mot de passe enregistré avant activation)
  ```

## 4. Lire l'e-mail dans Mailpit et activer le compte

1. Ouvrir Mailpit : http://localhost:8025.
2. Ouvrir l'e-mail destiné à `marie.dupont@example.test`, objet
   « Unify — Action requise sur votre compte », expéditeur `no-reply@unify.local`.
3. Ouvrir le lien d'action (`.../realms/unify/login-actions/action-token?...`). Définir un mot de
   passe conforme à la politique (12 caractères minimum, non compromis, par exemple
   `Phrase-de-passe-Unify-2026!`), puis valider la vérification de l'e-mail.
4. Se connecter à la SPA (http://localhost:5173) avec `marie.dupont@example.test` et ce mot de
   passe. L'Intervenant n'a pas de MFA TOTP imposé.
5. Récupérer son jeton (`TOKEN_MARIE`) depuis la console du navigateur puis appeler `GET /api/v1/me` :

   ```bash
   curl -sS -H "Authorization: Bearer $TOKEN_MARIE" http://localhost:8080/api/v1/me
   # 200 : profil avec les Profils INTERVENANT et ELEVE_ADHERENT
   curl -sS -H "Authorization: Bearer $TOKEN_ADMIN" \
     "http://localhost:8080/api/v1/persons/$PERSON_ID/account"
   # attendu : invitationStatus=ACCEPTED
   ```

Attendu : l'invitation passe de `PENDING` à `ACCEPTED` à la première connexion authentifiée ; le
journal d'audit contient `INVITATION_SENT` (acteur = sujet de l'Administrateur) puis
`INVITATION_ACCEPTED` (acteur = sujet de Marie), avec la Personne pseudonymisée et les Profils :

```bash
curl -sS -H "Authorization: Bearer $TOKEN_ADMIN" \
  "http://localhost:8080/api/v1/audit-log?eventType=INVITATION_SENT"
curl -sS -H "Authorization: Bearer $TOKEN_ADMIN" \
  "http://localhost:8080/api/v1/audit-log?eventType=INVITATION_ACCEPTED"
# ou en base
docker compose exec -T postgres psql -U unify -d unify -c \
  "SELECT sequence, actor, event_type, person_pseudonym, details FROM audit_logs \
   WHERE event_type LIKE 'INVITATION_%' ORDER BY sequence"
```

## 5. Renvoi d'invitation, unicité et refus

Créer une seconde Personne (`paul.martin@example.test`) puis :

```bash
# 201 : invitation initiale
curl -sS -X POST "http://localhost:8080/api/v1/persons/$PAUL_ID/account" \
  -H "Authorization: Bearer $TOKEN_ADMIN" -H "Content-Type: application/json" \
  -d '{"profiles":["PARENT_RESPONSABLE_LEGAL"]}'

# 409 ACCOUNT_ALREADY_EXISTS_FOR_PERSON : une seule invitation par Personne
curl -sS -o /tmp/invite2.json -w "%{http_code}\n" -X POST \
  "http://localhost:8080/api/v1/persons/$PAUL_ID/account" \
  -H "Authorization: Bearer $TOKEN_ADMIN" -H "Content-Type: application/json" \
  -d '{"profiles":["INTERVENANT"]}'
cat /tmp/invite2.json

# 200 : renvoi de l'invitation encore en attente (nouvel e-mail dans Mailpit)
curl -sS -X POST "http://localhost:8080/api/v1/persons/$PAUL_ID/account/invitation/resend" \
  -H "Authorization: Bearer $TOKEN_ADMIN"

# 409 INVITATION_ALREADY_ACCEPTED : renvoi refusé après acceptation de Marie
curl -sS -o /tmp/resend-accepted.json -w "%{http_code}\n" -X POST \
  "http://localhost:8080/api/v1/persons/$PERSON_ID/account/invitation/resend" \
  -H "Authorization: Bearer $TOKEN_ADMIN"
cat /tmp/resend-accepted.json
```

Attendu : un seul Compte utilisateur et un seul utilisateur Keycloak par Personne ; le renvoi
d'une invitation en attente ajoute `INVITATION_RESENT` dans le journal d'audit et un nouvel e-mail
dans Mailpit ; le renvoi après acceptation est refusé en `409`.

## 6. MFA TOTP obligatoire pour un Profil à privilèges

Créer une troisième Personne (`claire.petit@example.test`) et l'inviter avec le Profil
`PERSONNEL_ADMINISTRATIF` :

```bash
curl -sS -X POST "http://localhost:8080/api/v1/persons/$CLAIRE_ID/account" \
  -H "Authorization: Bearer $TOKEN_ADMIN" -H "Content-Type: application/json" \
  -d '{"profiles":["PERSONNEL_ADMINISTRATIF"]}'
```

Attendu :

- dans Keycloak, l'utilisateur porte les actions requises `UPDATE_PASSWORD`, `VERIFY_EMAIL` et
  `CONFIGURE_TOTP` ;
- l'e-mail d'action ne demande que `UPDATE_PASSWORD` et `VERIFY_EMAIL` ; à la première connexion
  après activation, Keycloak impose `CONFIGURE_TOTP` avant d'ouvrir la session (codes de secours
  proposés à l'enregistrement) ;
- pour les Profils non privilégiés (Intervenant, Élève / Adhérent, Parent / Responsable légal),
  le MFA n'est pas imposé ; il peut être activé volontairement depuis le compte Keycloak.

## 7. Validation et autorisations

```bash
# 400 VALIDATION_ERROR (aucun Profil choisi)
curl -sS -o /tmp/empty-profiles.json -w "%{http_code}\n" -X POST \
  "http://localhost:8080/api/v1/persons/$PERSON_ID/account" \
  -H "Authorization: Bearer $TOKEN_ADMIN" -H "Content-Type: application/json" \
  -d '{"profiles":[]}'
cat /tmp/empty-profiles.json

# 403 ACCESS_DENIED (Profil non Administrateur) ; 401 sans jeton
curl -sS -o /dev/null -w "%{http_code}\n" -X POST \
  "http://localhost:8080/api/v1/persons/$PERSON_ID/account" \
  -H "Authorization: Bearer $TOKEN_MARIE" -H "Content-Type: application/json" \
  -d '{"profiles":["INTERVENANT"]}'
curl -sS -o /dev/null -w "%{http_code}\n" -X POST \
  "http://localhost:8080/api/v1/persons/$PERSON_ID/account" \
  -H "Content-Type: application/json" -d '{"profiles":["INTERVENANT"]}'
```

## 8. Indisponibilité de l'API Admin Keycloak

Créer une quatrième Personne (`hugo.moreau@example.test`) puis arrêter Keycloak :

```bash
docker compose stop keycloak
curl -sS -o /tmp/keycloak-down.json -w "%{http_code}\n" -X POST \
  "http://localhost:8080/api/v1/persons/$HUGO_ID/account" \
  -H "Authorization: Bearer $TOKEN_ADMIN" -H "Content-Type: application/json" \
  -d '{"profiles":["INTERVENANT"]}'
cat /tmp/keycloak-down.json
docker compose start keycloak
```

Attendu : `503` avec `code=IDENTITY_PROVIDER_UNAVAILABLE` et un message explicite ; aucun Compte
utilisateur n'est enregistré pour Hugo en base et aucune entrée `INVITATION_SENT` n'est ajoutée au
journal d'audit. Une fois Keycloak redémarré, relancer l'invitation aboutit normalement (`201`).
