# Validation manuelle — thèmes du design system (tickets 01 à 04)

> **Évolution ultérieure (lot `polices-design-system`, ADR 0042)** : les résultats ci-dessous
> datent du lot `themes-design-system` (2026-12-27). Depuis l'ADR 0042, la suppression est élargie
> à tout thème non défaut, y compris un thème livré, et le code `THEME_BUILT_IN` a disparu du
> contrat et de l'interface. La validation du comportement actuel, y compris le refus du thème
> par défaut, la suppression d'un thème livré hors défaut et les polices administrées, est
> consignée dans
> [`polices-design-system-validation-manuelle.md`](polices-design-system-validation-manuelle.md).

Mode opératoire pour vérifier le lot `themes-design-system` (Option B, ADR 0041) : catalogue
administré de thèmes, sélection utilisateur, import JSON par l'Administrateur, suppression et thème
par défaut. Toutes les commandes sont à lancer depuis **Git Bash** à la racine du dépôt (`unify`).

La référence technique est [`docs/design-system.md`](../design-system.md) ; la décision est dans
l'[ADR 0041](../adr/0041-themes-design-system-administres.md). La procédure historique du design
system (vitrine, surcharge `design-system.json`, thème Keycloak) reste dans
[`docs/operations/web-design-system-validation-manuelle.md`](web-design-system-validation-manuelle.md).

Les résultats ci-dessous ont été observés le **2026-12-27** sur la pile locale de développement
sans aucune commande `docker compose` pendant la validation (backend `http://localhost:8080`, Web
`http://localhost:5173`, Keycloak `http://localhost:8180`, Mailpit `http://localhost:8025`,
PostgreSQL 5432, migration V18 appliquée). Le catalogue a été laissé dans son état livré : quatre
thèmes, « Papier & Encre » par défaut, aucun thème importé résiduel.

## 0. Prérequis et préparation

1. Docker Desktop démarré, pile locale reconstruite avec le code du lot puis saine :

   ```bash
   docker info --format '{{.ServerVersion}}'
   docker compose --env-file .env up -d --build --wait
   docker compose --env-file .env ps
   # attendu : postgres, keycloak, mailpit, backend, worker, web, ... healthy
   ```

2. Vérifier que la migration V18 est appliquée et que le catalogue public répond :

   ```bash
   docker compose --env-file .env logs backend 2>&1 | grep -E "Migrating schema|Successfully applied"
   # attendu : Migrating schema "public" to version "18 - create design system themes"
   #            Successfully applied 1 migration to schema "public", now at version v18
   curl -s http://localhost:8080/api/v1/design-system/catalog
   # attendu : defaultThemeKey="papier-encre" et 4 thèmes livrés
   ```

3. Dépendances Web installées pour les vérifications automatisées : `cd web && npm ci && cd ..`.

4. Jetons pour les appels API d'administration : les comptes de démonstration
   (`admin.demo@example.test`, `personnel.demo@example.test`) sont créés sans mot de passe. Pour la
   validation HTTP, obtenir un jeton par impersonation Keycloak avec les identifiants
   `KEYCLOAK_ADMIN_USERNAME` / `KEYCLOAK_ADMIN_PASSWORD` du `.env` (procédure détaillée au §6.1 de
   [`web-design-system-validation-manuelle.md`](web-design-system-validation-manuelle.md)) :
   jeton maître `admin-cli` → utilisateur du realm `unify` → session d'impersonation
   (`KEYCLOAK_IDENTITY`) → flux Authorization Code + PKCE du client public `unify-web`. Ne jamais
   inscrire les jetons dans ce document ni modifier les comptes de démonstration.
   Pour les contrôles navigateur, ouvrir le navigateur avec la session `admin.demo@example.test`
   (ou utiliser la même impersonation dans un contexte de navigateur).

## 1. Ticket 01 — Catalogue public et sélection du thème

### 1.1 Vérifications automatisées

```bash
./mvnw -B -pl backend/shared,backend/identity,backend/app -am test \
  -Dtest='DesignSystemThemeTest,ListDesignSystemThemesUseCaseTest,DesignSystemThemeControllerTest,JdbcDesignSystemThemeRepositoryAdapterTest,IdentityPermissionsTest,SecurityConfigurationTest,DesignSystemThemeIntegrationTest,PermissionMatrixIntegrationTest,EmailChangeRequestIntegrationTest,IdentityIntegrationTest' \
  -Dsurefire.failIfNoSpecifiedTests=false

cd web
npm test
npm run typecheck
npm run lint
npm run format:check
npm run build
cd ..
```

