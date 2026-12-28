# Thèmes du design system administrés : catalogue en base, sélection locale et validation partagée

Complète et amende l'[ADR 0039](0039-design-system-web-configurable.md) (design system Web
configurable). Reprend les décisions d'architecture du lot « thèmes du design system » (schéma v1
inchangé, catalogue administré par l'Administrateur, sélection par l'utilisateur) et s'appuie sur
les ADR 0021 (permissions et matrice des profils), 0030 (journal d'audit protégé), 0034
(authentification déléguée Keycloak et thème statique) et 0035 (architecture hexagonale).

> **Amendée et complétée par l'[ADR 0042](0042-polices-design-system-et-suppression-elargie-des-themes.md)**
> (polices administrées du design system et suppression élargie des thèmes) : la décision 3 est
> amendée (validation Web contre un registre de polices fusionné livrées + importées, la surcharge
> `design-system.json` restant limitée aux polices livrées) et la décision 4 est amendée (tout
> thème non défaut est supprimable, y compris un thème livré ; `THEME_BUILT_IN` disparaît et seul
> `THEME_DEFAULT` protège le thème par défaut courant). La décision 8 est étendue à la section
> « Polices » de l'écran d'administration ; les autres décisions, dont la limite Keycloak,
> restent en vigueur.

## Contexte

L'ADR 0039 a livré un design system configurable dont l'identité effective ne peut être adaptée
que par la surcharge de déploiement `design-system.json` : un seul thème actif à la fois, aucun
catalogue nommé, aucun choix par l'utilisateur et aucune administration à chaud. Les trois thèmes
alternatifs validés (Océan, Forêt, Améthyste) ne peuvent être testés qu'en remplaçant un fichier
dans le conteneur Web puis en rechargeant la page. L'objectif produit (§19.1 et §19.2 de
`PRODUCT_DEFINITION.md`) demande une identité visuelle personnalisable, des configurations
validées et un historique audité des changements : il faut passer à un catalogue de thèmes nommés,
sélectionnable par chaque utilisateur dans l'en-tête et administré exclusivement par les
détenteurs des permissions dédiées, avec import de nouveaux thèmes au format JSON.

## Décision

1. **Catalogue administré en base dans le module `identity`.** La persistance, les permissions,
   l'audit et la résolution des acteurs relèvent du module `identity`, sans nouvelle dépendance
   entre contextes (ADR 0035). Une table PostgreSQL `design_system_themes` porte `key`, `label`,
   `built_in`, `is_default`, `config` (JSONB objet) et `created_at`, avec un index unique sur le
   libellé en minuscules et un index unique partiel garantissant un seul thème par défaut. La
   migration versionnée V18 crée la table, les permissions, la contrainte d'audit et **quatre
   thèmes livrés** : `papier-encre` (« Papier & Encre », défaut, configuration `{}` identique aux
   défauts du code), `ocean` (« Océan »), `foret` (« Forêt ») et `amethyste` (« Améthyste »), avec
   les documents JSON validés du lot. Une clé de thème livré est lisible et stable ; un thème
   importé reçoit une clé UUID générée par le serveur. Le libellé est retiré des espaces, contient
   1 à 100 caractères et est unique sans tenir compte de la casse. Aucun renommage ni modification
   en place n'est proposé : on supprime puis réimporte. Les thèmes sont listés livrés puis
   importés, chacun trié par libellé.

2. **Schéma v1 inchangé.** Chaque `config` est un document JSON de surcharge du schéma v1, partiel,
   de même format que `design-system.json` (`schemaVersion` facultatif égal à 1, `typography`,
   `shape`, `light`, `dark`), fusionné avec les défauts du code. Aucune version de schéma
   supplémentaire n'est introduite ; les fichiers de thèmes déjà validés restent importables.

3. **Validation Web complète, enveloppe backend.** Le Web reste la seule source du validateur
   complet (structure, clés, catalogue fermé de polices, bornes, contrastes WCAG AA sur les palettes
   claire et sombre fusionnées) : il l'exécute avant l'envoi de l'import, affiche les diagnostics en
   direct et rejoue la validation au chargement de chaque thème du catalogue, en ignorant un thème
   invalide. Le backend ne duplique pas ces règles : après avoir vérifié l'autorisation (avant tout
   contrôle de format), il contrôle uniquement l'enveloppe — racine JSON objet non nulle, `config`
   objet non nul, `schemaVersion` entier égal à 1 s'il est présent, sérialisation normalisée de
   `config` limitée à 65 536 caractères, libellé requis de 1 à 100 caractères et unique sans tenir
   compte de la casse. La configuration est stockée en JSONB telle que normalisée par Jackson.
   Un thème dont le document passerait l'enveloppe sans respecter les règles complètes est donc
   stocké mais jamais appliqué par le Web : un validateur unique évite deux règles divergentes.
   **Amendé par l'ADR 0042** : le registre de polices est ouvert aux polices importées du
   catalogue public (registre fusionné) pour les thèmes, la surcharge `design-system.json`
   conservant le catalogue livré.

