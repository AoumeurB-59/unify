# Design system Web — référence

Référence technique du design system configurable de la SPA (`web/`). La décision d'architecture
est consignée dans l'[ADR 0039](adr/0039-design-system-web-configurable.md), complétée et amendée
par l'[ADR 0041](adr/0041-themes-design-system-administres.md) pour le catalogue administré de
thèmes et la sélection par l'utilisateur, et par l'[ADR 0042](adr/0042-polices-design-system-et-suppression-elargie-des-themes.md)
pour les polices administrées et la suppression élargie des thèmes. La procédure de validation
manuelle et ses résultats sont dans
[`docs/operations/web-design-system-validation-manuelle.md`](operations/web-design-system-validation-manuelle.md)
et
[`docs/operations/polices-design-system-validation-manuelle.md`](operations/polices-design-system-validation-manuelle.md)
(lot polices et thèmes, tickets 01 à 04). Le vocabulaire métier reste dans
[`GLOSSARY.md`](../GLOSSARY.md) ; ce document ne le modifie pas.

## 1. Vue d'ensemble

Le module `web/src/design-system/` est la **seule source de vérité** des couleurs, de la
typographie et de la forme de l'interface Web :

| Fichier                    | Rôle                                                                    |
| -------------------------- | ----------------------------------------------------------------------- |
| `types.ts`                 | Modèle typé des tokens, surcharges, catalogue, diagnostics et résultats de chargement |
| `defaults.ts`              | Défauts versionnés « Papier & Encre » et version de schéma (`1`)        |
| `fonts.ts`                 | Polices livrées, registre dynamique fusionné, `@font-face` et piles de repli |
| `color.ts`                 | Format hexadécimal, luminance relative, contraste et dérivation `on*`   |
| `validation.ts`            | Validation structurelle, des polices fusionnées et des contrastes WCAG AA |
| `resolve.ts`               | Fusion partielle de la surcharge avec les défauts et dérivation         |
| `loader.ts`                | Chargement de `design-system.json` avant le premier rendu               |
| `catalog.ts`               | Chargement et validation du catalogue public thèmes + polices (délai borné) |
| `bootstrap.ts`             | Chargement parallèle catalogue + surcharge et résolution avant React    |
| `selection.ts`             | Priorité de sélection et persistance locale `unify.designTheme`         |
| `errors.ts`                | Classification des erreurs API (accès refusé, doublon, police, thème)   |
| `variables.ts`             | Génération et application des variables CSS sur la racine               |
| `active.ts`                | Catalogue, polices et configuration actifs en mémoire pour la session   |

La configuration effective se compose en **quatre niveaux**, du plus fort au plus faible priorité
(ADR 0041, complétée par l'ADR 0042 pour le registre de polices) :

1. le **choix personnel de thème** : `localStorage` `unify.designTheme` contient la clé d'un thème
   du catalogue ; son absence signifie « suivre le thème par défaut » ;
2. le **thème par défaut du catalogue administré** en base, exposé par
   `GET /api/v1/design-system/catalog` (§4) ;
3. une **surcharge JSON facultative par déploiement**, servie à côté du build Web
   (`design-system.json`), utilisée en **repli** lorsque le catalogue est indisponible ou ne
   fournit aucun thème valide (§5) ;
4. les **défauts versionnés dans le code** (`web/src/design-system/defaults.ts`).

S'y ajoutent les **préférences orthogonales** : thème système/clair/sombre (`localStorage`
`unify.theme`) et langue français / arabe RTL / anglais LTR (`localStorage` `unify.language`), qui
choisissent respectivement la palette claire ou sombre et la police de base à appliquer au thème
actif (pile latine pour `fr` et `en`, pile arabe pour `ar`).

Le chargement du catalogue et de la surcharge précède le montage React (`web/src/main.tsx`,
`bootstrapDesignSystem`). Le catalogue est administré côté backend dans le module `identity`
(§4) ; l'écran `/administration/design-system` permet aux profils détenant
`identity/design-system/READ`/`UPDATE` (Administrateur par défaut) de l'entretenir, y compris les
polices importées (§7). Le module de thème existant (`web/src/preferences/theme.ts`),
le fournisseur de thème (`web/src/preferences/ThemeProvider.tsx`) et le fournisseur i18n
(`web/src/i18n/I18nProvider.tsx`) délèguent l'application des variables au design system.
`web/src/styles.css` expose ces variables à Tailwind CSS v4 (`@theme inline`) et alimente les
tokens shadcn/ui ; les composants (`web/src/components/ui/`,
`web/src/components/patterns/`) ne codent ni couleur ni police en dur.

## 2. Rôles des tokens

### 2.1 Groupes sémantiques

| Groupe      | Token                                             | Rôle                                                                                                                               |
| ----------- | ------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------- |
| `brand`     | `primary`                                         | Action principale, liens, couleur de focus par défaut                                                                              |
| `brand`     | `secondary`                                       | Action secondaire, accents et surfaces d'appui                                                                                     |
| `brand`     | `accent`                                          | Mise en avant ponctuelle                                                                                                           |
| `brand`     | `onPrimary`, `onSecondary`, `onAccent`            | Texte et icônes posés sur la couleur de marque ; défauts explicites (clair `#FFFFFF`, sombre teinté), recalculés par luminance (`#FFFFFF` ou `#000000`) si la marque est surchargée sans `on*` ; surchargeables individuellement |
| `brand`     | `focus`                                           | Anneau de focus ; suit `primary` par défaut quand celui-ci est surchargé, surchargeable séparément                                 |
| `neutral`   | `background`                                      | Fond général de l'application                                                                                                      |
| `neutral`   | `surface`                                         | Cartes, dialogues, feuilles, champs et menus                                                                                       |
| `neutral`   | `surfaceMuted`                                    | Zones atténuées : onglets, survols neutres, fonds secondaires                                                                     |
| `neutral`   | `text`                                            | Texte principal                                                                                                                    |
| `neutral`   | `textMuted`                                       | Texte secondaire et descriptif                                                                                                     |
| `neutral`   | `border`                                          | Bordure **fine et décorative** : cartes, séparateurs, tableaux, structure                                                        |
| `neutral`   | `borderStrong`                                    | Bordure **forte** (≥ 3:1) : champs, contrôles interactifs, délimitations qui portent du sens                                     |
| `semantic`  | `danger`, `dangerSurface`                         | Erreur, suppression, refus d'accès et surface teintée associée                                                                     |
| `semantic`  | `success`, `successSurface`                       | Confirmation et surface teintée associée                                                                                           |
| `semantic`  | `warning`, `warningSurface`                       | Avertissement et surface teintée associée                                                                                          |
| `semantic`  | `info`, `infoSurface`                             | Information et surface teintée associée                                                                                            |
| `typography`| `latin`, `arabic`, `mono`                         | Clés du registre de polices fusionné (livrées + importées, §7)                                                                     |
| `typography`| `baseSize`                                        | Taille de base en pixels (12 à 24 ; défaut 16), appliquée à `html`                                                                 |
| `typography`| `headingWeight`                                   | Graisse des titres (400, 500, 600 ou 700 ; défaut 600)                                                                             |
| `shape`     | `radius`                                          | Rayon de base en rem (0 à 2 ; défaut 0,75)                                                                                         |

Règles complémentaires :

- **Bordures à deux niveaux** : `border` reste discrète pour la structure ; `borderStrong` est
  réservée aux contrôles et vérifiée à ≥ 3:1 sur `background` et `surface`.
- **États dérivés** : les survols et appuis (`hover`, `active`) sont obtenus par mélange de
  couleurs CSS (modificateurs d'opacité Tailwind ou `color-mix`) à partir des couleurs de marque ;
  aucun jeton supplémentaire n'est à configurer.
- **Palettes explicites** : `light` et `dark` sont définies séparément et complètement ; aucune
  dérivation automatique d'un thème à partir de l'autre n'est effectuée. Surcharger une seule clé
  de `light` ne modifie pas `dark`.
- **Dérivations de marque** : les défauts `on*` sont explicites (clair `#FFFFFF`, sombre teinté
  `#1E1B4B`/`#042F2E`/`#3B1F05`) et ne changent pas sans surcharge. Si une couleur `primary`,
  `secondary` ou `accent` est surchargée sans son `on*`, le texte sur la marque est alors recalculé
  par luminance (noir ou blanc, le contraste le plus élevé). Un `on*` fourni explicitement est
  conservé. Si `primary` change sans `focus` explicite, `focus` prend la nouvelle valeur de
  `primary`.
- **Contrastes** : les seuils WCAG AA sont des garde-fous d'ingénierie (PRODUCT_DEFINITION §19.3
  ne revendique pas une conformité WCAG 2.2 AA certifiée).

### 2.2 Variables CSS et correspondance Tailwind / shadcn/ui

`applyDesignSystemTokens` pose sur `document.documentElement` l'attribut `data-theme`
(`light`/`dark`), `color-scheme` et les variables suivantes :

