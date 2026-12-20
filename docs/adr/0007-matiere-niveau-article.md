# Matière, Niveau porté par l'Activité, Article rattaché par Prêt

Un cours comme « Langue arabe — Niveau 2 » et les manuels associés devaient être modélisés ; la définition produit mentionnait « niveaux pédagogiques » sans les définir et l'inventaire ne connaissait que l'Article sans lien aux cours. Nous avons décidé que le **Niveau** est un référentiel ordonné et configurable porté par l'**Activité** (au plus un par Activité, qui reste l'offre datée portant capacité, liste d'attente et tarif), qu'une **Matière** est un référentiel léger facultatif regroupant les Activités d'un même sujet, et qu'un livre est un **Article** d'inventaire pouvant porter des liens facultatifs vers Matière et Niveau — jamais vers l'Activité, qui est datée. Le stock reste la somme des **Mouvements de stock** ; l'usage d'un livre par une Activité ou un Groupe se trace par un **Prêt**.

## Considered Options

- Niveau porté par le Groupe (une seule Activité « Langue arabe » contenant des Groupes-Niveaux) : écarté — capacité, liste d'attente et tarif sont uniques par Activité (ADR 0003, 0005) : impossible de plafonner, mettre en file ou tarifer par niveau, et le demandeur ne choisit pas son groupe.
- Niveau dans le nom libre de l'Activité : écarté — aucun filtrage structuré, aucun lien durable pour les livres.
- Lien Article → Activité : écarté — un manuel survit aux Activités et aux périodes.
- Liaison de l'usage d'un livre par modification directe de la quantité : écarté — la quantité reste la somme des Mouvements de stock, et le Prêt porte le bénéficiaire.

## Consequences

- Deux termes distincts à ne pas confondre : **Niveau** (niveau de cours) et **Niveau d'acquisition** (pédagogie).
- « Langue arabe » se décline en plusieurs Activités, une par Niveau, regroupées par la Matière.
- La Vente de manuel à un élève est traitée par l'ADR 0008.
