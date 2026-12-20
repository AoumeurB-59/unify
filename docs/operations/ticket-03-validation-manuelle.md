# Validation manuelle — ticket 03 (authentification Keycloak)

Mode opératoire complet pour tester manuellement l'authentification déléguée à Keycloak : realm
en code, politique de mots de passe, sessions, MFA TOTP et codes de secours, thème français/arabe
RTL, e-mails techniques dans Mailpit, SPA Web en Authorization Code + PKCE et API resource server.
Toutes les commandes sont à lancer depuis **Git Bash** à la racine du dépôt (`unify`).

## 0. Prérequis

1. Docker Desktop démarré (`docker info --format '{{.ServerVersion}}'`).
2. Java 25, Node 24, npm 11.
3. Environnement local :

   ```bash
   cp .env.example .env
   ```

   `.env.example` contient les valeurs de développement : `KEYCLOAK_BACKEND_CLIENT_SECRET`,
   `KEYCLOAK_PUBLIC_URL=http://localhost:8180`, `WEB_BASE_URL=http://localhost:5173`,
   `SMTP_HOST=mailpit`, `SMTP_PORT=1025`, `SMTP_FROM=no-reply@unify.local`, `SMTP_SSL=false`, etc.

## 1. Vérifications automatisées

```bash
./mvnw -B verify
cd web && npm run lint && npm run format:check && npm run typecheck \
  && npm run test:coverage && npm run build && npm run test:e2e && cd ..
cd mobile && npm run typecheck && cd ..
cp .env.example .env && docker compose config --quiet
```

Attendu :

- Backend **BUILD SUCCESS** : `MfaPolicyTest` (MFA obligatoire pour Administrateur et Personnel
  administratif, facultative sinon, union des Profils), `KeycloakAdminAdapterTest` (jeton client
  credentials, révocation via `POST .../users/{sub}/logout`, exigence TOTP via `CONFIGURE_TOTP`,
  idempotence), `ResourceServerSecurityTest` (401 sans jeton / jeton invalide, expiré, mauvaise
  clé, mauvais émetteur ; 200 avec jeton valide ; endpoints publics ; CORS),
  `KeycloakRealmConfigurationTest` (contrat du realm en code) et `KeycloakRealmIntegrationTest`
  (import réel du realm dans un conteneur Keycloak Testcontainers : résolution des variables
  d'environnement, thème FR/AR RTL, politique de mot de passe + blacklist locale, API Admin avec
  le client de service, révocation de session).
- Frontend : tests Vitest de la configuration OIDC (`response_type=code`, aucun secret client),
  du client `OidcAuthClient` et de l'interface de connexion ; couverture ≥ 80 %.
- Mobile : `npm run typecheck` OK.

## 2. Démarrer la pile et vérifier l'import du realm

```bash
docker compose up -d --build
docker compose logs keycloak | grep -E "Realm 'unify' imported|Import finished successfully|Loading denylist finished"
```

Attendu : `Realm 'unify' imported`, `Import finished successfully` et `Loading denylist finished`
(41 mots de passe locaux). `docker compose ps` doit montrer `postgres`, `keycloak` et `mailpit`
`healthy`. Le premier démarrage de Keycloak prend 1 à 3 minutes (augmentation Quarkus + import).

## 3. Vérifier la configuration du realm (API Admin)

```bash
KC_ADMIN_TOKEN=$(curl -fsS -X POST http://localhost:8180/realms/master/protocol/openid-connect/token \
  -d grant_type=password -d client_id=admin-cli \
  -d username=admin -d password=change-me-local-dev \
  | python -c "import sys,json; print(json.load(sys.stdin)['access_token'])")
curl -fsS -H "Authorization: Bearer $KC_ADMIN_TOKEN" http://localhost:8180/admin/realms/unify \
  | python -c "import sys,json; r=json.load(sys.stdin); print({k:r.get(k) for k in ['registrationAllowed','loginWithEmailAllowed','registrationEmailAsUsername','resetPasswordAllowed','verifyEmail','accessTokenLifespan','ssoSessionIdleTimeout','ssoSessionMaxLifespan','revokeRefreshToken','refreshTokenMaxReuse','actionTokenGeneratedByUserLifespan','bruteForceProtected','permanentLockout','failureFactor','passwordPolicy','eventsEnabled','adminEventsEnabled','internationalizationEnabled','supportedLocales','defaultLocale','loginTheme','emailTheme','otpPolicyType','otpPolicyAlgorithm','browserFlow']})"
curl -fsS -H "Authorization: Bearer $KC_ADMIN_TOKEN" http://localhost:8180/admin/realms/unify/identity-provider/instances
# attendu : []
```

