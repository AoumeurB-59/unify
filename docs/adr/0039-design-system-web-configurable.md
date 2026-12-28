# Design system Web configurable : tokens sémantiques, défauts versionnés et surcharge JSON de déploiement

Complète les ADR 0018 (socle monorepo), 0024 (hébergement auto-géré), 0025 (seuils qualité CI),
0026 (objectifs de performance), 0034 (authentification déléguée Keycloak et son thème) et 0038
(stratégie de tests).

> **Amendée et complétée par l'[ADR 0041](0041-themes-design-system-administres.md)** : la
> décision 6 (« aucun changement backend… ») est caduque pour le catalogue administré des thèmes
> (backend, API, base de données, permissions, audit) ; la surcharge `design-system.json` devient
> une couche de repli derrière le catalogue et le choix local de l'utilisateur. Les autres
> décisions, dont le thème Keycloak statique, restent en vigueur.
>
> **Amendée par l'[ADR 0042](0042-polices-design-system-et-suppression-elargie-des-themes.md)** :
> le catalogue de polices n'est plus fermé pour les thèmes administrés (polices `.woff2`
> importées par l'Administrateur), tandis que la surcharge `design-system.json` reste limitée aux
> polices livrées ; tout thème non défaut devient supprimable, y compris un thème livré.

## Contexte

La définition produit (§19.1 à §19.3) demande un design system centralisé, des thèmes clair et
sombre et une identité visuelle personnalisable. L'interface Web dispose déjà de Tailwind CSS v4,
de tokens sémantiques et de composants shadcn/ui, mais son identité restait figée : palette
unique codée dans un module de thème, aucune couleur primaire/secondaire/accent ni surface
sémantique, typographie latine système et aucune configuration possible sans modifier le code,
les tests de contraste et le thème Keycloak. Le module de configuration administrateur du §19.2
n'existe pas encore côté backend (ADR 0017) ; ouvrir un écran et une API de configuration aurait
élargi le lot à un stockage, des permissions, un versionnement et un audit.

## Décision

1. **Tokens sémantiques uniques** dans `web/src/design-system/` : groupes `brand` (`primary`,
   `secondary`, `accent`, `onPrimary`, `onSecondary`, `onAccent`, `focus`), `neutral`
   (`background`, `surface`, `surfaceMuted`, `text`, `textMuted`, `border`, `borderStrong`),
   `semantic` (`danger`, `success`, `warning`, `info` et leurs surfaces teintées), `typography`
   (`latin`, `arabic`, `mono`, `baseSize`, `headingWeight`) et `shape` (`radius`). Le module est la
   seule source de vérité ; les tokens sont exposés en variables CSS sur la racine, consommés par
   Tailwind v4 et mappés vers les tokens shadcn/ui existants sans changer le contrat des
   composants.
2. **Défauts « Papier & Encre » versionnés dans le code** : palettes claire et sombre explicites
   et complètes (aucune dérivation automatique de l'une à l'autre), contrastes WCAG AA vérifiés
   par les tests (≥ 4,5:1 pour textes, marques et sémantiques ; ≥ 3:1 pour `borderStrong` et
   `focus`), polices auto-hébergées Geist, IBM Plex Sans Arabic et Geist Mono, rayon de base
   0,75 rem. Les couleurs `on*` ont des défauts explicites (clair `#FFFFFF`, sombre teinté) ;
   lorsqu'une couleur de marque est surchargée sans son `on*`, celui-ci est recalculé par
   luminance (noir/blanc), et `focus` suit `primary` par défaut, le tout restant surchargeable.
3. **Bordures à deux niveaux** : `border` fine et décorative pour cartes, séparateurs et
   tableaux ; `borderStrong` ≥ 3:1 pour les champs et contrôles interactifs, mappée sur `--input`.
