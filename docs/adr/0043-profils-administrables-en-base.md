# Profils administrables en base

Complète et amende l'[ADR 0021](0021-permissions-catalogue-et-matrice-profils.md) (permissions : catalogue
dans le code, matrice des profils en base). S'appuie sur les ADR 0030 (journal d'audit protégé),
0034 (authentification déléguée Keycloak et MFA) et 0035 (architecture hexagonale backend).
L'ajout de l'anglais aux libellés des Profils est traité par l'[ADR 0044](0044-anglais-troisieme-langue.md).

## Contexte

Au lot 1, les cinq **Profils** (Administrateur, Personnel administratif, Intervenant, Élève /
Adhérent, Parent / Responsable légal) sont figés dans le code : enum `Profile` du backend,
contraintes `CHECK` en base sur `profile_permissions`, `user_account_profiles` et
`permission_matrix_changes`, constante `PROFILE_CODES` du Web, libellés i18n FR/AR, couleurs de
badge et sections du tableau de bord. La matrice Profil → permissions est déjà stockée en base,
historisée et auditée ; l'ADR 0021 avait écarté les rôles personnalisés au lot 1 pour éviter de
contourner les cinq Profils métier, tout en préparant leur venue.

L'Administration veut désormais créer de nouveaux **Profils personnalisés** et modifier les cinq
**Profils intégrés** existants (nom, description, couleur, MFA obligatoire). Le nombre de Profils
n'est plus figé. Le vocabulaire distingue **Profil intégré** et **Profil personnalisé** ; le mot
« rôle » reste proscrit (glossaire).

## Décision

1. **Profils stockés en base.** Une table `profiles` porte les Profils : `code` (clé primaire,
   immuable), noms `name_fr`, `name_ar`, `name_en`, descriptions facultatives `description_fr`,
   `description_ar`, `description_en`, `color`, `mfa_required` et date de création. Une migration
   versionnée crée la table et y seede les cinq **Profils intégrés** avec leurs codes actuels
   inchangés (`ADMINISTRATEUR`, `PERSONNEL_ADMINISTRATIF`, `INTERVENANT`, `ELEVE_ADHERENT`,
   `PARENT_RESPONSABLE_LEGAL`), leurs libellés FR/AR existants et leur libellé anglais, leurs
   couleurs de badge actuelles (`primary`, `warning`, `info`, `success`, `danger`) et leur règle
   MFA actuelle (vraie pour Administrateur et Personnel administratif, fausse pour les trois
   autres). Les contraintes `CHECK` limitant `profile` aux cinq codes sont retirées ;
   `user_account_profiles.profile` et `profile_permissions.profile` référencent
   `profiles(code)` (`RESTRICT` pour les attributions, `CASCADE` pour les permissions de la
   matrice) ; `permission_matrix_changes.profile` reste sans clé étrangère afin de préserver
   l'historique après suppression d'un Profil. Le Profil n'est plus un enum de domaine : les
   adresses et attributs des comptes conservent un code de Profil sous forme de chaîne.

2. **Champs et règles de saisie.** Un Profil porte un **nom obligatoire dans les trois langues**
   (`name_fr`, `name_ar`, `name_en`), retiré des espaces, long de 1 à 80 caractères et unique par
   langue parmi tous les Profils existants (comparaison insensible à la casse) ; une **description
   optionnelle dans chacune des trois langues** (500 caractères maximum) ; une **couleur
   obligatoire** choisie parmi les six variantes de badge du design system (`neutral`, `primary`,
   `info`, `success`, `warning`, `danger`, `neutral` par défaut) ; l'indicateur **« MFA
   obligatoire »** (booléen, vrai par défaut) ; et un **code technique immuable** généré à la
   création à partir du nom français (slug ASCII en majuscules `A-Z0-9_`, 50 caractères maximum,
   suffixé en cas de collision). L'API et la matrice référencent toujours un Profil par son code.
   Les noms des cinq Profils intégrés restent modifiables (sauf Administrateur, voir décision 3),
   leur code jamais.

