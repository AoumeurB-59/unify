# Polices administrées du design system et suppression élargie des thèmes

Complète et amende les [ADR 0039](0039-design-system-web-configurable.md) (design system Web
configurable) et [ADR 0041](0041-themes-design-system-administres.md) (thèmes du design system
administrés). S'appuie sur les ADR 0021 (permissions et matrice des profils), 0024 (hébergement
auto-géré et souveraineté), 0026 (objectifs de performance), 0030 (journal d'audit protégé), 0034
(authentification déléguée Keycloak et thème statique) et 0035 (architecture hexagonale).

## Contexte

L'ADR 0041 a livré un catalogue administré de thèmes dont la validation s'appuie sur un catalogue
**fermé** de six polices embarquées dans le build Web (`geist`, `inter`, `ibm-plex-sans-arabic`,
`noto-sans-arabic`, `cairo`, `geist-mono`). Ajouter une police comme Manrope exige encore une
modification du code, l'installation d'un paquet `@fontsource` et un redéploiement ; un thème
importé qui référence une police non livrée est refusé avec le diagnostic `unknown-font`.

Par ailleurs, l'ADR 0041 protège les thèmes livrés (`Océan`, `Forêt`, `Améthyste`, `Papier &
Encre`) contre la suppression : ils ne peuvent jamais être retirés, même lorsqu'ils ne sont plus
utilisés ou posent problème. L'administrateur veut pouvoir supprimer n'importe quel thème sauf
le thème par défaut courant, afin de retirer un thème devenu inutile ou défectueux ; les
utilisateurs qui l'avaient choisi reviennent automatiquement au thème par défaut.

## Décision

1. **Catalogue de polices administré dans le module `identity`.** La persistance, les
   permissions, l'audit et la résolution des acteurs restent dans `identity`, sans nouvelle
   dépendance entre contextes (ADR 0035). Les polices livrées restent embarquées dans le build
   Web (paquets `@fontsource*` existants) et ne sont pas stockées en base. Une table PostgreSQL
   `design_system_fonts` porte uniquement les polices importées : `key` (clé primaire, format
   `^[a-z0-9][a-z0-9-]*$`, 1 à 100 caractères), `label` (libellé retiré des espaces, 1 à 100
   caractères, index unique sur `lower(label)`), `category` (`latin`, `arabic` ou `mono`),
   `file_content` (`bytea` non vide), `sha256` (64 caractères hexadécimaux), `byte_size` (entier
   strictement positif) et `created_at`. Aucune mise à jour en place : une police importée se
   supprime puis se réimporte. La migration versionnée **V19** crée la table, ses contraintes et
   son index, retire le privilège `UPDATE` à `unify_app` (droits `SELECT`, `INSERT`, `DELETE`
   uniquement) et étend la contrainte `ck_audit_logs_event_type` avec les deux événements
   d'audit des polices. La migration V18 n'est pas modifiée.

2. **Import `.woff2` contrôlé par le backend.** `POST /api/v1/design-system/fonts` accepte un
   corps `multipart/form-data` avec les champs `key`, `label`, `category` et `file`. La permission
   `identity/design-system/UPDATE` est vérifiée **avant** toute lecture ou analyse du multipart
   (résolution multipart différée), afin de tracer un refus d'accès même sur un corps invalide ou
   hors limite. Le serveur ne fait pas confiance aux valeurs client : il contrôle la clé
   (`REQUIRED`, `TOO_LONG`, `INVALID_FONT_KEY`), le libellé (`REQUIRED`, `TOO_LONG`), la catégorie
   (`REQUIRED`, `INVALID_CATEGORY`), l'absence de collision avec une clé ou un libellé livré ou
   importé (`FONT_KEY_ALREADY_EXISTS`, `FONT_LABEL_ALREADY_EXISTS`, libellé insensible à la
   casse), puis le fichier : non vide, au plus **2 Mio**, signé par les quatre octets ASCII `wOF2`
   (`INVALID_FONT_FILE`, `FILE_TOO_LARGE`). La requête multipart est limitée à **3 Mio** ; un
   corps non multipart, absent ou malformé est traité comme une validation `400` avec les champs
   obligatoires manquants. Le serveur calcule le SHA-256 et la taille réels, stocke le binaire en
   `bytea` et renvoie `201` avec les métadonnées de la police créée. La variable `version`
   exposée est le préfixe de 12 caractères du SHA-256.

3. **Catalogue public enrichi et fichier public versionné.** `GET /api/v1/design-system/catalog`
   reste public et retourne, en plus de `defaultThemeKey` et `themes`, un tableau `fonts` trié
   polices livrées puis importées (chacune triée par libellé puis clé), composé d'objets
   `{ key, label, category, builtIn, version }`. Les polices livrées portent `builtIn=true` et
   une version fixe (`1`) ; les polices importées portent `builtIn=false` et le préfixe du
   SHA-256. Le champ `fonts` est purement additif : un ancien Web l'ignore et un nouveau Web
   traite son absence comme un catalogue limité aux polices livrées.
   `GET /api/v1/design-system/fonts/{key}/file` est public (sans authentification) et sert
   uniquement les polices importées stockées en base ; une clé inconnue ou une police livrée
   renvoie `404` `DESIGN_SYSTEM_FONT_NOT_FOUND`. La réponse `200` porte `Content-Type: font/woff2`,
   `Content-Disposition: inline; filename="<key>.woff2"`,
   `X-Content-Type-Options: nosniff`, `ETag: "<sha256>"` et
   `Cache-Control: public, max-age=31536000, immutable` ; l'URL est versionnée par `?v=<version>`
   afin qu'une réimportation invalide le cache.

4. **API d'administration des polices.** Sous `/api/v1/design-system/fonts` : `GET` liste les
   polices livrées et importées avec leurs métadonnées (`key`, `label`, `category`, `builtIn`,
   `version`, `sha256`, `byteSize`, ces deux derniers étant `null` pour une police livrée),
   permission `identity/design-system/READ` ; `POST` importe (permission UPDATE) ; `DELETE
   /{key}` supprime une police importée non référencée (permission UPDATE), réponse `204`. Une
   police livrée est refusée en `409` `FONT_BUILT_IN`, une police référencée par au moins un thème
   — même un thème invalide stocké — en `409` `FONT_IN_USE`, une clé inconnue en `404`
   `FONT_NOT_FOUND`. Les codes d'erreur stables de validation sont `VALIDATION_ERROR` avec
   `details[].code` parmi `REQUIRED`, `TOO_LONG`, `INVALID_FONT_KEY`, `INVALID_CATEGORY`,
   `INVALID_FONT_FILE` et `FILE_TOO_LARGE`. Les mutations calculent la référence des thèmes sur
   les clés typographiques `typography.latin`, `typography.arabic` et `typography.mono` de tous
   les thèmes stockés.

5. **Audit des polices.** Deux événements sont ajoutés et écrits dans la même transaction que la
   mutation, avec le sujet et la Personne de l'administrateur (pseudonymisée par le journal) :
   `DESIGN_SYSTEM_FONT_UPLOADED` (`fontKey`, `label`, `category`, `byteSize`, `sha256`) et
   `DESIGN_SYSTEM_FONT_DELETED` (`fontKey`, `label`, `category`). Les refus d'accès restent tracés
   par `ACCESS_DENIED` (`reason=MISSING_PERMISSION`, `permission=…`). Une opération refusée
   (`400`, `403`, `404`, `409`) n'écrit aucun événement de mutation ; la consultation et
   l'utilisation d'une police dans un thème ne sont pas auditées séparément. Un échec d'écriture
   d'audit annule la mutation dans la même transaction.

6. **Registre de polices Web fusionné et validation unique.** Le module `web/src/design-system/`
   fusionne les polices livrées statiques et les polices importées du catalogue public dans un
   registre unique. Chaque police dynamique reçoit une famille CSS générée `UnifyFont-<key>` et
   une pile de repli déterminée par sa catégorie (latine, arabe ou monospace), sans accepter de
   pile fournie par le serveur ou l'utilisateur. Les clés `typography.latin`, `typography.arabic`
   et `typography.mono` deviennent des chaînes validées à l'exécution contre ce registre fusionné
   pour l'import de thème, le chargement du catalogue et l'écran d'administration ; les
   diagnostics `unknown-font` listent toutes les clés disponibles (livrées et importées) et
   `font-category-mismatch` distingue une mauvaise catégorie. La validation de la surcharge de
   déploiement `design-system.json` continue d'utiliser **uniquement** les polices livrées pour
   rester indépendante de la disponibilité de la base. Une entrée `fonts` invalide du catalogue
   est ignorée avec un diagnostic sans invalider les autres polices ni les thèmes valides ; un
   thème référençant une police absente est ignoré comme auparavant.

7. **Feuilles `@font-face` dynamiques et ordre de chargement.** Au chargement du catalogue, le Web
   crée ou met à jour dans `document.head` une feuille de style dédiée
   (`unify-design-system-font-faces`) contenant, pour chaque police importée, une règle
   `@font-face` avec `font-family: 'UnifyFont-<key>'`,
   `src: url("<base API>/api/v1/design-system/fonts/<key>/file?v=<version>") format("woff2")`,
   `font-weight: 100 900` et `font-display: swap`. La base API est celle configurée pour le Web et
   la clé comme la version sont encodées ; aucune URL fournie par le serveur n'est interpolée
   brute. Les polices retirées du catalogue disparaissent de la feuille ; les polices livrées
   restent chargées par les paquets `@fontsource*`. Le bootstrap enregistre d'abord les polices
   dynamiques valides, puis valide les thèmes contre le registre fusionné, puis résout la
   sélection selon la priorité inchangée (choix local valide > thème par défaut valide du
   catalogue > surcharge `design-system.json` valide > défauts du code), le tout borné par le
   même délai de 1 500 ms. En cas de catalogue indisponible ou de timeout, les polices livrées et
   la surcharge de déploiement suffisent au fonctionnement actuel.

8. **Écran d'administration des polices.** La route `/administration/design-system` ajoute une
   section « Polices » (libellés français et arabe RTL) : liste des polices livrées et importées
   avec badges d'origine et de catégorie, aperçu de rendu par catégorie, formulaire d'import
   (libellé, clé, catégorie, fichier `.woff2`) avec validation locale et messages d'erreur par
   code et par champ, et suppression avec confirmation pour les polices importées uniquement.
   Les polices livrées n'affichent aucune action de suppression. Après import ou suppression, la
   liste d'administration et le catalogue actif sont rechargés, de sorte que la police soit
   immédiatement proposée par le validateur des thèmes et que le rendu de l'application soit mis
   à jour. Les messages d'erreur couvrent `400`, `401`, `403`, `404` et `409` (`FONT_BUILT_IN`,
   `FONT_IN_USE`, collisions).

9. **Suppression élargie des thèmes.** Tout thème dont `is_default` est faux peut être supprimé,
   **y compris un thème livré** ; la condition SQL de suppression ne porte plus que sur
   `is_default = false`. Le thème par défaut courant reste protégé (`409` `THEME_DEFAULT`) : pour
   le supprimer, l'administrateur désigne d'abord un autre thème par défaut. Le code
   `THEME_BUILT_IN` disparaît du contrat, du backend et de l'interface ; la colonne `built_in`
   reste utilisée pour l'origine affichée et l'ordre de liste. Un thème supprimé disparaît du
   catalogue ; les utilisateurs qui l'avaient choisi voient leur clé locale `unify.designTheme`
   nettoyée et reviennent au thème par défaut courant à la prochaine application ou au prochain
   rechargement. Le bouton « Supprimer » est proposé pour tout thème non défaut (livré ou
   importé), avec un dialogue de confirmation mentionnant le retour des utilisateurs au thème par
   défaut ; seules les actions applicables (« Définir par défaut », « Supprimer ») sont affichées.
   Comme le défaut ne peut pas être supprimé et que sa désignation est la seule mutation du défaut,
   il existe toujours au moins un thème par défaut.

10. **Compatibilité, migrations et déploiement coordonné.** Le schéma JSON v1 des thèmes reste
    inchangé. Le champ `fonts` du catalogue public est additif ; un Web plus ancien l'ignore et
    refuse un thème référençant une police importée (`unknown-font`), et un Web plus récent tolère
    l'absence de `fonts` en ne conservant que les polices livrées. L'usage des polices importées
    exige donc un **déploiement coordonné** du backend et du Web de même version (le backend peut
    être déployé seul sans casser l'ancien Web, mais l'ancien Web ne propose pas les polices
    importées). La migration V19, comme les migrations déjà appliquées, n'est jamais modifiée
    après application : toute évolution ultérieure du schéma `design_system_fonts` passe par une
    nouvelle migration versionnée. Le thème de connexion Keycloak reste statique et aligné sur
    les défauts « Papier & Encre » ; ni le catalogue de polices, ni les thèmes administrés, ni le
    choix utilisateur ne lui sont appliqués ou synchronisés (limite de l'ADR 0039 et de l'ADR
    0041 inchangée).

11. **Amendements explicites des ADR 0039 et 0041.** La présente ADR **amende** l'ADR 0041 sur
    deux décisions : sa décision 3, qui restreint la validation au « catalogue fermé de polices »,
    est remplacée par la validation contre le registre fusionné (décision 6 ci-dessus), la
    surcharge `design-system.json` restant limitée aux polices livrées ; sa décision 4, qui
    interdit la suppression des thèmes livrés et prévoit `THEME_BUILT_IN`, est remplacée par la
    suppression de tout thème non défaut sans `THEME_BUILT_IN` (décision 9 ci-dessus). Les autres
    décisions de l'ADR 0041 restent en vigueur : schéma v1, enveloppe backend, API `/themes`,
    permissions READ/UPDATE non protégées, audit des mutations, sélection locale, sélection et
    priorité de chargement, limite Keycloak et amende de l'ADR 0039. L'ADR 0042 **amende**
    également l'ADR 0039 : la décision 4 (« police hors catalogue fermé » refusée dans la
    surcharge) et l'option écartée « polices personnalisées » valent désormais pour la surcharge
    de déploiement (`design-system.json`, toujours limitée aux polices livrées) et non plus pour
    les thèmes du catalogue administré, qui peuvent référencer les polices importées par le Web
    via le registre fusionné.

## Options considérées et écartées

- **Conserver le catalogue fermé et ajouter chaque police par une release** : écartée — exige
  un redéploiement et une modification du code pour chaque police, ce qui prive l'administration
  de l'objectif d'identité visuelle personnalisable à chaud (ADR 0039, ADR 0041).
- **Servir les polices depuis un CDN ou une URL externe fournie dans le thème** : écartée —
  souveraineté des données (ADR 0024), aucune requête externe et maîtrise des en-têtes de cache et
  de sécurité ; les fichiers restent stockés et servis par le backend de l'application.
- **Stocker aussi les polices livrées en base ou les rendre supprimables** : écartée — elles
  garantissent les polices de secours et le rendu par défaut ; elles restent embarquées dans le
  build Web et ne sont jamais servies par l'endpoint public.
- **Accepter les polices statiques multi-fichiers, les sous-ensembles ou une mise à jour en
  place** : écartée pour v1 — un seul fichier `.woff2` variable par clé, contrôlé par signature
  `wOF2` et taille ; une modification se fait par suppression puis réimportation, ce qui renouvelle
  la version de cache.
- **Valider entièrement les polices dans le backend (catalogue de polices livrées dupliqué)** :
  écartée — deux validateurs divergeraient ; le backend contrôle l'enveloppe et la sécurité du
  fichier (signature, taille, unicité), le Web reste seul validateur complet des thèmes avec le
  registre fusionné.
- **Promouvoir automatiquement un autre thème par défaut à la suppression du défaut** :
  écartée — décision explicite de l'administrateur exigée ; désigner d'abord un autre défaut
  garantit qu'aucune suppression accidentelle ne change silencieusement l'identité par défaut.
- **Conserver `THEME_BUILT_IN` à côté de `THEME_DEFAULT`** : écartée — le comportement de
  suppression ne distingue plus l'origine ; conserver un code mort complexifierait le contrat et
  l'interface.
- **Appliquer les polices administrées au thème Keycloak** : écartée — le thème de connexion
  reste statique (ADR 0034, ADR 0039, ADR 0041) ; aucune synchronisation n'est introduite.

## Conséquences

- L'administrateur peut importer une police `.woff2` variable (clé, libellé, catégorie) sans
  redéploiement, l'utiliser immédiatement dans les thèmes JSON et la supprimer tant qu'aucun thème
  ne la référence ; les polices livrées restent disponibles et non supprimables.
- Le catalogue public expose désormais les thèmes et les polices ; le fichier public est servi
  avec un cache immutable versionné et les en-têtes de sécurité existants, sans aucune requête
  externe.
- La validation Web s'appuie sur un registre fusionné et reste l'unique validateur complet ; le
  backend ne contrôle que l'autorisation, l'enveloppe multipart, la signature `wOF2`, la taille et
  l'unicité, avec des codes d'erreur stables et une trace d'audit transactionnelle.
- Tout thème non défaut est supprimable, y compris un thème livré ; le défaut courant reste
  protégé et les utilisateurs d'un thème supprimé reviennent au défaut sans interface cassée.
- Un déploiement partiel reste sûr mais limité : l'ancien Web ignore les polices importées et
  refuse les thèmes qui les référencent ; un déploiement coordonné backend/Web est nécessaire pour
  exploiter l'administration des polices. Les migrations V18 et V19 restent immuables.
- Deux événements d'audit supplémentaires (`DESIGN_SYSTEM_FONT_UPLOADED`,
  `DESIGN_SYSTEM_FONT_DELETED`) rejoignent le journal append-only ; la contrainte de types est
  étendue par V19 et le thème de connexion Keycloak reste inchangé.
- La référence technique `docs/design-system.md`, le contrat `docs/api/openapi.yaml` et la note
  de validation manuelle `docs/operations/polices-design-system-validation-manuelle.md`
  décrivent le catalogue de polices, l'API, le cache, la validation, la suppression élargie des
  thèmes et la compatibilité de déploiement.