Résultats observés : tests ciblés backend **BUILD SUCCESS** (`DesignSystemThemeIntegrationTest` 5
tests, `PermissionMatrixIntegrationTest` 7, `IdentityIntegrationTest` 7,
`EmailChangeRequestIntegrationTest` 13) ; Web **57 fichiers / 557 tests** au ticket 01 puis
**60 fichiers / 610 tests** après les tickets 02-03, typecheck/lint/format/build OK.

### 1.2 Catalogue public et repli

```bash
API=http://localhost:8080
curl -s -o /dev/null -w '%{http_code}\n' "$API/api/v1/design-system/catalog"   # 200, sans jeton
curl -s "$API/api/v1/design-system/catalog" | head -c 400
```

Résultat observé : `200` sans jeton, `defaultThemeKey="papier-encre"`, thèmes livrés
`Améthyste`, `Forêt`, `Océan`, `Papier & Encre` (`builtIn=true`, seul `papier-encre` avec
`isDefault=true`), configurations JSON v1 fusionnables avec les défauts.

### 1.3 Sélection dans l'interface (navigateur sans session ni `localStorage`)

1. Ouvrir `http://localhost:5173/` et contrôler le sélecteur « Thème » dans l'en-tête anonyme.
2. Choisir successivement **Océan**, **Forêt**, **Améthyste** : vérifier l'application immédiate
   sans rechargement, `localStorage.unify.designTheme`, puis la bascule clair/sombre.
3. Choisir la langue **arabe** : vérifier `lang="ar"`, `dir="rtl"`, la police arabe du thème,
   `--line-height-base: 1.7`, l'absence de débordement horizontal, puis recharger pour vérifier la
   persistance.
4. Revenir à « Thème par défaut (Papier & Encre) » : la clé `unify.designTheme` doit être effacée
   et les défauts appliqués.
5. Écrire une clé inconnue dans `localStorage.unify.designTheme` (par ex.
   `supprime-ou-inconnu`), recharger : la clé est effacée et le thème par défaut s'applique sans
   erreur visible.
6. Faire définir **Océan** par défaut depuis l'écran d'administration (§3.2), ouvrir un navigateur
   anonyme neuf : Océan doit s'appliquer sans choix local ; rétablir ensuite **Papier & Encre** par
   défaut.
7. Vérifier le repli : arrêter le backend ou simuler un catalogue indisponible, recharger la SPA
   avec `web/public/design-system.json` valide puis absent — la priorité attendue est choix
   personnel valide > thème par défaut du catalogue > surcharge `design-system.json` > défauts.

Résultats exactement observés (Chromium headless, 1280 × 900, thèmes livrés) :

| Scénario | Résultat observé |
| --- | --- |
| Anonyme initial | `lang=fr`, `dir=ltr`, `data-theme=light`, `--color-primary: #4338CA`, `--color-background: #F7F5F0`, `--radius: 0.75rem`, police `'Geist Variable', …` ; sélecteur valorisé `""`, options `Thème par défaut (Papier & Encre)`, `Améthyste`, `Forêt`, `Océan`, `Papier & Encre` |
| Océan clair | `--color-primary: #0B6E99`, `--color-background: #F2F7FA`, `--radius: 0.5rem`, police `'Inter Variable', …`, `unify.designTheme=ocean`, sans rechargement |
| Océan sombre | `data-theme=dark`, `color-scheme=dark`, `#5CC8F0` / `#0A141B`, `unify.theme=dark` |
| Océan sombre arabe | `lang=ar`, `dir=rtl`, police `'Cairo Variable', 'Cairo', 'Noto Sans Arabic', …`, `--line-height-base: 1.7`, libellés arabes (`المظهر`, `المظهر الافتراضي (Papier & Encre)`), débordement horizontal `0`, `unify.language=ar` |
| Forêt (FR/AR, clair/sombre) | FR clair `#166534` / `#F4F7F0`, `--radius: 1rem`, 16 px, graisse 600, Geist ; FR sombre `#86E0A0` / `#0D1510` ; arabe `lang=ar`, `dir=rtl`, police `'Noto Sans Arabic', …`, `--line-height-base: 1.7`, pas de débordement |
| Améthyste (FR/AR, clair/sombre) | FR clair `#6D28D9` / `#F8F4F7`, `--radius: 0.75rem`, `--font-size-base: 17px`, `--font-weight-heading: 500`, Inter ; FR sombre `#C4A7FF` / `#120D17` ; arabe `lang=ar`, `dir=rtl`, police `'IBM Plex Sans Arabic', …`, pas de débordement |
| Rechargement | Persistance complète (`lang=ar`, `dir=rtl`, `data-theme=dark`, sélecteur `ocean`, `unify.designTheme=ocean`, `unify.theme=dark`, `unify.language=ar`) |
| Option « Thème par défaut » | `unify.designTheme` supprimé (`null`), « Papier & Encre » sombre appliqué (`#A5B4FC` / `#121110`, `0.75rem`, police arabe, interligne 1,7) |
| Clé locale inconnue | Clé effacée au chargement, option par défaut sélectionnée, défauts clair appliqués (`#4338CA`, `#F7F5F0`, `0.75rem`, Geist), aucune erreur console/page |
| Défaut catalogue = Océan | Sélecteur : `Thème par défaut (Océan)` ; nouveau visiteur anonyme : `#0B6E99` / `#F2F7FA`, `0.5rem`, Inter ; retour à Papier & Encre rétabli ensuite |