| Variables CSS                                                                                                                                    | Source                                                                                     |
| ------------------------------------------------------------------------------------------------------------------------------------------------ | ------------------------------------------------------------------------------------------ |
| `--color-background`, `--color-surface`, `--color-surface-muted`                                                                                 | `neutral.background`, `neutral.surface`, `neutral.surfaceMuted`                            |
| `--color-text`, `--color-text-muted`                                                                                                             | `neutral.text`, `neutral.textMuted`                                                        |
| `--color-border`, `--color-border-strong`                                                                                                        | `neutral.border`, `neutral.borderStrong`                                                   |
| `--color-primary`, `--color-secondary`, `--color-accent`                                                                                         | `brand.primary`, `brand.secondary`, `brand.accent`                                         |
| `--color-on-primary`, `--color-on-secondary`, `--color-on-accent`, `--color-focus`                                                               | `brand.onPrimary`, `brand.onSecondary`, `brand.onAccent`, `brand.focus`                     |
| `--color-danger`, `--color-danger-surface`, `--color-success`, `--color-success-surface`, `--color-warning`, `--color-warning-surface`, `--color-info`, `--color-info-surface` | `semantic.*`                                                                               |
| `--font-family-base`                                                                                                                             | pile latine ou arabe selon `lang` (`fr`/`en` : latine ; `ar` : arabe)                      |
| `--font-family-latin`, `--font-family-arabic`, `--font-family-mono`                                                                              | piles du registre de polices fusionné (§7)                                                  |
| `--font-size-base`, `--font-weight-heading`                                                                                                      | `typography.baseSize` (`px`), `typography.headingWeight`                                   |
| `--letter-spacing-heading`, `--line-height-base`                                                                                                 | fixes : `-0.02em` ; `1.7` en arabe, `1.5` sinon                                           |
| `--radius`                                                                                                                                       | `shape.radius` (`rem`)                                                                     |

`web/src/styles.css` fait suivre les tokens shadcn/ui et les utilitaires Tailwind :

- `--background` ← `--color-background`, `--foreground` ← `--color-text` ;
- `--card`, `--popover` ← `--color-surface` ; `--card-foreground`, `--popover-foreground` ← `--color-text` ;
- `--primary` ← `--color-primary`, `--primary-foreground` ← `--color-on-primary` ;
- `--secondary`, `--muted`, `--accent` ← `--color-surface-muted` ; `--secondary-foreground`,
  `--accent-foreground` ← `--color-text` ; `--muted-foreground` ← `--color-text-muted` ;
- `--destructive` ← `--color-danger`, `--destructive-foreground` ← `--color-surface` ;
- `--border` ← `--color-border`, `--input` ← `--color-border-strong`, `--ring` ← `--color-focus` ;
- les alias `--brand-secondary`, `--brand-accent`, `--border-strong`, `--focus`, `--danger`,
  `--danger-surface`, `--success`, `--success-surface`, `--warning`, `--warning-surface`,
  `--info`, `--info-surface` reprennent les variables `--color-*` correspondantes ;
- `@theme inline` expose `--font-sans`/`--font-mono`, les couleurs shadcn/ui, les variantes
  `brand-*`, `border-strong`, `focus`, sémantiques et les rayons dérivés `sm`/`md`/`lg`/`xl`
  (`calc(var(--radius) ± 2px/4px)`).

## 3. Valeurs par défaut « Papier & Encre »

Définies dans `web/src/design-system/defaults.ts` et figées par les tests
(`defaults.test.ts`, `validation.test.ts`, `variables.test.ts`).

### 3.1 Palettes

| Token                         | Clair     | Sombre    |
| ----------------------------- | --------- | --------- |
| `brand.primary`               | `#4338CA` | `#A5B4FC` |
| `brand.secondary`             | `#0F766E` | `#5EEAD4` |
| `brand.accent`                | `#9A3412` | `#F0B27A` |
| `brand.onPrimary`             | `#FFFFFF` | `#1E1B4B` |
| `brand.onSecondary`           | `#FFFFFF` | `#042F2E` |
| `brand.onAccent`              | `#FFFFFF` | `#3B1F05` |
| `brand.focus`                 | `#4338CA` | `#A5B4FC` |
| `neutral.background`          | `#F7F5F0` | `#121110` |
| `neutral.surface`             | `#FFFFFF` | `#1B1A18` |
| `neutral.surfaceMuted`        | `#EFEBE3` | `#262421` |
| `neutral.text`                | `#1C1917` | `#F5F3EF` |
| `neutral.textMuted`           | `#57534E` | `#B8B2A7` |
| `neutral.border`              | `#E2DDD3` | `#35322D` |
| `neutral.borderStrong`        | `#8C8477` | `#8A8478` |
| `semantic.danger`             | `#B42318` | `#FDA29B` |
| `semantic.dangerSurface`      | `#FEF3F2` | `#3A1D1A` |
| `semantic.success`            | `#067647` | `#6CE9A6` |
| `semantic.successSurface`     | `#ECFDF3` | `#12331F` |
| `semantic.warning`            | `#B54708` | `#FEC84B` |
| `semantic.warningSurface`     | `#FFFAEB` | `#3B2A08` |
| `semantic.info`               | `#175CD3` | `#93C5FD` |
| `semantic.infoSurface`        | `#EFF8FF` | `#10243E` |

### 3.2 Typographie et forme

| Token                         | Défaut                    |
| ----------------------------- | ------------------------- |
| `typography.latin`            | `geist` (Geist)           |
| `typography.arabic`           | `ibm-plex-sans-arabic`    |
| `typography.mono`             | `geist-mono` (Geist Mono) |
| `typography.baseSize`         | `16` px                   |
| `typography.headingWeight`    | `600`                     |
| `shape.radius`                | `0.75` rem                |
| Interlignage (`--line-height-base`) | `1.5` en français et en anglais, `1.7` en arabe |
| Interlettrage des titres      | `-0.02em` (fixe)          |
| Rayons dérivés Tailwind       | `sm` = `calc(var(--radius) - 4px)`, `md` = `- 2px`, `lg` = `var(--radius)`, `xl` = `+ 4px` |
| Badges                        | forme pilule (`rounded-full`) |

> Le thème Keycloak reprend ces valeurs par défaut, mais applique la règle noir/blanc par
> luminance aux `on*` : en sombre, ces textes sont donc `#000000` au lieu des défauts teintés
> `#1E1B4B`/`#042F2E`/`#3B1F05` du thème de connexion statique (voir §11).

## 4. Catalogue administré de thèmes

### 4.1 Stockage, seed et identité des thèmes

Le catalogue est porté par le module `identity` (ADR 0041) : table PostgreSQL
`design_system_themes` (migration `V18__create_design_system_themes.sql`) avec les colonnes
suivantes :

| Colonne      | Type           | Contraintes et rôle                                                     |
| ------------ | -------------- | ----------------------------------------------------------------------- |
| `key`        | `varchar(100)` | Clé primaire, format `^[a-z0-9][a-z0-9-]*$`                             |
| `label`      | `varchar(100)` | Libellé affiché non vide ; index unique sur `lower(label)`              |
| `built_in`   | `boolean`      | Thème livré avec l'application (badge d'origine et tri ; supprimable hors défaut) |
| `is_default` | `boolean`      | Thème par défaut ; index unique partiel garantissant un seul défaut     |
| `config`     | `jsonb`        | Document objet de surcharge du schéma v1 (`{}` par défaut)              |
| `created_at` | `timestamptz`  | Date de création                                                        |

Quatre thèmes livrés sont seedés par la migration. Les thèmes livrés ont une clé stable ; un
thème importé reçoit une clé UUID générée par le serveur. Le libellé est retiré des espaces,
contient 1 à 100 caractères et est unique sans tenir compte de la casse :

| Clé            | Libellé        | Par défaut | Configuration                                                              |
| -------------- | -------------- | ---------- | -------------------------------------------------------------------------- |
| `papier-encre` | Papier & Encre | oui        | `{}` — défauts du code (§3)                                                |
| `ocean`        | Océan          | non        | surcharge v1 : Inter/Cairo, rayon 0,5 rem                                  |
| `foret`        | Forêt          | non        | surcharge v1 : Geist/Noto Sans Arabic, rayon 1 rem                         |
| `amethyste`    | Améthyste      | non        | surcharge v1 : Inter/IBM Plex Sans Arabic, base 17 px, titres 500, rayon 0,75 rem |

Aucun renommage ni modification en place n'est proposé : un thème importé se supprime puis se
réimporte. La liste est toujours ordonnée thèmes livrés puis importés, chacun trié par libellé
(insensible à la casse) puis par clé.

