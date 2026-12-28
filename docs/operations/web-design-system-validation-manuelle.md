# Validation manuelle — design system Web (vitrine, surcharge et catalogue de thèmes)

> **Évolution ultérieure (lot `polices-design-system`, ADR 0042)** : le catalogue de polices est
> désormais administré (import `.woff2`, fichier public versionné, registre fusionné livrées +
> importées) et tout thème non défaut est supprimable, y compris un thème livré (`THEME_BUILT_IN`
> retiré, `THEME_DEFAULT` conservé). Les résultats historiques ci-dessous restent valables pour
> le reste du design system ; la validation du comportement actuel est consignée dans
> [`polices-design-system-validation-manuelle.md`](polices-design-system-validation-manuelle.md).

Mode opératoire pour vérifier la référence du design system configurable (ADR 0039 et ADR 0041,
`docs/design-system.md`) : catalogue administré et sélection de thème (§6), vitrine en
français/arabe et clair/sombre (§2), surcharge JSON de déploiement valide puis invalide (§3),
thème de connexion Keycloak (§4) et comportement responsive (§5). Toutes les commandes sont à
lancer depuis **Git Bash** à la racine du dépôt (`unify`).

Résultats de l'exécution de référence du chantier design system (2026-12-24, §1 à §5) : les
vérifications automatisées et navigateur ci-dessous ont été exécutées ; la pile Keycloak locale
déjà disponible sur `http://localhost:8180` a été utilisée en lecture seule (aucun
`docker compose up` exécuté), et la feuille servie était identique à
`infra/keycloak/themes/unify/login/resources/css/unify.css` (SHA-256 `86de2161…`). Aucun fichier
de test Playwright n'a été ajouté ni modifié : les contrôles navigateur ont été joués par des
scripts jetables non versionnés (Chromium headless) puis supprimés.

Validation du catalogue administré (lot thèmes, ticket 04) : exécutée le **2026-12-27** sur la
pile locale déjà démarrée et saine (backend `http://localhost:8080`, Web
`http://localhost:5173`, Keycloak `http://localhost:8180`, Mailpit `http://localhost:8025`,
PostgreSQL 5432 ; migration V18 appliquée), sans aucune commande `docker compose` et sans
modification durable des comptes ou données de démonstration. Les étapes, commandes et résultats
exactement observés — y compris les écritures d'audit générées — sont consignés au §6 ; le
catalogue a été laissé dans son état livré (4 thèmes, « Papier & Encre » par défaut).

## 0. Prérequis

1. Node.js 24 et npm 11.
2. Dépendances Web installées : `cd web && npm ci && cd ..`. Chromium de Playwright disponible
   (`npx playwright install chromium`) si les contrôles navigateur sont rejoués avec un script.
3. Pour le contrôle visuel Keycloak (§4), une instance Keycloak servant le realm `unify` et le thème
   `unify` est nécessaire (pile locale ou `docker compose up -d postgres keycloak`, voir
   `docs/operations/runbook.md`) ; les contrôles statiques restent possibles sans pile.

## 1. Vérifications automatisées

Depuis `web/` :

```bash
npm ci
npm test
npm run test:coverage   # ajouter -- --retry=2 sur un hôte chargé
npm run typecheck
npm run lint
npm run format:check
npm run build
```

Résultats obtenus :

| Commande                | Résultat                                                                                                                     |
| ----------------------- | ---------------------------------------------------------------------------------------------------------------------------- |
| `npm ci`                | OK — dépendances installées depuis `package-lock.json` (356 paquets)                                                          |
| `npm test`              | OK — **49 fichiers, 418 tests passés** (343 s sur hôte chargé)                                                               |
| `npm run test:coverage` | OK — **49 fichiers, 418 tests passés** ; couverture **98,52 % lignes, 94,02 % branches, 99,17 % fonctions, 98,46 % instructions** (`--retry=2` sur hôte chargé) |
| `npm run typecheck`     | OK — aucune erreur                                                                                                           |
| `npm run lint`          | OK — aucune erreur                                                                                                           |
| `npm run format:check`  | OK — `All matched files use Prettier code style!`                                                                            |
| `npm run build`         | OK — build de production standard (576,52 kB JS / 51,97 kB CSS, avertissement de taille de chunk > 500 kB)                    |

Garde-fous de périmètre (base initiale du lot `8baecc2`) :

```bash
git diff --name-only 8baecc2 -- web/e2e backend mobile docs/api compose.yaml
git diff --name-only 8baecc2 -- web/e2e
```

Résultat obtenu : sortie vide pour les deux commandes (aucun fichier modifié dans `web/e2e`,
`backend`, `mobile`, `docs/api` ni `compose.yaml` depuis la base initiale du lot `8baecc2`).

Aucune suite Playwright (`web/e2e`) n'a été ajoutée ou modifiée ; aucun changement backend, API,
base de données, `compose.yaml` ou mobile n'a été introduit. La couverture Vitest reste ≥ 80 % sur
les lignes, branches, fonctions et instructions.

## 2. Vitrine FR/AR clair/sombre

