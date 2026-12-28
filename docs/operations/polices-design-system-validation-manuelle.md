# Validation manuelle — polices et thèmes du design system (tickets 01 à 04)

Mode opératoire et résultats observés pour le lot `polices-design-system` (ADR 0042) : catalogue de
polices administré, import `.woff2` et suppression protégée, fichier public versionné, rendu
dynamique et validation fusionnée, suppression élargie des thèmes hors défaut. Toutes les
commandes sont à lancer depuis **Git Bash** à la racine du dépôt (`unify`).

La référence technique est [`docs/design-system.md`](../design-system.md) ; les décisions sont
dans l'[ADR 0042](../adr/0042-polices-design-system-et-suppression-elargie-des-themes.md), qui
amende les [ADR 0039](../adr/0039-design-system-web-configurable.md) et
[ADR 0041](../adr/0041-themes-design-system-administres.md). La procédure historique du catalogue
de thèmes reste dans
[`themes-design-system-validation-manuelle.md`](themes-design-system-validation-manuelle.md) et
celle du design system Web dans
[`web-design-system-validation-manuelle.md`](web-design-system-validation-manuelle.md).

Les résultats ci-dessous ont été observés le **2026-12-28** sur la pile locale de développement
fournie par l'orchestrateur et saine (backend `http://localhost:8080`, Web
`http://localhost:5173`, Keycloak `http://localhost:8180`, PostgreSQL 5432, migration V19
appliquée). Aucune commande `docker compose` n'a été lancée pendant la validation ; seules des
lectures `docker logs`/`docker ps` et une restauration SQL ciblée du thème livré `ocean` (état
initial copié avant suppression, §6) ont été effectuées. Le catalogue a été laissé dans son état
livré : quatre thèmes, « Papier & Encre » par défaut, aucune police importée résiduelle.

## 0. Prérequis, pile et authentification

1. La pile locale répond et le backend est sain :

   ```bash
   curl -s http://localhost:8080/actuator/health/readiness   # {"status":"UP"}
   curl -s -o /dev/null -w '%{http_code}\n' http://localhost:5173   # 200
   curl -s -o /dev/null -w '%{http_code}\n' http://localhost:8180   # 302
   ```

2. Migration V19 appliquée (lecture des journaux du conteneur backend, sans commande compose) :

   ```bash
   docker logs unify-backend-1 2>&1 | grep -E "Migrating schema|Successfully applied" | tail
   ```

   Résultat observé : `Migrating schema "public" to version "19 - create design system fonts"`
   puis `Successfully applied 1 migration to schema "public", now at version v19` ; la migration
   V18 reste inchangée.

3. Dépendances Web installées pour les contrôles (et pour disposer de vrais fichiers `.woff2`) :

   ```bash
   cd web && npm ci && cd ..
   ```

4. Jetons API : comme dans
   [`web-design-system-validation-manuelle.md`](web-design-system-validation-manuelle.md) §6.1,
   les comptes `admin.demo@example.test` (`Amina Demo`) et `personnel.demo@example.test`
   (`Benoit Demo`) sont créés sans mot de passe. Les jetons d'accès ont été obtenus par
   impersonation Keycloak à partir du compte administrateur maître du `.env` (client
   `admin-cli` → utilisateur du realm `unify` → session d'impersonation `KEYCLOAK_IDENTITY` →
   flux Authorization Code + PKCE S256 du client public `unify-web`). Aucun compte, rôle, mot de
   passe ni profil n'a été modifié et aucun jeton n'est inscrit dans ce document.
   Pour les contrôles navigateur administrateur, la session issue du même flux a été injectée
   dans `sessionStorage` sous la clé
   `oidc.user:http://localhost:8180/realms/unify:unify-web` (contexte Chromium headless jetable,
   script non versionné puis supprimé). Le navigateur anonyme n'avait ni session ni `localStorage`.