Depuis l'ADR 0042, **tout thème non défaut est supprimable**, y compris un thème livré. Le thème
par défaut courant reste protégé (`409` `THEME_DEFAULT`) : pour le supprimer, l'administrateur
désigne d'abord un autre thème par défaut. Le code `THEME_BUILT_IN` n'existe plus dans le
contrat, le backend ni l'interface ; la colonne `built_in` ne conditionne plus la suppression,
mais reste utilisée pour le badge d'origine et l'ordre de liste (thèmes livrés d'abord).
Lorsqu'un thème est supprimé, les utilisateurs qui l'avaient choisi voient leur sélection locale
nettoyée et retombent sur le thème par défaut courant (§4.5).

### 4.2 API REST et formats

Endpoints sous `/api/v1/design-system` (contrat versionné : [`docs/api/openapi.yaml`](api/openapi.yaml),
qui fait foi ; `/v3/api-docs` expose les mêmes chemins et `operationId`, ses annotations
historiques restant partielles sur les nouveaux codes d'erreur des polices, balise
« Design system ») :

| Méthode et chemin              | Permission                     | Réponses principales                                                       |
| ------------------------------ | ------------------------------ | -------------------------------------------------------------------------- |
| `GET /catalog`                 | aucune (public)                | `200` `{ defaultThemeKey, themes, fonts }` (§7)                            |
| `GET /themes`                  | `identity/design-system/READ`  | `200` liste des thèmes ; `401` ; `403`                                     |
| `POST /themes`                 | `identity/design-system/UPDATE`| `201` thème créé ; `400` ; `401` ; `403` ; `409`                           |
| `PUT /themes/{key}/default`    | `identity/design-system/UPDATE`| `204` ; `401` ; `403` ; `404` ; idempotent si déjà défaut (sans écriture ni audit) |
| `DELETE /themes/{key}`         | `identity/design-system/UPDATE`| `204` ; `401` ; `403` ; `404` ; `409`                                      |
| `GET /fonts`                   | `identity/design-system/READ`  | `200` liste d'administration des polices ; `401` ; `403` (§7.4)            |
| `POST /fonts`                  | `identity/design-system/UPDATE`| `201` import multipart ; `400` ; `401` ; `403` ; `409` (§7.4)              |
| `GET /fonts/{key}/file`        | aucune (public)                | `200` fichier `.woff2` ; `404` (§7.4)                                      |
| `DELETE /fonts/{key}`          | `identity/design-system/UPDATE`| `204` ; `401` ; `403` ; `404` ; `409` (§7.4)                               |

Formats :

- **Thème** : `{ "key": "…", "label": "…", "builtIn": true|false, "isDefault": true|false,
  "config": { … } }`. Le catalogue public expose tous les thèmes avec leur configuration brute
  (`config`, document de surcharge v1) et, depuis l'ADR 0042, un tableau `fonts` (§7.4) ;
  `defaultThemeKey` vaut `null` si aucun thème n'est par défaut.
- **Import** (`POST /themes`) : corps `{ "label": "…", "config": { … } }` ; la réponse `201` porte
  le thème créé avec une clé UUID, `builtIn=false`, `isDefault=false` ; `config` est stockée en
  JSONB normalisée par Jackson.
- **Polices** : voir les formats et en-têtes détaillés au §7.4.
- **Codes d'erreur stables** (`ApiError` `{ code, message, details }`) :

| Code                          | Statut | Signification                                                                                              |
| ----------------------------- | ------ | ---------------------------------------------------------------------------------------------------------- |
| `VALIDATION_ERROR`            | `400`  | Enveloppe ou fichier invalide ; `details[].code` vaut `REQUIRED` ou `TOO_LONG` (`field` : `label`/`config` pour un thème ; `key`/`label`/`category`/`file` pour une police), `INVALID_THEME_CONFIG` ou `UNSUPPORTED_SCHEMA_VERSION` (thème), `INVALID_FONT_KEY`, `INVALID_CATEGORY`, `INVALID_FONT_FILE` ou `FILE_TOO_LARGE` (police) |
| `UNAUTHENTICATED`             | `401`  | Jeton absent, invalide ou expiré                                                                           |
| `ACCESS_DENIED`               | `403`  | Permission absente, Compte utilisateur absent ou désactivé                                                 |
| `DESIGN_SYSTEM_THEME_NOT_FOUND` | `404` | Clé de thème inconnue                                                                                     |
| `THEME_LABEL_ALREADY_EXISTS`  | `409`  | Libellé de thème déjà utilisé (comparaison insensible à la casse)                                           |
| `THEME_DEFAULT`               | `409`  | Suppression du thème par défaut refusée                                                                    |

Les codes d'erreur spécifiques aux polices (`FONT_NOT_FOUND`, `DESIGN_SYSTEM_FONT_NOT_FOUND`,
`FONT_KEY_ALREADY_EXISTS`, `FONT_LABEL_ALREADY_EXISTS`, `FONT_BUILT_IN`, `FONT_IN_USE`, ainsi que
les codes de champ `INVALID_FONT_KEY`, `INVALID_CATEGORY`, `INVALID_FONT_FILE`,
`FILE_TOO_LARGE`) sont détaillés au §7.4.

Seul le thème par défaut ne peut pas être supprimé ; tout autre thème (livré ou importé) est
supprimable. L'import de thème, la suppression de thème, la désignation par défaut et toutes les
opérations d'administration des polices vérifient d'abord la permission
`identity/design-system/UPDATE` (ou `READ` pour les listes), avant tout contrôle de format,
d'existence ou de corps multipart.

### 4.3 Permissions et audit

Deux permissions sont déclarées dans le catalogue du module `identity` et attribuées par défaut
au seul Profil **Administrateur** (seed V18), mais accordables à tout autre Profil (intégré ou
personnalisé) via la matrice (ADR 0043) :

| Permission                     | Attribution par défaut | Protection                                                                          |
| ------------------------------ | ---------------------- | ----------------------------------------------------------------------------------- |
| `identity/design-system/READ`  | Administrateur         | non protégée : retirable et attribuable à un autre Profil via la matrice (ADR 0021) |
| `identity/design-system/UPDATE`| Administrateur         | non protégée : retirable et attribuable à un autre Profil via la matrice (ADR 0021) |

Le catalogue public `/catalog` reste sans permission. Une tentative d'administration sans
permission, sans Compte ou avec un Compte désactivé renvoie `403` `ACCESS_DENIED` et est tracée
dans le journal d'audit (`ACCESS_DENIED` avec `reason=MISSING_PERMISSION` / `NO_ACCOUNT` /
`ACCOUNT_DISABLED` et `permission=…`). Un jeton absent est refusé en `401` par la sécurité
resource server.

Les mutations sont tracées dans le journal d'audit append-only (ADR 0030), dans la même
transaction que la mutation, avec le sujet et la Personne de l'administrateur (pseudonymisée par
le journal) :

| Événement                             | Déclencheur                                   | Détails (`details`)             |
| ------------------------------------- | --------------------------------------------- | ------------------------------- |
| `DESIGN_SYSTEM_THEME_IMPORTED`        | Import réussi                                 | `themeKey`, `label`             |
| `DESIGN_SYSTEM_THEME_DELETED`         | Suppression d'un thème (livré ou importé, hors défaut) | `themeKey`, `label`    |
| `DESIGN_SYSTEM_DEFAULT_THEME_CHANGED` | Changement effectif de thème par défaut       | `fromThemeKey`, `toThemeKey`    |
| `DESIGN_SYSTEM_FONT_UPLOADED`         | Import réussi d'une police `.woff2`           | `fontKey`, `label`, `category`, `byteSize`, `sha256` |
| `DESIGN_SYSTEM_FONT_DELETED`          | Suppression d'une police importée             | `fontKey`, `label`, `category`  |

La contrainte `ck_audit_logs_event_type` est étendue par la migration V19 pour les deux
événements de polices. Les écritures sont faites dans la même transaction que la mutation : un
échec d'audit annule l'import ou la suppression. Un `PUT .../default` sur le thème déjà par défaut
est idempotent et n'écrit aucun audit. Une opération refusée (`400`, `403`, `404`, `409`) n'écrit
aucun événement de mutation ; les refus d'accès sont tracés par `ACCESS_DENIED`. La sélection
personnelle d'un thème, la consultation et l'utilisation d'une police dans un thème ne sont pas
auditées séparément.

### 4.4 Validation partagée Web / backend

- **Validation complète dans le Web** : le formulaire d'import, l'écran d'administration et le
  chargement du catalogue réutilisent le validateur unique du §6 (structure, clés autorisées,
  polices du **registre fusionné** livrées + importées, bornes, contrastes WCAG AA sur la
  configuration fusionnée claire et sombre). En cas de problème, le formulaire affiche les
  diagnostics (clé, code, ratio et seuil éventuels) et n'envoie rien ; au chargement,
  `catalog.ts` enregistre d'abord les polices dynamiques valides puis ignore individuellement
  tout thème invalide et conserve les thèmes valides. La surcharge de déploiement
  `design-system.json` reste validée contre les seules polices livrées (§5, §7.6).
- **Enveloppe seule dans le backend** : après l'autorisation, le backend vérifie que la racine est
  un objet JSON non nul, que `label` est une chaîne (espaces retirés, 1 à 100 caractères, unique
  sans tenir compte de la casse), que `config` est un objet JSON non nul, que `schemaVersion`,
  s'il est présent, est un entier strictement égal à `1`, et que la sérialisation normalisée de
  `config` ne dépasse pas **65 536 caractères** (`TOO_LONG`). Il ne contrôle ni les clés inconnues,
  ni les couleurs, ni les polices, ni les contrastes : un thème qui ne respecte que l'enveloppe
  est stocké mais ignoré par le Web. Ce choix évite deux validateurs divergents ; les fichiers
  déjà validés (Océan, Forêt, Améthyste) restent au schéma v1.

### 4.5 Chargement, priorité et sélection locale

- **Bootstrap** (`web/src/main.tsx`, `bootstrapDesignSystem`) : le catalogue public
  (`GET /api/v1/design-system/catalog`) et la surcharge de déploiement (`design-system.json`) sont
  chargés **en parallèle** avant le montage React, chacun avec un délai borné de **1 500 ms**
  (`AbortController`). Les polices dynamiques valides du catalogue sont d'abord enregistrées
  (registre fusionné et feuille `@font-face`, §7.5), puis les thèmes sont validés contre ce
  registre et les thèmes valides sont conservés en mémoire ; les échecs réseau, timeouts, JSON
  invalides, entrées de polices invalides et thèmes invalides sont ignorés silencieusement
  (diagnostic en développement uniquement). Un catalogue sans champ `fonts` reste valide et
  n'offre que les polices livrées (§7.8).
- **Priorité de résolution** (`selection.ts`), de la plus forte à la plus faible :
  1. choix personnel valide (`localStorage` `unify.designTheme`, clé présente dans le catalogue
     validé) ;
  2. thème par défaut valide du catalogue (`defaultThemeKey`, sinon premier thème marqué
     `isDefault`) ;
  3. surcharge `design-system.json` valide ;
  4. défauts du code (§3).
- **Persistance locale** : `unify.designTheme` contient la clé du thème choisi ; l'absence de clé
  (ou une valeur vide) signifie « suivre le thème par défaut ». Le choix n'est pas enregistré
  côté serveur et n'est pas synchronisé entre appareils. Une clé inconnue ou supprimée est ignorée
  et effacée du stockage ; la configuration retombe sur le thème par défaut courant. Lorsqu'un
  thème est supprimé dans l'écran d'administration, le catalogue actif est rechargé
  immédiatement : `ThemeProvider` nettoie alors la clé locale obsolète et applique le thème par
  défaut sans attendre le prochain rechargement ; les autres utilisateurs basculent au prochain
  chargement de l'application.