1. Lancer `cd web && npm run dev` puis ouvrir `http://localhost:5173/design-system`.
2. Contrôler en **français clair** :
   - titre « Vitrine du design system » et sections « Tokens du design system », « Typographie »,
     « Composants », « Motifs transverses » ;
   - palettes claire et sombre affichées avec les valeurs par défaut (`#4338CA`, `#A5B4FC`,
     `#F7F5F0`, `#121110`, `--radius: 0.75rem`) ;
   - spécimens latin (français), arabe et monospace, puis échelle typographique et réglages actifs
     (`Geist`, `IBM Plex Sans Arabic`, `Geist Mono`, `16px`, `600`) ;
   - variantes de boutons, badges, alertes, champs, cartes, dialogue, feuille, menu, infobulle,
     onglets, notifications et motifs (en-tête de page, tuiles, état vide, tableau, filtres,
     panneau d'erreur, squelettes).
3. Cliquer sur « Passer au thème sombre » : `data-theme="dark"`, `--color-background: #121110`,
   `--color-primary: #A5B4FC` ; revenir en clair.
4. Choisir la langue **arabe** dans le sélecteur : `html lang="ar" dir="rtl"`, titre
   « واجهة نظام التصميم », `--font-family-base` sur la pile `IBM Plex Sans Arabic` et
   `--line-height-base: 1.7` ; passer également en thème sombre pour contrôler la combinaison
   arabe + sombre.
5. Ouvrir le dialogue puis appuyer sur Échap : fermeture et retour du focus sur le déclencheur ;
   sélectionner l'onglet « Détails » : `aria-selected="true"` et contenu du panneau affiché.
6. Vérifier la **production standard** : `npm run build` puis `npm run preview -- --port 4173` ;
   ouvrir `http://localhost:4173/design-system` : la vitrine est absente (écran anonyme « Unify »
   avec « Se connecter »), et le bundle `web/dist` ne contient plus les chaînes de la vitrine.

Résultats obtenus :

- FR clair : tous les titres, palettes et spécimens présents ; variables racine `--color-primary:
  #4338CA`, `--color-background: #F7F5F0`, `--radius: 0.75rem`, police `Geist Variable`.
- Bascule sombre : `data-theme="dark"`, `--color-background: #121110`, `--color-primary: #A5B4FC`,
  `--color-on-primary: #1E1B4B` ; retour clair OK.
- Arabe : `lang="ar"`, `dir="rtl"`, titre arabe affiché, `--font-family-base` =
  `'IBM Plex Sans Arabic', 'Noto Sans Arabic', …`, `--line-height-base: 1.7`.
- Arabe sombre : `lang="ar"`, `dir="rtl"`, `data-theme="dark"`, titre et palette sombre
  (`اللوحة الداكنة`) affichés, `--color-background: #121110`, `--color-primary: #A5B4FC`,
  police `IBM Plex Sans Arabic` et `--line-height-base: 1.7`, sans débordement horizontal.
- Dialogue : Échap ferme le dialogue et restitue le focus au bouton « Ouvrir le dialogue » ;
  onglet « Détails » actif et panneau « Contenu de l'onglet Détails. » affiché.
- Build standard : `grep` de « Vitrine du design system » dans `dist/` sans résultat ; `/design-system`
  affiche l'écran anonyme (titre de niveau 1 « Unify », bouton « Se connecter »), défauts appliqués
  (`#4338CA`, `#F7F5F0`, `--radius: 0.75rem`, police `Geist`).

## 3. Surcharge JSON de déploiement : valide puis invalide

Le fichier `design-system.json` est lu avant le montage React depuis la racine du build
(`${BASE_URL}design-system.json`). Pour un essai local, créer le dossier `web/public/` s'il n'existe
pas (`mkdir -p web/public`) et y placer `design-system.json` (serveur `npm run dev`), ou le placer
dans `web/dist/design-system.json` (build de production + `npm run preview`), puis recharger la
page. Ne pas le versionner.

### 3.1 Surcharge valide (partielle)

```json
{
  "schemaVersion": 1,
  "light": { "brand": { "primary": "#1E3A8A" } },
  "typography": { "latin": "inter" },
  "shape": { "radius": 1 }
}
```

Attendu et obtenu : fusion partielle avec les défauts — `--color-primary: #1E3A8A`,
`--color-on-primary: #FFFFFF` (dérivé par luminance), `--radius: 1rem`, `--font-family-base` avec
`Inter Variable` ; le fond clair reste `#F7F5F0`, la palette sombre reste celle par défaut. La
vitrine reflète la surcharge (`#1E3A8A` et `Inter` affichés). Vérifié en développement **et** sur le
build de production en aperçu, sans reconstruction.

Absence du fichier : le retirer puis recharger — les défauts reviennent (`#4338CA`, `0.75rem`,
`Geist`). En développement, une erreur réseau ou un délai > 1 500 ms est également silencieuse et
applique les défauts.

### 3.2 Surcharge invalide

Remplacer le fichier par une surcharge incohérente :

```json
{
  "shape": { "radius": 1 },
  "light": { "neutral": { "text": "#AAAAAA" } },
  "inconnu": true
}
```

Attendu et obtenu : **refus en bloc** — aucune clé n'est appliquée (`--color-primary: #4338CA`,
`--color-background: #F7F5F0`, `--radius: 0.75rem`, police `Geist`), et en développement la console
affiche `Surcharge du design system refusée, défauts appliqués :` avec le diagnostic
`{ code: "unknown-key", key: "inconnu", message: "Clé inconnue : inconnu" }`. En production, le
diagnostic console n'est pas émis mais les défauts sont appliqués de la même façon.