5. Fichiers `.woff2` réels utilisés (variables, signature `wOF2`) :

   | Clé importée | Libellé        | Catégorie | Fichier source                                                                          | Taille observée | SHA-256 observé                                                    |
   | ------------ | -------------- | --------- | --------------------------------------------------------------------------------------- | --------------- | ------------------------------------------------------------------ |
   | `manrope`    | Manrope        | `latin`   | `web/node_modules/@fontsource-variable/inter/files/inter-latin-wght-normal.woff2`        | 48 368 octets   | `7607354f1c7c3affaa83d5efbc70b35528d5f4a9d2976f5537c21a5ffc9caa90` |
   | `cairo-ui`   | Cairo UI       | `arabic`  | `web/node_modules/@fontsource-variable/cairo/files/cairo-arabic-wght-normal.woff2`       | 30 896 octets   | `748022f50c427456ad66031e855349be3448ee1f05a5f1eb59574ebe0c686749` |

   Le fichier Inter est importé sous la clé d'essai `manrope` afin de suivre le parcours
   « Manrope » de la spécification ; il vérifie le mécanisme dynamique (signature, stockage,
   service, `@font-face`, rendu), pas les glyphes de la police Manrope elle-même. `cairo-ui` est
   importé depuis l'IU avec le fichier arabe réel de Cairo.

## 1. Ticket 01 — Socle des polices, catalogue public, fichier et rendu dynamique

### 1.1 Catalogue public et liste d'administration

```bash
API=http://localhost:8080
curl -s "$API/api/v1/design-system/catalog"
curl -s -o /dev/null -w '%{http_code}\n' "$API/api/v1/design-system/fonts"
curl -s -o /dev/null -w '%{http_code}\n' -H "Authorization: Bearer $TOKEN" "$API/api/v1/design-system/fonts"
curl -s -o /dev/null -w '%{http_code}\n' -H "Authorization: Bearer $PTOKEN" "$API/api/v1/design-system/fonts"
```

Résultats observés :

- `GET /api/v1/design-system/catalog` sans jeton : `200`, `defaultThemeKey="papier-encre"`,
  4 thèmes livrés, `fonts` avec les **6 polices livrées** dans l'ordre `cairo`, `geist`,
  `geist-mono`, `ibm-plex-sans-arabic`, `inter`, `noto-sans-arabic` ; chacune porte
  `{ key, label, category, builtIn: true, version: "1" }` et aucun `sha256` ni `byteSize`.
  Après import de `manrope` : 7 polices, `manrope` en dernier avec
  `{ key: "manrope", label: "Manrope", category: "latin", builtIn: false, version: "7607354f1c7c" }`.
- `GET /api/v1/design-system/fonts` sans jeton : `401`, corps vide. Avec le jeton du personnel
  administratif : `403` `{ "code": "ACCESS_DENIED", "message": "Accès refusé.", "details": [] }`.
  Avec le jeton administrateur : `200`, 6 puis 7 polices ; la police importée expose en plus
  `"sha256": "7607354f1c7c3affaa83d5efbc70b35528d5f4a9d2976f5537c21a5ffc9caa90"` et
  `"byteSize": 48368`.
- Import valide par API (`multipart/form-data`, champs `key=manrope`, `label="  Manrope  "`,
  `category=latin`, `file=@inter-latin-wght-normal.woff2`) : `201` avec le libellé retiré des
  espaces (`"Manrope"`), `builtIn=false`, `version="7607354f1c7c"`, `sha256` et `byteSize`
  exacts ; le catalogue public passe à 7 polices et la liste d'administration à 7 entrées.

### 1.2 Fichier public versionné et cache

```bash
curl -s -D - -o /tmp/font.bin -H 'Origin: http://localhost:5173' \
  "$API/api/v1/design-system/fonts/manrope/file?v=7607354f1c7c"
curl -s -o /dev/null -w '%{http_code}\n' "$API/api/v1/design-system/fonts/geist/file"
curl -s -o /dev/null -w '%{http_code}\n' "$API/api/v1/design-system/fonts/inconnu/file"
```

Résultats observés pour `manrope` : `200`, 48 368 octets identiques au fichier importé
(SHA-256 recalculé identique), en-têtes :