- **Application immédiate** : `ThemeProvider` étend son contexte avec `themes`,
  `selectedThemeKey`, `defaultThemeKey`, `defaultThemeLabel` et `setThemeKey` ; changer de thème
  réapplique les variables CSS sans rechargement. La bascule clair/sombre (`unify.theme`) et la
  langue (`unify.language`) restent inchangées et s'appliquent au thème actif, avant connexion
  comme dans l'espace authentifié ou la page publique de confirmation d'e-mail.

### 4.6 Sélecteur d'en-tête et écran d'administration

- **Sélecteur** (`web/src/components/ThemeSelector.tsx`) : sélecteur natif accessible libellé
  « Thème » / « المظهر », présent dans l'en-tête anonyme (`AppHeader`) et la barre supérieure de
  la coquille (`AppShell`). Il n'est pas rendu si le catalogue contient au plus un thème ; sa
  première option « Thème par défaut (nom) » correspond à l'absence de `unify.designTheme`, puis
  viennent les thèmes valides du catalogue.
- **Écran d'administration** (`web/src/pages/DesignSystemThemesPage.tsx`, route
  `/administration/design-system`) : accessible aux profils détenant la permission effective
  `identity/design-system/READ` (l'entrée de navigation Administration est pilotée par les
  permissions effectives de `/me`, y compris pour un Profil personnalisé) ; un Compte sans cette
  permission voit le message d'accès refusé sans appel à l'API, les actions d'écriture restent
  conditionnées par `identity/design-system/UPDATE` et les appels API restent contrôlés par les
  permissions READ/UPDATE. L'écran présente :
  - la liste des thèmes avec libellé, clé, badges « Thème livré » / « Thème par défaut » et aperçu
    clair/sombre (trois pastilles fond, texte, primaire dérivées du thème résolu ; un thème
    invalide affiche « Thème invalide : aperçu indisponible ») ;
  - boutons « Définir par défaut » et « Supprimer » sur **tout thème non par défaut**, qu'il soit
    livré ou importé ; un thème par défaut n'affiche aucune de ces actions. « Supprimer » ouvre un
    dialogue de confirmation (`ConfirmDialog`) rappelant que les utilisateurs qui l'avaient choisi
    reviendront au thème par défaut ;
  - formulaire d'import : champ libellé (pré-rempli avec le nom du fichier sans extension quand il
    est vide), champ fichier `.json` ou zone de collage JSON, diagnostics en direct du validateur,
    bouton « Importer le thème » ;
  - section « Polices » (ADR 0042, §7.7) : liste des polices livrées et importées, import `.woff2`
    et suppression des seules polices importées avec confirmation ;
  - messages de succès et messages d'erreur localisés selon le code HTTP/stable (`400`, `401`,
    `403`, `404`, `409`), puis rechargement de la liste et du catalogue actif ; les autres
    utilisateurs voient les changements au prochain chargement de l'application. Tous les
    libellés existent en français, en arabe RTL et en anglais (`designSystem.*`,
    `settings.designTheme*`).

### 4.7 Limite : thème Keycloak inchangé

Le catalogue administré de thèmes, les polices administrées, le thème par défaut et le choix
local de l'utilisateur ne s'appliquent **jamais** au thème de connexion Keycloak, qui reste
statique et aligné sur les défauts « Papier & Encre » (§11). Aucune synchronisation n'est
introduite.

## 5. Surcharge JSON de déploiement (repli)

Depuis l'ADR 0041, la surcharge `design-system.json` reste supportée comme **repli** : elle n'est
retenue que lorsqu'aucun choix personnel valide ni thème par défaut valide du catalogue n'est
disponible (catalogue absent, en échec, vide ou sans thème valide). Elle conserve le format et les
règles ci-dessous. Conformément à l'ADR 0042, sa validation utilise **uniquement les polices
livrées** (`BUILT_IN_FONT_LOOKUP`) : une clé de police importée y est refusée comme `unknown-font`,
afin que le repli reste indépendant de la disponibilité de la base.

### 5.1 Fichier et chargement

- **Nom et emplacement** : `design-system.json`, servi à la base du build Web
  (`${import.meta.env.BASE_URL}design-system.json`, soit `/design-system.json` par défaut). En
  déploiement, le fichier se dépose à côté d'`index.html` (dans la racine servie par nginx,
  `/usr/share/nginx/html/design-system.json` dans l'image Web) ; aucun rebuild n'est nécessaire.
- **Moment du chargement** : avant le montage React (`web/src/main.tsx`), en parallèle du
  catalogue public, afin d'éviter un flash des couleurs ou polices par défaut. La lecture
  complète du corps de la réponse est bornée par un délai de **1 500 ms**
  (`DESIGN_SYSTEM_OVERRIDE_TIMEOUT_MS`, annulation par `AbortController`).
- **En-tête** : requête `GET` avec `Accept: application/json`.
- **Comportement en cas d'échec** : l'application démarre toujours avec les défauts.

| Situation                                                         | Statut        | Configuration appliquée | Diagnostic                         |
| ----------------------------------------------------------------- | ------------- | ----------------------- | ---------------------------------- |
| Fichier valide                                                    | `applied`     | défauts + surcharge     | aucun                              |
| `404`                                                             | `missing`     | défauts                 | aucun (silencieux)                 |
| Erreur réseau, HTTP non 2xx autre que 404                         | `unavailable` | défauts                 | aucun (silencieux)                 |
| Délai de 1 500 ms dépassé (requête ou lecture du corps)           | `timeout`     | défauts                 | aucun (silencieux)                 |
| JSON malformé, structure ou clés invalides, contrastes insuffisants | `invalid`  | défauts (refus en bloc) | `issues` dans le résultat ; en développement uniquement, `console.error` liste les clés fautives |

> Avec le `try_files` SPA de nginx, un fichier absent peut renvoyer `index.html` en `200` plutôt
> qu'un `404` ; le corps n'est alors pas un JSON valide et les défauts s'appliquent également
> (statut `invalid`, sans impact visuel). Pour un diagnostic clair en développement, ne pas
> laisser de fichier partiel à la racine du build.

### 5.2 Format et clés

La surcharge est un **objet JSON partiel** de même structure que les défauts. La fusion est
profonde par groupe de couleurs : une clé absente conserve la valeur par défaut, une clé fournie
remplace la valeur correspondante. Une clé inconnue, à n'importe quel niveau, est une erreur.

Structure complète (toutes les clés sont facultatives sauf que `schemaVersion`, s'il est présent,
doit valoir `1`) :

```json
{
  "schemaVersion": 1,
  "typography": {
    "latin": "geist",
    "arabic": "ibm-plex-sans-arabic",
    "mono": "geist-mono",
    "baseSize": 16,
    "headingWeight": 600
  },
  "shape": {
    "radius": 0.75
  },
  "light": {
    "brand": {
      "primary": "#4338CA",
      "secondary": "#0F766E",
      "accent": "#9A3412",
      "onPrimary": "#FFFFFF",
      "onSecondary": "#FFFFFF",
      "onAccent": "#FFFFFF",
      "focus": "#4338CA"
    },
    "neutral": {
      "background": "#F7F5F0",
      "surface": "#FFFFFF",
      "surfaceMuted": "#EFEBE3",
      "text": "#1C1917",
      "textMuted": "#57534E",
      "border": "#E2DDD3",
      "borderStrong": "#8C8477"
    },
    "semantic": {
      "danger": "#B42318",
      "dangerSurface": "#FEF3F2",
      "success": "#067647",
      "successSurface": "#ECFDF3",
      "warning": "#B54708",
      "warningSurface": "#FFFAEB",
      "info": "#175CD3",
      "infoSurface": "#EFF8FF"
    }
  },
  "dark": {
    "brand": {
      "primary": "#A5B4FC",
      "secondary": "#5EEAD4",
      "accent": "#F0B27A",
      "onPrimary": "#1E1B4B",
      "onSecondary": "#042F2E",
      "onAccent": "#3B1F05",
      "focus": "#A5B4FC"
    },
    "neutral": {
      "background": "#121110",
      "surface": "#1B1A18",
      "surfaceMuted": "#262421",
      "text": "#F5F3EF",
      "textMuted": "#B8B2A7",
      "border": "#35322D",
      "borderStrong": "#8A8478"
    },
    "semantic": {
      "danger": "#FDA29B",
      "dangerSurface": "#3A1D1A",
      "success": "#6CE9A6",
      "successSurface": "#12331F",
      "warning": "#FEC84B",
      "warningSurface": "#3B2A08",
      "info": "#93C5FD",
      "infoSurface": "#10243E"
    }
  }
}
```

Exemple minimal de surcharge valide (seules les clés fournies changent ; `onPrimary` est dérivé
automatiquement du nouveau primaire, `dark` reste par défaut) :

```json
{
  "schemaVersion": 1,
  "light": { "brand": { "primary": "#1E3A8A" } },
  "typography": { "latin": "inter" },
  "shape": { "radius": 1 }
}
```

Clés autorisées par groupe :

| Niveau                | Clés autorisées                                                                                   |
| --------------------- | ------------------------------------------------------------------------------------------------- |
| Racine                | `schemaVersion`, `typography`, `shape`, `light`, `dark`                                           |
| `typography`          | `latin`, `arabic`, `mono`, `baseSize`, `headingWeight`                                            |
| `shape`               | `radius`                                                                                          |
| `light` / `dark`      | `brand`, `neutral`, `semantic`                                                                    |
| `brand`               | `primary`, `secondary`, `accent`, `onPrimary`, `onSecondary`, `onAccent`, `focus`                 |
| `neutral`             | `background`, `surface`, `surfaceMuted`, `text`, `textMuted`, `border`, `borderStrong`            |
| `semantic`            | `danger`, `dangerSurface`, `success`, `successSurface`, `warning`, `warningSurface`, `info`, `infoSurface` |