Surcharge limitée au seul contraste (`{"shape":{"radius":1},"light":{"neutral":{"text":"#AAAAAA"}}}`) :
console de développement avec `insufficient-contrast` sur `light.neutral.text` pour
`light.neutral.background` (ratio 2,13 < 4,5), `light.neutral.surface` (2,32 < 4,5) et
`light.neutral.surfaceMuted` (1,95 < 4,5), puis défauts conservés.

JSON malformé (`{ "shape": `) : statut `invalid` (`malformed-json`), défauts appliqués
(`#4338CA`, `0.75rem`). Retirer ensuite le fichier de test (`web/public/design-system.json` ou
`web/dist/design-system.json`), supprimer `web/public/` s'il a été créé pour l'essai, et vérifier
que les défauts sont de nouveau seuls en place.

> En déploiement nginx, déposer `design-system.json` à côté d'`index.html` (racine servie). Le
> `try_files` SPA peut renvoyer `index.html` en `200` pour un fichier absent ; le contenu n'est alors
> pas du JSON valide et les défauts s'appliquent aussi, sans impact visuel.

## 4. Thème de connexion Keycloak

Contrôles statiques (sans pile) :

```bash
cd web && npm test -- src/preferences/keycloakTheme.test.ts
```

Attendu et obtenu : les tests vérifient que `theme.properties` référence `css/styles.css` et
`css/unify.css`, que les polices Geist et IBM Plex Sans Arabic sont déclarées en `@font-face` avec
`font-display: swap` et des fichiers locaux sous `resources/fonts/`, sans URL externe, et que les
palettes claire/sombre, bordures, rayon et contrastes respectent les défauts.

Contrôle visuel sur Keycloak (instance servant le realm `unify`) : ouvrir l'écran de connexion
depuis la SPA (« Se connecter ») ou l'URL d'autorisation OAuth, en français et en arabe, thème
système clair puis sombre.

Résultats obtenus sur l'instance locale `http://localhost:8180` (thème servi identique à
`infra/keycloak/themes/unify/login/resources/css/unify.css`, aucune requête externe observée) :

| Contexte            | Constat                                                                                                                           |
| ------------------- | --------------------------------------------------------------------------------------------------------------------------------- |
| FR clair            | `lang="fr"`, `dir="ltr"`, titre « Se connecter à Unify », marque et logo chargés ; primaire `#4338CA`, secondaire `#0F766E`, accent `#9A3412`, fond `#F7F5F0`, texte `#1C1917`, rayon `0.75rem`, police Geist chargée et appliquée |
| FR sombre           | classe `pf-v5-theme-dark`, primaire `#A5B4FC`, secondaire `#5EEAD4`, accent `#F0B27A`, fond `#121110`, texte `#F5F3EF`, `onPrimary` `#000000` (règle noir/blanc par luminance) |
| AR clair            | `lang="ar"`, `dir="rtl"`, titre arabe, police `IBM Plex Sans Arabic` chargée et appliquée, palette claire par défaut              |
| AR sombre           | `lang="ar"`, `dir="rtl"`, classe sombre, fond `#121110`, police arabe appliquée                                                    |

Limite assumée : avec une surcharge SPA valide (`light.brand.primary: #1E3A8A`) active, la SPA
affiche `--color-primary: #1E3A8A` tandis que l'écran de connexion Keycloak conserve `#4338CA`.
Le thème Keycloak est statique et n'est jamais synchronisé avec `design-system.json`.

## 5. Responsive

Contrôler la vitrine, l'écran anonyme et l'espace authentifié aux largeurs 375 px (mobile),
768 px (tablette) et 1440 px (bureau), en français et en arabe RTL, clair et sombre :

1. Vitrine : `npm run dev`, `/design-system`, sans débordement horizontal.
2. Écran anonyme : `/` sans session, bouton « Se connecter » et sélecteurs utilisables, sans
   débordement horizontal.
3. Espace authentifié (session injectée et API `/api/v1/me` interceptée pour le contrôle manuel) :
   - mobile 375 px : barre latérale masquée, bouton « Ouvrir le menu » visible ; la feuille ouvre la
     navigation « Navigation principale », Échap la referme et restitue le focus au bouton ; bascule
     arabe (`dir="rtl"`, police arabe) et sombre (`#121110`) sans débordement ;
   - tablette 768 px et bureau 1440 px : barre latérale visible, bouton de menu masqué, sans
     débordement ; sur bureau, le bouton « Réduire la navigation » replie la barre latérale de
     256 px à 64 px en conservant les noms accessibles.

