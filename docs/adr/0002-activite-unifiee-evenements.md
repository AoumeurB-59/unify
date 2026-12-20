# Une seule entité Activité pour les cours, activités ponctuelles et événements

Le produit doit couvrir des cours réguliers, des activités ponctuelles (ateliers, stages, formations) et des événements associatifs réutilisant inscriptions, paiements et présences. Nous avons décidé qu'**Activité** est le concept unique : son **Type d'activité** (référentiel configurable) fixe des comportements par défaut — forme récurrente ou ponctuelle, modules activables (présences, pédagogie, examens, liste d'attente, tarification) — que chaque Activité peut surcharger. Un **Événement** est une Activité de type événement ; le « module événementiel » désigne le périmètre fonctionnel et l'interface dédiés, pas un modèle distinct.

## Considered Options

- Entités distinctes Cours / Activité ponctuelle / Événement : écarté — duplication des inscriptions, paiements, séances, présences et listes d'attente.
- Cours comme sous-type de l'Activité : écarté — tables filles sans gain, la forme de déroulement étant un attribut configurable.

## Consequences

- Une **Séance** est une occurrence datée d'une Activité, pouvant cibler optionnellement un ou plusieurs Groupes reliés par un **Enseignement**.
- Le contrôle de présence par QR code, option événementielle du document produit initial, est retiré du MVP (hors périmètre de la première version) ; les présences d'événement restent gérées par le constat manuel.