- `Content-Type: font/woff2` ;
- `Content-Disposition: inline; filename="manrope.woff2"` ;
- `X-Content-Type-Options: nosniff` ;
- `ETag: "7607354f1c7c3affaa83d5efbc70b35528d5f4a9d2976f5537c21a5ffc9caa90"` ;
- `Cache-Control: public, max-age=31536000, immutable` ;
- `Access-Control-Allow-Origin: http://localhost:5173` (requête avec `Origin`).

`geist` (police livrée) et `inconnu` renvoient tous deux `404`
`{ "code": "DESIGN_SYSTEM_FONT_NOT_FOUND", "message": "Police du design system introuvable.", "details": [] }`.

### 1.3 Import, validation, collisions et permissions (API)

Les appels ci-dessous utilisent le jeton administrateur (`$TOKEN`) et le jeton du personnel
administratif (`$PTOKEN`) ; les erreurs de validation observées sont :

| Cas envoyé | Statut | Réponse observée |
| ---------- | ------ | ---------------- |
| `key` absent | `400` | `VALIDATION_ERROR`, `details: [{ field: "key", code: "REQUIRED" }]` |
| `key="Manrope"` (majuscules) | `400` | `VALIDATION_ERROR`, `{ field: "key", code: "INVALID_FONT_KEY" }` |
| `label="   "` | `400` | `VALIDATION_ERROR`, `{ field: "label", code: "REQUIRED" }` |
| `category="cyrillic"` | `400` | `VALIDATION_ERROR`, `{ field: "category", code: "INVALID_CATEGORY" }` |
| `file` absent | `400` | `VALIDATION_ERROR`, `{ field: "file", code: "REQUIRED" }` |
| fichier `NOTW-payload` | `400` | `VALIDATION_ERROR`, `{ field: "file", code: "INVALID_FONT_FILE" }` |
| fichier `wOF2` de 2 097 153 octets | `400` | `VALIDATION_ERROR`, `{ field: "file", code: "FILE_TOO_LARGE" }` |
| requête multipart de 3 145 729 octets | `400` | `VALIDATION_ERROR`, `{ field: "file", code: "FILE_TOO_LARGE" }` |
| clé `geist` (livrée) ou `manrope` (importée) | `409` | `FONT_KEY_ALREADY_EXISTS` |
| libellé `GEIST` (livré) ou `MANROPE` (importé, casse différente) | `409` | `FONT_LABEL_ALREADY_EXISTS` |
| personnel administratif, corps valide ou invalide | `403` | `ACCESS_DENIED` (autorisation vérifiée avant tout contrôle de format) |
| personnel administratif, multipart malformé | `403` | `ACCESS_DENIED` |
| import sans jeton | `401` | corps vide |

Aucune de ces erreurs n'a créé de police ni d'entrée d'audit de mutation ; les refus d'accès du
personnel sont tracés par `ACCESS_DENIED` (§5).

### 1.4 Administration des polices et rendu dynamique (`@font-face`)

1. Sur `/administration/design-system` (session administrateur), la section « Polices » affiche
   initialement 6 polices livrées + `manrope` (7 lignes) : badges « Police livrée » /
   « Police importée », catégorie (« Latin », « Arabe », « Monospace »), aperçu de rendu et bouton
   « Supprimer » uniquement sur la police importée. Aucun bouton n'est présent sur les polices
   livrées. La feuille `@font-face` (`#unify-design-system-font-faces`) contient une règle pour
   `manrope` :
   `font-family: 'UnifyFont-manrope'`, `src: url("http://localhost:8080/api/v1/design-system/fonts/manrope/file?v=7607354f1c7c") format("woff2")`, `font-weight: 100 900`, `font-display: swap` ; aucune règle n'existe pour une police livrée.
2. Soumission du formulaire vide : messages locaux affichés « Le libellé de la police est
   obligatoire. », « La clé de la police est obligatoire. », « La catégorie de la police est
   obligatoire. », « Le fichier de la police est obligatoire. ».
3. Import via l'interface de `cairo-ui` / « Cairo UI » / catégorie « Arabe » avec
   `cairo-arabic-wght-normal.woff2` : succès « La police « Cairo UI » a été importée. », 8 polices,
   ligne avec badge « Police importée » et catégorie « Arabe », aperçu
   `UnifyFont-cairo-ui, "IBM Plex Sans Arabic", "Noto Sans Arabic", …`, et ajout de la règle
   `@font-face` `UnifyFont-cairo-ui` (`?v=748022f50c42`) tout en conservant `manrope`.