## 6. Règles de validation

Toute erreur rend la configuration **refusée en bloc** : aucune clé n'est appliquée partiellement,
les défauts sont utilisés et le diagnostic est retourné (`DesignSystemIssue[]`).

### 6.1 Validation structurelle et de format

| Règle                | Contrainte                                                                                           |
| -------------------- | ---------------------------------------------------------------------------------------------------- |
| Racine               | Objet JSON non nul et non tableau (un tableau, `null`, une chaîne ou un nombre produit `invalid-root`) |
| Groupes              | `typography`, `shape`, `light`, `dark`, `brand`, `neutral`, `semantic` doivent être des objets non tableaux |
| Clés                 | Toute clé hors des listes autorisées est refusée (`unknown-key`) à tous les niveaux                  |
| `schemaVersion`      | Facultatif ; s'il est présent, nombre strictement égal à `1` (`unsupported-schema-version` sinon)     |
| Couleurs             | Chaîne respectant strictement `#RRGGBB` (six chiffres hexadécimaux, `#FFF` et les noms refusés) (`invalid-color`) |
| Polices              | Clé du registre fusionné (§7) — livrées et importées pour les thèmes, livrées seules pour la surcharge de déploiement — appartenant à la catégorie du champ (`latin`, `arabic`, `mono`) (`unknown-font`, `font-category-mismatch`) |
| `typography.baseSize`| Nombre fini compris entre `12` et `24` inclus (pixels) (`out-of-range`)                                |
| `typography.headingWeight` | Nombre fini parmi `400`, `500`, `600`, `700` (`unsupported-weight`)                            |
| `shape.radius`       | Nombre fini compris entre `0` et `2` inclus (rem) (`out-of-range`)                                    |
| Types                | Chaînes pour les couleurs et clés de police ; nombres pour `baseSize`, `headingWeight`, `radius`, `schemaVersion` (`invalid-type` sinon) |

Un objet vide `{}` est valide et produit exactement les défauts. Les nombres sous forme de chaîne
(`"16"`), `NaN` ou l'infini sont refusés.

### 6.2 Validation des contrastes

Après fusion avec les défauts, la configuration complète est contrôlée sur **les deux thèmes**
(`light` et `dark`) avec la formule de luminance relative WCAG :

| Contraste vérifié                                                                    | Seuil minimal |
| ------------------------------------------------------------------------------------ | ------------- |
| `neutral.text` et `neutral.textMuted` sur `background`, `surface`, `surfaceMuted`     | ≥ 4,5:1       |
| `brand.primary`, `brand.secondary`, `brand.accent` sur `background`, `surface`, `surfaceMuted` | ≥ 4,5:1 |
| `semantic.danger`, `success`, `warning`, `info` sur `background`, `surface`, `surfaceMuted` | ≥ 4,5:1 |
| chaque couleur sémantique sur sa surface teintée (`danger` sur `dangerSurface`, etc.) | ≥ 4,5:1      |
| `brand.onPrimary` sur `brand.primary`, `onSecondary` sur `secondary`, `onAccent` sur `accent` | ≥ 4,5:1 |
| `neutral.borderStrong` sur `background` et `surface`                                 | ≥ 3:1         |
| `brand.focus` sur `background` et `surface`                                          | ≥ 3:1         |

La bordure décorative `border` n'est pas soumise au seuil de 3:1 (elle ne porte pas la
délimitation des contrôles) ; les états dérivés (survol/appui) ne sont pas contrôlés
individuellement. Les défauts sont figés comme valides par les tests de `defaults.test.ts`.

### 6.3 Diagnostic

Chaque problème est un objet `DesignSystemIssue` :

```ts
{
  code: 'insufficient-contrast',
  key: 'light.neutral.text',
  message: 'Contraste insuffisant entre light.neutral.text (#AAAAAA) et light.neutral.background (#F7F5F0) : 2.13:1 < 4.5:1',
  comparedWith: 'light.neutral.background',
  ratio: 2.13,
  minimum: 4.5,
}
```

Codes possibles : `malformed-json`, `invalid-root`, `unknown-key`, `unsupported-schema-version`,
`invalid-type`, `invalid-color`, `unknown-font`, `font-category-mismatch`, `out-of-range`,
`unsupported-weight`, `insufficient-contrast`. Les champs `comparedWith`, `ratio` et `minimum`
sont fournis pour les problèmes de contraste ; `key` indique le chemin de la clé fautive.

## 7. Polices du design system

Depuis l'ADR 0042, le catalogue de polices comprend deux origines, fusionnées dans un **registre
unique** côté Web :

1. les **polices livrées**, embarquées dans le build Web via les paquets `@fontsource*` déjà
   installés ;
2. les **polices importées**, stockées en base PostgreSQL et servies par le backend.

Aucune requête CDN ni externe n'est effectuée : les polices livrées viennent du bundle Web et les
polices importées uniquement du backend de l'application (souveraineté, ADR 0024). Les polices
livrées gardent leurs piles et métadonnées statiques ; les polices importées reçoivent une famille
CSS générée et une pile de repli par catégorie.

### 7.1 Polices livrées

Chacune est installée via un paquet `@fontsource*` importé dans `web/src/main.tsx` et déclarée
dans `web/src/design-system/fonts.ts` (`FONT_CATALOG`). Le backend les expose avec
`builtIn=true` et une version fixe (`1`) : le catalogue public les décrit sans `sha256` ni
`byteSize`, tandis que la liste d'administration les expose avec `sha256` et `byteSize` à
`null` (§7.4). Elles ne sont jamais stockées en base, ne sont pas servies par l'endpoint public
de fichier et ne sont pas supprimables (`FONT_BUILT_IN`).

| Clé                     | Libellé               | Catégorie | Graisses disponibles | Pile CSS (`stack`)                                                                                                |
| ----------------------- | --------------------- | --------- | -------------------- | ----------------------------------------------------------------------------------------------------------------- |
| `geist`                 | Geist                 | `latin`   | 400, 500, 600, 700   | `'Geist Variable', 'Geist', 'Segoe UI', system-ui, -apple-system, sans-serif`                                     |
| `inter`                 | Inter                 | `latin`   | 400, 500, 600, 700   | `'Inter Variable', 'Inter', 'Segoe UI', system-ui, -apple-system, sans-serif`                                     |
| `ibm-plex-sans-arabic`  | IBM Plex Sans Arabic  | `arabic`  | 400, 500, 600, 700   | `'IBM Plex Sans Arabic', 'Noto Sans Arabic', 'Segoe UI', Tahoma, Arial, sans-serif`                                |
| `noto-sans-arabic`      | Noto Sans Arabic      | `arabic`  | 400, 500, 600, 700   | `'Noto Sans Arabic', 'Noto Naskh Arabic', 'Segoe UI', Tahoma, Arial, sans-serif`                                  |
| `cairo`                 | Cairo                 | `arabic`  | 400, 500, 600, 700   | `'Cairo Variable', 'Cairo', 'Noto Sans Arabic', 'Segoe UI', Tahoma, Arial, sans-serif`                            |
| `geist-mono`            | Geist Mono            | `mono`    | 400, 500, 600, 700   | `'Geist Mono Variable', 'Geist Mono', ui-monospace, SFMono-Regular, Menlo, Consolas, monospace`                    |

- Paire par défaut : **Geist** (latin) + **IBM Plex Sans Arabic** (arabe), **Geist Mono**
  (identifiants et données).
- Alternatives livrées : **Inter** pour le latin, **Noto Sans Arabic** ou **Cairo** pour l'arabe ;
  `mono` n'accepte que `geist-mono`.
- Chargement effectif : paquets variables (`geist`, `geist-mono`, `inter`, `cairo`) via
  `@fontsource-variable/*/index.css` ; `IBM Plex Sans Arabic` et `Noto Sans Arabic` limités aux
  sous-ensembles arabes et aux graisses 400/500/600/700. Les piles incluent des replis système.

### 7.2 Polices importées : format, stockage et limites

Une police importée est un **fichier `.woff2` variable unique** (pas de police statique
multi-fichiers par graisse, pas de sous-ensembles, pas de conversion). Elle est décrite par :

| Champ            | Contrainte                                                                                       |
| ---------------- | ------------------------------------------------------------------------------------------------ |
| `key`            | Clé technique stable, `^[a-z0-9][a-z0-9-]*$`, 1 à 100 caractères ; unique parmi les polices livrées et importées |
| `label`          | Libellé affiché, espaces de début et de fin retirés, 1 à 100 caractères ; unique sans tenir compte de la casse (y compris face aux libellés livrés) |
| `category`       | `latin`, `arabic` ou `mono`                                                                      |
| `file`           | Fichier `.woff2` non vide, **2 Mio maximum** (`2 097 152` octets), en-tête binaire ASCII `wOF2` |
| `sha256`         | Empreinte SHA-256 du fichier, calculée par le serveur (`64` caractères hexadécimaux)             |
| `byte_size`      | Taille réelle du fichier en octets, calculée par le serveur                                     |
| `version`        | Préfixe de 12 caractères du `sha256`, utilisé pour versionner l'URL et invalider le cache        |

Le backend calcule lui-même l'empreinte et la taille et ne fait pas confiance aux valeurs client.
La requête `multipart/form-data` est limitée à **3 Mio** (`spring.servlet.multipart.max-file-size`
et `max-request-size`), avec une résolution multipart différée pour vérifier l'autorisation avant
toute lecture du corps. Aucune mise à jour en place n'est proposée : on supprime puis réimporte
(cette réimportation produit une nouvelle URL versionnée et un nouvel `ETag`). Une clé ou un
libellé déjà utilisé — livré ou importé — est refusé (`FONT_KEY_ALREADY_EXISTS`,
`FONT_LABEL_ALREADY_EXISTS`).

