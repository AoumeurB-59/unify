# Cycle de vie de l'Inscription : statut unique, capacité par Activité, promotion manuelle

L'ADR 0003 a posé une **Inscription** multi-activités à statut unique, mais laissait ouverts les statuts et les règles de liste d'attente (question 11 du produit). Nous avons décidé que les statuts sont *Brouillon* (créé par l'administration seule), *En attente*, *En liste d'attente*, *Acceptée*, *Refusée* et *Annulée* ; *Refusée* et *Annulée* sont terminaux et il n'existe pas de statut *Terminée* (une Inscription acceptée dont les périodes d'effet sont échues est passée, dérivé). Une place est une Inscription acceptée sur une **Activité** : la capacité de l'Activité est vérifiée à l'acceptation, en tout-ou-rien, et la capacité d'un **Groupe** n'est vérifiée qu'à l'**Affectation**. La liste d'attente est une file unique ordonnée par date d'entrée ; elle ne réserve aucune place et la promotion est toujours une action explicite de l'administration parmi les Inscriptions dont toutes les Activités ont une place. Le **Refus** est une décision administrative motivée (depuis *En attente* ou *En liste d'attente*, sans réactivation) ; l'**Annulation** est un retrait définitif par l'administration ou le demandeur, sans effet automatique sur la **Somme due**, les **Échéances** ni les **Paiements**. Le **Retrait d'activité** est réservé à l'administration, historisé, n'accepte jamais automatiquement, et annule l'Inscription si plus aucune Activité ne subsiste. La **Période d'effet** des liens est fixée à l'acceptation (par défaut du début de l'Activité ou de la date d'acceptation si postérieure, jusqu'à la fin de l'Activité), ajustable et historisée par l'administration ; le demandeur ne saisit pas de dates. Enfin, une Personne ne peut avoir deux Inscriptions actives chevauchantes sur la même Activité.

## Considered Options

- Promotion automatique FIFO ou offre de place avec délai d'expiration : écarté — l'administration vérifie l'intérêt réel avant de consommer une place, et le MVP reste simple.
- File d'attente par Activité : écarté — incompatible avec un statut unique pour l'ensemble (une Inscription peut attendre sur plusieurs Activités à la fois).
- Vérifier la capacité des Groupes à l'acceptation : écarté — l'Affectation est un acte distinct et historisé (ADR 0004) ; une Inscription acceptée peut rester temporairement sans Groupe.
- Statut « Terminée » : écarté — la fin se déduit des périodes d'effet.
- Refus pour saturation : écarté — la liste d'attente est le statut prévu pour ce cas.

## Consequences

- La qualité **Élève** naît de l'Acceptation, jamais de la soumission ni de la liste d'attente.
- Un lien Inscription–Activité n'a de période d'effet qu'à compter de l'Acceptation ; l'administration peut antidater ou raccourcir avec trace.
- Un retrait ou une annulation libère une place et notifie l'administration pour la liste d'attente ; les ajustements financiers qui en découlent restent des décisions distinctes (Finances).