Résultats obtenus : débordement horizontal nul (`scrollWidth - innerWidth = 0`) sur la vitrine
(375/768/1440, thème sombre système), l'écran anonyme (375/768/1440) et la coquille authentifiée
(375/768/1440) ; feuille mobile, Échap avec retour du focus, RTL arabe et mode sombre conformes ;
repli bureau mesuré à 256 px → 64 px avec liens accessibles conservés.

## 6. Catalogue administré de thèmes et sélection (lot thèmes, ticket 04, 2026-12-27)

Validation exécutée sur la pile locale déjà démarrée et saine (backend `http://localhost:8080`,
Web `http://localhost:5173`, Keycloak `http://localhost:8180`, Mailpit `http://localhost:8025`,
PostgreSQL 5432 ; migration V18 appliquée), sans aucune commande `docker compose`, sans édition du
code et sans modification durable des comptes ou données de démonstration. Le Web servi est le
build de production standard (nginx, `/assets/index-Bgy2yx5M.js`, `/assets/index-DVFhjfHa.css`).
Aucun fichier de test Playwright n'a été ajouté ni modifié ; les contrôles navigateur ont été
joués par des scripts jetables non versionnés (Chromium headless via Playwright) puis supprimés.

### 6.1 Prérequis et jetons

Le compte de démonstration `admin.demo@example.test` (`ADMINISTRATEUR`, `ELEVE_ADHERENT`) est créé
sans mot de passe par le seed de démonstration. Pour la validation HTTP, aucun mot de passe ni
profil n'a été modifié : le jeton d'accès a été obtenu par l'API Admin Keycloak.

1. Obtenir un jeton maître avec le client `admin-cli` du realm `master` et les identifiants
   `KEYCLOAK_ADMIN_USERNAME` / `KEYCLOAK_ADMIN_PASSWORD` du `.env`.
2. Résoudre l'identifiant de l'utilisateur `admin.demo@example.test` dans le realm `unify`
   (`GET /admin/realms/unify/users?email=admin.demo@example.test&exact=true`).
3. Ouvrir une session d'impersonation avec le jeton maître
   (`POST /admin/realms/unify/users/{id}/impersonation`, cookie `KEYCLOAK_IDENTITY`), puis jouer
   le flux Authorization Code + PKCE S256 du client public `unify-web`
   (`redirect_uri=http://localhost:5173/`, `state=teststate`) avec ce cookie et échanger le code
   sur `/realms/unify/protocol/openid-connect/token`. Le jeton obtenu porte le sujet
   `0e471fd0-ab81-41bf-8faa-2c191130c4b6` (`preferred_username=admin.demo@example.test`).
4. Pour les contrôles de refus, même méthode avec `personnel.demo@example.test` (`Benoit Demo`,
   Profil `PERSONNEL_ADMINISTRATIF`, sans permission design system, sujet
   `07e80d2a-9f18-49e7-ad16-45acc80eb2cc`).

Le jeton maître et les jetons d'accès n'ont pas été inscrits dans ce document. Les sessions
d'impersonation Keycloak créées pour la validation sont normales ; aucun compte, rôle ou mot de
passe n'a été changé.

### 6.2 Sélection d'un thème, clair/sombre et FR/AR RTL