4. Import d'un thème par l'interface avec le JSON
   `{"schemaVersion":1,"typography":{"latin":"manrope","arabic":"cairo-ui","mono":"geist-mono"},"shape":{"radius":0.75}}` :
   avant import, un JSON référençant une police inconnue affiche le diagnostic
   `typography.latin : police inconnue « inconnue » (catalogue : geist, inter, ibm-plex-sans-arabic, noto-sans-arabic, cairo, geist-mono, cairo-ui, manrope)` avec
   `Code : unknown-font` et aucun `POST` n'est envoyé ; le JSON valide produit `201` (libellé
   « Thème Polices UI », clé `877d5388-fac5-486f-ad8e-a30bf77ab102`), le thème apparaît dans la
   liste et dans le sélecteur de l'en-tête de l'administration.
5. Navigateur anonyme (`http://localhost:5173/`, sans session ni `localStorage`) : le sélecteur
   propose les 4 thèmes livrés + « Thème Polices UI » ; le choisir écrit
   `localStorage.unify.designTheme = 877d5388-fac5-486f-ad8e-a30bf77ab102` et applique :
   - `--font-family-latin: 'UnifyFont-manrope', 'Geist Variable', 'Geist', 'Segoe UI', system-ui, -apple-system, sans-serif` ;
   - `--font-family-arabic: 'UnifyFont-cairo-ui', 'IBM Plex Sans Arabic', 'Noto Sans Arabic', 'Segoe UI', Tahoma, Arial, sans-serif` ;
   - `document.body` calculé avec `UnifyFont-manrope, "Geist Variable", Geist, …` ;
   - `document.fonts.check('16px "UnifyFont-manrope"') === true` et
     `document.fonts.check('16px "UnifyFont-cairo-ui"') === true` (statuts `loaded` pour les deux
     familles dynamiques, réponses `200` pour `fonts/manrope/file?v=7607354f1c7c` et
     `fonts/cairo-ui/file?v=748022f50c42`).
   - Bascule « Passer au thème sombre » : `data-theme="dark"`, `--color-background: #121110`, la
     pile latine dynamique reste appliquée. Langue arabe : `lang=ar`, `dir=rtl`,
     `--font-family-base: 'UnifyFont-cairo-ui', 'IBM Plex Sans Arabic', …`,
     `--line-height-base: 1.7`, débordement horizontal `0` ; retour en clair : la pile arabe
     dynamique reste appliquée. Aucune erreur console ni erreur de page.

## 2. Ticket 02 — Administration des polices et suppression protégée

1. Sur la ligne `Cairo UI`, clic sur « Supprimer la police Cairo UI » : dialogue titre
   « Supprimer la police ? », message « La police « Cairo UI » sera définitivement supprimée.
   Vérifiez qu’aucun thème ne la référence. » ; « Annuler » ferme le dialogue et conserve la
   police.
2. Nouvelle tentative et confirmation : refus `409` attendu, message affiché « Cette police est
   utilisée par au moins un thème et ne peut pas être supprimée. », la police reste listée ; une
   erreur console de ressource `409` (réponse HTTP attendue) est la seule observée.
3. Appels API de protection (jeton administrateur) :

   | Requête | Statut | Réponse observée |
   | ------- | ------ | ---------------- |
   | `DELETE /api/v1/design-system/fonts/manrope` (référencée par le thème) | `409` | `FONT_IN_USE` — « Cette police est utilisée par au moins un thème et ne peut pas être supprimée. » |
   | `DELETE /api/v1/design-system/fonts/geist` (police livrée) | `409` | `FONT_BUILT_IN` — « Une police livrée avec l'application ne peut pas être supprimée. » |
   | `DELETE /api/v1/design-system/fonts/inconnu` | `404` | `FONT_NOT_FOUND` — « Police du design system introuvable. » |

