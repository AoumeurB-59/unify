# Validation manuelle — ticket 20 (parcours E2E Playwright sur pile réelle)

Mode opératoire pour vérifier le parcours de bout en bout du lot 1 contre la pile Docker Compose
réelle (PostgreSQL, Keycloak, Mailpit, backend, worker, Web) : amorçage du premier Administrateur,
activation par e-mail, MFA TOTP obligatoire, création d'une Personne, invitation d'un Compte
utilisateur, autorisations `200`/`403`/`401`, révocation de sessions, journal d'audit, bascule
arabe/RTL, historique des connexions alimenté par le SPI Keycloak et en-têtes nginx. Toutes les
commandes sont à lancer depuis **Git Bash** à la racine du dépôt (`unify`).

## 0. Prérequis

1. Docker Desktop démarré (`docker info --format '{{.ServerVersion}}'`) et ports libres : `5432`,
   `8180`, `8025`, `1025`, `8080`, `8081`, `5173`.
2. Java 25, Node 24 et npm 11.
3. Dépendances Web installées et Chromium disponible :

   ```bash
   cd web
   npm ci
   npx playwright install chromium
   cd ..
   ```

4. Aucun autre `docker compose up` en cours : le script E2E réinitialise les volumes de la pile de
   développement (`down -v`) avant de la reconstruire. Le fichier `e2e.env` versionné ne contient
   que des valeurs jetables locales (démonstration désactivée, premier Administrateur
   `admin.premier@example.test`, mot de passe de bootstrap absent : le lien d'action arrive dans
   Mailpit).

## 1. Vérifications automatisées

```bash
cd web
npm run typecheck
npm run lint
npm run format:check
npm test
npm run test:e2e        # Playwright rapide sans Docker : fumée + parcours API interceptée
npm run test:e2e:compose # parcours complet sur pile Docker Compose fraîche (à la demande)
```

Attendu :

- `test:e2e` exécute la fumée `e2e/smoke.spec.ts` et les parcours rapides sans Docker avec API
  interceptée (`login-fast`, `authenticated-fast`, `arabic-fast`) ; les specs du sous-dossier
  `compose/` et `perf/` sont ignorées par `web/playwright.config.ts` ;
- `npm run test:e2e:compose` détruit les volumes (`docker compose --env-file e2e.env down -v`),
  démarre les six services cœur (`postgres`, `keycloak`, `mailpit`, `backend`, `worker`, `web`) et
  attend leur santé, puis exécute un unique spec sérial `web/e2e/compose/journey.spec.ts` dont
  chaque étape est un `test.step` :
  1. Administrateur amorcé (`admin.premier@example.test`) : e-mail d'action lu dans Mailpit, mot de
     passe défini via le lien, connexion à la SPA, `CONFIGURE_TOTP` (MFA obligatoire pour
     `ADMINISTRATEUR`), reconnexion avec code TOTP calculé localement, tableau de bord ;
  2. création dans l'UI d'une Personne `invite.e2e@example.test` puis invitation de son Compte
     utilisateur avec le Profil `PERSONNEL_ADMINISTRATIF` (case à cocher, `Élève / Adhérent`
     conservé par défaut) ;
  3. invité dans un contexte navigateur séparé : e-mail d'activation Mailpit, mot de passe,
     connexion, `CONFIGURE_TOTP` (MFA obligatoire pour `PERSONNEL_ADMINISTRATIF`), reconnexion avec
     code TOTP, tableau de bord sans navigation d'administration ;
  4. `GET /api/v1/me` → `200` avec le jeton porteur de l'invité, `403 ACCESS_DENIED` sur
     `/api/v1/audit-log` et `/api/v1/persons`, appel sans jeton → `401` ;
  5. révocation des sessions de l'invité par l'Administrateur depuis la fiche Personne (dialogue de
     confirmation), puis appel authentifié suivant de l'invité → `401` ;
  6. journal d'audit (`/audit`) : traces `FIRST_ADMINISTRATOR_BOOTSTRAPPED`, `ACCOUNT_CREATED`,
     `INVITATION_SENT`, `INVITATION_ACCEPTED`, `ACCOUNT_SESSIONS_REVOKED`, `ACCESS_DENIED`,
     `LOGIN_SUCCEEDED` (événements SPI) ;
  7. bascule de langue en arabe : `dir="rtl"`, `lang="ar"` et textes arabes sur l'interface ;
  8. l'invité se reconnecte et consulte `/profil` : `LoginHistorySection` affiche les connexions
     remontées par le SPI Keycloak (attente si nécessaire) ;
  9. en-têtes nginx vérifiés sur une réponse Web : `X-Content-Type-Options: nosniff`,
     `X-Frame-Options: DENY`, `Referrer-Policy: strict-origin-when-cross-origin`,
     `Permissions-Policy: camera=(), microphone=(), geolocation=()`.