Les polices importées sont stockées dans la table PostgreSQL `design_system_fonts` (module
`identity`, migration **V19** `V19__create_design_system_fonts.sql`) :

| Colonne        | Type           | Contraintes et rôle                                              |
| -------------- | -------------- | ---------------------------------------------------------------- |
| `key`          | `varchar(100)` | Clé primaire ; format `^[a-z0-9][a-z0-9-]*$`                     |
| `label`        | `varchar(100)` | Non vide ; index unique `uq_design_system_fonts_label_lower` sur `lower(label)` |
| `category`     | `varchar(16)`  | `latin`, `arabic` ou `mono`                                      |
| `file_content` | `bytea`        | Contenu binaire non vide du `.woff2`                             |
| `sha256`       | `char(64)`     | 64 caractères hexadécimaux                                       |
| `byte_size`    | `integer`      | Strictement positif                                              |
| `created_at`   | `timestamptz`  | Date de création                                                 |

La migration V19 accorde à `unify_app` les droits `SELECT`, `INSERT` et `DELETE` uniquement (le
privilège `UPDATE` par défaut est retiré) et étend la contrainte `ck_audit_logs_event_type` avec
`DESIGN_SYSTEM_FONT_UPLOADED` et `DESIGN_SYSTEM_FONT_DELETED`. La migration V18 n'est pas modifiée
et **la migration V19 ne doit pas être modifiée après application** : toute évolution ultérieure
de la table ou des événements passe par une nouvelle migration versionnée.

### 7.3 Catégories, familles générées et piles de repli

Chaque police importée reçoit une famille CSS générée `UnifyFont-<key>` (jamais une famille
fournie par le client) et une pile de repli déterminée par sa catégorie, sans accepter de pile
utilisateur ou serveur :

| Catégorie | Pile de repli (`DYNAMIC_FONT_FALLBACKS`)                                                                         |
| --------- | ---------------------------------------------------------------------------------------------------------------- |
| `latin`   | `'Geist Variable', 'Geist', 'Segoe UI', system-ui, -apple-system, sans-serif`                                     |
| `arabic`  | `'IBM Plex Sans Arabic', 'Noto Sans Arabic', 'Segoe UI', Tahoma, Arial, sans-serif`                                |
| `mono`    | `'Geist Mono Variable', 'Geist Mono', ui-monospace, SFMono-Regular, Menlo, Consolas, monospace`                    |

La pile effective d'une police dynamique est `'UnifyFont-<key>', <pile de repli de la catégorie>`.
La validation impose qu'une clé utilisée dans `typography.latin`, `typography.arabic` ou
`typography.mono` appartienne à la catégorie correspondante (`font-category-mismatch` sinon) ;
une police absente du registre fusionné produit `unknown-font`. Les variables
`--font-family-latin`, `--font-family-arabic`, `--font-family-mono` et `--font-family-base`
(selon `lang`) utilisent ces piles, en clair comme en sombre et en français comme en arabe ; si le
fichier d'une police dynamique échoue à charger, la pile de repli système de sa catégorie prend
le relais.

### 7.4 API publique et d'administration

Endpoints sous `/api/v1/design-system/fonts` (contrat versionné : [`docs/api/openapi.yaml`](api/openapi.yaml),
balise « Design system ») :

| Méthode et chemin                | Permission                      | Réponses principales                                                                                   |
| -------------------------------- | ------------------------------- | ------------------------------------------------------------------------------------------------------ |
| `GET /api/v1/design-system/catalog` | aucune (public)              | `200` `{ defaultThemeKey, themes, fonts }` ; `fonts` = livrées puis importées, triées par libellé puis clé |
| `GET /api/v1/design-system/fonts`    | `identity/design-system/READ` | `200` liste d'administration ; `401` ; `403`                                                           |
| `POST /api/v1/design-system/fonts`   | `identity/design-system/UPDATE` | `201` police créée ; `400` ; `401` ; `403` ; `409` (autorisation vérifiée avant tout contrôle de format) |
| `DELETE /api/v1/design-system/fonts/{key}` | `identity/design-system/UPDATE` | `204` ; `401` ; `403` ; `404` ; `409`                                                            |
| `GET /api/v1/design-system/fonts/{key}/file` | aucune (public)       | `200` fichier `.woff2` ; `404` (`DESIGN_SYSTEM_FONT_NOT_FOUND`)                                         |

Formats et comportements :

- **Catalogue public** (`GET /catalog`) : chaque entrée de `fonts` est
  `{ "key": "manrope", "label": "Manrope", "category": "latin", "builtIn": false, "version": "3f2a9c1b7de4" }`.
  Les polices livrées ont `builtIn=true` et `version="1"` ; les polices importées ont
  `builtIn=false` et `version` = préfixe de 12 caractères du SHA-256. Le catalogue public n'expose
  ni `sha256` ni `byteSize`. Les polices livrées et importées sont listées livrées d'abord puis
  importées, chacune triée par libellé (insensible à la casse) puis par clé.
- **Liste d'administration** (`GET /fonts`) : mêmes champs plus `sha256` (chaîne de 64 caractères)
  et `byteSize` (entier) pour une police importée, `null` pour une police livrée. Exige la
  permission `identity/design-system/READ`.
- **Import** (`POST /fonts`, permission `identity/design-system/UPDATE`) : corps
  `multipart/form-data` avec les champs `key`, `label`, `category` et `file`. La réponse `201`
  porte les métadonnées d'administration de la police créée (`key`, `label` retiré des espaces,
  `category`, `builtIn=false`, `version`, `sha256`, `byteSize`). Un corps non multipart, absent ou
  malformé est traité comme une validation `400` (`details[].code=REQUIRED` sur les champs
  manquants, dont `file`) ; un dépassement de la limite multipart produit
  `details[].code=FILE_TOO_LARGE` sur `file`.
- **Suppression** (`DELETE /fonts/{key}`, permission `identity/design-system/UPDATE`) : `204` pour
  une police importée non référencée. `409` `FONT_BUILT_IN` pour une police livrée, `409`
  `FONT_IN_USE` si au moins un thème stocké (y compris un thème invalide) référence la clé dans
  `typography.latin`, `typography.arabic` ou `typography.mono`, `404` `FONT_NOT_FOUND` pour une
  clé inconnue.
- **Fichier public** (`GET /fonts/{key}/file`, sans authentification) : sert uniquement une police
  importée stockée en base. Une clé inconnue ou une police livrée renvoie `404`
  `DESIGN_SYSTEM_FONT_NOT_FOUND`. La réponse `200` porte :
  - `Content-Type: font/woff2` ;
  - `Content-Disposition: inline; filename="<key>.woff2"` ;
  - `X-Content-Type-Options: nosniff` (en-têtes de sécurité existants conservés) ;
  - `ETag: "<sha256>"` ;
  - `Cache-Control: public, max-age=31536000, immutable`.

  L'URL publique est versionnée par le Web en `?v=<version>` (préfixe du SHA-256) ; le serveur ne
  dépend pas de ce paramètre pour servir le fichier courant, mais le cache navigateur et
  intermédiaire reste immuable pour une version donnée et une réimportation change le SHA-256, le
  `ETag` et l'URL.

Codes d'erreur stables supplémentaires des polices (en plus de `VALIDATION_ERROR` / `ApiError` du
§4.2) :

| Code                          | Statut | Signification                                                                                       |
| ----------------------------- | ------ | --------------------------------------------------------------------------------------------------- |
| `VALIDATION_ERROR` (champs)   | `400`  | `details[].code` : `REQUIRED`, `TOO_LONG`, `INVALID_FONT_KEY`, `INVALID_CATEGORY`, `INVALID_FONT_FILE`, `FILE_TOO_LARGE` (`field` : `key`, `label`, `category`, `file`) |
| `ACCESS_DENIED`               | `403`  | Permission absente, Compte utilisateur absent ou désactivé ; refus tracé dans le journal d'audit    |
| `FONT_NOT_FOUND`              | `404`  | Clé de police inconnue en administration                                                            |
| `DESIGN_SYSTEM_FONT_NOT_FOUND`| `404`  | Clé inconnue ou police livrée sur le téléchargement public                                          |
| `FONT_KEY_ALREADY_EXISTS`     | `409`  | Clé déjà utilisée par une police livrée ou importée                                                 |
| `FONT_LABEL_ALREADY_EXISTS`   | `409`  | Libellé déjà utilisé, sans tenir compte de la casse                                                 |
| `FONT_BUILT_IN`               | `409`  | Suppression d'une police livrée refusée                                                             |
| `FONT_IN_USE`                 | `409`  | Suppression d'une police référencée par au moins un thème refusée                                   |

L'import et la suppression sont tracés dans le journal d'audit (`DESIGN_SYSTEM_FONT_UPLOADED` et
`DESIGN_SYSTEM_FONT_DELETED`, §4.3) dans la même transaction que la mutation ; un refus d'accès
est tracé par `ACCESS_DENIED` même lorsque le corps multipart est invalide ou hors limite.

### 7.5 Chargement, règles `@font-face` et ordre de validation

- **Ordre au bootstrap** : le Web charge le catalogue public (et la surcharge de déploiement en
  parallèle, délai borné de 1 500 ms), valide et enregistre d'abord les **polices dynamiques**
  valides du champ `fonts`, puis valide les **thèmes** contre le registre fusionné, puis résout la
  sélection selon la priorité inchangée (§4.5). Les polices livrées restent chargées par les
  imports `@fontsource*` de `web/src/main.tsx`.