Limite : le cas d'un catalogue réduit à un seul thème (sélecteur masqué) n'est pas reproductible
sans altérer le seed ; il reste couvert par les tests Vitest du sélecteur et du catalogue.

## 2. Ticket 02 — Import d'un thème par l'Administrateur

### 2.1 Vérifications automatisées

```bash
./mvnw -B -pl backend/shared,backend/identity,backend/app -am test \
  -Dtest='ImportDesignSystemThemeUseCaseTest,JacksonDesignSystemThemeImportParserTest,DesignSystemThemeControllerTest,ListDesignSystemThemesUseCaseTest,JdbcDesignSystemThemeRepositoryAdapterTest,DesignSystemThemeTest,DesignSystemThemeIntegrationTest,HexagonalArchitectureTest' \
  -Dsurefire.failIfNoSpecifiedTests=false
./mvnw -B -pl backend/identity,backend/app spotless:check checkstyle:check
```

Résultats observés : **BUILD SUCCESS**, `DesignSystemThemeIntegrationTest` 12 tests,
`HexagonalArchitectureTest` 6 tests, 0 violation Checkstyle/Spotless ; côté Web, tests du client
API et de l'écran d'administration verts dans la suite complète.

### 2.2 Écran d'administration et import (navigateur avec session admin)

1. Ouvrir `http://localhost:5173/administration/design-system` (ou l'entrée « Design system » du
   groupe Administration de la barre latérale). Contrôler la liste initiale : quatre thèmes livrés,
   badges « Thème livré » / « Thème par défaut », aperçu des couleurs clair/sombre, aucun bouton
   « Supprimer » sur un thème livré.
2. Coller un JSON invalide dans « Contenu JSON du thème » :

   ```json
   {"schemaVersion":1,"light":{"neutral":{"text":"#AAAAAA"}},"inconnu":true}
   ```

   Vérifier l'affichage des diagnostics (clé fautive, code, message, contraste) et qu'aucune
   requête `POST` n'est envoyée en cliquant sur « Importer le thème ».
3. Préparer un fichier `theme-ui-validation.json` valide (par exemple avec les clés v1) :

   ```json
   {
     "schemaVersion": 1,
     "typography": {
       "latin": "inter",
       "arabic": "cairo",
       "mono": "geist-mono",
       "baseSize": 16,
       "headingWeight": 600
     },
     "shape": { "radius": 1 },
     "light": { "brand": { "primary": "#1E3A8A" } }
   }
   ```

4. Champ libellé vide, choisir le fichier : le libellé est pré-rempli avec le nom sans extension
   (`theme-ui-validation`). Saisir un libellé lisible (par ex. `Thème UI Validation`), importer :
   vérifier le succès, l'apparition dans la liste et dans le sélecteur de l'en-tête.
5. Tester les refus : même libellé avec une casse différente (`THEME UI VALIDATION`) → 409 ; libellé
   vide ou > 100 caractères → 400 ; `schemaVersion: 2` → 400 ; `config: []` → 400 ; `config` de plus
   de 65 536 caractères → 400.
6. Ouvrir `/administration/design-system` avec la session `personnel.demo@example.test` : écran
   d'accès refusé sans tableau.

Résultats exactement observés :