- En cas d'échec, Playwright conserve capture d'écran, trace et contexte d'erreur dans
  `web/test-results/` ; les journaux de la pile restent consultables (`docker compose --env-file
  e2e.env logs backend`, `keycloak`, `web`…).

> Le premier démarrage de Keycloak après `down -v` (augmentation Quarkus, schéma et import du
> realm) peut prendre plusieurs minutes sur un poste lent : le script attend la santé des services
> avec un délai de 20 minutes et les healthchecks disposent d'une période de démarrage adaptée.

## 2. Rejouer le parcours manuellement (optionnel)

1. Démarrer une pile fraîche sans démonstration :

   ```bash
   docker compose --env-file e2e.env down -v --remove-orphans
   docker compose --env-file e2e.env up -d --build --wait \
     postgres keycloak mailpit backend worker web
   ```

2. Ouvrir Mailpit (http://localhost:8025) : l'e-mail « Unify — Action requise sur votre compte »
   destiné à `admin.premier@example.test` est présent. Ouvrir le lien, cliquer sur « Cliquez ici
   pour continuer », définir un mot de passe conforme (12 caractères minimum, non compromis, par
   exemple `Phrase-de-passe-Unify-2026!`).
3. Ouvrir http://localhost:5173, cliquer sur « Se connecter », saisir `admin.premier@example.test`
   et le mot de passe : Keycloak impose `CONFIGURE_TOTP` (clé secrète lue sur la page, ou QR code),
   puis affiche les codes de récupération à confirmer. Se déconnecter et se reconnecter : le code
   TOTP à 6 chiffres (30 s, HmacSHA1) est demandé avant d'afficher le tableau de bord.
4. Dans « Personnes », créer une Personne (`invite.manuel@example.test` par exemple) puis, sur sa
   fiche, cocher uniquement `Personnel administratif` en plus d'`Élève / Adhérent` et envoyer
   l'invitation.
5. Dans une fenêtre de navigation privée (contexte séparé), ouvrir le lien reçu dans Mailpit pour
   `invite.manuel@example.test`, définir le mot de passe, se connecter, configurer le TOTP puis se
   reconnecter avec un code : le tableau de bord affiche le Profil `Personnel administratif` et ne
   propose ni « Personnes », ni « Journal d'audit », ni « Matrice des permissions ».
6. Copier le jeton de l'invité depuis `sessionStorage` (clé `oidc.user:…`) et vérifier :

   ```bash
   TOKEN_INVITE='<jeton>'
   curl -s -o /dev/null -w '%{http_code}\n' -H "Authorization: Bearer $TOKEN_INVITE" \
     http://localhost:8080/api/v1/me               # 200
   curl -s -o /dev/null -w '%{http_code}\n' -H "Authorization: Bearer $TOKEN_INVITE" \
     http://localhost:8080/api/v1/audit-log         # 403 ACCESS_DENIED
   curl -s -o /dev/null -w '%{http_code}\n' http://localhost:8080/api/v1/me # 401
   ```

7. Côté Administrateur, sur la fiche de la Personne invitée, cliquer sur « Révoquer les sessions
   actives » puis confirmer : le message « Sessions actives révoquées. » s'affiche et l'appel
   suivant de l'invité avec son ancien jeton renvoie `401`.
8. Consulter « Journal d'audit » : filtrer par types d'événements pour retrouver l'amorçage, la
   création de compte, l'invitation envoyée et acceptée, la révocation de sessions, les refus
   d'accès et les connexions réussies.
9. Basculer la langue en arabe dans l'en-tête : la page passe en `dir="rtl"` avec les libellés
   arabes.
10. Dans la fenêtre de l'invité, se reconnecter puis ouvrir « Profil » : la section « Historique de
    mes connexions » liste les événements d'authentification remontés par Keycloak.

## 3. Vérifier les workflows CI

- Le workflow manuel `.github/workflows/e2e-complet.yml` (`on: workflow_dispatch` uniquement,
  jamais sur PR/push) installe Node 24 et Chromium, exécute `npm run test:e2e:compose`, puis
  nettoie la pile avec `docker compose --env-file e2e.env down -v --remove-orphans` même en cas
  d'échec (`if: always()`).
- Le job `e2e` de `.github/workflows/ci.yml` reste bloquant sur chaque PR avec la fumée et les
  parcours rapides sans Docker (API interceptée) ; il n'exécute jamais `compose/**` ni `perf/**`.