4. **API REST dédiée et erreurs stables.** Le catalogue est exposé sous `/api/v1/design-system` :
   `GET /catalog` public (sans authentification), `GET /themes` (permission READ), `POST /themes`
   (permission UPDATE), `PUT /themes/{key}/default` (UPDATE, idempotent si le thème est déjà par
   défaut, sans écriture ni audit) et `DELETE /themes/{key}` (UPDATE). Les codes d'erreur stables
   sont `VALIDATION_ERROR` (`details[].code` : `REQUIRED`, `TOO_LONG`, `INVALID_THEME_CONFIG`,
   `UNSUPPORTED_SCHEMA_VERSION`), `DESIGN_SYSTEM_THEME_NOT_FOUND` (404),
   `THEME_LABEL_ALREADY_EXISTS`, `THEME_BUILT_IN`, `THEME_DEFAULT` (409) et `ACCESS_DENIED` (403).
   Un thème livré et le thème par défaut ne peuvent pas être supprimés. Le contrat versionné est
   tenu dans `docs/api/openapi.yaml`, cohérent avec le document d'exécution `/v3/api-docs`.
   **Amendé par l'ADR 0042** : `THEME_BUILT_IN` est retiré du contrat ; tout thème non défaut
   (livré ou importé) est supprimable, seul le thème par défaut reste refusé (`THEME_DEFAULT`).
   Le contrat versionné `docs/api/openapi.yaml` fait foi ; `/v3/api-docs` expose les mêmes
   chemins et `operationId`, ses annotations pouvant rester partielles sur les nouveaux codes
   d'erreur.

5. **Permissions dédiées, non protégées.** Deux permissions `identity/design-system/READ` et
   `identity/design-system/UPDATE` sont déclarées dans le catalogue du module `identity` et
   attribuées par défaut au seul Profil Administrateur par la migration V18. Contrairement aux
   permissions socle du module, elles sont volontairement **non protégées** : elles peuvent être
   retirées ou attribuées à un autre Profil via la matrice des permissions (ADR 0021), ce qui
   permet de déléguer l'administration du design system sans créer de rôle ad hoc. Le catalogue
   public reste sans permission et les contrôles sont appliqués côté serveur.

6. **Audit des mutations.** Trois événements sont ajoutés et écrits dans la même transaction que
   la mutation, avec le sujet et la Personne de l'administrateur (pseudonymisée par le journal) :
   `DESIGN_SYSTEM_THEME_IMPORTED` (`themeKey`, `label`), `DESIGN_SYSTEM_THEME_DELETED` (`themeKey`,
   `label`) et `DESIGN_SYSTEM_DEFAULT_THEME_CHANGED` (`fromThemeKey`, `toThemeKey`). Le refus d'une
   opération d'administration par absence de permission est tracé par le mécanisme existant
   `ACCESS_DENIED` (`reason=MISSING_PERMISSION`, `permission=…`). La sélection personnelle d'un
   thème n'est pas auditée ; la contrainte de types d'événements de `audit_logs` est étendue par
   la migration V18.

7. **Sélection locale et priorité de chargement.** Le choix de l'utilisateur est une préférence
   locale du navigateur, stockée dans `localStorage` sous `unify.designTheme` (clé du thème ;
   absence = suivre le thème par défaut du catalogue), sans synchronisation serveur ni entre
   appareils. La configuration effective est résolue avant le montage React, dans cet ordre de
   priorité : **choix personnel valide > thème par défaut valide du catalogue > surcharge
   `design-system.json` valide > défauts du code**. Le bootstrap charge en parallèle le catalogue
   public et la surcharge de déploiement, chacun borné par un délai de 1 500 ms ; un échec réseau,
   un timeout, un JSON invalide ou un thème inconnu ou invalide est ignoré silencieusement
   (diagnostic en développement uniquement) et la priorité suivante s'applique. Un thème choisi
   qui disparaît ou devient invalide est retiré du stockage local et ramène au thème par défaut.
   Le choix s'applique immédiatement aux variables CSS sans rechargement, y compris avant
   connexion et sur les écrans anonymes ; la bascule clair/sombre (`unify.theme`) et la langue
   (`unify.language`, RTL arabe) restent inchangées et s'appliquent au thème actif. Un sélecteur
   natif accessible est ajouté dans l'en-tête (y compris avant connexion) dès que le catalogue
   contient plus d'un thème, avec une option « Thème par défaut (nom) ».

8. **Écran d'administration protégé.** La route `/administration/design-system` est réservée à
   l'Administrateur via la navigation et la garde de route (message d'accès refusé sans appel API
   pour un autre Profil) ; les appels API restent protégés par les permissions READ/UPDATE. L'écran
   (libellés français et arabe) liste les thèmes avec libellé, clé, badges livré/défaut et aperçu
   clair/sombre, propose l'import par fichier JSON ou collage avec validation en direct et
   diagnostics, la désignation du thème par défaut, la suppression d'un thème importé après
   confirmation, et un message clair par code d'erreur (400/401/403/404/409). Après mutation, la
   liste et le catalogue actif sont rechargés ; les autres utilisateurs voient le changement au
   prochain chargement de l'application. **Étendu par l'ADR 0042** : la suppression concerne tout
   thème non défaut (livré ou importé) et l'écran comporte une section « Polices » (liste,
   aperçu, import `.woff2`, suppression des seules polices importées).

