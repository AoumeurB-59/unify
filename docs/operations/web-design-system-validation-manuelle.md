# Validation manuelle — design system Web (chantier design system, ticket 07)

Mode opératoire pour vérifier la référence du design system configurable (ADR 0039,
`docs/design-system.md`) : vitrine en français/arabe et clair/sombre, surcharge JSON de
déploiement valide puis invalide, thème de connexion Keycloak et comportement responsive. Toutes
les commandes sont à lancer depuis **Git Bash** à la racine du dépôt (`unify`).

Résultats de l'exécution de référence (2026-12-24) : les vérifications automatisées et
navigateur ci-dessous ont été exécutées ; la pile Keycloak locale déjà disponible sur
`http://localhost:8180` a été utilisée en lecture seule (aucun `docker compose up` exécuté), et la
feuille servie était identique à `infra/keycloak/themes/unify/login/resources/css/unify.css`
(SHA-256 `86de2161…`). Aucun fichier de test Playwright n'a été ajouté ni modifié : les contrôles
navigateur ont été joués par des scripts jetables non versionnés (Chromium headless) puis supprimés.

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

## 6. Conclusion

Tous les contrôles de la vitrine, de la surcharge JSON (valide, invalide, absente, malformée), du
thème Keycloak (statique et visuel), du responsive et des vérifications automatisées sont conformes
aux attendus. Points de vigilance : la surcharge JSON ne s'applique jamais au thème Keycloak
(aligner `unify.css` manuellement en cas de changement d'identité), et un changement de défauts
suit la procédure versionnée de `docs/design-system.md` (§8) avec mise à jour des tests et du thème
Keycloak.