Étapes (navigateur sans session ni `localStorage`, http://localhost:5173/) :

1. Ouvrir `/` et contrôler le sélecteur « Thème » de l'en-tête et les variables CSS racine.
2. Choisir « Océan » ; vérifier l'application immédiate sans rechargement, le stockage local et
   les variables CSS.
3. Cliquer sur « Passer au thème sombre » ; vérifier la palette sombre du thème choisi.
4. Choisir la langue **arabe** ; vérifier `lang`/`dir`, les polices et l'absence de débordement
   horizontal, puis recharger pour vérifier la persistance.
5. Revenir à l'option « Thème par défaut (Papier & Encre) », puis en français clair.
6. Placer une clé inconnue dans `localStorage` (`unify.designTheme = supprime-ou-inconnu`) et
   recharger : la clé doit être effacée et les défauts appliqués.
7. Faire définir Océan par défaut dans l'écran d'administration (§6.3) et ouvrir un nouveau
   navigateur anonyme : le thème par défaut du catalogue doit s'appliquer sans choix local ;
   rétablir ensuite « Papier & Encre » par défaut.

Résultats exactement observés (Chromium headless, 1280 × 900 ; les trois thèmes livrés
alternatifs Océan, Forêt et Améthyste ont été sélectionnés puis basculés clair/sombre en français
et en arabe RTL) :

| Étape | Résultat observé |
| ----- | ---------------- |
| Anonyme initial | `lang=fr`, `dir=ltr`, `data-theme=light`, `--color-primary: #4338CA`, `--color-background: #F7F5F0`, `--radius: 0.75rem`, police `'Geist Variable', …`, `--line-height-base: 1.5` ; sélecteur « Thème » valorisé `""`, options `Thème par défaut (Papier & Encre)`, `Améthyste`, `Forêt`, `Océan`, `Papier & Encre` ; `unify.designTheme`, `unify.theme`, `unify.language` absents |
| Choix Océan (clair) | Même document (marqueur JS conservé, aucun rechargement), `--color-primary: #0B6E99`, `--color-background: #F2F7FA`, `--radius: 0.5rem`, police `'Inter Variable', …` ; `localStorage.unify.designTheme = ocean` |
| Océan sombre | `data-theme=dark`, `color-scheme=dark`, `--color-primary: #5CC8F0`, `--color-background: #0A141B`, `--color-primary` inchangé après bascule, `unify.theme = dark` |
| Océan sombre arabe | `lang=ar`, `dir=rtl`, `data-theme=dark`, police `'Cairo Variable', 'Cairo', 'Noto Sans Arabic', …`, `--line-height-base: 1.7`, libellés `المظهر`, `المظهر الافتراضي (Papier & Encre)`, boutons `التبديل إلى المظهر الفاتح` et `تسجيل الدخول` présents ; débordement horizontal `scrollWidth - innerWidth = 0` ; `unify.language = ar` |
| Forêt (FR/AR, clair/sombre) | FR clair : `#166534` / `#F4F7F0`, `--radius: 1rem`, `16px`, graisse 600, Geist ; FR sombre : `#86E0A0` / `#0D1510` ; arabe clair/sombre : `lang=ar`, `dir=rtl`, police `'Noto Sans Arabic', 'Noto Naskh Arabic', …`, `--line-height-base: 1.7`, palettes claire/sombre identiques ; débordement horizontal `0` |
| Améthyste (FR/AR, clair/sombre) | FR clair : `#6D28D9` / `#F8F4F7`, `--radius: 0.75rem`, `--font-size-base: 17px`, `--font-weight-heading: 500`, Inter ; FR sombre : `#C4A7FF` / `#120D17` ; arabe clair/sombre : `lang=ar`, `dir=rtl`, police `'IBM Plex Sans Arabic', 'Noto Sans Arabic', …`, `--line-height-base: 1.7`, palettes claire/sombre identiques ; débordement horizontal `0` |
| Rechargement | Persistance complète : `lang=ar`, `dir=rtl`, `data-theme=dark`, sélecteur valorisé `ocean`, `unify.designTheme = ocean`, `unify.theme = dark`, `unify.language = ar`, variables Océan sombre arabes inchangées |
| Option « Thème par défaut » | `unify.designTheme` supprimé (`null`), thème « Papier & Encre » sombre appliqué : `--color-primary: #A5B4FC`, `--color-background: #121110`, `--radius: 0.75rem`, police `'IBM Plex Sans Arabic', …`, `--line-height-base: 1.7`, sélecteur valorisé `""` |
| Retour français clair | `lang=fr`, `dir=ltr`, `data-theme=light`, `--color-primary: #4338CA`, `--color-background: #F7F5F0`, `--radius: 0.75rem`, police `'Geist Variable', …`, `--line-height-base: 1.5` |
| Clé locale inconnue (`supprime-ou-inconnu`) | Clé effacée au chargement (`unify.designTheme = null`), option par défaut sélectionnée, défauts « Papier & Encre » clair appliqués (`#4338CA`, `#F7F5F0`, `0.75rem`, Geist) ; aucune erreur console/page |
| Défaut catalogue = Océan | Sélecteur de l'en-tête (après rafraîchissement) : `Thème par défaut (Océan)` ; nouveau visiteur anonyme sans choix local : `--color-primary: #0B6E99`, `--color-background: #F2F7FA`, `--radius: 0.5rem`, Inter |
| Défaut rétabli « Papier & Encre » | Sélecteur : `Thème par défaut (Papier & Encre)` ; nouveau visiteur anonyme : `#4338CA`, `#F7F5F0`, `0.75rem`, Geist |

Aucune erreur console ni exception de page n'a été relevée pendant ces scénarios. Le cas d'un
catalogue réduit à un seul thème (sélecteur masqué) n'est pas reproductible sans altérer le seed :
il reste couvert par les tests Vitest du sélecteur et du catalogue.

### 6.3 Import depuis un fichier JSON, thème par défaut, suppression et thème invalide

Étapes (navigateur avec session de démonstration `admin.demo@example.test`) :

1. Ouvrir `http://localhost:5173/administration/design-system` et vérifier la liste initiale.
2. Coller un JSON invalide dans « Contenu JSON du thème » et vérifier les diagnostics en direct,
   sans envoi réseau.
3. Préparer un fichier `theme-ui-validation.json` valide :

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

4. Vérifier le pré-remplissage du libellé depuis le nom du fichier (champ libellé vide, il devient
   `theme-ui-validation`), saisir « Thème UI Validation », importer et vérifier l'apparition dans
   la liste et dans le sélecteur de l'en-tête.
5. Cliquer sur « Définir par défaut » pour ce thème, vérifier le badge et l'absence du bouton
   « Supprimer » sur un thème par défaut (le refus serveur `409 THEME_DEFAULT` sur `DELETE` est
   vérifié au §6.4).
6. Rétablir « Papier & Encre » par défaut depuis l'écran, puis supprimer le thème importé : ouvrir
   le dialogue de confirmation, annuler (le thème reste), rouvrir puis confirmer.
7. Importer via l'API un thème dont l'enveloppe est valide mais le contraste invalide, vérifier
   qu'il est ignoré par le sélecteur et signalé comme invalide dans l'écran d'administration, puis
   le supprimer.
8. Ouvrir directement `/administration/design-system` avec la session `personnel.demo@example.test`
   et vérifier l'écran d'accès refusé sans tableau.

Résultats exactement observés :

- **Liste initiale (4 thèmes)** : `Améthyste` (`amethyste`, livré), `Forêt` (`foret`, livré),
  `Océan` (`ocean`, livré), `Papier & Encre` (`papier-encre`, livré, badge « Thème par défaut ») ;
  boutons « Définir par défaut le thème … » sur les trois thèmes non défaut, aucun bouton
  « Supprimer » sur les thèmes livrés ; entrée de navigation « Design system » présente.
- **JSON invalide collé** (`{"schemaVersion":1,"light":{"neutral":{"text":"#AAAAAA"}},"inconnu":true}`) :
  alerte « Diagnostics du thème » avec « Clé inconnue : inconnu » et
  « Clé : inconnu — Code : unknown-key » ; clic sur « Importer le thème » : **0 requête POST**,
  toujours 4 lignes dans le tableau.
- **Pré-remplissage fichier** : avec le champ libellé vide, le fichier `theme-ui-validation.json`
  remplit le libellé à `theme-ui-validation` ; sans diagnostic pour ce fichier valide. Si le champ
  libellé est déjà rempli, son contenu est conservé (observé : `Theme invalide UI` non écrasé).
- **Import du fichier** (libellé « Thème UI Validation ») : `POST /api/v1/design-system/themes`
  → `201`, thème `key=45fa1c4c-0cce-4914-9a1a-3882735b03d8`, `label=Thème UI Validation`,
  `builtIn=false`, `isDefault=false` ; message « Le thème « Thème UI Validation » a été
  importé. » ; 5 lignes ; le sélecteur de l'en-tête gagne l'option de valeur
  `45fa1c4c-0cce-4914-9a1a-3882735b03d8` et de libellé « Thème UI Validation » après
  rafraîchissement du catalogue actif.
- **Définition par défaut** : clic sur « Définir par défaut le thème Thème UI Validation » →
  `PUT …/default`, message « Le thème « Thème UI Validation » est désormais le thème par
  défaut. », badge « Thème par défaut » déplacé, bouton « Supprimer » absent pour ce thème,
  « Définir par défaut » réapparu pour « Papier & Encre ». Le sélecteur de l'en-tête affiche le
  nouveau défaut après rafraîchissement (vérifié de la même manière avec `Océan` : option
  `Thème par défaut (Océan)`).
- **Retour à « Papier & Encre »** : clic « Définir par défaut le thème Papier & Encre » →
  `204`, message « Le thème « Papier & Encre » est désormais le thème par défaut. », badge
  rétabli, bouton « Supprimer le thème Thème UI Validation » réapparu.
- **Dialogue de suppression** : titre « Supprimer le thème ? », message « Le thème « Thème UI
  Validation » sera définitivement supprimé. Les utilisateurs qui l’avaient choisi reviendront
  au thème par défaut. » ; « Annuler » ferme le dialogue et laisse la ligne ; confirmation
  « Supprimer » → `DELETE …` `204`, message « Le thème « Thème UI Validation » a été
  supprimé. », retour à 4 lignes et sélecteur à 4 thèmes.
- **Thème au contraste invalide** (`label=Theme Contraste Invalide`, `config={"schemaVersion":1,
  "light":{"neutral":{"text":"#AAAAAA"}}}`) : l'API l'accepte (`201`) car l'enveloppe est valide ;
  le sélecteur anonyme reste à 4 options et applique « Papier & Encre » (`#4338CA`) ; l'écran
  d'administration affiche dans sa ligne « Thème invalide : aperçu indisponible. » avec les
  boutons « Définir par défaut » et « Supprimer » ; suppression `204`, retour à 4 thèmes (aucune
  erreur console en build de production).
- **Accès refusé (personnel administratif)** : la route directe affiche « Accès refusé. La gestion
  des thèmes est réservée aux administrateurs. », 0 ligne de tableau ; aucune entrée
  `ACCESS_DENIED` supplémentaire n'a été écrite pour cet écran (les 4 entrées observées
  proviennent des appels API directs du §6.4).

