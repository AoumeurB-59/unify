# Validation manuelle — ticket 06 (amorçage du premier Administrateur)

Mode opératoire pour tester la commande d'initialisation idempotente du premier **Compte
utilisateur** Administrateur (ADR 0032) : création dans Keycloak via l'API Admin sans mot de passe
codé en dur, lien d'activation à usage unique reçu dans Mailpit, création du Compte utilisateur
lié par `sub` avec les Profils `ADMINISTRATEUR` et `ELEVE_ADHERENT`, relance sans doublon et accès
aux endpoints réservés au Profil Administrateur. Toutes les commandes sont à lancer depuis **Git
Bash** à la racine du dépôt (`unify`).

## 0. Prérequis

1. Docker Desktop démarré (`docker info --format '{{.ServerVersion}}'`).
2. Java 25.
3. Environnement local : `cp .env.example .env` (valeurs de développement uniquement).
4. Une base vierge de tout Compte Administrateur. Pour repartir d'un état neuf :
   `docker compose down -v` (supprime les volumes locaux de développement).

## 1. Vérifications automatisées

```bash
./mvnw -B verify
```

Attendu — en plus des tests des tickets précédents :

- `BootstrapFirstAdministratorUseCaseTest` : création de la Personne, création de l'utilisateur
  Keycloak, exigence MFA et envoi du lien d'activation, enregistrement du Compte lié par `sub`
  avec `ADMINISTRATEUR` et `ELEVE_ADHERENT` ; relance avec un Administrateur existant sans aucun
  doublon ; réutilisation d'une Personne ou d'un utilisateur Keycloak existants (reprise après
  échec) ; refus en cas de conflit ; aucun Compte enregistré si l'e-mail d'activation échoue ;
- `KeycloakAdminAdapterTest` : recherche exacte par e-mail, création d'utilisateur sans mot de passe
  avec actions requises `UPDATE_PASSWORD`/`VERIFY_EMAIL` (identifiant lu dans l'en-tête `Location`,
  repli par recherche e-mail), envoi de l'action `execute-actions-email` ;
- `JpaUserAccountRepositoryAdapterTest` et `JpaPersonRepositoryAdapterTest` : recherche d'un compte
  par Profil et d'une Personne par e-mail ;
- `BootstrapAdminRunnerTest`, `UnifyApplicationTest`, `IdentityPersonBridgeConfigurationTest` et
  `FindOrCreatePersonUseCaseTest` : lecture des paramètres de la commande, validation des données,
  mode sans serveur HTTP, pont identité ↔ Personne et provisionnement de la Personne ;
- `BootstrapAdministratorIntegrationTest` (Testcontainers PostgreSQL + API Admin Keycloak
  simulée + jeton Keycloak signé) : la commande s'exécute au démarrage, crée la Personne et le
  Compte en base, sollicite l'API Admin (sans mot de passe), relancée elle ne crée aucun doublon,
  et le sujet de l'Administrateur accède via l'API à `/api/v1/me` et aux endpoints Personne
  réservés à son Profil (`200`, `401` sans jeton) ;
- `BootstrapAdministratorFailureIntegrationTest` : si l'envoi du lien d'activation échoue, la
  transaction est annulée et aucune Personne, aucun Compte ni aucun Profil n'est laissé en base ;
- `KeycloakRealmIntegrationTest` : sur le realm Keycloak réel et Mailpit, création d'utilisateur via
  le client de service `unify-backend`, exigence MFA `CONFIGURE_TOTP` et réception de l'e-mail
  « Unify — Action requise sur votre compte » contenant un lien `login-actions/action-token`.

## 2. Démarrer la pile

```bash
docker compose up -d --build
docker compose ps
```