4. Après suppression du thème qui référençait `manrope` et `cairo-ui` (§3), la suppression de
   `cairo-ui` depuis l'interface réussit (« La police « Cairo UI » a été supprimée. ») : retour à
   7 polices, la règle `UnifyFont-cairo-ui` disparaît de la feuille `@font-face`, celle de
   `manrope` reste. La suppression de `manrope` par l'API (`DELETE /fonts/manrope`) renvoie
   `204`, puis l'écran rechargé affiche les 6 polices livrées et la feuille dynamique est vide.
5. `GET/POST/DELETE` avec le jeton du personnel administratif : `403` `ACCESS_DENIED` (y compris
   sur corps invalide ou multipart malformé, cf. §1.3) ; les 4 refus observés sont audités.

## 3. Ticket 03 — Suppression élargie des thèmes

1. Thème non défaut livré ou importé : boutons « Définir par défaut » et « Supprimer » présents ;
   le thème par défaut « Papier & Encre » n'affiche aucune action (ni « Définir par défaut », ni
   « Supprimer »).
2. Refus du thème par défaut (API) : `PUT /api/v1/design-system/themes/ocean/default` → `204` ;
   `DELETE /api/v1/design-system/themes/ocean` → `409` `THEME_DEFAULT` — « Le thème par défaut ne
   peut pas être supprimé. » ; `PUT /api/v1/design-system/themes/papier-encre/default` → `204`.
3. Suppression d'un thème importé depuis l'interface (`Thème Polices UI`) : dialogue titre
   « Supprimer le thème ? », message « Le thème « Thème Polices UI » sera définitivement supprimé.
   Les utilisateurs qui l’avaient choisi reviendront au thème par défaut. » ; confirmation →
   « Le thème « Thème Polices UI » a été supprimé. », retour à 4 thèmes, thème retiré du
   sélecteur. Un navigateur anonyme qui avait choisi ce thème puis est rechargé voit
   `localStorage.unify.designTheme` supprimé (`null`), le sélecteur revenir sur l'option par
   défaut et les variables « Papier & Encre » rétablies (`--color-primary: #4338CA`, police
   `Geist Variable`).
4. Suppression d'un thème livré non défaut (`Océan`) depuis l'interface : le dialogue mentionne
   le retour au thème par défaut ; la confirmation renvoie « Le thème « Océan » a été supprimé. »
   (équivalent `DELETE /themes/ocean` → `204`, sans `THEME_BUILT_IN`), l'écran passe à 3 thèmes et
   « Océan » disparaît du sélecteur. Un navigateur anonyme qui avait choisi `ocean`
   (`localStorage.unify.designTheme = ocean`, `--color-primary: #0B6E99`) puis est rechargé voit
   la clé locale nettoyée, « Océan » absent des options et le thème par défaut « Papier & Encre »
   appliqué (`--color-primary: #4338CA`, `Geist Variable`).
