# Architecture hexagonale du backend

Le backend (API et workers) suit l'**architecture hexagonale** : un **module Maven par contexte délimité** (lot 1 : `identity`, `person`, `shared`), contenant à l'intérieur les packages `domain` (modèle et règles métier, **POJO purs sans aucune dépendance Spring/JPA**), `application` (cas d'usage et ports entrants/sortants, frontières transactionnelles) et `infrastructure` (adaptateurs : REST, persistance JPA, API Admin Keycloak, SMTP/jobs, événements, listener SPI). Les dépendances pointent vers l'intérieur ; les règles sont vérifiées automatiquement par **ArchUnit** (ADR 0025) : aucune dépendance framework dans `domain`, aucun contournement des ports entre `application` et `infrastructure`. **Séparation stricte** : les entités JPA et le mapping vers/depuis le domaine vivent dans l'adaptateur de persistance. Le frontend Web et mobile est organisé par fonctionnalités, sans architecture hexagonale.

## Considered Options

- **Trois modules Maven par contexte** (`-domain`, `-application`, `-infrastructure`) : écarté — même garantie par ArchUnit sans multiplier les modules Maven.
- **Entités JPA annotées dans le domaine** : écarté — couplage du métier à Hibernate et aux tests avec base.
- **Sans contrôle automatique** : écarté — l'architecture serait érodée dès les premiers lots.

## Consequences

- Le domaine se teste sans Spring ni base de données ; les adaptateurs sont remplaçables et testables isolément.
- Le mapping domaine ↔ entités JPA est un coût à maintenir, assumé au profit de la pureté du domaine.
- Chaque nouveau contexte reprend le même gabarit de packages et les mêmes règles ArchUnit.
- Les adaptateurs (REST, JPA, Keycloak, jobs) portent les dépendances techniques ; les cas d'usage ne connaissent que les ports.
