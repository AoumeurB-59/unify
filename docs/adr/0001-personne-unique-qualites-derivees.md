# Une seule entité Personne, des qualités dérivées

Adhérents, élèves, intervenants et responsables légaux partagent la même identité civile et peuvent cumuler ces rôles. Nous avons décidé de ne stocker qu'une entité **Personne** et de dériver les qualités de relations distinctes : **Adhésion** (→ Adhérent), **Inscription** (→ Élève), désignation comme Intervenant, **Rattachement** (→ Responsable légal). Une Personne peut exister sans **Compte utilisateur** ; un Compte utilisateur, créé par invitation uniquement, la relie à un ou plusieurs **Profils** cumulables.

## Considered Options

- Entités séparées `Adhérent`, `Élève`, `Intervenant`, `Parent` portant chacune leur identité : écarté — duplication des données d'identité et conflits entre fiches pour une même personne (ex. un parent qui s'inscrit à un cours).
- Un champ unique « type de personne » ou un statut générique : écarté — contredit l'indépendance des qualités (l'adhésion et le statut d'élève évoluent séparément) et empêche le cumul.

## Consequences

- « Élève » et « Adhérent » ne sont jamais des booléens stockés ; leurs états vivent sur l'Inscription et l'Adhésion.
- Le profil « Élève / Adhérent » est le profil self-service de toute Personne dotée d'un Compte utilisateur, indépendamment de ses qualités.