3. **Garde-fous des Profils intégrés.** Les cinq **Profils intégrés** sont **indestructibles** :
   leur existence et leur code sont réservés et un Profil intégré ne peut jamais être supprimé.
   Le Profil **Administrateur** est en outre entièrement figé (ses noms, descriptions, couleur et
   MFA obligatoire ne sont pas modifiables) ; seul son code `ADMINISTRATEUR` reste la référence.
   Ses permissions restent gérées par la matrice comme aujourd'hui : les permissions protégées du
   module `identity` ne peuvent pas lui être retirées, les permissions non protégées (design
   system) restent attribuables et retirables. Les quatre autres Profils intégrés
   (**Personnel administratif**, **Intervenant**, **Élève / Adhérent**, **Parent / Responsable
   légal**) restent modifiables pour leurs noms, descriptions, couleur et MFA obligatoire, mais
   ne peuvent pas être supprimés. Le Profil **Élève / Adhérent** demeure le Profil self-service
   attribué automatiquement à tout **Compte utilisateur** et jamais retirable d'un compte :
   l'invariant d'attribution automatique est inchangé, si bien qu'un compte portant **Parent /
   Responsable légal** porte toujours aussi **Élève / Adhérent**. Les règles de périmètre métier
   (propres données, enfants rattachés, activités affectées, responsabilités administratives)
   restent rattachées aux codes des **Profils intégrés** et ne s'appliquent jamais à un **Profil
   personnalisé** du seul fait de ses permissions. Codes d'erreur stables : `404`
   `PROFILE_NOT_FOUND` (code inconnu), `409` `PROFILE_IMMUTABLE` (modification d'Administrateur),
   `409` `PROFILE_UNDELETABLE` (suppression de tout **Profil intégré**), `409` `PROFILE_ASSIGNED`
   (suppression d'un **Profil personnalisé** encore porté par au moins un **Compte
   utilisateur**).

4. **Permissions de gestion et matrice.** Quatre permissions du catalogue sont ajoutées au module
   `identity` : `identity/profile/READ`, `identity/profile/CREATE`, `identity/profile/UPDATE` et
   `identity/profile/DELETE`. Comme les permissions de gestion des comptes, elles sont
   **protégées** (non retirables de la matrice) et attribuées au seul Profil Administrateur par la
   migration ; elles peuvent être accordées à un autre Profil via la matrice. Une API
   `/api/v1/profiles` fournit la liste (`GET`, permission READ), la création (`POST`, permission
   CREATE, réponse `201`), la consultation et la modification par code (`GET`/`PUT
   /api/v1/profiles/{code}`, permissions READ/UPDATE) et la suppression (`DELETE
   /api/v1/profiles/{code}`, permission DELETE, réponse `204`) ; les mutations valident les champs
   et renvoient des erreurs de validation par champ (`REQUIRED`, `TOO_LONG`,
   `INVALID_COLOR`, `NAME_ALREADY_EXISTS`). Un Profil est créé **sans aucune permission** ; ses
   permissions se règlent ensuite dans la matrice existante, dont l'API et l'écran affichent
   dynamiquement tous les Profils (Profils intégrés dans l'ordre canonique, puis Profils
   personnalisés par ordre de création) et acceptent tout code de Profil existant dans leurs
   chemins. Les changements de permissions d'un Profil restent historisés dans
   `permission_matrix_changes` et audités (`PERMISSION_MATRIX_UPDATED`) ; les modifications de
   métadonnées d'un Profil ne touchent pas cet historique.

5. **Suppression d'un Profil.** Seul un **Profil personnalisé** peut être supprimé, et uniquement
   s'il n'est porté par aucun **Compte utilisateur** (`409` `PROFILE_ASSIGNED` sinon). La
   suppression retire en cascade ses lignes `profile_permissions` mais **conserve intactes** les
   lignes de `permission_matrix_changes` : l'API et l'écran d'historique exposent alors le code
   technique du Profil supprimé à la place de son libellé. Recréer un Profil du même nom lui donne
   un nouveau code et ne restaure pas l'historique précédent.

6. **MFA porté par le Profil.** Passer `mfa_required` de faux à vrai sur un Profil existant
   applique immédiatement la règle aux **Comptes utilisateur** actifs qui le portent : exigence
   TOTP dans Keycloak (`requireMfa`) et révocation des sessions actives des comptes qui n'étaient
   pas déjà soumis au MFA, comme pour l'attribution d'un Profil à privilèges. Passer à faux ne
   force pas la suppression d'un TOTP déjà configuré dans Keycloak : seules les futures invitations
   et attributions recalculent le besoin de MFA. L'attribution d'un Profil et l'invitation d'un
   Compte utilisateur conservent leur comportement actuel sur l'union des Profils détenus.

7. **Audit des Profils.** Trois événements d'audit sont ajoutés et écrits dans la même transaction
   que la mutation, avec le sujet et la **Personne** de l'administrateur : `PROFILE_CREATED`,
   `PROFILE_UPDATED` et `PROFILE_DELETED` (portant le code du Profil et, pour la mise à jour, les
   champs modifiés). Une opération refusée (`400`, `403`, `404`, `409`) n'écrit aucun événement de
   mutation ; les refus d'accès restent tracés par `ACCESS_DENIED`. La contrainte
   `ck_audit_logs_event_type` est étendue par la migration.

8. **Interface Web et permissions effectives.** `GET /api/v1/me` reste compatible (le tableau
   `profiles` des codes est conservé) et expose en plus les **droits effectifs** du Compte
   utilisateur ainsi que les métadonnées d'affichage de ses Profils (noms et descriptions dans les
   trois langues, couleur) ; le Web lit désormais les libellés et couleurs des Profils depuis
   l'API au lieu de constantes i18n et de tables codées en dur, et la langue active choisit le
   libellé affiché. Le menu et les routes d'administration ne dépendent plus du code
   `ADMINISTRATEUR` mais des permissions de lecture : **Personnes** si `person/person/READ` ou
   `identity/account/READ`, **Matrice** si `identity/permission-matrix/READ`, **Profils** si
   `identity/profile/READ`, **Audit** si `identity/audit/READ`, **Design system** si
   `identity/design-system/READ`. Dans les écrans, les boutons d'action (créer, modifier,
   supprimer, attribuer/retirer, importer, inviter, désactiver, réactiver, révoquer, anonymiser)
   ne s'affichent qu'avec la permission CREATE, UPDATE ou DELETE correspondante ; les Comptes
   utilisateur restent gérés dans la fiche **Personne** (pas d'entrée de menu « Comptes »
   distincte) ; le serveur reste l'autorité et répond `403` sinon. Un utilisateur qui a perdu une
   permission ne voit plus l'entrée ni l'action correspondante au rechargement du profil.

