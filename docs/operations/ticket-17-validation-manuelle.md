# Validation manuelle — ticket 17 (interface Web : matrice des permissions)

Mode opératoire pour vérifier l'écran de la matrice **Profil → permissions** réservé à
l'Administrateur (ADR 0021, ADR 0022) : consultation des permissions de chaque Profil et de leurs
droits effectifs, attribution ou retrait d'une permission avec confirmation, permissions
nécessaires au module identité présentées comme verrouillées et non supprimables, consultation de
l'historique des modifications, messages localisés français/arabe, sens RTL et accessibilité de
base. Toutes les commandes sont à lancer depuis **Git Bash** à la racine du dépôt (`unify`).

## 0. Prérequis

1. Docker Desktop démarré (`docker info --format '{{.ServerVersion}}'`).
2. Node.js 24 et dépendances Web installées (`cd web && npm ci`).
3. Environnement local : `cp .env.example .env` (valeurs de développement uniquement).
4. Base recréée avec les migrations des tickets 08 et 17 : en cas de doute,
   `docker compose down -v`.
5. Un Compte Administrateur activé (`admin.demo@example.test` en développement, voir
   `docs/operations/ticket-19-validation-manuelle.md`, ou le premier Administrateur amorcé, voir
   `docs/operations/ticket-06-validation-manuelle.md`), et un Compte non Administrateur (par
   exemple `eleve.demo@example.test`) pour le contrôle du refus.
6. Rappel de l'état initial (migration `V4`/`V6`/`V8`) : seul le Profil `ADMINISTRATEUR` détient
   des permissions ; les permissions du module `identity` sont protégées (non retirables).

## 1. Vérifications automatisées

```bash
cd web
npm ci
npm run typecheck
npm run lint
npm run format:check
npm test
npm run test:e2e
```

Attendu — en plus des tests des tickets précédents :

- `PermissionsMatrixPage.test.tsx` (8 tests) : chargement puis matrice, droits effectifs et
  permissions verrouillées ; attribution d'une permission après confirmation et rechargement de
  l'historique ; retrait d'une permission après confirmation, gestion d'Échap et rechargement de
  l'historique ; accès refusé sur `403` sans nouvel essai ; erreur passagère avec « Réessayer » ;
  historique paginé avec formats français ; historique vide et reprise après erreur ; libellés
  arabes RTL avec formats français et confirmation en arabe ;
- `permissions/errors.test.ts`, `permissions/labels.test.ts` et `api/permissions.test.ts` :
  correspondance des codes d'erreur (`PROTECTED_PERMISSION`, `PERMISSION_ALREADY_GRANTED`,
  `PERMISSION_NOT_GRANTED`, `UNKNOWN_PERMISSION`, `ACCESS_DENIED`…), libellés des modules,
  fonctionnalités et actions, et contrat de l'API de la matrice.

Vérifications backend associées :

```bash
./mvnw -B -q -pl backend/app -am test \
  -Dtest=PermissionMatrixIntegrationTest,PermissionMatrixControllerTest,GetPermissionMatrixUseCaseTest,ListPermissionMatrixChangesUseCaseTest,PermissionDeclarationRuleTest,IdentityPermissionsTest,EffectivePermissionsTest \
  -Dsurefire.failIfNoSpecifiedTests=false
```

## 2. Démarrer la pile et ouvrir la matrice

```bash
docker compose up -d --build
docker compose ps
```

Attendre que `postgres`, `keycloak`, `mailpit`, `backend` et `web` soient `healthy`, ouvrir
http://localhost:5173, se connecter en Administrateur (MFA TOTP) et cliquer sur « Permissions » dans
la navigation (route `/permissions`).

Attendu :

- titre de page « Matrice des permissions » ;
- section « Droits effectifs par Profil » : un bloc par Profil (`Administrateur`, `Personnel
  administratif`, `Intervenant`, `Élève / Adhérent`, `Parent / Responsable légal`) listant ses
  droits effectifs (« Aucun droit effectif. » pour les Profils sans permission) ;
- section « Attribution des permissions » : tableau « Matrice Profil → permissions », colonne
  « Permission » et une colonne par Profil, avec les libellés localisés des modules, fonctionnalités
  et actions (par exemple « Identité — Comptes utilisateur — Lire », « Personnes — Personnes —
  Créer ») ;
- les permissions du module `identity` (Comptes utilisateur, Journal d'audit, Matrice des
  permissions) portent le badge « Verrouillée » et la mention « Les permissions nécessaires au
  module identité sont verrouillées et ne peuvent pas être retirées. » ; les lignes du module
  `person` (Personnes — Lire / Créer / Supprimer) ne sont pas verrouillées.