4. **Surcharge JSON facultative par déploiement** : un fichier partiel `design-system.json` servi
   à la racine du build Web est chargé avant le premier rendu (délai 1,5 s), fusionné en
   profondeur avec les défauts. Une clé absente conserve le défaut ; un fichier absent, une erreur
   réseau ou un délai dépassé applique silencieusement les défauts ; toute surcharge invalide
   (JSON malformé, clé inconnue, format, borne, police hors catalogue fermé, schemaVersion non
   prise en charge, contraste insuffisant) est refusée en bloc avec un diagnostic exploitable et
   les défauts restent appliqués. Les préférences utilisateur thème/langue restent la troisième
   couche.
5. **Thème Keycloak statique aligné sur les défauts** : le thème de connexion reprend palette,
   polices, rayons, FR/AR RTL et mode sombre, mais la surcharge JSON de la SPA **ne s'y applique
   pas** ; aucune synchronisation n'est introduite.
6. **Aucun changement backend, API, base de données ou Playwright** : le chantier reste strictement
   front-end ; les tests sont Vitest unitaires et de composants (couverture ≥ 80 %), la validation
   Keycloak et visuelle est manuelle et documentée.

## Considered Options

- **Configuration à chaud par l'Administrateur** (écran d'administration, API, stockage en base,
  versionnement, audit) : écartée et reportée à un lot ultérieur car elle relève du module
  Configuration de l'ADR 0017 (définitions en brouillon/activée, permissions dédiées, historique
  audité) ; la surcharge de déploiement apporte la configurabilité sans ouvrir prématurément un
  chantier backend.
- **Configuration uniquement dans le code ou au build** : écartée — un changement d'identité par
  déploiement exigerait une reconstruction et un nouveau build à chaque environnement.
- **Dérivation automatique du thème sombre à partir du clair** ou surcharge inter-thèmes
  implicite : écartée — les contrastes chutent sans contrôle ; les deux palettes sont explicites
  et vérifiées.
- **Polices personnalisées ou chargées depuis un CDN** : écartée — souveraineté et aucune requête
  externe (ADR 0024), maîtrise du poids de la page et de l'affichage < 2 s (ADR 0026), lisibilité
  arabe/RTL garantie par un catalogue fermé. **Amendée par l'ADR 0042** : les polices importées
  sont autorisées dans les thèmes administrés, stockées en base et servies par le backend (aucun
  CDN) ; la surcharge `design-system.json` reste limitée aux polices livrées.
- **Synchronisation du thème Keycloak avec la surcharge JSON de la SPA** : écartée — complexité de
  distribution/sécurité hors périmètre ; le thème de connexion reste statique et aligné sur les
  défauts, la limite est documentée et testée.
- **Storybook, tests Playwright de design ou captures visuelles** : écartés pour ce chantier
  (aucun test Playwright ajouté ou modifié) ; la vitrine interne est couverte par des tests Vitest
  et n'est pas exposée en production.

## Conséquences

- Changer l'identité par défaut devient une opération unique et traçable dans
  `web/src/design-system/defaults.ts`, accompagnée de ses tests, du report manuel dans
  `infra/keycloak/themes/unify/login/resources/css/unify.css` et de la documentation
  (`docs/design-system.md`).
- Un déploiement peut adapter couleurs, typographie et forme sans recompiler via
  `design-system.json` ; l'adaptation ne couvre que la SPA, jamais l'écran de connexion Keycloak.
- Une surcharge invalide n'applique jamais une identité partielle ou illisible : les défauts
  priment toujours, avec un diagnostic en développement.
- Les garde-fous de contraste et de catalogue rendent l'accessibilité indépendante de la seule
  vigilance humaine ; conformément au §19.3, ils ne constituent pas une certification de
  conformité WCAG 2.2 AA.
- La configuration administrateur à chaud reste hors périmètre et sera traitée avec le module
  Configuration (ADR 0017) dans un lot ultérieur, sur la base de ce modèle de tokens.