9. **Écran d'administration des Profils et tableau de bord.** Une route d'administration dédiée
   « Profils » (visible avec `identity/profile/READ`) liste tous les Profils avec aperçu du badge,
   noms, MFA obligatoire, couleur et nombre de **Comptes utilisateur** qui les portent, et propose
   la création et la modification (formulaires trilingues) ainsi que la suppression avec
   confirmation, sauf pour les **Profils intégrés** qui ne proposent aucune suppression
   (Administrateur en lecture seule, les quatre autres éditables sans suppression) ; l'écran
   **Matrice des permissions** ajoute dynamiquement les colonnes des
   Profils personnalisés. Le tableau de bord conserve une section par **Profil intégré** détenu,
   dans l'ordre canonique, et affiche après elles une **carte générique** par **Profil
   personnalisé** détenu : titre et couleur du Profil, texte égal à sa description dans la langue
   active, sinon à sa description française si elle est renseignée, sinon à une phrase générique
   localisée. Aucun espace fonctionnel ni configuration de tableau de bord n'est associé à un
   Profil personnalisé.

10. **Amendements et compatibilité.** La présente ADR **amende** l'ADR 0021 : le caractère figé
    des cinq Profils en code et le rejet des rôles personnalisés sont remplacés par les Profils
    administrables en base décrits ci-dessus. Le reste de l'ADR 0021 demeure : Profils
    cumulables sur un **Compte utilisateur**, droits effectifs = union des permissions bornées à
    leur périmètre, catalogue des permissions déclaré dans le code de chaque module, matrice en
    base historisée et auditée, permissions protégées du module `identity`, contrôle serveur
    systématique et Profil « Élève / Adhérent » self-service obligatoire. Les codes des cinq
    Profils intégrés restent les mêmes, donc les Comptes utilisateur, la matrice et l'historique
    existants restent valides après migration. Le contrat OpenAPI, le README et la documentation
    sont mis à jour lors de l'implémentation ; la migration appliquée n'est plus modifiée par la
    suite.