## 3. Attribuer une permission

1. Sur une permission non protégée non accordée à un Profil (par exemple « Personnes — Personnes —
   Lire » pour « Personnel administratif »), cliquer sur « Attribuer » (libellé accessible
   « Attribuer la permission {permission} au Profil {profil} »).
2. La boîte de dialogue « Confirmer l'attribution » s'affiche avec le message « Attribuer la
   permission « {permission} » au Profil « {profil} » ? » et les boutons « Confirmer » /
   « Annuler » (Échap ou « Annuler » ferment sans appeler l'API).
3. Confirmer : message « Permission attribuée au Profil {profil}. » ; la cellule passe au badge
   « Accordée » avec le bouton « Retirer » ; les « Droits effectifs » du Profil et l'historique
   sont rechargés.
4. Vérifier l'effet immédiat : un utilisateur `PERSONNEL_ADMINISTRATIF` peut désormais appeler
   `GET /api/v1/persons` (`200`). Au lot 1, cette permission n'est détenue par aucun Profil par
   défaut en dehors de l'Administrateur.

```bash
# 200 : permission accordée à Personnel administratif
curl -sS -X POST \
  "http://localhost:8080/api/v1/permission-matrix/profiles/PERSONNEL_ADMINISTRATIF/permissions" \
  -H "Authorization: Bearer $TOKEN_ADMIN" -H "Content-Type: application/json" \
  -d '{"module":"person","feature":"person","action":"READ"}'

curl -sS -H "Authorization: Bearer $TOKEN_ADMIN" \
  "http://localhost:8080/api/v1/permission-matrix/profiles/PERSONNEL_ADMINISTRATIF/permissions"
```

## 4. Retirer une permission et protection du module identité

1. Sur la permission précédemment accordée, cliquer sur « Retirer » (libellé accessible « Retirer
   la permission {permission} du Profil {profil} »).
2. Boîte de dialogue « Confirmer le retrait » (« Retirer la permission « {permission} » du Profil
   « {profil} » ? ») : confirmer → message « Permission retirée du Profil {profil}. », badge
   « Accordée » retiré, droits effectifs et historique rechargés.
3. Les permissions du module `identity` déjà accordées à l'Administrateur n'affichent pas de
   bouton « Retirer » (verrouillées) ; une tentative directe par l'API renvoie `409
   PROTECTED_PERMISSION` :

```bash
curl -sS -o /tmp/protected.json -w "%{http_code}\n" -X DELETE \
  "http://localhost:8080/api/v1/permission-matrix/profiles/ADMINISTRATEUR/permissions/identity/account/READ" \
  -H "Authorization: Bearer $TOKEN_ADMIN"
cat /tmp/protected.json
```

4. Doublons et absences : accorder une permission déjà accordée renvoie `409
   PERMISSION_ALREADY_GRANTED` ; retirer une permission non accordée renvoie `409
   PERMISSION_NOT_GRANTED` ; une permission hors catalogue renvoie `409 UNKNOWN_PERMISSION`.

## 5. Historique des modifications

- La section « Historique des modifications » affiche le tableau « Historique des modifications de
  la matrice » avec les colonnes Date, Auteur, Profil, Permission, Avant, Après, et la pagination
  « Page 1 sur N — X modifications » (« Page précédente » / « Page suivante »).
- Chaque attribution/retrait confirme crée une ligne avec l'auteur (Administrateur), le Profil, la
  permission, l'état avant/après et une date au format français `JJ/MM/AAAA HH:MM`.
- « Aucune modification enregistrée. » s'affiche sur une base vierge.

```bash
curl -sS -H "Authorization: Bearer $TOKEN_ADMIN" \
  "http://localhost:8080/api/v1/permission-matrix/history?page=0&size=20"
```

Le journal d'audit contient en outre une entrée `PERMISSION_MATRIX_UPDATED` par modification
(consultable via « Journal d’audit », voir `docs/operations/ticket-18-validation-manuelle.md`).

## 6. Refus des Profils non Administrateurs

1. Se connecter avec un Compte non Administrateur (`eleve.demo@example.test`) : le lien
   « Permissions » n'est pas présent dans la navigation ; ouvrir directement `/permissions`
   affiche « Accès refusé. Cette section est réservée aux administrateurs. ».
2. Côté API, avec le jeton de ce compte, `GET /api/v1/permission-matrix`, l'attribution et le
   retrait renvoient `403 ACCESS_DENIED`.

## 7. Langue arabe et RTL

Basculer la langue en arabe : titre, libellés des permissions, boutons « Attribuer »/« Retirer »,
dialogues de confirmation et historique passent en arabe avec le sens RTL ; les dates et heures
conservent les formats français.