- **Liste initiale** : `Améthyste` (`amethyste`), `Forêt` (`foret`), `Océan` (`ocean`),
  `Papier & Encre` (`papier-encre`, badge « Thème par défaut ») ; entrée de navigation
  « Design system » présente pour l'administrateur.
- **JSON invalide collé** : alerte « Diagnostics du thème » avec « Clé inconnue : inconnu » et
  « Clé : inconnu — Code : unknown-key » ; clic sur « Importer le thème » : **0 requête POST**,
  toujours 4 lignes.
- **Pré-remplissage** : avec le libellé vide, `theme-ui-validation.json` remplit
  `theme-ui-validation` ; si le champ est déjà rempli, son contenu est conservé.
- **Import fichier** : `POST /api/v1/design-system/themes` → `201`, clé UUID, `builtIn=false`,
  `isDefault=false`, message « Le thème « Thème UI Validation » a été importé. », 5 lignes, nouvelle
  option dans le sélecteur de l'en-tête après rafraîchissement du catalogue actif.
- **API** (jeton admin `$TOKEN`, jeton personnel `$PTOKEN`, `$API=http://localhost:8080`) :

  | Requête | Statut | Réponse observée |
  | --- | --- | --- |
  | `GET /api/v1/design-system/themes` sans jeton | `401` | corps vide, en-tête `WWW-Authenticate` |
  | `GET /themes` jeton admin | `200` | 4 thèmes livrés |
  | `POST /themes` valide (`label: "  Theme Validation  "`) | `201` | `label` retiré des espaces, clé UUID générée, `builtIn=false`, `isDefault=false`, JSONB relu conforme |
  | `POST /themes` libellé déjà utilisé (`THEME VALIDATION`) | `409` | `THEME_LABEL_ALREADY_EXISTS` |
  | `POST /themes` libellé absent | `400` | `VALIDATION_ERROR`, `details[].code=REQUIRED` |
  | `POST /themes` libellé > 100 caractères | `400` | `VALIDATION_ERROR`, `details[].code=TOO_LONG` |
  | `POST /themes` `schemaVersion: 2` | `400` | `VALIDATION_ERROR`, `details[].code=UNSUPPORTED_SCHEMA_VERSION` |
  | `POST /themes` JSON malformé / `config: []` | `400` | `VALIDATION_ERROR`, `details[].code=INVALID_THEME_CONFIG` |
  | `POST /themes` config > 65 536 caractères | `400` | `VALIDATION_ERROR`, `details[].code=TOO_LONG` |
  | `GET/POST/PUT/DELETE` admin avec `personnel.demo` | `403` | `ACCESS_DENIED` ; `POST` au corps invalide renvoie aussi `403` (autorisation avant format) ; `GET /catalog` reste `200` |

- **Accès refusé (personnel administratif)** : route directe → « Accès refusé. La gestion des
  thèmes est réservée aux administrateurs. », 0 ligne de tableau.

## 3. Ticket 03 — Suppression et thème par défaut administrés

### 3.1 Vérifications automatisées

```bash
./mvnw -B -pl backend/shared,backend/identity,backend/app -am test \
  -Dtest='SetDefaultDesignSystemThemeUseCaseTest,DeleteDesignSystemThemeUseCaseTest,DesignSystemThemeControllerTest,ListDesignSystemThemesUseCaseTest,ImportDesignSystemThemeUseCaseTest,JdbcDesignSystemThemeRepositoryAdapterTest,DesignSystemThemeIntegrationTest' \
  -Dsurefire.failIfNoSpecifiedTests=false
./mvnw -B -pl backend/identity,backend/app spotless:check checkstyle:check
```

Résultats observés : **BUILD SUCCESS**, 44 tests `identity` et 17 tests
`DesignSystemThemeIntegrationTest` ; côté Web, suite complète **60 fichiers / 610 tests**,
typecheck/lint/format/build verts.

### 3.2 Définir un thème par défaut

1. Sur `/administration/design-system`, cliquer sur « Définir par défaut » pour un thème non
   défaut (par ex. le thème importé ou `Océan`) : le badge « Thème par défaut » se déplace, le
   bouton « Supprimer » disparaît pour ce thème, « Définir par défaut » réapparaît pour l'ancien.
2. Vérifier que le sélecteur de l'en-tête affiche le nouveau défaut après rafraîchissement et
   qu'un visiteur anonyme sans choix local reçoit ce thème.