## Options considérées et écartées

- **Conserver les cinq Profils figés et ajouter des Profils personnalisés séparés** : écartée —
  deux sources de vérité pour les Profils, la matrice, les attributions et les libellés
  divergeraient ; l'Administration veut aussi renommer, recolorer et personnaliser les Profils
  intégrés non immuables.
- **Rendre les cinq Profils intégrés entièrement figés en bloc** : écartée — l'existence et le
  code des cinq Profils sont réservés, mais seul Administrateur est immuable ; les noms,
  descriptions, couleurs et MFA des quatre autres restent administrables (Élève / Adhérent devant
  de plus rester attribué à tout compte).
- **Autoriser la suppression des Profils intégrés non structurants (Personnel administratif,
  Intervenant, Parent / Responsable légal)** : écartée — les futurs périmètres métier (enfants
  rattachés, activités affectées, responsabilités administratives) s'appuient sur ces codes
  intégrés ; les supprimer ferait disparaître le chemin d'accès métier correspondant, et un Profil
  recréé avec le même nom ne le récupérerait pas. Seuls les **Profils personnalisés** sont
  supprimables.
- **Archivage logique (suppression douce) plutôt que suppression physique** : écartée — un Profil
  personnalisé attribué ne peut déjà pas être supprimé ; pour un Profil non attribué, conserver
  l'historique de la matrice avec repli sur le code suffit et évite un état « supprimé mais
  présent ».
- **Couleur libre en hexadécimal** : écartée — risque de contraste insuffisant et de sortie de la
  charte dans les thèmes clair/sombre ; la palette des six variantes de badge garantit la
  cohérence et l'accessibilité.
- **Dériver le MFA obligatoire des permissions détenues** : écartée — la règle MFA est une
  propriété du Profil (ADR 0034) ; un indicateur explicite reste lisible et maîtrisé par
  l'Administration.
- **Cloner les permissions d'un Profil existant ou les choisir dans le formulaire de création** :
  écartée — un Profil naît vide et se configure dans la matrice unique, ce qui garde un seul
  chemin d'attribution, d'historisation et d'audit des permissions.
- **Garder le verrouillage Web sur le code `ADMINISTRATEUR`** : écarté — un Profil personnalisé
  détenteur d'une permission d'administration n'aurait accès à aucun écran ; le filtrage par
  permissions effectives rend les Profils personnalisés réellement utilisables.
- **Configurer un espace ou une section de tableau de bord par Profil personnalisé** : écartée —
  aucun espace fonctionnel n'existe encore pour un Profil personnalisé ; une carte générique
  l'identifie sans inventer de configuration produit.

## Conséquences

- Les Profils deviennent des données d'administration : création et gestion des **Profils
  personnalisés** (nom trilingue, description, couleur, MFA obligatoire, suppression si non
  attribué) et personnalisation des **Profils intégrés** (métadonnées des quatre non
  Administrateur), les cinq Profils intégrés restant indestructibles pour préserver les futurs
  périmètres métier.
- Une permission de gestion supplémentaire (`identity/profile/*`) rejoint le catalogue protégé et
  le journal d'audit accueille `PROFILE_CREATED`, `PROFILE_UPDATED` et `PROFILE_DELETED`.
- La matrice des permissions, l'historique et les écrans Comptes/Personnes fonctionnent avec un
  nombre variable de Profils ; l'historique de la matrice reste lisible après suppression d'un
  Profil grâce au repli sur le code.
- Le Web s'appuie sur les permissions effectives exposées par `/api/v1/me` pour le menu, les
  routes et les actions ; les Profils personnalisés accèdent aux écrans correspondant à leurs
  permissions et disposent d'une carte générique sur le tableau de bord.
- Les libellés des Profils sont trilingues (FR/AR/EN) conformément à l'ADR 0044.