- **Registre dynamique** (`web/src/design-system/fonts.ts`) : `applyCatalogFonts` reconstruit les
  polices importées à chaque chargement du catalogue. Une entrée dont la clé ne respecte pas
  `^[a-z0-9][a-z0-9-]*$` (1 à 100 caractères), dont la catégorie est inconnue, dont la version est
  vide, dont la clé est en double ou appartient aux polices livrées est ignorée. Le catalogue
  actif est mis à jour après mutation dans l'écran d'administration (`setDesignSystemCatalog`),
  ce qui réapplique immédiatement registre, feuille de style et variables CSS.
- **Feuille `@font-face`** : au chargement, le Web crée ou met à jour dans `document.head` une
  feuille de style dédiée d'identifiant `unify-design-system-font-faces`, avec une règle par
  police importée :

  ```css
  @font-face {
    font-family: 'UnifyFont-<key>';
    src: url("<base API>/api/v1/design-system/fonts/<key>/file?v=<version>") format("woff2");
    font-weight: 100 900;
    font-display: swap;
  }
  ```

  La base API provient de la configuration du Web (`apiConfig.baseUrl`) et la clé comme la
  version sont encodées (`encodeURIComponent`) : aucune URL fournie par le serveur n'est
  interpolée brute. Les polices retirées du catalogue (suppression ou rechargement) disparaissent
  de la feuille et du registre. Une police livrée n'apparaît jamais dans cette feuille.
- **Repli** : en cas de catalogue indisponible, de timeout ou de catalogue vide/invalide, les
  polices livrées et la surcharge `design-system.json` (validée contre les seules polices livrées)
  suffisent au fonctionnement actuel ; aucune requête ne bloque le montage de l'application.

### 7.6 Validation fusionnée

- `validateDesignSystemOverride` et `resolveDesignSystemOverride` acceptent un `FontLookup` ; par
  défaut ils utilisent `MERGED_FONT_LOOKUP` (polices livrées + polices dynamiques du catalogue).
  Le formulaire d'import de thème, l'écran d'administration et le chargement du catalogue
  (`catalog.ts`) utilisent ainsi le registre fusionné.
- `unknown-font` indique la clé fautive et énumère les clés disponibles du registre (livrées et
  importées) ; `font-category-mismatch` distingue une clé connue placée dans la mauvaise
  catégorie. Les diagnostics d'une entrée `fonts` invalide du catalogue utilisent `invalid-type`
  avec la clé `fonts[i]` et n'invalident ni les autres polices ni les thèmes valides.
- Un thème du catalogue qui référence une police absente ou invalide est ignoré comme
  auparavant ; le thème par défaut valide (ou la surcharge de repli) s'applique.
- La validation de la surcharge de déploiement `design-system.json` utilise explicitement
  `BUILT_IN_FONT_LOOKUP` (`loader.ts`) et refuse donc une police importée (`unknown-font`) pour
  rester indépendante de la disponibilité de la base.

### 7.7 Administration des polices dans l'écran `/administration/design-system`

La section **« Polices »** (`web/src/pages/DesignSystemThemesPage.tsx`, libellés français, arabe
RTL et anglais) présente :

- **Liste** : libellé avec badge « Police livrée » ou « Police importée », clé, catégorie
  (« Latin », « Arabe », « Monospace »), aperçu de rendu et actions. L'aperçu utilise la pile
  effective de la police (celle du catalogue livré ou `UnifyFont-<key>, <repli>` pour une police
  importée) avec un échantillon adapté à la catégorie (« Le design system Unify », texte arabe,
  `const police = "Unify";`).
- **Suppression** : proposée uniquement pour les polices importées (aucune action pour une police
  livrée). Elle ouvre un dialogue de confirmation « Supprimer la police ? » rappelant que la
  police sera définitivement supprimée et qu'aucun thème ne doit la référencer. En cas de succès,
  la liste et le catalogue actif sont rechargés ; en cas de `FONT_IN_USE`, `FONT_BUILT_IN` ou
  `FONT_NOT_FOUND`, le message localisé correspondant est affiché et les listes sont rechargées.
- **Import** : formulaire avec libellé (obligatoire, 100 caractères maximum), clé (obligatoire,
  100 caractères maximum, format `^[a-z0-9][a-z0-9-]*$`), catégorie (`latin`, `arabic`, `mono`,
  choix obligatoire) et fichier `.woff2` (accepté `.woff2`/`font/woff2`, non vide, 2 Mio maximum).
  La validation locale bloque l'envoi et affiche les messages par champ ; les erreurs serveur
  `400` sont mappées par `field`/`code` (`key`, `label`, `category`, `file`), et les autres codes
  (`401`, `403`, `404`, `409` dont `FONT_KEY_ALREADY_EXISTS`, `FONT_LABEL_ALREADY_EXISTS`) sont
  affichés par message localisé. Après un import réussi, la liste et le catalogue actif sont
  rechargés : la nouvelle police est immédiatement proposée par le validateur des thèmes et
  appliquée au rendu (clair/sombre, fr/ar/en).
- Toutes les chaînes existent en français, en arabe RTL et en anglais (`designSystem.font*`,
  `designSystem.error.font*`).

### 7.8 Compatibilité, rétrocompatibilité et déploiement coordonné

- **Schéma v1 inchangé** : les thèmes existants et les documents `design-system.json` restent au
  schéma v1 ; aucune migration de thème n'est nécessaire.
- **Champ `fonts` additif** : un ancien Web ignore le champ `fonts` du catalogue public ; il
  continue de fonctionner avec ses polices livrées et refuse comme `unknown-font` un thème qui
  référence une police importée. Un Web récent tolère un catalogue sans `fonts` (ou avec une
  entrée invalide) en ne conservant que les polices livrées valides.
- **Déploiement coordonné** : le backend peut être déployé avec un ancien Web sans casser
  l'application, mais l'ancien Web ignore les polices importées et refuse les thèmes qui les
  référencent ; exploiter l'administration des polices (import, catalogue enrichi, fichier
  public) exige donc un déploiement coordonné du backend et du Web de même version.
- **Migrations** : la migration V19 est appliquée une fois et n'est pas modifiée ensuite ; la V18
  reste inchangée.
- **Limite Keycloak inchangée** : le thème de connexion Keycloak reste statique et aligné sur les
  défauts « Papier & Encre » ; ni les polices administrées, ni le catalogue de thèmes, ni le
  thème par défaut, ni le choix utilisateur, ni la surcharge `design-system.json` ne s'y
  appliquent ou ne sont synchronisés avec lui (§11).

## 8. Règles RTL, accessibilité et mouvement

### 8.1 RTL et arabe

- La bascule de langue met à jour `lang` et `dir` sur `<html>` (`fr`/`ltr`, `en`/`ltr`,
  `ar`/`rtl`) et fournit la direction au `DirectionProvider` Radix ; `--font-family-base` passe à
  la pile arabe et `--line-height-base` à `1.7` pour l'arabe, et reste sur la pile latine (`1.5`)
  pour le français et l'anglais.
- Les composants utilisent les **propriétés logiques** (`ms-`, `me-`, `ps-`, `pe-`, `start-`,
  `end-`, `border-s`, `border-e`, `text-start`, `text-end`) plutôt que des marges gauche/droite ;
  les icônes directionnelles sont miroitées par `rtl:-scale-x-100`.
- Les données numériques, dates, e-mails, téléphones et identifiants sont enveloppés de `<bdi>`
  pour conserver leur sens de lecture ; les identifiants et colonnes numériques utilisent la
  police monospace et `tabular-nums` avec alignement de fin (`text-end`).

### 8.2 Accessibilité

- Lien d'évitement « Aller au contenu principal » vers `#contenu`, repères `header`, `navigation`
  (« Navigation principale »), `main` et `aria-current="page"` sur l'entrée courante.
- Focus visible : contour de 2 px (`--color-focus`) avec décalage de 2 px ; les contrôles
  shadcn/ui ajoutent un anneau de 3 px (`--ring`). Tous les champs, boutons, onglets, menus et
  interrupteurs restent opérables au clavier.
- Cibles tactiles d'au moins 44 px (`min-h-11`, `size-11`) pour boutons, entrées, onglets, éléments
  de menu et cases à cocher ; le sélecteur natif est conservé et restylé pour l'accessibilité et la
  compatibilité mobile.
- Dialogues, feuilles et confirmations : focus piégé, fermeture par `Échap`, retour du focus au
  déclencheur ; infobulles et menus accessibles ; libellés associés aux champs, `aria-invalid` et
  `role="alert"` sur les erreurs, `role="status"` sur les chargements.
- Contrastes WCAG AA appliqués par les tokens et la validation (§6.2).

### 8.3 Mouvement

- Animations et transitions sobres : 150 à 200 ms (`duration-150`/`duration-200`), sans mouvement
  superflu.
- Préférence `prefers-reduced-motion: reduce` respectée : la règle globale de `styles.css` ramène
  durées d'animation et de transition à `0.01ms`, complétée par `motion-reduce:transition-none` et
  `motion-reduce:animate-none` sur les composants.

## 9. Procédure de changement des défauts

Un changement des **défauts versionnés** (thème livré « Papier & Encre », configuration `{}` du
catalogue et repli du code) reste une modification **versionnée et testée** du code, jamais une
simple surcharge de déploiement ni une mutation du catalogue. Le **thème par défaut** du catalogue
se choisit, lui, dans l'écran d'administration (§4.6) :

1. Modifier uniquement `web/src/design-system/defaults.ts` (palettes, typographie, forme) ;
   ne jamais coder de couleur ou de police dans un composant.
2. Si la typographie par défaut change vers une police hors catalogue livré ou une nouvelle
   graisse, ajouter d'abord le paquet `@fontsource*` et son import dans `web/src/main.tsx`, puis le
   catalogue dans `web/src/design-system/fonts.ts` (§7.1). Le défaut versionné et le repli
   `design-system.json` restent servis par les polices livrées et ne peuvent pas dépendre d'une
   police importée en base (ADR 0042).