3. Rétablir `Papier & Encre` par défaut.

Résultats observés : `PUT /api/v1/design-system/themes/{clé}/default` → `204` ; message
« Le thème « … » est désormais le thème par défaut. » ; catalogue avec un seul `isDefault=true` ;
ancien défaut non défaut ; retour à `Papier & Encre` (`204`) rétabli. `PUT` sur un thème déjà par
défaut → `204` sans nouvelle écriture d'audit.

### 3.3 Supprimer un thème importé

1. Sur un thème importé non défaut, cliquer sur « Supprimer » : le dialogue de confirmation
   s'ouvre (« Supprimer le thème ? », avertissement sur le retour des utilisateurs au thème par
   défaut).
2. Cliquer sur « Annuler » : le dialogue se ferme, le thème reste dans la liste.
3. Rouvrir et confirmer : le thème disparaît de la liste et du sélecteur ; les utilisateurs qui
   l'avaient choisi retombent sur le thème par défaut.
4. Vérifier les protections : suppression d'un thème livré → 409 `THEME_BUILT_IN` ; suppression du
   thème par défaut → 409 `THEME_DEFAULT` ; clé inconnue → 404 `DESIGN_SYSTEM_THEME_NOT_FOUND`.

Résultats observés : confirmation `DELETE /api/v1/design-system/themes/{clé}` → `204`, message
« Le thème « Thème UI Validation » a été supprimé. », retour à 4 thèmes ; refus observés `409
THEME_BUILT_IN` (`DELETE /themes/ocean`), `409 THEME_DEFAULT` (thème importé défini par défaut),
`404 DESIGN_SYSTEM_THEME_NOT_FOUND` (`PUT`/`DELETE /themes/inconnu`). Le bouton « Supprimer » est
absent pour un thème livré ou le thème par défaut.

### 3.4 Thème importé invalide au chargement

1. Importer par appel API direct un thème dont l'enveloppe est valide mais le contraste invalide :

   ```json
   {"label":"Theme Contraste Invalide","config":{"schemaVersion":1,"light":{"neutral":{"text":"#AAAAAA"}}}}
   ```

2. Recharger la SPA : le sélecteur ne propose pas ce thème (4 options) et applique le thème par
   défaut ; l'écran d'administration signale « Thème invalide : aperçu indisponible. » et permet de
   le supprimer.

Résultat observé : import API `201` (validation complète côté Web, enveloppe serveur valide),
sélecteur anonyme à 4 options avec Papier & Encre (`#4338CA`), ligne admin marquée invalide,
suppression `204`, retour à 4 thèmes, aucune erreur console.

### 3.5 Journal d'audit

Avant la validation, `GET /api/v1/audit-log?eventType=…&size=100` (jeton admin, permission
`identity/audit/READ`) renvoyait `totalElements=0` pour les trois événements. Après les parcours
précédents, les écritures attendues ont été observées :

| Événement | Écritures observées |
| --- | --- |
| `DESIGN_SYSTEM_THEME_IMPORTED` | 3 (`Theme Validation`, `Thème UI Validation`, `Theme Contraste Invalide`), détails `themeKey` + `label` |
| `DESIGN_SYSTEM_THEME_DELETED` | 3 (mêmes thèmes), détails `themeKey` + `label` |
| `DESIGN_SYSTEM_DEFAULT_THEME_CHANGED` | 6 (aller-retours importé ↔ `papier-encre` et `papier-encre` ↔ `ocean`), détails `fromThemeKey` + `toThemeKey` |
| `ACCESS_DENIED` (périmètre design system) | 4 pour le personnel administratif (`identity/design-system/READ` ×2, `UPDATE` ×2), `reason=MISSING_PERMISSION` |

Aucune écriture pour le `PUT .../default` idempotent, les refus `400`/`404`/`409`, les `401` sans
jeton ni la sélection personnelle d'un thème. Les mutations portent pour acteur le sujet admin
(`Amina Demo`) et sa Personne pseudonymisée par le journal.

## 4. Ticket 04 — Documentation et validation finale

1. Vérifier les documents :

   ```bash
   ls docs/adr/0041-themes-design-system-administres.md
   grep -n "catalogue\|unify.designTheme\|design-system.json" docs/design-system.md | head
   test -f docs/operations/themes-design-system-validation-manuelle.md && echo OK
   ls docs/operations/web-design-system-validation-manuelle.md
   ```

   L'ADR 0041 décrit le catalogue administré, le schéma v1, la validation Web + enveloppe backend,
   les permissions, l'audit, la priorité de chargement, la limite Keycloak et amende l'ADR 0039.
   `docs/design-system.md` documente les couches, l'API, les permissions, l'audit, le sélecteur et
   l'écran d'administration.