### 6.4 API REST, permissions et erreurs

Commandes utilisées (jeton admin dans `$TOKEN`, jeton du personnel dans `$PTOKEN`) :

```bash
API=http://localhost:8080
curl -s -o /dev/null -w '%{http_code}\n' "$API/api/v1/design-system/catalog"
curl -s -o /dev/null -w '%{http_code}\n' "$API/api/v1/design-system/themes"
curl -s -H "Authorization: Bearer $TOKEN" "$API/api/v1/design-system/themes"
curl -s -X POST -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  --data-binary @theme.json "$API/api/v1/design-system/themes"
curl -s -X PUT -H "Authorization: Bearer $TOKEN" \
  "$API/api/v1/design-system/themes/$KEY/default"
curl -s -X DELETE -H "Authorization: Bearer $TOKEN" \
  "$API/api/v1/design-system/themes/$KEY"
curl -s -H "Authorization: Bearer $PTOKEN" "$API/api/v1/design-system/themes"
```

Résultats exactement observés :

| Requête | Statut | Réponse observée |
| ------- | ------ | ---------------- |
| `GET /catalog` sans jeton | `200` | `defaultThemeKey=papier-encre` ; 4 thèmes dans l'ordre `amethyste`, `foret`, `ocean`, `papier-encre`, `builtIn=true`, seul `papier-encre` `isDefault=true`, `config` objet |
| `GET /themes` sans jeton | `401` | corps vide (`Content-Length: 0`), en-tête `WWW-Authenticate` |
| `GET /themes` jeton admin | `200` | 4 thèmes livrés (même ordre) |
| `POST /themes` valide (`label: "  Theme Validation  "`, config `01-ocean.json`) | `201` | `label` retiré des espaces → `Theme Validation`, `key=fda91b24-5cb9-4e84-9ff1-e6d7e653bfee`, `builtIn=false`, `isDefault=false`, `config` JSONB relue conforme ; catalogue public passe à 5 thèmes |
| `POST /themes` doublon (`label: "THEME VALIDATION"`, casse différente) | `409` | `THEME_LABEL_ALREADY_EXISTS` — « Un thème du catalogue utilise déjà ce libellé. » |
| `POST /themes` libellé manquant (`config: {}`) | `400` | `VALIDATION_ERROR`, `details: [{field: label, code: REQUIRED}]` |
| `POST /themes` libellé > 100 caractères | `400` | `VALIDATION_ERROR`, `details: [{field: label, code: TOO_LONG}]` |
| `POST /themes` `schemaVersion: 2` | `400` | `VALIDATION_ERROR`, `details: [{field: config, code: UNSUPPORTED_SCHEMA_VERSION}]` |
| `POST /themes` JSON malformé (`{"label": `) | `400` | `VALIDATION_ERROR`, `details: [{field: label, code: REQUIRED}, {field: config, code: INVALID_THEME_CONFIG}]` |
| `POST /themes` `config: []` | `400` | `VALIDATION_ERROR`, `details: [{field: config, code: INVALID_THEME_CONFIG}]` |
| `POST /themes` `config` de 66 000 caractères | `400` | `VALIDATION_ERROR`, `details: [{field: config, code: TOO_LONG}]` |
| `PUT /themes/{clé importée}/default` | `204` | catalogue : `defaultThemeKey` = clé UUID, seul `isDefault=true` pour ce thème |
| `PUT /themes/{même clé}/default` (idempotent) | `204` | aucune nouvelle entrée d'audit (vérifié au §6.5) |
| `DELETE /themes/{thème par défaut}` | `409` | `THEME_DEFAULT` — « Le thème par défaut ne peut pas être supprimé. » |
| `PUT /themes/papier-encre/default` | `204` | catalogue : `defaultThemeKey=papier-encre`, seul `papier-encre` par défaut |
| `DELETE /themes/ocean` (thème livré) | `409` | `THEME_BUILT_IN` — « Un thème livré avec l'application ne peut pas être supprimé. » |
| `PUT /themes/inconnu/default` et `DELETE /themes/inconnu` | `404` | `DESIGN_SYSTEM_THEME_NOT_FOUND` — « Thème du design system introuvable. » |
| `DELETE /themes/{clé importée}` | `204` | liste admin et catalogue reviennent à 4 thèmes, `defaultThemeKey=papier-encre` |
| `GET/POST/PUT/DELETE` admin avec `personnel.demo@example.test` | `403` | `ACCESS_DENIED` — « Accès refusé. » ; le `POST` au corps invalide renvoie aussi `403` (autorisation vérifiée avant le format) ; `GET /catalog` reste `200` |