Attendu : `postgres`, `keycloak`, `mailpit`, `backend`, `web` (et la pile d'observabilité) sont
démarrés ; attendre que `postgres`, `keycloak`, `mailpit` et `backend` soient `healthy`.

## 3. Exécuter la commande d'amorçage

```bash
docker compose run --rm backend \
  --unify.bootstrap.enabled=true \
  --unify.bootstrap.email=admin.premier@example.test \
  --unify.bootstrap.last-name=Admin \
  --unify.bootstrap.first-name=Premier \
  --unify.bootstrap.birth-date=1980-01-01 \
  --unify.bootstrap.phone="+33 6 00 00 00 00"
```

Attendu :

- le processus se termine avec le code `0` sans démarrer de serveur HTTP ;
- un log `Premier Administrateur créé : compte=..., personne=..., sujet=... ; lien d'activation
  envoyé par e-mail.` est affiché ;
- dans l'application, la Personne et le Compte utilisateur sont créés avec les bons Profils :

  ```bash
  docker compose exec -T postgres psql -U unify -d unify -c \
    "SELECT p.email, p.last_name, p.first_name, a.subject, a.status, a.invitation_status, \
            string_agg(up.profile, ',' ORDER BY up.profile) AS profils \
     FROM user_accounts a \
     JOIN persons p ON p.id = a.person_id \
     JOIN user_account_profiles up ON up.user_account_id = a.id \
     GROUP BY p.email, p.last_name, p.first_name, a.subject, a.status, a.invitation_status"
  ```

  Attendu : une ligne avec `admin.premier@example.test`, `Admin`, `Premier`, un `subject` UUID
  Keycloak, `ACTIVE`, `PENDING` et les profils `ADMINISTRATEUR,ELEVE_ADHERENT` ;

- dans Keycloak, l'utilisateur existe **sans mot de passe**, avec les actions requises
  `UPDATE_PASSWORD`, `VERIFY_EMAIL` et `CONFIGURE_TOTP` :

  ```bash
  KC_ADMIN_TOKEN=$(curl -fsS -X POST http://localhost:8180/realms/master/protocol/openid-connect/token \
    -d grant_type=password -d client_id=admin-cli \
    -d username=admin -d password=change-me-local-dev \
    | python -c "import sys,json; print(json.load(sys.stdin)['access_token'])")
  USER_ID=$(curl -fsS -H "Authorization: Bearer $KC_ADMIN_TOKEN" \
    "http://localhost:8180/admin/realms/unify/users?email=admin.premier@example.test&exact=true" \
    | python -c "import sys,json; print(json.load(sys.stdin)[0]['id'])")
  curl -fsS -H "Authorization: Bearer $KC_ADMIN_TOKEN" \
    "http://localhost:8180/admin/realms/unify/users/$USER_ID" \
    | python -c "import sys,json; u=json.load(sys.stdin); print(u.get('email'), u.get('requiredActions'), 'emailVerified=', u.get('emailVerified'))"
  curl -fsS -H "Authorization: Bearer $KC_ADMIN_TOKEN" \
    "http://localhost:8180/admin/realms/unify/users/$USER_ID/credentials"
  # attendu : [] (aucun mot de passe enregistré avant activation)
  ```

## 4. Vérifier l'idempotence

Relancer exactement la même commande :

```bash
docker compose run --rm backend \
  --unify.bootstrap.enabled=true \
  --unify.bootstrap.email=admin.premier@example.test \
  --unify.bootstrap.last-name=Admin \
  --unify.bootstrap.first-name=Premier \
  --unify.bootstrap.birth-date=1980-01-01 \
  --unify.bootstrap.phone="+33 6 00 00 00 00"
```

Attendu :

- code `0` et log `Un Administrateur existe déjà : aucun doublon créé (compte=..., personne=...,
  sujet=...).` ;
- toujours une seule Personne, un seul Compte utilisateur et deux Profils :

  ```bash
  docker compose exec -T postgres psql -U unify -d unify -tAc \
    "SELECT (SELECT count(*) FROM persons), (SELECT count(*) FROM user_accounts), (SELECT count(*) FROM user_account_profiles)"
  # attendu : 1|1|2
  ```

- toujours un seul utilisateur Keycloak pour cet e-mail :

  ```bash
  curl -fsS -H "Authorization: Bearer $KC_ADMIN_TOKEN" \
    "http://localhost:8180/admin/realms/unify/users?email=admin.premier@example.test&exact=true" \
    | python -c "import sys,json; print(len(json.load(sys.stdin)))"
  # attendu : 1
  ```

## 5. Définir le mot de passe via le lien reçu

1. Ouvrir Mailpit : http://localhost:8025.
2. Ouvrir l'e-mail destiné à `admin.premier@example.test`, objet
   « Unify — Action requise sur votre compte », expéditeur `no-reply@unify.local`.
3. Ouvrir le lien d'action (`.../realms/unify/login-actions/action-token?...`). Définir un mot
   de passe conforme à la politique (12 caractères minimum, non présent dans la liste locale de
   mots de passe compromis, par exemple `Phrase-de-passe-Unify-2026!`), puis valider la
   vérification de l'e-mail si elle est proposée.
4. Rouvrir le même lien : il est refusé (jeton d'action à usage unique déjà consommé, « Action
   expirée »).

## 6. Se connecter, activer le MFA TOTP et accéder aux endpoints réservés

1. Ouvrir http://localhost:5173 et cliquer sur **Se connecter**.
2. Saisir `admin.premier@example.test` et le mot de passe défini à l'étape 5.
3. À la première connexion, Keycloak impose `CONFIGURE_TOTP` : scanner le QR code (ou saisir la
   clé manuelle) dans une application d'authentification, saisir le code à 6 chiffres, puis
   enregistrer les codes de secours affichés une seule fois et confirmer.
4. La SPA affiche « Connecté en tant que admin.premier@example.test ».
5. Dans l'onglet **Console** des outils de développement du navigateur, copier le jeton d'accès :

   ```js
   const key = Object.keys(sessionStorage).find((k) => k.startsWith('oidc.user:'));
   copy(JSON.parse(sessionStorage.getItem(key)).access_token);
   ```

6. Dans Git Bash, coller le jeton dans `TOKEN` puis appeler l'API :

   ```bash
   TOKEN='<coller le jeton>'
   # 200 : profil complet avec les Profils ADMINISTRATEUR et ELEVE_ADHERENT
   curl -sS -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/v1/me
   # 200 : l'Administrateur détient person/person/READ (liste paginée des Personnes)
   curl -sS -H "Authorization: Bearer $TOKEN" "http://localhost:8080/api/v1/persons?page=0&size=20"
   # 201 : création d'une Personne (permission person/person/CREATE)
   curl -sS -X POST http://localhost:8080/api/v1/persons \
     -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
     -d '{"lastName":"Martin","firstName":"Paul","birthDate":"1985-03-02","email":"paul.martin@example.test"}'
   # 401 sans jeton
   curl -s -o /dev/null -w "%{http_code}\n" http://localhost:8080/api/v1/me
   ```

Attendu : `GET /api/v1/me` retourne l'identité de l'administrateur, l'e-mail
`admin.premier@example.test` et les profils `["ADMINISTRATEUR","ELEVE_ADHERENT"]` ; les endpoints
Personne répondent `200`/`201` avec son jeton et `401` sans jeton.

## 7. Vérifier que les secrets proviennent de l'environnement

```bash
git ls-files .env
# attendu : aucune sortie (.env est ignoré)
grep -n "KEYCLOAK_BACKEND_CLIENT_SECRET" infra/keycloak/realm-unify.json
# attendu : "secret": "${KEYCLOAK_BACKEND_CLIENT_SECRET}"
grep -n -A5 "identity:" backend/app/src/main/resources/application.yml
# attendu : client-secret lu depuis KEYCLOAK_ADMIN_CLIENT_SECRET
```

Attendu : aucun mot de passe ni secret n'est codé en dur dans le dépôt ; la commande ne prend
aucun mot de passe en paramètre, et les identifiants du client de service `unify-backend` sont
fournis par `.env` / l'environnement de déploiement.
