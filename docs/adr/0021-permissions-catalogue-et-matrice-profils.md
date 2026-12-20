# Permissions : catalogue dans le code, matrice des profils en base

Les cinq **Profils** (Administrateur, Personnel administratif, Intervenant, Élève / Adhérent, Parent / Responsable légal) sont **cumulables** sur un **Compte utilisateur** ; les droits effectifs sont l'union de leurs permissions, chacune bornée à son périmètre (glossaire). Le **catalogue des permissions** — par module, fonctionnalité et action (lecture, création, modification, suppression, validation, export) — est déclaré dans le code de chaque module. La **matrice profils → permissions** est stockée en **base**, seedée par migration et historisée/auditée, ce qui prépare les rôles personnalisés sans contourner les cinq profils métier. Les contrôles sont appliqués et testés **côté serveur**. Les règles de périmètre (propres données, enfants rattachés, activités affectées) seront codées dans les modules qui portent ces périmètres. Le profil « Élève / Adhérent » est attribué à toute Personne dotée d'un compte. Dans le lot 1, **seul l'Administrateur** invite et gère les comptes : invitation par e-mail depuis la fiche Personne, lien d'action à durée limitée émis par Keycloak (ADR 0034), attribution des profils à l'invitation et ensuite.

## Considered Options

- **Tout en code** : écarté — les rôles personnalisés exigeraient plus tard une migration lourde.
- **Rôles personnalisables dès le lot 1** : écarté — complexité prématurée et risque de contourner les cinq profils métier.
- **Personnel administratif autorisé à inviter dès le lot 1** : écarté — moindre privilège ; ses droits viendront avec les modules métier.

## Consequences

- Une permission ne peut exister que si le module qui la porte l'a déclarée ; le seed de la matrice est vérifié par test contre le catalogue.
- Toute modification de la matrice est auditée.
- Le lot 1 ne pose que les règles de périmètre du module identité ; les autres périmètres arrivent avec leurs modules.
- L'invitation et le lien d'activation sont émis par Keycloak (ADR 0034) ; un compte cumule autant de profils que nécessaire.