Le contrat versionné `docs/api/openapi.yaml` documente ces opérations (balise « Design system »,
`operationId` `getDesignSystemCatalog`, `listDesignSystemThemes`, `importDesignSystemTheme`,
`setDefaultDesignSystemTheme`, `deleteDesignSystemTheme`) ; le document d'exécution
`/v3/api-docs` expose les mêmes chemins et `operationId`.

### 6.5 Journal d'audit

Avant la validation, `GET /api/v1/audit-log?eventType=…&size=100` (jeton admin, permission
`identity/audit/READ`) renvoyait `totalElements=0` pour chacun des trois événements design system.

Après la validation complète (API et interface), écritures observées :

| Événement | Total | Séquences et détails observés |
| --------- | ----- | ----------------------------- |
| `DESIGN_SYSTEM_THEME_IMPORTED` | 3 | `51` : `Theme Validation` / `fda91b24-…` ; `62` : `Thème UI Validation` / `45fa1c4c-…` ; `68` : `Theme Contraste Invalide` / `84a6c862-…` |
| `DESIGN_SYSTEM_THEME_DELETED` | 3 | `54` : `Theme Validation` / `fda91b24-…` ; `65` : `Thème UI Validation` / `45fa1c4c-…` ; `69` : `Theme Contraste Invalide` / `84a6c862-…` |
| `DESIGN_SYSTEM_DEFAULT_THEME_CHANGED` | 6 | `52` `papier-encre → fda91b24-…` ; `53` `fda91b24-… → papier-encre` ; `63` `papier-encre → 45fa1c4c-…` ; `64` `45fa1c4c-… → papier-encre` ; `66` `papier-encre → ocean` ; `67` `ocean → papier-encre` |
| `ACCESS_DENIED` (périmètre design system) | 4 | `57` `identity/design-system/READ`, `58`, `59`, `60` `identity/design-system/UPDATE` ; acteur `Benoit Demo`, `reason=MISSING_PERMISSION` |

