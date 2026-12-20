# Inscription multi-activités à statut unique

Le commanditaire a retenu qu'une **Inscription** est la démarche d'une **Personne** portant sur **une ou plusieurs Activités**, sans objet « ligne d'inscription » par activité : statut, liste d'attente et tarification sont uniques pour l'ensemble. Conséquences actées : la capacité s'applique en **tout-ou-rien** (une Inscription n'est acceptée que si toutes ses Activités ont une place) ; les liens Inscription ↔ Activité portent une période d'effet et les ajouts/retraits sont historisés ; une seule **Somme due** est créée par Inscription, portant un unique **Tarif** pour le package que forment ses Activités (voir ADR 0009) ; l'**Affectation** relie le couple (Inscription, Activité) à un **Groupe**, chaque Activité pouvant viser un Groupe différent.

## Considered Options

- **Ligne d'inscription** par Activité, portant son propre statut, sa liste d'attente, son tarif, sa somme due et son affectation : recommandé par l'agent mais écarté par le commanditaire au profit de la simplicité.
- Dossier facultatif regroupant plusieurs inscriptions à une activité : écarté — deux notions pour la même démarche.
- Acceptation partielle d'une Inscription multi-activités : écarté — impossible sans réintroduire un statut par Activité.

## Consequences

- Un dossier dont une seule Activité est complète met tout l'ensemble en liste d'attente ; l'administration peut retirer une Activité (retrait historisé) pour débloquer le reste.
- Le suivi financier par matière repose sur les Activités liées et le Tarif unique de l'Inscription, pas sur des dettes séparées ; un retrait ou un ajout d'Activité ne recalcule pas le Tarif — l'ajustement passe par une **Ligne de réduction** ou un remplacement tracé du Tarif (ADR 0009).
