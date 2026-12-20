# Adhésion découplée du paiement et de l'Inscription

La définition produit laissait le lien entre adhésion, cotisation et inscription à la conception détaillée. Nous avons décidé que la **Validation d'adhésion** est une décision administrative indépendante du paiement : elle fixe explicitement le **Tarif** de cotisation et crée la **Somme due** correspondante, qui suit ensuite sa propre vie (paiements, échéances, réductions) ; une Adhésion peut être *Validée* avec une cotisation impayée, et une Adhésion *En attente* ne crée aucune Somme due. Une **Personne** détient au plus une Adhésion par **Période d'adhésion** (référentiel de périodes non chevauchantes), quel que soit le statut, avec cinq statuts (*En attente*, *Validée*, *Refusée*, *Suspendue*, *Clôturée*) ; la qualité **Adhérent** est dérivée (*Validée* et période couvrant la date du jour) et la fin de période ne change pas le statut. Le **Renouvellement** crée une nouvelle Adhésion liée à la précédente, jamais automatique. Aucune Adhésion n'est exigée par défaut pour s'inscrire : une **Activité** peut porter l'option « réservée aux adhérents à jour » (défaut du **Type d'activité**, surchargeable), vérifiée à l'acceptation seulement — jamais remise en cause ensuite par la fin, la suspension ou la clôture de l'Adhésion.

## Considered Options

- Bloquer la validation de l'Adhésion tant que la cotisation n'est pas réglée : écarté — mélange le suivi financier et l'état de l'adhésion ; le glossaire sépare déjà Somme due et Paiement.
- Adhésion obligatoire pour toute Inscription : écarté — les notions sont indépendantes par principe ; l'exigence est un attribut d'Activité.
- Réévaluer l'exigence « adhérent à jour » en cours d'année (suspension automatique de l'Inscription) : écarté — une Inscription acceptée ne se défait que par retrait ou annulation.

## Consequences

- Un impayé de cotisation est suivi financièrement, pas comme un blocage d'adhésion.
- Le type d'**Autorisation de rattachement** permettant à un responsable légal de demander l'Adhésion d'un élève rattaché reste à préciser avec le volet Famille (C).
- La **Somme due** de cotisation naît à la Validation d'adhésion ; celle des frais d'activité relève de l'Inscription (Finances).