- Toutes les mutations design system portent pour acteur le sujet admin
  `0e471fd0-ab81-41bf-8faa-2c191130c4b6` (`Amina Demo`), avec sa Personne pseudonymisée par le
  journal ; les détails contiennent uniquement `themeKey`/`label` ou `fromThemeKey`/`toThemeKey`.
- Aucun événement n'a été écrit pour le `PUT .../default` idempotent, pour les opérations refusées
  (`400`, `404`, `409`), pour la sélection personnelle d'un thème, ni pour les requêtes `401` sans
  jeton.
- Les 4 `ACCESS_DENIED` proviennent des appels API directs avec le jeton du personnel
  administratif (§6.4) ; l'écran d'accès refusé par la garde de route n'a généré aucun appel.
- Les écritures ci-dessus sont attendues et laissées dans le journal append-only local ; le
  catalogue final a été vérifié : 4 thèmes livrés, « Papier & Encre » par défaut, aucun thème
  importé résiduel.

### 6.6 Web servi et bundle

```bash
curl -s -o /dev/null -w '%{http_code}\n' http://localhost:5173/administration/design-system
# 200
curl -s http://localhost:5173/ | grep -o '/assets/[^"]*\.js'
# /assets/index-Bgy2yx5M.js
curl -s http://localhost:5173/assets/index-Bgy2yx5M.js -o /tmp/web_asset.js
grep -c 'Importer le thème' /tmp/web_asset.js
grep -o 'administration/design-system\|unify.designTheme\|design-system/catalog' /tmp/web_asset.js
```

Résultats observés : route `/administration/design-system` servie en `200` (index SPA avec
`/assets/index-Bgy2yx5M.js` et `/assets/index-DVFhjfHa.css`) ; le bundle contient
`administration/design-system`, `unify.designTheme`, `design-system/catalog` et la chaîne
« Importer le thème » ; aucune erreur console ni exception de page relevée lors des scénarios
anonyme, admin et accès refusé.

### 6.7 Limites et points de vigilance

- Les jetons ont été obtenus par impersonation Keycloak à partir du compte administrateur maître,
  pas par le parcours de connexion interactif avec activation et MFA TOTP (les comptes de
  démonstration sont créés sans mot de passe) ; le contrôle d'accès serveur repose sur le sujet du
  jeton et la matrice en base, identiques à une connexion interactive. Aucun compte n'a été
  modifié durablement.
- Le `401` du resource server sur `/themes` sans jeton a été observé avec un corps vide, alors que
  la documentation OpenAPI décrit un `ApiError` pour `401` (comportement global existant de la
  configuration de sécurité, non propre au catalogue).
- `/v3/api-docs` expose `config` avec `type: string` dans `DesignSystemThemeImportRequest` et
  `DesignSystemThemeResponse` (limite de génération springdoc) alors que les charges utiles réelles
  et `docs/api/openapi.yaml` décrivent un objet JSON ; le contrat versionné fait foi.
- La validation complète des documents de thème est côté Web (conformément à l'ADR 0041) : un
  thème importé par appel direct qui ne respecte que l'enveloppe est stocké puis ignoré par le
  Web ; ce cas a été vérifié avec le thème `Theme Contraste Invalide`.
- Les vérifications automatisées complètes (`./mvnw -B verify`, `npm test`, etc.) ne sont pas
  rejouées dans ce ticket documentaire ; les résultats du §1 datent de l'exécution de référence du
  2026-12-24.

## 7. Conclusion

Tous les contrôles de la vitrine, de la surcharge JSON (valide, invalide, absente, malformée), du
thème Keycloak (statique et visuel), du responsive, du catalogue administré et de la sélection de
thème sont conformes aux attendus. Points de vigilance : la surcharge JSON, le catalogue et le
choix utilisateur ne s'appliquent jamais au thème Keycloak (aligner `unify.css` manuellement en
cas de changement d'identité) ; un changement de défauts suit la procédure versionnée de
`docs/design-system.md` (§9) avec mise à jour des tests et du thème Keycloak ; le backend ne
valide que l'enveloppe des thèmes et la validation complète reste côté Web ; le thème par défaut
final est « Papier & Encre » avec les quatre thèmes livrés.
