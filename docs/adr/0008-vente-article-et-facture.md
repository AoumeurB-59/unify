# Vente d'article rattachée à l'Inscription, facturée sur la Somme due

Un élève peut acheter un manuel et pas seulement l'emprunter, et cet achat doit apparaître sur la facture de paiement. Nous avons décidé d'introduire la **Vente** : cession définitive d'un ou plusieurs **Articles** à une **Personne**, rattachée à une **Inscription** Acceptée, à un **Tarif de vente** versionné choisi explicitement et figé sur la **Ligne de vente** ; elle génère un **Mouvement de stock** de sortie définitif (distinct du **Prêt**, réversible), est refusée si le stock disponible est insuffisant et n'est enregistrée que par l'administration. La **Ligne de vente** s'ajoute à la **Somme due** unique de l'Inscription, aux côtés des frais d'activité ; Échéancier, Échéances et Imputations restent inchangés. La **Facture** (détail d'une Somme due : frais d'activité, Lignes de vente, Lignes de réduction, Échéances, Paiements, solde) et le **Reçu** (preuve d'un Paiement) sont des **Documents** générés, instantanés immuables. La Ligne de vente reste due si l'Inscription est annulée ou une Activité retirée ; sa remise en cause (réduction, exonération, remboursement) et un retour physique en stock sont des décisions distinctes de l'administration.

## Considered Options

- Somme due distincte « vente » rattachée à la Personne : écarté — l'achat n'apparaîtrait pas sur la facture unique de l'Inscription et multiplierait les documents à agréger.
- Achat en self-service depuis l'espace élève : écarté pour le MVP — l'administration contrôle le stock et la remise des livres ; le modèle n'interdit pas de l'ajouter plus tard.
- Manuel vendu comme tarification d'Activité : écarté — un manuel n'est pas une Activité et cet usage aurait mélangé les frais d'activité et les ventes.
- Prix porté directement par l'Article : écarté — le prix doit être un Tarif versionné, choisi et figé comme tout Tarif.

## Consequences

- La Somme due d'une Inscription se détaille en frais d'activité et Lignes de vente ; le retrait/annulation n'annule automatiquement aucune vente ni aucun paiement.
- Un retour physique d'un manuel vendu est un Mouvement de stock d'entrée décidé par l'administration, sans remboursement automatique.
- « Facture de paiement » recouvre désormais deux Documents distincts : la Facture (ce qui est dû, manuel compris) et le Reçu (un Paiement).