Attendu :

- `registrationAllowed` : `false` ; une seule fédération possible : aucune (`[]`) ;
- `accessTokenLifespan` : `900` (15 min), `ssoSessionIdleTimeout` : `2592000` (30 jours),
  `ssoSessionMaxLifespan` : `7776000` (90 jours) ;
- `revokeRefreshToken` : `true`, `refreshTokenMaxReuse` : `0` ;
- `actionTokenGeneratedByUserLifespan` : `3600` (lien de réinitialisation 1 h, à usage unique) ;
- `bruteForceProtected` : `true`, `permanentLockout` : `false`, `failureFactor` : `5` ;
- `passwordPolicy` : `length(12) and hashAlgorithm(argon2) and passwordBlacklist(compromised-passwords.txt)`
  (pas de politique d'expiration périodique) ;
- `eventsEnabled` : `true`, `adminEventsEnabled` : `true` ;
- `supportedLocales` : `['ar', 'fr']`, `defaultLocale` : `fr`, `loginTheme` / `emailTheme` :
  `unify` ;
- `browserFlow` : `unify-browser` (TOTP **ou** code de secours en alternatives).

Clients :

```bash
curl -fsS -H "Authorization: Bearer $KC_ADMIN_TOKEN" http://localhost:8180/admin/realms/unify/clients \
  | python -c "import sys,json; [print(c['clientId'], 'public=', c.get('publicClient'), 'std=', c.get('standardFlowEnabled'), 'pkce=', c.get('attributes',{}).get('pkce.code.challenge.method'), 'redirects=', c.get('redirectUris')) for c in json.load(sys.stdin)]"
```

Attendu notamment : `unify-web` et `unify-mobile` publics, `standardFlowEnabled=true`,
`pkce.code.challenge.method=S256`, aucun secret ; `unify-backend` confidentiel avec
`serviceAccountsEnabled=true` et portée `kc-admin-api`.

## 4. Politique de mot de passe et Argon2id

Créer un utilisateur de test puis tenter plusieurs mots de passe via l'API Admin :

```bash
curl -fsS -X POST -H "Authorization: Bearer $KC_ADMIN_TOKEN" -H "Content-Type: application/json" \
  http://localhost:8180/admin/realms/unify/users \
  -d '{"username":"test.user@example.test","email":"test.user@example.test","enabled":true,"emailVerified":true}'
USER_ID=$(curl -fsS -H "Authorization: Bearer $KC_ADMIN_TOKEN" \
  "http://localhost:8180/admin/realms/unify/users?email=test.user@example.test&exact=true" \
  | python -c "import sys,json; print(json.load(sys.stdin)[0]['id'])")
# Trop court -> 400 invalidPasswordMinLengthMessage
curl -sS -X PUT -H "Authorization: Bearer $KC_ADMIN_TOKEN" -H "Content-Type: application/json" \
  "http://localhost:8180/admin/realms/unify/users/$USER_ID/reset-password" \
  -d '{"type":"password","value":"court123","temporary":false}'
# Blacklist local -> 400 invalidPasswordBlacklistedMessage
curl -sS -X PUT -H "Authorization: Bearer $KC_ADMIN_TOKEN" -H "Content-Type: application/json" \
  "http://localhost:8180/admin/realms/unify/users/$USER_ID/reset-password" \
  -d '{"type":"password","value":"password1234","temporary":false}'
# Mot de passe valide -> 204
curl -sS -o /dev/null -w "%{http_code}\n" -X PUT -H "Authorization: Bearer $KC_ADMIN_TOKEN" \
  -H "Content-Type: application/json" \
  "http://localhost:8180/admin/realms/unify/users/$USER_ID/reset-password" \
  -d '{"type":"password","value":"Phrase-de-passe-Unify-2026!","temporary":false}'
```

Vérifier le hachage Argon2id stocké par Keycloak :

```bash
docker compose exec -T postgres psql -U unify -d keycloak -c \
  "select credential_data::json->>'algorithm' as algorithm from credential where user_id = (select id from user_entity where username='test.user@example.test');"
# attendu : argon2 (Argon2id, paramètres par défaut Keycloak m=7168 Kio, t=5, p=1)
```

## 5. Connexion SPA, déconnexion, réinitialisation et e-mails (FR/AR)

Démarrer la SPA et le backend hors conteneurs si besoin (ou `docker compose up -d backend web`) :

```bash
cd web && npm run dev -- --port 5173 --strictPort &
```

1. Ouvrir http://localhost:5173, cliquer sur **Se connecter**.
2. Dans l'onglet réseau, l'URL d'autorisation Keycloak contient `response_type=code`,
   `client_id=unify-web`, `code_challenge=...`, `code_challenge_method=S256`, sans
   `client_secret`.
3. L'écran de connexion affiche le logo et le nom **Unify** (thème `unify`). Choisir la langue
   **العربية (Arabe)** : la page passe en `lang="ar" dir="rtl"` avec les textes arabes.
4. Cliquer sur **Mot de passe oublié ?**, saisir `test.user@example.test`, valider.
5. Dans Mailpit (http://localhost:8025) : e-mail reçu avec l'objet
   « Unify — Réinitialisation de votre mot de passe », expéditeur `no-reply@unify.local`.
   Le lien contient un jeton d'action dont `exp - iat = 3600` (1 heure).
6. Ouvrir le lien, définir un nouveau mot de passe conforme, valider. Rouvrir le même lien : il est
   refusé (usage unique, « Action expirée »).
7. Se connecter via la SPA avec le nouveau mot de passe : l'espace affiche
   « Connecté en tant que … » ; cliquer sur **Se déconnecter** ramène au bouton **Se connecter**.
8. Pour l'arabe : renseigner l'attribut `locale=ar` de l'utilisateur via l'API Admin puis
   redemander un e-mail ; l'e-mail est émis en arabe avec `lang="ar" dir="rtl"` et un objet
   « Unify — … » en arabe.

## 6. MFA TOTP, codes de secours et code de secours à usage unique

1. Créer un utilisateur avec l'action requise `CONFIGURE_TOTP` :

   ```bash
   curl -fsS -X POST -H "Authorization: Bearer $KC_ADMIN_TOKEN" -H "Content-Type: application/json" \
     http://localhost:8180/admin/realms/unify/users \
     -d '{"username":"mfa.user@example.test","email":"mfa.user@example.test","enabled":true,"emailVerified":true,"requiredActions":["CONFIGURE_TOTP"]}'
   ```

   Définir un mot de passe valide via `reset-password` (comme à l'étape 4).
2. Se connecter via la SPA : Keycloak affiche l'écran de configuration TOTP (thémé Unify) avec QR
   code. Scanner le QR code avec une application d'authentification (ou saisir la clé manuelle),
   saisir le code à 6 chiffres et un nom d'appareil, valider.
3. L'écran **Codes de récupération** s'affiche : 12 codes sont présentés **une seule fois**
   (avertissement explicite), avec impression/téléchargement/copie. Cocher la confirmation et
   valider ; la session SPA s'ouvre.
4. Se déconnecter, se reconnecter : le second facteur est demandé. Saisir un code TOTP de
   l'application : connexion réussie.
5. Se déconnecter, se reconnecter, cliquer sur **Essayer une autre méthode**, choisir
   l'authentification par code de secours, saisir un code de récupération : connexion réussie.
6. Réutiliser le même code de secours : il est refusé (usage unique).
7. Régénération : ouvrir http://localhost:8180/realms/unify/account/, section de sécurité /
   codes de récupération, générer de nouveaux codes (affichés une seule fois).
8. Mécanisme MFA obligatoire par Profil : vérifier que `Profile` et `MfaPolicy` marquent
   Administrateur et Personnel administratif comme obligatoires (tests `MfaPolicyTest`), et que
   `IdentityProviderPort.requireMfa(subject)` ajoute `CONFIGURE_TOTP` aux actions requises de
   l'utilisateur Keycloak ; il sera appelé lors de l'attribution des Profils (tickets 09 et 10).

## 7. API resource server et révocation via l'API Admin

```bash
# Endpoints publics sans jeton
curl -s -o /dev/null -w "health=%{http_code}\n" http://localhost:8080/api/v1/health
curl -s -o /dev/null -w "actuator readiness=%{http_code}\n" http://localhost:8080/actuator/health/readiness
# Endpoint protégé sans jeton / avec jeton invalide -> 401
curl -s -o /dev/null -w "info sans jeton=%{http_code}\n" http://localhost:8080/actuator/info
curl -s -o /dev/null -w "info jeton invalide=%{http_code}\n" -H "Authorization: Bearer invalide" http://localhost:8080/actuator/info

# Jeton réel Keycloak (client de test admin-cli en développement) puis endpoint protégé -> 200
TOKEN=$(curl -fsS -X POST http://localhost:8180/realms/unify/protocol/openid-connect/token \
  -d grant_type=password -d client_id=admin-cli -d username=test.user@example.test \
  -d 'password=Phrase-de-passe-Unify-2026!' -d scope=openid \
  | python -c "import sys,json; print(json.load(sys.stdin)['access_token'])")
curl -s -o /dev/null -w "info avec jeton=%{http_code}\n" -H "Authorization: Bearer $TOKEN" http://localhost:8080/actuator/info

# Révocation à distance par le client de service (API Admin)
SA_TOKEN=$(curl -fsS -X POST http://localhost:8180/realms/unify/protocol/openid-connect/token \
  -d grant_type=client_credentials -d client_id=unify-backend -d client_secret=change-me-local-dev \
  | python -c "import sys,json; print(json.load(sys.stdin)['access_token'])")
REFRESH=$(curl -fsS -X POST http://localhost:8180/realms/unify/protocol/openid-connect/token \
  -d grant_type=password -d client_id=admin-cli -d username=test.user@example.test \
  -d 'password=Phrase-de-passe-Unify-2026!' | python -c "import sys,json; print(json.load(sys.stdin)['refresh_token'])")
curl -s -o /dev/null -w "logout admin=%{http_code}\n" -X POST \
  -H "Authorization: Bearer $SA_TOKEN" \
  "http://localhost:8180/admin/realms/unify/users/$USER_ID/logout"
# Le refresh token est révoqué : invalid_grant / Session not active
curl -sS -X POST http://localhost:8180/realms/unify/protocol/openid-connect/token \
  -d grant_type=refresh_token -d client_id=admin-cli -d "refresh_token=$REFRESH"
```

Vérifier enfin que les événements Keycloak sont enregistrés en secours :

```bash
curl -fsS -H "Authorization: Bearer $KC_ADMIN_TOKEN" "http://localhost:8180/admin/realms/unify/events?max=5"
```

## 8. Squelette mobile

Vérifier `mobile/src/auth/oidcClient.ts` (client public `unify-mobile`, `responseType: 'code'`,
`usePkce: true`, `tokenEndpointAuthMethod: 'none'`, URI `unifymobile://auth/callback`) et le
schéma `unifymobile` dans `mobile/app.json` ; `cd mobile && npm run typecheck` passe. Aucun écran
n'est ajouté au lot 1.

## 9. Arrêt

```bash
docker compose down          # conserve les données ; le realm reste importé
docker compose down -v       # réinitialise PostgreSQL (dont le realm) et l'observabilité
```