5. Restauration de l'état livré : la ligne `ocean` (issue de la migration V18) a été copiée avant
   suppression puis réinsérée en SQL ; le catalogue final expose de nouveau 4 thèmes
   (`amethyste`, `foret`, `ocean`, `papier-encre`), `papier-encre` par défaut, et les 6 polices
   livrées. L'entrée d'audit `DESIGN_SYSTEM_THEME_DELETED` de `ocean` reste dans le journal
   append-only (aucune suppression d'audit).

## 4. Ticket 04 — Documentation, OpenAPI et vérifications ciblées

Documents livrés et vérifiés :

- [ADR 0042](../adr/0042-polices-design-system-et-suppression-elargie-des-themes.md) : décisions
  des polices administrées, fichier public, registre Web, suppression élargie, compatibilité et
  amendements explicites des ADR 0039 et 0041 ; renvois croisés ajoutés dans l'ADR 0041 (et
  l'ADR 0039).
- [`docs/design-system.md`](../design-system.md) : section 7 complète (polices livrées et
  importées, `.woff2` et limites, catégories et piles de repli, `@font-face` et ordre de
  chargement, validation fusionnée, endpoints/erreurs/cache, écran d'administration,
  rétrocompatibilité et déploiement coordonné, limite Keycloak) ; thèmes (suppression de tout
  thème non défaut, `THEME_DEFAULT`, `THEME_BUILT_IN` retiré, repli local) ; migration V19 non
  modifiée ultérieurement.
- [`docs/api/openapi.yaml`](../api/openapi.yaml) : opérations `listDesignSystemFonts`,
  `importDesignSystemFont`, `getDesignSystemFontFile`, `deleteDesignSystemFont` ; champ `fonts`
  du catalogue ; schémas `DesignSystemFontCategory`, `DesignSystemFontCatalogResponse`,
  `DesignSystemFontResponse`, `DesignSystemFontImportRequest` ; nouveaux codes d'erreur ; retrait
  de `THEME_BUILT_IN` et mise à jour de la suppression des thèmes ; événements d'audit des
  polices.
- Notes de validation mises à jour : renvoi vers la présente note dans
  [`themes-design-system-validation-manuelle.md`](themes-design-system-validation-manuelle.md) et
  [`web-design-system-validation-manuelle.md`](web-design-system-validation-manuelle.md) pour les
  comportements amendés.

Validations exécutées :

```bash
cd web
node -e "const y=require('js-yaml'),fs=require('fs'); y.load(fs.readFileSync('../docs/api/openapi.yaml','utf8')); console.log('YAML OK')"
cd ..
curl -s http://localhost:8080/v3/api-docs -o /tmp/runtime-api.json
```

Résultats observés : `YAML OK`, 30 chemins dont 7 sous `/api/v1/design-system` et 9 opérations ;
les 9 `operationId` du contrat versionné correspondent exactement à ceux de `/v3/api-docs`
(`getDesignSystemCatalog`, `listDesignSystemThemes`, `importDesignSystemTheme`,
`setDefaultDesignSystemTheme`, `deleteDesignSystemTheme`, `listDesignSystemFonts`,
`importDesignSystemFont`, `getDesignSystemFontFile`, `deleteDesignSystemFont`) ; le document
d'exécution expose `DesignSystemFontCatalogResponse` et `DesignSystemFontResponse`. Les schémas
`DesignSystemFontCategory` et `DesignSystemFontImportRequest` sont propres au contrat versionné,
qui fait foi pour le corps multipart ; de même, les annotations springdoc historiques restent
partielles (`DesignSystemThemeController` décrit encore `GET /catalog` sans `fonts`, `ApiError`
et `FieldError` n'énumèrent pas encore les nouveaux codes d'erreur des polices, et le schéma
runtime `DesignSystemFontResponse` n'annote pas `required` pour `sha256`/`byteSize`, alors que la
réponse réelle les expose à `null` pour une police livrée).

Vérification des liens et de la cohérence documentaire (script Node jetable non versionné sur
les 8 fichiers Markdown modifiés) : **64 liens relatifs vérifiés, 0 cassé**, mots-clés attendus
présents, `THEME_BUILT_IN` absent de `docs/api/openapi.yaml` (0 occurrence) et « catalogue
fermé » absent de `docs/design-system.md` (0 occurrence).

La vérification complète finale (Maven `verify` et suite Web complète) est exécutée à
l'intégration ; ce ticket documentaire n'a pas relancé ces suites ni `npm run build`.

## 5. Journal d'audit observé

Avant la validation, le journal contenait 0 entrée `DESIGN_SYSTEM_FONT_UPLOADED`, 0 entrée
`DESIGN_SYSTEM_FONT_DELETED`, 3 entrées `DESIGN_SYSTEM_THEME_DELETED` et 4 `ACCESS_DENIED` du lot
précédent. Écritures observées pendant ce lot (acteur `admin.demo@example.test`, Personne
pseudonymisée par le journal, ou `personnel.demo@example.test` pour les refus) :

| Événement | Séquences observées | Détails observés |
| --------- | ------------------- | ---------------- |
| `DESIGN_SYSTEM_FONT_UPLOADED` | `87` (API `manrope`), `96` (réimport API `manrope`), `97` (UI `cairo-ui`) | `fontKey`, `label`, `category`, `byteSize`, `sha256` conformes aux fichiers |
| `DESIGN_SYSTEM_FONT_DELETED` | `95` (API `manrope`), `102` (UI `cairo-ui`), `104` (API `manrope`) | `fontKey`, `label`, `category` |
| `DESIGN_SYSTEM_THEME_IMPORTED` | `91` (`Thème Police API`), `98` (UI `Thème Polices UI`) | `themeKey`, `label` |
| `DESIGN_SYSTEM_THEME_DELETED` | `94` (API `Thème Police API`), `101` (UI `Thème Polices UI`), `103` (UI `Océan`) | `themeKey`, `label` |
| `DESIGN_SYSTEM_DEFAULT_THEME_CHANGED` | `92` `papier-encre` → `ocean`, `93` `ocean` → `papier-encre` | `fromThemeKey`, `toThemeKey` |
| `ACCESS_DENIED` (permissions design system) | `86` (`READ`), `88`, `89`, `90` (`UPDATE`), acteur personnel | `permission`, `reason=MISSING_PERMISSION` |

Aucune entrée de mutation pour les refus `400`/`404`/`409`, les requêtes `401`, le `PUT` par
défaut idempotent ou la sélection personnelle ; un import ou une suppression est écrit dans la
même transaction que la mutation (vérifié par les tests d'intégration backend).

## 6. Nettoyage et état final

1. `ocean` a été restauré depuis la copie SQL prise avant sa suppression (colonne `created_at`
   et configuration JSONB d'origine conservées) ; l'insertion a renvoyé `INSERT 0 1`. Le
   catalogue final expose 4 thèmes livrés et 6 polices livrées, `papier-encre` par défaut, aucune
   police importée (`select count(*) from design_system_fonts` = `0`, `design_system_themes` = `4`).
2. Les contextes Chromium jetables ont été fermés (aucun stockage local persistant) ; les scripts
   de validation temporaires n'ont pas été versionnés. Les écritures d'audit de validation
   restent dans le journal append-only local (comportement attendu).
3. Aucune commande `docker compose` n'a été exécutée ; la pile locale est restée en service.

## 7. Limites et points de vigilance

- Les jetons ont été obtenus par impersonation Keycloak (comptes de démonstration sans mot de
  passe) : le parcours interactif MFA n'est pas rejoué ; aucun compte n'a été modifié.
- Un `401` sans jeton renvoie un corps vide, alors que le contrat OpenAPI décrit `ApiError`
  (comportement global du resource server, déjà constaté pour les thèmes).
- La suppression d'une police référencée déclenche une réponse `409` attendue qui apparaît comme
  erreur de ressource dans la console du navigateur ; aucune autre erreur console ni erreur de
  page n'a été relevée.
- Le sélecteur de l'en-tête de l'administration reflète un thème importé après rafraîchissement
  du catalogue actif ; le sélecteur anonyme chargé après le rafraîchissement le propose
  immédiatement.
- La restauration d'un thème livré supprimé pour la validation nécessite une intervention SQL
  manuelle (l'API ne recrée pas un thème livré avec sa clé et son drapeau `built_in`) ; sur une
  pile de validation, préférer une copie préalable de la ligne.
- Les tests automatisés ciblés des tickets 01 à 03 et la vérification complète finale ne sont
  pas rejoués dans cette note ; elle documente les contrôles manuels et documentaires réellement
  observés le 2026-12-28.

## 8. Correspondance avec les critères d'acceptation

| Ticket | Critère | Sections |
| ------ | ------- | -------- |
| 01 | Migration V19, catalogue public `fonts`, fichier public avec cache et en-têtes, import API et validation | §0, §1.1 à §1.3 |
| 01 | Registre Web fusionné, `@font-face`, rendu FR/AR clair/sombre, repli/erreurs | §1.4 |
| 02 | Liste d'administration, import UI, aperçu, erreurs par champ, suppression protégée | §2 |
| 02 | Permissions READ/UPDATE, audit des polices, refus avant format | §1.3, §2, §5 |
| 03 | Suppression de tout thème non défaut (livré inclus), refus du défaut, repli local | §3 |
| 04 | ADR 0042, amendements ADR 0039/0041, `docs/design-system.md`, OpenAPI valide, note de validation | §4 |
| 04 | Rétrocompatibilité, migration V19 immuable, déploiement coordonné documentés | §4, `docs/design-system.md` §7.8 |
