# Groupe = classe d'élèves, reliée aux Activités par Enseignement

Un **Groupe** est une classe d'élèves, entité autonome (nom, période de validité, capacité, hiérarchie facultative de sous-groupes). Les élèves d'une classe pouvant suivre plusieurs matières, **Groupe** et **Activité** sont reliés plusieurs-à-plusieurs par une entité d'association **Enseignement** (Groupe × Activité sur une période), qui porte les **Intervenants** propres au couple (avec un **Responsable** facultatif, au plus un) ; une Activité peut être enseignée à plusieurs Groupes avec professeurs et horaires distincts. Les **Séances** restent rattachées à l'Activité et peuvent cibler des Groupes reliés par un Enseignement ; la Séance peut désigner un **Remplaçant** ponctuel. L'**Affectation** relie le couple (Inscription, Activité) à un Groupe ; l'effectif d'un Groupe est l'ensemble des Personnes distinctes ayant au moins une Affectation active.

## Considered Options

- Groupe subdivision d'une seule Activité : écarté — ne permet pas qu'une classe suive plusieurs matières.
- Groupe relié directement à plusieurs Activités sans entité d'association : écarté — impossible de porter les Intervenants du couple (une classe a plusieurs professeurs, une matière a des professeurs différents selon la classe).
- Liste de membres de classe indépendante des Affectations : écarté — deux sources de vérité pour l'appartenance.

## Consequences

- Les Activités sans classe (stage, événement, atelier ouvert) n'ont pas d'Enseignement : leurs Intervenants sont portés par l'Activité elle-même.
- La capacité du Groupe s'applique à son effectif distinct (toutes Activités confondues) ; celle de l'Activité s'applique aux Inscriptions acceptées.