2. Valider le contrat OpenAPI versionné (le fichier est maintenu à la main) :

   ```bash
   cd web
   node -e "const y=require('js-yaml'),fs=require('fs'); y.load(fs.readFileSync('../docs/api/openapi.yaml','utf8')); console.log('YAML OK')"
   cd ..
   ```

   Résultat observé : `YAML OK`, 5 opérations `/api/v1/design-system/*` et schémas associés,
   `operationId` alignés sur `/v3/api-docs`.

3. Vérifications complètes finales :

   ```bash
   ./mvnw -B verify
   cd web
   npm ci
   npm test
   npm run typecheck
   npm run lint
   npm run format:check
   npm run build
   cd ..
   ```

   Résultats observés : Maven **BUILD SUCCESS** en 16 min 12 s ; Web **60 fichiers / 610 tests**
   verts, typecheck, lint, format et build OK (avertissement Vite de chunk > 500 kB préexistant,
   non bloquant). Aucun test Playwright ajouté ou modifié.

4. Limites et points de vigilance constatés :

   - jetons obtenus par impersonation Keycloak (comptes de démonstration sans mot de passe) : le
     parcours interactif MFA n'est pas rejoué, aucune donnée de compte n'est modifiée ;
   - `401` sans jeton sur `/api/v1/design-system/themes` : corps vide observé, alors que la
     documentation OpenAPI décrit `ApiError` (comportement global du resource server) ;
   - `/v3/api-docs` expose `config` en `type: string` pour les schémas d'import/réponse (limite
     springdoc), alors que la charge utile réelle et `docs/api/openapi.yaml` décrivent un objet
     JSON ; le contrat versionné fait foi ;
   - un thème stocké par appel API direct avec une enveloppe valide mais des contrastes invalides
     est ignoré par le Web et signalé invalide dans l'écran d'administration ;
   - le thème Keycloak reste statique et n'est jamais synchronisé avec le catalogue
     ([`web-design-system-validation-manuelle.md`](web-design-system-validation-manuelle.md) §4 et
     §11 de `docs/design-system.md`).

## 5. Correspondance avec les critères d'acceptation des tickets

| Ticket | Critère | Sections |
| --- | --- | --- |
| 01 | Migration V18, seed des 4 thèmes, permissions et événements d'audit | §0, §1.2 |
| 01 | Permissions retirables, catalogue de 13 permissions | §1.1, §2.1 |
| 01 | Endpoint public `GET /catalog` sans jeton | §1.2 |
| 01 | Chargement pré-montage, priorité et replis, thèmes invalides ignorés | §1.3, §3.4 |
| 01 | Sélecteur dans les en-têtes, bascule immédiate, persistance, FR/AR RTL | §1.3 |
| 02 | `GET /themes` avec `READ`, 401/403 et audit de refus | §2.2, §3.5 |
| 02 | `POST /themes` avec `UPDATE`, validation, unicité, audit | §2.2, §3.5 |
| 02 | Écran `/administration/design-system`, import fichier/collage, diagnostics, garde admin | §2.2 |
| 03 | `PUT .../default` et `DELETE ...` avec règles, conflits, idempotence, audit | §3.2 à §3.5 |
| 03 | Actions de l'écran, confirmation, repli du thème supprimé, catalogue actif | §3.2 à §3.4 |
| 04 | ADR 0041, `docs/design-system.md`, note de validation, OpenAPI | §4 |
| 04 | Validation sur pile réelle et vérifications complètes | §0 à §4.3 |

## 6. Nettoyage après validation

1. Laisser le catalogue dans l'état livré : 4 thèmes, `papier-encre` par défaut, aucun thème
   importé (supprimer les thèmes créés pour le test).
2. Dans le navigateur de test, nettoyer les préférences locales si nécessaire :
   `localStorage.removeItem('unify.designTheme')`, `removeItem('unify.theme')`,
   `removeItem('unify.language')`, ou fermer le contexte de navigation.
3. La pile peut être arrêtée avec `docker compose --env-file .env stop` (les volumes sont
   conservés) ou `docker compose --env-file .env down` (sans `-v` pour conserver les données).
