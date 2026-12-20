# Séances, présences et absences : justification dérivée, clôture explicite, signalement

La définition produit laissait ouvertes les règles de clôture des feuilles de présence et de validation des justificatifs d'absence (question 12). Nous avons décidé que les **Séances** d'une Activité récurrente sont générées sur la période depuis une récurrence portée par l'**Enseignement** (ou par l'**Activité** pour les séances sans Groupe), saisies manuellement pour une Activité ponctuelle ; elles ont deux statuts, *Planifiée* et *Annulée*. Le **déplacement** (report) modifie la date ou l'heure d'une Séance *Planifiée* avec historique, sans changer son identité ni ses Constats ; l'**annulation** est motivée, définitive, et une reprogrammation se fait par une nouvelle Séance liée à l'annulée. Un **Constat de présence** vaut présent, absent ou en retard ; il est porté par un **Intervenant** de la Séance (titulaire ou **Remplaçant**) ou par l'administration, avec auteur et date, et toute modification est historisée. « Absence justifiée » n'est **pas** une valeur de Constat : c'est un Constat *absent* couvert par un **Signalement d'absence** accepté ; l'acceptation ne modifie jamais le Constat. La **feuille de présence** est clôturée explicitement par l'Intervenant ou l'administration, jamais automatiquement ; après clôture, seule l'administration corrige, avec motif et trace. Le **Signalement d'absence** est déposé par l'élève ou par un responsable légal détenant l'**Autorisation de rattachement** *signalement* (sixième type canonique), vise une Séance précise (passée ou à venir, non annulée) d'une Inscription acceptée dont la Période d'effet couvre la date, avec motif obligatoire et pièce facultative ; un seul par (Personne, Séance), un refus est définitif, et il est traité par l'administration ou l'Intervenant de la Séance (refus motivé, décision tracée).

## Considered Options

- Faire de « absence justifiée » une quatrième valeur du Constat : écarté — la justification a sa propre vie (dépôt, pièce, acceptation/refus) et ne doit pas être écrasée par une correction du Constat.
- Clôture automatique de la feuille après la Séance ou après un délai : écarté pour le MVP — la saisie peut être tardive ; la clôture reste explicite.
- Blocage d'une Séance en conflit de Disponibilité ou en double affectation : écarté — conflit signalé et non bloquant, outrepassement tracé (déjà au glossaire).
- Rattachement actif suffisant pour signaler une absence, sans autorisation dédiée : écarté — la règle « jamais déduite du lien » s'applique ; on ajoute le type canonique *signalement*.

## Consequences

- L'état « absence justifiée » est toujours calculé à partir du Constat et du Signalement accepté, jamais stocké comme valeur de Constat.
- Le référentiel des Autorisations de rattachement compte six types canoniques : consultation, inscription, adhésion, paiement, récupération, signalement.