9. **Limite Keycloak inchangée.** Le thème de connexion Keycloak reste statique et aligné sur les
   défauts « Papier & Encre » (ADR 0039, ADR 0034) : ni le catalogue administré, ni le thème par
   défaut, ni le choix de l'utilisateur, ni la surcharge `design-system.json` ne s'y appliquent ou
   ne sont synchronisés avec lui. Toute évolution d'identité de l'écran de connexion reste une
   modification manuelle du thème Keycloak.

10. **Amendement de l'ADR 0039.** La présente ADR **complète et amende** l'ADR 0039 sans la
    remplacer. Sa décision 6 (« aucun changement backend, API, base de données ou Playwright »)
    est **caduque pour le catalogue** : le lot ajoute un catalogue backend dans `identity`, des
    endpoints REST, une table et une migration, des permissions et des événements d'audit. La
    décision 4 de l'ADR 0039 reste valable, mais la surcharge `design-system.json` devient une
    couche de **repli** derrière le catalogue et le choix utilisateur. Les décisions 1 à 3 et 5
    (tokens sémantiques, défauts versionnés, bordures, thème Keycloak statique) restent inchangées.
    La règle « aucun test Playwright ajouté ou modifié » demeure applicable au lot.

## Considered Options

- **Conserver uniquement la surcharge de déploiement `design-system.json`** : écartée — aucun
  choix utilisateur, aucun catalogue nommé et pas de changement d'identité sans déploiement.
- **Créer un module ou écran Configuration générique (ADR 0017) pour porter le catalogue** :
  écartée pour ce lot — le catalogue est indissociable des permissions, des acteurs et de l'audit
  déjà portés par `identity` ; ouvrir un contexte ou un cadre de définitions brouillon/activée
  élargissait le périmètre sans bénéfice immédiat.
- **Valider intégralement le document dans le backend en plus du Web** : écartée — deux
  validateurs (polices, bornes, contrastes WCAG) divergent dès la première évolution ; le backend
  ne contrôle que l'enveloppe et fait confiance aux règles du client qu'il documente.
- **Ne rien contrôler dans le backend (stockage brut du corps)** : écartée — un document non
  objet, trop volumineux, de schéma inconnu ou un libellé dupliqué polluerait le catalogue et
  contournerait les garanties d'intégrité ; l'enveloppe est donc vérifiée.
- **Enregistrer le choix de thème sur le Compte utilisateur** : écartée pour ce lot — elle
  introduirait une donnée de préférence serveur et une synchronisation entre appareils hors
  périmètre ; la préférence locale au navigateur suffit au besoin et reste sans impact RGPD.
- **Notifier le Keycloak ou synchroniser son thème avec le catalogue** : écartée — la limite de
  l'ADR 0039 est conservée (distribution, sécurité, périmètre).
- **Rendre les permissions design-system protégées comme les permissions socle d'`identity`** :
  écartée — l'Administrateur doit pouvoir déléguer ou retirer cette administration via la matrice
  sans modifier la matrice en base ni le code.
- **Introduire un schéma v2 ou stocker des documents complets plutôt que des surcharges** :
  écartée — le schéma v1 partiel est déjà validé et testé ; les thèmes livrés réutilisent les
  fichiers existants et les défauts du code restent la base de fusion.

## Conséquences

- L'identité visuelle de la SPA peut évoluer à chaud sans redéploiement : quatre thèmes livrés dès
  l'installation, import de thèmes JSON, désignation du thème par défaut et suppression des thèmes
  importés (étendue depuis à tout thème non défaut, y compris livré, par l'ADR 0042) ; un thème
  supprimé ou invalide ne casse pas l'interface, les utilisateurs concernés reviennent au thème
  par défaut.
- Le catalogue est un état administré, contraint par la base (unicité du libellé, unicité du
  défaut, configuration objet) et tracé dans le journal d'audit append-only ; la matrice des
  permissions gagne deux permissions non protégées attribuées à l'Administrateur.
- Un déploiement qui ne dispose pas du catalogue (backend indisponible ou catalogue vide) conserve
  le comportement antérieur : `design-system.json` puis les défauts du code s'appliquent.
- La décision 6 de l'ADR 0039 est amendée pour le catalogue ; les tests backend d'intégration, les
  tests Vitest du Web et la validation manuelle documentée remplacent la validation visuelle
  Playwright, aucun test Playwright n'étant ajouté ou modifié.
- Le thème de connexion Keycloak reste à aligner manuellement sur les défauts en cas de changement
  d'identité de référence ; le catalogue et le choix utilisateur ne le modifient jamais.
- La référence technique `docs/design-system.md`, le contrat `docs/api/openapi.yaml` et la note de
  validation manuelle décrivent le catalogue, l'API, les permissions, l'audit, la priorité de
  chargement et la limite Keycloak. L'ADR 0042 complète cette documentation pour les polices
  administrées et la suppression élargie des thèmes.