3. Mettre à jour ou compléter les tests de référence : `defaults.test.ts` (valeurs exactes et
   contrastes), `validation.test.ts` (bornes, formats, contrastes, registre fusionné),
   `fonts.test.ts` (piles, `@font-face`, registre dynamique), `resolve.test.ts`,
   `variables.test.ts` (variables CSS clair/sombre FR/AR) et `preferences/keycloakTheme.test.ts`.
4. Reporter les valeurs par défaut dans le thème de connexion statique
   `infra/keycloak/themes/unify/login/resources/css/unify.css` (palette claire/sombre, rayons,
   polices), en appliquant aux `on*` la règle noir/blanc par luminance du thème Keycloak
   (`#FFFFFF`/`#000000`, soit `#000000` en sombre, cf. §3.2 et §11) ; ajouter les fichiers de
   police auto-hébergés dans `infra/keycloak/themes/unify/login/resources/fonts/` si nécessaire.
   Le thème Keycloak n'est jamais synchronisé automatiquement (§11).
5. Mettre à jour cette référence (`docs/design-system.md`) et, si nécessaire, la note de
   validation manuelle, l'ADR 0039, l'ADR 0041 et l'ADR 0042. Un changement de structure de
   surcharge incrémente `DESIGN_SYSTEM_SCHEMA_VERSION` dans `defaults.ts`, la validation, les
   migrations de seed du catalogue et le backend (`schemaVersion` attendu), puis documente la
   nouvelle version et le rejet de l'ancienne.
6. Exécuter depuis `web/` : `npm ci`, `npm test`, `npm run test:coverage` (couverture ≥ 80 %),
   `npm run typecheck`, `npm run lint`, `npm run format:check`, `npm run build` ; puis rejouer les
   notes de validation manuelle. Aucun test Playwright ne doit être ajouté ou modifié
   (ADR 0039, décision 6).

Pour une adaptation ponctuelle par déploiement (sans changer les défauts ni recompiler), utiliser
la surcharge `design-system.json` (§5) ou, pour un thème réutilisable et administrable, l'importer
dans le catalogue (§4).

## 10. Vitrine interne

La vitrine du design system permet de juger visuellement les tokens, la typographie, les
composants et les motifs en **français / arabe RTL / anglais** et en **clair/sombre** :

- **Route** : `/design-system` (`web/src/showcase/DesignSystemShowcase.tsx`). Elle n'est liée
  depuis aucune navigation.
- **Activation** : en développement (`npm run dev`), en mode démonstration
  (`npm run build:showcase`, équivalent à `vite build --mode demo`) ou avec le drapeau explicite
  `VITE_DESIGN_SYSTEM_SHOWCASE=true` au build. Dans le build de production standard
  (`npm run build`), `vite.config.ts` remplace le module par `ShowcaseDisabled` (composant inerte)
  et `routeFromPath` ignore `/design-system` : la vitrine est absente du bundle.
- **Contenu** : palette claire et sombre avec valeurs des tokens et rayon ; spécimens latin,
  arabe et monospace, échelle typographique et réglages actifs (polices, taille de base, graisse
  des titres) ; composants (boutons avec variantes et tailles, badges, alertes, champs de
  formulaire, cartes, dialogue, feuille, menu déroulant, infobulle, onglets, notifications toast,
  avatars, squelettes) ; motifs transverses (en-tête de page, tuiles statistiques, état vide,
  tableau de données, barre de filtres, panneau d'erreur rechargeable, squelettes de chargement).
- **Préférences** : les sélecteurs de langue et clair/sombre de l'en-tête de la vitrine
  modifient réellement `lang`/`dir` et la palette ; la vitrine affiche la configuration active
  résolue (thème du catalogue ou surcharge de repli).
- **Tests** : uniquement des tests Vitest (`DesignSystemShowcase.test.tsx`, `showcase-*.test.ts*`,
  `enabled.test.ts`) ; aucun test Playwright ni capture visuelle.

Pour la lancer en local : `cd web && npm run dev` puis ouvrir `http://localhost:5173/design-system`,
ou `npm run build:showcase && npm run preview`.

## 11. Limite : le thème de connexion Keycloak n'est pas surchargeable

Le thème Keycloak (`infra/keycloak/themes/unify/login/`) est **statique** et hérite de
`keycloak.v2` (`styles=css/styles.css css/unify.css`, `locales=fr,ar,en`). Il reprend les valeurs
par défaut « Papier & Encre » : fond papier/encre, surfaces, texte, primaire indigo, secondaire
teal, accent cuivre, rayons 0,75 rem, polices Geist et IBM Plex Sans Arabic auto-hébergées dans
les ressources du thème, français, arabe RTL et anglais LTR (messages personnalisés des thèmes de
connexion et d'e-mail dans `messages/messages_{fr,ar,en}.properties`) et mode sombre par préférence système
(`:root.pf-v5-theme-dark`). Les textes `on*` y suivent la règle noir/blanc par luminance
(`#FFFFFF` ou `#000000`), d'où `#000000` en sombre.

**Limite assumée** : ni la surcharge JSON `design-system.json`, ni le catalogue administré de
thèmes, ni les polices administrées (livrées et importées), ni le thème par défaut, ni le choix
de thème de l'utilisateur ne s'appliquent au thème Keycloak, et aucune synchronisation réseau ou
à distance n'existe (ADR 0039, ADR 0041, ADR 0042). Un changement d'identité dans la SPA
(surcharge de déploiement, import de thème ou de police, sélection locale) ne modifie donc que
l'espace applicatif ; pour aligner l'écran de connexion, modifier le thème Keycloak statiquement
(procédure §9) ou accepter l'écart. Le garde-fou `web/src/preferences/keycloakTheme.test.ts`
vérifie l'alignement sur les défauts, l'absence de ressource externe et les contrastes AA des
palettes claire et sombre.

## 12. Fichiers de référence et garde-fous

- Source Web : `web/src/design-system/*.ts` (`defaults.ts`, `fonts.ts`, `validation.ts`,
  `resolve.ts`, `loader.ts`, `catalog.ts`, `bootstrap.ts`, `selection.ts`, `active.ts`,
  `errors.ts`, `variables.ts`), `web/src/styles.css`, `web/src/main.tsx`,
  `web/src/api/designSystem.ts`, `web/src/preferences/theme.ts`,
  `web/src/preferences/ThemeProvider.tsx`, `web/src/i18n/I18nProvider.tsx`,
  `web/src/routing.ts`.
- Composants et motifs : `web/src/components/ui/`, `web/src/components/patterns/`,
  `web/src/components/ThemeSelector.tsx`, `web/src/components/AppShell.tsx`,
  `web/src/components/AuthenticatedSpace.tsx`, page d'administration
  `web/src/pages/DesignSystemThemesPage.tsx`, traductions `web/src/i18n/translations.ts`.
- Backend du catalogue : `backend/identity/src/main/java/fr/unify/identity/` (domaine
  `DesignSystemTheme`, `DesignSystemFont`, `BuiltInDesignSystemFonts`, cas d'usage
  `*DesignSystemTheme*` et `*DesignSystemFont*`, contrôleurs REST
  `DesignSystemThemeController` et `DesignSystemFontController`, adaptateurs
  `JdbcDesignSystemThemeRepositoryAdapter` et `JdbcDesignSystemFontRepositoryAdapter`,
  permissions `IdentityPermissions`, événements `AuditEventType`) et migrations
  `backend/app/src/main/resources/db/migration/V18__create_design_system_themes.sql` et
  `V19__create_design_system_fonts.sql`.
- Vitrine : `web/src/showcase/`.
- Thème de connexion : `infra/keycloak/themes/unify/login/` (`theme.properties`, `template.ftl`,
  `info.ftl`, `messages/messages_{fr,ar,en}.properties`, `resources/css/unify.css`,
  `resources/fonts/`).
- Thème d'e-mail : `infra/keycloak/themes/unify/email/` (`theme.properties`, `html/*.ftl`,
  `messages/messages_{fr,ar,en}.properties`).
- Tests automatisés Web : `web/src/design-system/*.test.ts` (dont `fonts.test.ts`,
  `catalog.test.ts`, `validation.test.ts`, `bootstrap.test.ts`, `selection.test.ts`),
  `web/src/api/designSystem.test.ts`, `web/src/preferences/theme.test.tsx`,
  `web/src/preferences/designTheme.test.tsx`, `web/src/preferences/keycloakTheme.test.ts`,
  `web/src/pages/DesignSystemThemesPage.test.tsx`, `web/src/showcase/*.test.ts*`,
  `web/src/components/**/*.test.tsx`, `web/src/pages/*.test.tsx`, `web/src/App.test.tsx`.
- Tests automatisés backend :
  `backend/app/src/test/java/fr/unify/app/DesignSystemThemeIntegrationTest.java`,
  `backend/app/src/test/java/fr/unify/app/DesignSystemFontIntegrationTest.java` et tests
  unitaires de `backend/identity`.
- Contrat API : [`docs/api/openapi.yaml`](api/openapi.yaml) (balise « Design system »).
- Décisions : [ADR 0039](adr/0039-design-system-web-configurable.md),
  [ADR 0041](adr/0041-themes-design-system-administres.md),
  [ADR 0042](adr/0042-polices-design-system-et-suppression-elargie-des-themes.md).
- Validation manuelle et résultats :
  [`docs/operations/web-design-system-validation-manuelle.md`](operations/web-design-system-validation-manuelle.md),
  [`docs/operations/polices-design-system-validation-manuelle.md`](operations/polices-design-system-validation-manuelle.md).
