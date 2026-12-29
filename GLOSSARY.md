# Unify

Vocabulaire du domaine d'une application de gestion d'une association unique : personnes, activités, inscriptions, adhésions, cotisations et paiements. Le français est la langue de référence du produit.

## Personnes et accès

**Personne**:
Identité civile unique (nom, prénom, coordonnées, date de naissance) suivie par l'association. Une **Personne** ne porte aucune qualité unique : elle peut être simultanément adhérente, élève, intervenante ou responsable légal, chaque qualité résultant d'une relation distincte (**Adhésion**, **Inscription**, désignation comme intervenant, **Rattachement**).
_Avoid_: Adhérent (comme entité), Élève (comme entité), Intervenant (comme entité), Parent (comme entité), Fiche personne

**Adhérent**:
Qualité d'une **Personne** détenant une **Adhésion** *Validée* dont la **Période d'adhésion** couvre la date du jour. Ni entité, ni statut stocké.
_Avoid_: Membre (comme entité), Sociétaire

**Élève**:
Qualité d'une **Personne** ayant au moins une **Inscription** acceptée, en cours ou passée. Ni entité, ni statut stocké.
_Avoid_: Étudiant, Apprenant, Élève (comme entité)

**Période d'adhésion**:
Période définie par l'association (ex. campagne annuelle) dans un référentiel de périodes qui ne se chevauchent pas, pour laquelle une **Personne** peut détenir au plus une **Adhésion** ; sa validité suit strictement les dates de la période. Un renouvellement crée une **Adhésion** pour la période suivante, liée à la précédente.
_Avoid_: Saison, Année d'adhésion, Exercice

**Adhésion**:
Relation d'une **Personne** à l'association pour une **Période d'adhésion**, dotée d'un statut unique, dont la **Validation d'adhésion** crée la cotisation ; distincte de toute **Inscription**. Source de la qualité **Adhérent** ; son cycle de vie et son historique ne sont jamais écrasés.
_Avoid_: Abonnement, Inscription à l'association

**Inscription**:
Démarche d'une **Personne** portant sur une ou plusieurs **Activités** (liens à période d'effet, ajouts et retraits historisés), dotée d'un statut unique pour l'ensemble. La capacité s'applique en tout-ou-rien : l'**Inscription** n'est acceptée que si toutes ses **Activités** ont une place.
_Avoid_: Admission, Candidature, Dossier d'inscription, Ligne d'inscription

**Compte utilisateur**:
Accès authentifié rattaché à une **Personne**, créé par invitation de l'administration (aucune auto-inscription), portant un ou plusieurs **Profils**. Une **Personne** peut exister sans **Compte utilisateur**.
_Avoid_: Utilisateur (seul), Login, Compte

**Profil**:
Rôle applicatif attribué à un **Compte utilisateur**, qui détermine ses permissions et son espace par défaut. Un même **Compte utilisateur** peut cumuler plusieurs **Profils** simultanément ; les droits effectifs sont l'union des permissions de chaque **Profil**, chacune bornée à son périmètre. Le nombre de **Profils** n'est pas figé : s'ajoutent aux **Profils intégrés** les **Profils personnalisés** créés par l'Administration. Le **Profil intégré** « Élève / Adhérent » est le profil self-service attribué à toute **Personne** dotée d'un **Compte utilisateur**, quelles que soient ses qualités. Le caractère obligatoire du MFA est porté par le **Profil**.
_Avoid_: Rôle utilisateur, Type de compte, Statut

**Profil intégré**:
**Profil** livré avec l'application : Administrateur, Personnel administratif, Intervenant, Élève / Adhérent et Parent / Responsable légal. Les cinq **Profils intégrés** sont indestructibles et conservent leur code ; « Administrateur » est entièrement immuable, les quatre autres restent modifiables (nom, description, couleur, MFA obligatoire). « Élève / Adhérent » ne peut jamais être retiré d'un **Compte utilisateur**.
_Avoid_: Profil système, Rôle par défaut

**Profil personnalisé**:
**Profil** créé par l'Administration en plus des **Profils intégrés**, doté d'un nom, d'une description facultative et d'une couleur ; ses permissions se règlent dans la même matrice que celles des **Profils intégrés**. Il ne peut être supprimé tant qu'un **Compte utilisateur** le porte.
_Avoid_: Rôle personnalisé, Rôle utilisateur

## Cycle de vie de l'Inscription

**Statut d'inscription**:
État d'une **Inscription** parmi *Brouillon*, *En attente*, *En liste d'attente*, *Acceptée*, *Refusée* et *Annulée*, unique pour l'ensemble de ses **Activités**. *Refusée* et *Annulée* sont terminaux ; l'écoulement des périodes d'effet ne change pas le statut.
_Avoid_: État de dossier, Étape

**Acceptation**:
Décision administrative qui porte une **Inscription** au statut *Acceptée* — toutes ses **Activités** ayant une place — et fixe la **Période d'effet** de chaque lien. C'est elle qui donne à la **Personne** la qualité d'**Élève**.
_Avoid_: Validation (seul), Admission

**Liste d'attente**:
Statut d'une **Inscription** jugée recevable mais sans place sur au moins une de ses **Activités** ; elle ne réserve aucune place et l'administration choisit explicitement les promotions dans une file unique ordonnée par date d'entrée.
_Avoid_: File d'attente (seul), Priorité automatique

**Retrait d'activité**:
Action de l'administration qui retire une **Activité** d'une **Inscription** non terminale, avec date et motif ; l'**Inscription** se poursuit sur ses **Activités** restantes et devient *Annulée* si aucune ne subsiste.
_Avoid_: Désinscription partielle, Suppression d'activité

**Refus**:
Décision administrative motivée et définitive qui porte une **Inscription** *En attente* ou *En liste d'attente* au statut *Refusée*. Distinct de l'**Annulation**.
_Avoid_: Rejet, Annulation

**Annulation**:
Retrait définitif d'une **Inscription** par le demandeur ou l'administration, qui la porte au statut *Annulée* et clôt ses liens ; elle ne modifie par elle-même ni la **Somme due**, ni les **Échéances**, ni les **Paiements**.
_Avoid_: Désinscription, Résiliation, Suppression

**Période d'effet**:
Intervalle pendant lequel un lien **Inscription**–**Activité** produit ses effets ; fixée à l'**Acceptation** — par défaut du début de l'**Activité** (ou de la date d'acceptation si elle est postérieure) à la fin de l'**Activité** — puis ajustable par l'administration avec historique.
_Avoid_: Période d'inscription, Dates de cours

## Cycle de vie de l'Adhésion

**Statut d'adhésion**:
État d'une **Adhésion** parmi *En attente*, *Validée*, *Refusée*, *Suspendue* et *Clôturée* ; *Refusée* et *Clôturée* sont terminaux, la levée d'une *Suspension* ramène à *Validée*, et la fin de la **Période d'adhésion** ne change pas le statut.
_Avoid_: Statut adhérent, État d'adhésion

**Validation d'adhésion**:
Décision administrative qui porte une **Adhésion** *En attente* au statut *Validée*, fixe le **Tarif** de cotisation applicable et crée la **Somme due** correspondante ; elle est indépendante du paiement.
_Avoid_: Acceptation d'adhésion, Encaissement

**Refus d'adhésion**:
Décision administrative motivée et définitive qui porte une **Adhésion** *En attente* au statut *Refusée* ; un refus vaut pour toute la **Période d'adhésion**.
_Avoid_: Rejet, Annulation

**Suspension**:
Décision administrative motivée et temporaire qui prive une **Adhésion** *Validée* de la qualité d'**Adhérent** ; sa levée la ramène à *Validée* si la **Période d'adhésion** court encore, sans effet automatique sur la **Somme due**.
_Avoid_: Gel, Mise en pause

**Clôture**:
Fin anticipée définitive et motivée d'une **Adhésion** décidée par l'administration (statut *Clôturée*) ; elle ne modifie pas d'elle-même la **Somme due** ni les **Paiements**.
_Avoid_: Résiliation, Radiation, Fin d'adhésion

**Renouvellement**:
Nouvelle **Adhésion** d'une **Personne** pour la **Période d'adhésion** suivante, liée à son **Adhésion** précédente ; jamais automatique, il suppose une nouvelle validation, le choix d'un **Tarif** et une nouvelle **Somme due** de cotisation.
_Avoid_: Reconduction, Réabonnement, Prélèvement automatique

## Familles

**Famille**:
Dossier nommé créé et tenu par l'administration, regroupant des **Personnes** membres (élèves, responsables légaux ou simples membres du dossier) dont l'appartenance, explicite et historisée, n'est pas exclusive : une **Personne** peut relever de plusieurs **Familles**. Elle ne confère ni qualité ni droit et ne porte pas de coordonnées propres ; elle sert de cible aux **Contacts**, **Documents**, **Campagnes** et à la **Visibilité**.
_Avoid_: Foyer, Compte famille

**Rattachement**:
Relation directe entre une **Personne** en position d'élève (sans prérequis d'**Inscription**) et une **Personne** **Responsable légal**, indépendante de la **Famille**, typée par un lien configurable (père, mère, tuteur, autre), avec période et historique versionné ; elle porte les **Autorisations de rattachement** propres à ce responsable. Seule l'administration le crée, le modifie ou le clôture ; il ne s'éteint pas automatiquement à la majorité de l'élève : l'administration est alertée aux 18 ans et décide de clôturer ou de maintenir (tutelle).
_Avoid_: Lien familial, Tutelle (seul)

**Responsable légal**:
Qualité d'une **Personne** liée à un élève par un **Rattachement** actif, dont le type de lien est configurable (père, mère, tuteur, autre). Un élève peut avoir plusieurs responsables légaux et une **Personne** peut l'être de plusieurs élèves.
_Avoid_: Parent (pour la qualité), Tuteur (seul), Garant

**Autorisation de rattachement**:
Permission explicite accordée par l'administration sur un **Rattachement**, parmi les types canoniques **consultation**, **inscription**, **adhésion**, **paiement**, **récupération** et **signalement**, avec sa propre période et un historique versionné (auteur, date, motif). Aucune n'est implicite ni déduite du type de lien, aucune n'est accordée par défaut ; elle est vérifiée côté serveur à chaque opération. Le référentiel ne règle que libellés, descriptions et activation des types.
_Avoid_: Autorisation parentale (réservée aux accords ponctuels), Droit familial, Permission implicite

**Modalité de garde**:
Attribut informatif facultatif porté par un **Rattachement** (référentiel configurable : exclusive, alternée, autre) décrivant la situation de garde ; sans effet de contrôle — la séparation et la garde alternée se représentent par plusieurs **Rattachements** actifs avec leurs propres **Autorisations de rattachement**.
_Avoid_: Garde (seul), Droit de visite

**Contact**:
Relation entre une **Personne** et un élève ou une **Famille**, portant un rôle configurable (principal, urgence), un ordre de priorité et une période. Sans droits d'accès à l'application (seul un **Rattachement** en confère).
_Avoid_: Coordonnées libres, Contact texte

**Fratrie**:
Élèves partageant une même **Famille** ou au moins un **Responsable légal** actif ; notion dérivée, sans entité propre.
_Avoid_: Groupe fratrie

## Consentements, RGPD et autorisations ponctuelles

**Finalité de traitement**:
Référentiel configurable des finalités RGPD (ex. droit à l'image, communications, suivi pédagogique) auxquelles un **Consentement** rattache une **Personne** ; chaque finalité porte ses textes de consentement versionnés et datés (contenu intégral conservé).
_Avoid_: Usage, But (seul)

**Consentement**:
Accord RGPD d'une **Personne** majeure, ou de son **responsable légal** pour un mineur, rattaché à une **Finalité de traitement** et à une version datée du texte consenti (contenu conservé), avec preuve (date, canal — espace authentifié ou saisie par l'administration —, auteur), pièce ou expiration facultative, et historique de retrait **à effet prospectif** jamais destructif. Un texte modifié (nouvelle version) exige un nouveau **Consentement** ; les états *accordé*, *retiré*, *expiré* sont dérivés, jamais stockés.
_Avoid_: Autorisation, Accord (seul), Case à cocher

**Traitement**:
Entrée du registre des traitements : **Finalités de traitement**, catégories de données, base légale, destinataires, durée de conservation ou règle de calcul et date de prochaine revue ; versionnée et auditée, elle déclenche alerte et **Tâche** de revue à échéance, bloque la purge des **Documents** tant que la durée de conservation court, et ne provoque jamais de suppression ou d'anonymisation automatique.
_Avoid_: Fiche de traitement, Registre (pour l'entrée)

**Demande de droits**:
Demande d'une **Personne** (accès, rectification, portabilité, effacement), déposée par elle, par son **responsable légal** pour un mineur ou saisie par l'administration, suivie dans un workflow daté (*reçue*, *en cours*, *décidée*) avec échéance calculée sur un délai configurable, alertes et **Tâche** avant terme, et décision motivée notifiée ; l'issue d'une demande d'effacement est explicitement *suppression*, *anonymisation* ou *refus/conservation* pour obligation légale, appliquée par une **Personne** habilitée et toujours tracée, jamais automatique — aucune demande n'est clôturée sans décision motivée.
_Avoid_: Requête RGPD, Droit à l'oubli (seul)

**Anonymisation**:
Issue explicite et tracée d'une **Demande de droits** remplaçant de façon irréversible les données identifiantes du périmètre visé (aucune réidentification possible) tout en conservant les données statistiques ou comptables nécessaires. Distincte de la **suppression**, qui efface les données identifiantes sauf celles couvertes par une obligation légale de conservation ; aucune des deux n'est jamais automatique.
_Avoid_: Pseudonymisation, Effacement (seul)

**Autorisation parentale**:
Accord ponctuel d'un responsable légal (**Rattachement** actif) pour un élève et une **Activité** ou un **Événement** précis (sortie, activité, déplacement), avec date ou expiration (état *accordée*, *refusée*, *expirée* dérivé, alerte avant échéance) et justificatif éventuel (**Document**), déposé depuis l'espace du responsable ou saisi par l'administration, consultable par l'administration et les Intervenants concernés. Distincte d'une **Autorisation de rattachement** et d'un **Consentement**.
_Avoid_: Autorisation (seul), Permission

## Présences et absences

**Constat de présence**:
Observation portée par un **Intervenant** de la **Séance** (titulaire ou **Remplaçant**) ou par l'administration sur la participation d'une **Personne** attendue de cette **Séance** (ou d'un participant exceptionnel ajouté par l'administration) à l'**Activité** : présent, absent ou en retard, avec auteur et date ; toute modification est historisée. « Absence justifiée » n'est pas une valeur de **Constat** : c'est un **Constat** *absent* couvert par un **Signalement d'absence** accepté.
_Avoid_: Pointage, Appel, Absence justifiée (comme valeur)

**Feuille de présence**:
Ensemble des **Constats de présence** d'une **Séance**, clôturée explicitement par l'**Intervenant** ou l'administration, jamais automatiquement. Après clôture, l'**Intervenant** ne modifie plus ses **Constats** ; seule l'administration corrige, avec motif et trace. Une **Séance** annulée n'a pas de feuille de présence.
_Avoid_: Appel (seul), Registre de présence, Liste d'appel

**Signalement d'absence**:
Démarche déposée par l'élève ou par un responsable légal détenant l'**Autorisation de rattachement** *signalement*, visant une **Séance** précise (passée ou à venir, non annulée) d'une **Inscription** acceptée dont la **Période d'effet** couvre la date : motif obligatoire, pièce justificative facultative. Un seul par (Personne, Séance), refus définitif ; traité par l'administration ou l'**Intervenant** de la **Séance** (*accepté* / *refusé* motivé, tracé). La justification est portée par le **Signalement** accepté et jamais écrite dans le **Constat** : un **Constat** *absent* couvert devient « absence justifiée » ; un **Constat** *présent* ou *en retard* n'est pas modifié.
_Avoid_: Justificatif (seul), Excuse, Déclaration d'absence

## Activités et événements

**Activité**:
Offre organisée par l'association — cours régulier, accompagnement scolaire, atelier, stage, formation ou événement — caractérisée par un **Type d'activité** et une forme de déroulement : récurrente (période et séances récurrentes) ou ponctuelle (une ou plusieurs dates). Elle se rattache facultativement à une **Matière** et porte au plus un **Niveau**.
_Avoid_: Cours (comme entité distincte), Offre, Prestation, Session

**Matière**:
Référentiel configurable et sans comportement propre (ex. Langue arabe, Accompagnement scolaire) auquel une **Activité** peut se rattacher ; il regroupe les **Activités** d'une même matière et sert de référence aux **Articles** d'inventaire.
_Avoid_: Discipline, Sujet

**Niveau**:
Référentiel ordonné et configurable de niveaux de cours (ex. Niveau 1, Niveau 2) ; chaque **Activité** en porte au plus un. À ne pas confondre avec le **Niveau d'acquisition** pédagogique.
_Avoid_: Niveau pédagogique (seul), Niveau scolaire, Palier

**Type d'activité**:
Référentiel configurable fournissant les comportements par défaut d'une **Activité** — forme de déroulement, modules activables (présences, pédagogie, examens, QR code, liste d'attente, tarification) — que chaque **Activité** peut surcharger individuellement.
_Avoid_: Catégorie d'activité, Nature d'activité

**Événement**:
**Activité** de type événement, dotée des options événementielles (visibilité, invités externes, invitations). Le « module événementiel » désigne le périmètre fonctionnel et l'interface dédiés, pas un modèle distinct.
_Avoid_: Événement associatif (comme entité séparée)

**Séance**:
Occurrence datée d'une **Activité**, de statut *Planifiée* ou *Annulée*, générée sur la période à partir d'une récurrence portée par l'**Enseignement** (ou par l'**Activité** pour les séances sans **Groupe**) ou saisie manuellement pour une **Activité** ponctuelle ; elle peut cibler optionnellement un ou plusieurs **Groupes** reliés à cette **Activité** par un **Enseignement**. Les participants attendus sont les **Inscriptions** affectées aux **Groupes** ciblés, ou toutes les **Inscriptions** acceptées de l'**Activité** si aucun **Groupe** n'est ciblé.
_Avoid_: Cours, Session, Créneau

**Déplacement de séance**:
Modification de la date ou de l'heure d'une **Séance** *Planifiée*, historisée (avant/après, auteur, date, motif facultatif), sans changer son identité ni ses **Constats de présence**.
_Avoid_: Report (seul), Modification d'horaire

**Annulation de séance**:
Passage définitif d'une **Séance** *Planifiée* au statut *Annulée*, motivé et tracé ; elle n'attend plus aucun **Constat de présence**. Sa reprogrammation se fait par une nouvelle **Séance** liée à l'annulée.
_Avoid_: Suppression, Report

**Groupe**:
Classe d'élèves : entité autonome dotée d'un nom, d'une période de validité, d'une capacité et d'une hiérarchie facultative de sous-groupes (les groupes temporaires et regroupements ponctuels étant des **Groupes** à période courte). Elle est reliée à une ou plusieurs **Activités** par des **Enseignements** ; son effectif est l'ensemble des **Personnes** distinctes ayant au moins une **Affectation** active dans ce **Groupe**, toutes **Activités** confondues.
_Avoid_: Classe (comme entité distincte), Groupe transverse

**Enseignement**:
Couple **Groupe** × **Activité** sur une période de validité ; porte les **Intervenants** propres au couple. Une **Activité** peut être enseignée à plusieurs **Groupes** (un **Enseignement** par **Groupe**) et un **Groupe** suit plusieurs **Activités**.
_Avoid_: Cours (pour le couple), Session

**Intervenant**:
Qualité d'une **Personne** bénévole qui anime une **Activité** ou un **Enseignement**.
_Avoid_: Enseignant, Formateur, Animateur

**Responsable**:
Rôle facultatif porté par au plus un **Intervenant** d'une **Activité** ou d'un **Enseignement** (l'« intervenant principal »).
_Avoid_: Intervenant principal, Référent

**Remplaçant**:
**Intervenant** désigné ponctuellement sur une **Séance**, sans modifier les **Intervenants** de l'**Activité** ni de l'**Enseignement**.
_Avoid_: Suppléant, Intérimaire

**Disponibilité**:
Créneaux déclarés par un **Intervenant** (récurrence hebdomadaire + exceptions datées) servant au calendrier à signaler, sans la bloquer, toute **Séance** en conflit avec son indisponibilité ou sa double affectation. Un conflit signalé peut être outrepassé par l'administration, avec trace de l'outrepassement.
_Avoid_: Disponibilité implicite, Contrainte horaire

**Affectation**:
Relation entre le couple (**Inscription**, **Activité**) et un **Groupe** pour une période donnée, historisée ; valide seulement si un **Enseignement** relie ce **Groupe** à cette **Activité**. Une même **Inscription** peut affecter chacune de ses **Activités** à un **Groupe** différent.
_Avoid_: Placement, Mise en groupe, Assignation

## Événements

**Invité externe**:
**Personne** sans **Compte utilisateur** titulaire de sa propre **Inscription** à un **Événement** dont l'option « invités externes autorisés » est activée (désactivée par défaut), créée par l'administration ou par un membre authentifié ; la **Personne** existante est réutilisée, jamais dupliquée. Il n'a aucun accès à l'application et ses **Notifications** passent par le contact fourni.
_Avoid_: Invité (seul), Visiteur, Participant externe

**Visibilité**:
Mode unique choisi par **Événement** déterminant qui peut voir l'événement et s'y inscrire : tous les **Comptes utilisateur** authentifiés, **Adhérents** à jour, périmètre ciblé (union de Groupes, Activités ou Familles) ou invitations nominatives. Visible = inscriptible ; vérifiée côté serveur à l'affichage et à chaque tentative d'**Inscription** ; un événement « ouvert » reste réservé aux comptes authentifiés, jamais public. Les **Activités** ordinaires restent visibles de tout **Compte utilisateur** authentifié.
_Avoid_: Événement public, Ouvert au public

**Invitation**:
Objet émis par l'administration, ciblant une **Personne** (ou un **Invité externe**) pour un **Événement**, portant un état (*envoyée, acceptée, déclinée*) ; la réponse vient de la **Personne** depuis son **Compte** ou est enregistrée par l'administration pour un invité externe. Son acceptation ne crée jamais l'**Inscription** ni ne la remplace : elle pré-remplit la demande, que la **Personne** confirme en un clic. Dans le mode de **Visibilité** « invitations nominatives », elle ouvre la visibilité ; dans les autres modes, elle ne l'élargit pas.
_Avoid_: RSVP, Invitation personnalisée

## Pédagogie et évaluations

**Dossier pédagogique**:
Suivi individuel d'un couple (**Inscription**, **Activité**) — un élève pour une matière —, activé par le module pédagogie du **Type d'activité** (surchargeable par l'**Activité**). Il existe pour toute **Inscription** acceptée sur une **Activité** à module actif, sans acte de création séparé, et reste conservé après annulation de l'**Inscription** ; désactiver le module bloque la saisie sans rien supprimer.
_Avoid_: Dossier élève global, Carnet de notes

**Compétence**:
Item d'un référentiel configurable (par **Type d'activité** ou **Activité**) évalué sur l'échelle des **Niveaux d'acquisition** en vigueur de l'**Activité**. Référentiel et échelle sont versionnés : modifier une **Compétence** ou l'échelle ne réécrit jamais les **Résultats** ni les **Objectifs** passés.
_Avoid_: Objectif (pour l'item évalué), Critère d'évaluation

**Niveau d'acquisition**:
Degré d'acquisition d'une **Compétence** sur une échelle ordonnée configurable définie par le **Type d'activité** et surchargeable par l'**Activité** (ex. à améliorer < en cours < acquis).
_Avoid_: Niveau (seul), Note, Statut

**Objectif**:
**Niveau d'acquisition** attendu, défini explicitement par l'Intervenant ou l'administration pour une **Compétence**, un **Dossier pédagogique** et une période ; les statuts *acquis / en cours / à améliorer* résultent de la comparaison entre niveau atteint et niveau attendu, jamais saisis. Sans **Objectif**, pas de statut de comparaison ; le niveau atteint résulte de la règle d'agrégation explicite du **Barème** ou de l'**Activité**.
_Avoid_: Compétence (pour la cible), But pédagogique

**Évaluation**:
Épreuve ou observation rattachée à une **Activité** (et éventuellement à une **Séance**), de type configurable (écrite, orale, pratique), avec un **Barème** configurable. Elle concerne les élèves à **Dossier pédagogique** de l'**Activité**, ou ceux des **Groupes** ciblés si elle est rattachée à une **Séance**. Un **Examen** est une **Évaluation** dotée des options de planification (date, convocation, rattrapage).
_Avoid_: Contrôle, Examen (comme entité séparée), Test

**Barème**:
Référentiel configurable de notation d'une **Évaluation** : il détermine le ou les modes de notation (note chiffrée avec barre, grille de **Compétences**, appréciation libre, combinables), les pondérations des **Évaluations** et la règle d'agrégation des **Niveaux d'acquisition** (dernier niveau, plus fréquent, moyen…). Sans règle explicite configurée, aucune moyenne ni aucun total n'est calculé ni affiché ; les règles de calcul sont versionnées, jamais enfouies dans le code.
_Avoid_: Grille (seule), Règle de calcul cachée

**Résultat**:
Issue d'une **Évaluation** pour un élève (couple **Inscription**, **Activité**) : note, **Niveaux d'acquisition**, appréciation ; saisi élève par élève par l'Intervenant concerné ou l'administration, avec auteur et date, toute modification étant historisée. Un **Résultat** peut être *absent* (aucune note, motif éventuel), état distinct du **Constat de présence**.
_Avoid_: Note (seul), Score

**Évaluation de rattrapage**:
**Évaluation** liée à une **Évaluation** d'origine, créée par l'administration ou l'Intervenant pour les élèves concernés (absents à l'épreuve, **Résultat** sous le seuil fixé, ou désignés — décision tracée), avec sa propre date, son propre **Barème** et ses propres **Résultats**. La règle du résultat retenu (*dernier résultat*, *meilleur résultat*) est explicite et portée par l'**Activité** ou le **Barème** ; le **Résultat** d'origine n'est jamais écrasé, le résultat retenu est dérivé.
_Avoid_: Rattrapage (seul), Deuxième session

**Bilan périodique**:
Synthèse d'un **Dossier pédagogique** sur une période (période définie par l'**Activité** ou son **Type d'activité**, ex. trimestre), générée à la demande de l'Intervenant ou de l'administration ou à la clôture, puis historisée et figée ; elle agrège **Résultats**, **Niveaux d'acquisition**, comparaison aux **Objectifs** (*acquis / en cours / à améliorer*) et appréciation.
_Avoid_: Bulletin, Relevé

**Bulletin**:
Document PDF généré depuis un **Bilan périodique** figé (instantané versionné) ; jamais recalculé après diffusion — une correction crée un nouveau **Bilan** et un nouveau **Bulletin** versionnés, l'ancien demeurant dans l'historique. Il est soit *brouillon* (visible de l'administration et des Intervenants seulement), soit *publié* (daté, Notification essentielle) ; seuls les **Bulletins** publiés sont consultables par l'élève et par les responsables légaux disposant de l'**Autorisation de rattachement** *consultation*.
_Avoid_: Bilan, PDF de notes

## Documents

**Document**:
Fichier rattaché à une seule entité porteuse par un lien typé obligatoire (Personne, Famille, Adhésion, Inscription, Activité, Événement…), doté d'une **Catégorie** configurable, d'une **Visibilité** à trois niveaux (*Administration*, *Équipe* — administration et Intervenants en lien avec l'entité porteuse —, *Famille* — administration, Intervenants concernés, la Personne et ses responsables légaux détenant l'**Autorisation de rattachement** *consultation*) proposée par défaut par la Catégorie et surchargeable par l'administration avec trace. Son état est *Actif*, *Archivé* ou *Corbeille* ; la purge physique n'a lieu que sur décision explicite et tracée de l'administration, jamais automatiquement. Il peut porter une date d'expiration facultative dont l'état (*valide*, *expirant*, *expiré*) est dérivé : alertes avant échéance à délais configurables par Catégorie, aucun effacement ni blocage. Un PDF généré (reçu, attestation, bulletin, facture) est un **Document** comme un autre.
_Avoid_: Pièce jointe (pour le document métier), Fichier (seul)

**Modèle de document**:
Référentiel configurable par **Catégorie**, versionné (toute modification crée une version, jamais d'écrasement), portant par langue (français, arabe RTL) les polices et la mise en page, à partir duquel sont générés les **Documents**. À la génération, la langue est choisie — par défaut la langue préférée de la **Personne** destinataire, sinon le français ; le **Document** généré est un instantané immuable (version datée, référence au modèle et à sa version, langue et données figées), jamais régénéré silencieusement : une correction crée une nouvelle version.
_Avoid_: Template, Gabarit

**Version de document**:
État daté d'un **Document** (auteur, date, motif) ; un remplacement de fichier ou une régénération ou correction explicite d'un document généré crée une nouvelle version, la version courante étant la dernière, sans jamais écraser les précédentes. Une expiration déclenche des alertes avant échéance, jamais une suppression automatique.
_Avoid_: Révision, Mise à jour (seule)

**Facture**:
**Document** généré, instantané immuable, qui détaille une **Somme due** : frais d'activité, **Lignes de vente**, **Lignes de réduction**, **Échéances**, **Paiements** imputés et solde.
_Avoid_: Note, Décompte (seul), Reçu (seul)

**Reçu**:
**Document** généré, instantané immuable, qui atteste d'un **Paiement** : montant, moyen, date et **Imputations**.
_Avoid_: Facture (seul), Justificatif de paiement (seul)

## Communication et notifications

**Notification**:
Message transactionnel déclenché par un événement métier (confirmation d'inscription, rappel de séance, absence, échéance de paiement, changement/annulation), produit une seule fois par événement source et adressé à une **Personne**.
_Avoid_: Alerte (seul), Message système

**Notification essentielle**:
**Notification** liée à la relation (confirmation, refus ou évolution d'inscription, changement ou annulation de séance, convocation, échéance de paiement, absence, décision sur un signalement) envoyée à la **Personne** concernée et à ses responsables légaux détenant l'**Autorisation de rattachement** *consultation* (ou à ces derniers seuls pour un élève sans **Compte utilisateur**), qui ne peut jamais être bloquée par une **Préférence de notification** ou un refus de **Consentement**, sauf impossibilité légale ou décision d'administration sur le canal ; la notification in-app en est le canal de dernier recours.
_Avoid_: Notification obligatoire, Message marketing

**Préférence de notification**:
Choix d'une **Personne** par canal (e-mail, SMS, push, notification in-app) pour les messages non essentiels ; elle ne bloque jamais une **Notification essentielle**. Distincte du **Consentement** par **Finalité de traitement**, requis en plus pour une **Campagne**.
_Avoid_: Opt-in, Abonnement, Consentement

**Campagne**:
Annonce ciblée et programmée vers un segment combinable (Profil, Activité, Groupe, Intervenant, Famille, élève, Adhérents à jour…), rattachée à une **Finalité de traitement**, à un ou plusieurs canaux et à des **Modèles de notification** ; elle est *brouillon*, *programmée*, *en cours*, *terminée* ou *annulée* (avant le début de l'envoi seulement). Au moment de l'envoi, les destinataires sont résolus côté serveur selon permissions, **Préférences de notification** et **Consentements**, et elle fige un instantané des destinataires retenus et exclus (avec motif).
_Avoid_: Annonce (seule), Newsletter, Communication de masse

**Envoi**:
Occurrence de livraison d'une **Notification** ou d'une **Campagne** vers une **Personne** sur un canal (e-mail, SMS, push, notification in-app), portant statut (*en attente*, *envoyé*, *échoué*, *annulé*), historique des tentatives, erreurs de livraison et, lorsque le canal le fournit, indicateurs d'ouverture ou de consultation — agrégés par **Campagne** sans usage décisionnel. Un **Envoi** fige la version du **Modèle de notification** et la langue utilisées ; reprise bornée en cas d'échec, jamais de doublon d'un envoi réussi.
_Avoid_: Message (seul), Dispatch

**Modèle de notification**:
Contenu localisé français/arabe, **versionné par canal**, à variables typées issues d'un catalogue contrôlé, utilisé pour composer une **Notification** ou une **Campagne** ; chaque **Envoi** fige la version et la langue choisies (par défaut la langue préférée de la **Personne** destinataire, sinon le français), et aucun texte métier n'est jamais concaténé en dur dans le code.
_Avoid_: Template, Gabarit

## Tâches, inventaire et IA

**Tâche**:
Objet opérationnel assigné à une **Personne** habilitée (administrateur, personnel, bénévole) — titre, description, priorité configurable, catégorie configurable, échéance facultative, **Statut de tâche**, récurrence, commentaires en ajout seul, pièces jointes qui sont des **Documents** rattachés à la **Tâche** — pouvant référencer **au plus un objet métier** par lien typé et être générée automatiquement par une règle événementielle de catalogue fermé (source tracée, une seule **Tâche** active par couple règle × objet source, sans doublon). Outil strictement opérationnel : ni dépendances complexes entre tâches, ni gestion de projet.
_Avoid_: Ticket, Projet, Activité (pour une tâche)

**Statut de tâche**:
Statut configurable du référentiel portant une catégorie canonique (*À faire*, *En cours*, *Terminée*, *Annulée*) qui seule porte le comportement ; *Terminée* et *Annulée* sont terminaux. Chaque changement de statut est historisé.
_Avoid_: État, Étape

**Tâche récurrente**:
Modèle de **Tâche** (titre, description, assigné, priorité, catégorie, périodicité, date de fin facultative) générant des occurrences ordinaires et indépendantes à chaque échéance tant qu'il est actif ; désactiver le modèle arrête la génération ; aucun lien de dépendance entre occurrences.
_Avoid_: Tâche périodique, Routine, Rappel récurrent

**Circuit de validation**:
Suite ordonnée d'étapes de validation portée par une **Tâche**, chaque étape désignant la **Personne** habilitée attendue et recevant une décision *approuvée* ou *refusée* motivée (motif obligatoire au refus) et tracée (auteur, date) ; les étapes se traitent dans l'ordre et un refus arrête le circuit. L'issue est *en attente*, *validée* ou *refusée* ; une **Tâche** dont le circuit est en attente ou refusé ne peut être *Terminée* (elle peut être *Annulée*). Après un refus, après correction, un nouveau circuit peut être relancé, l'ancien demeurant dans l'historique ; pas de boucles ni de conditions — ce n'est pas un moteur de workflow générique.
_Avoid_: Workflow, BPM, Processus configurable

**Article**:
Élément d'inventaire (catégorie configurable — consommable ou matériel durable —, unité, quantité, état, seuil d'alerte de stock bas). Un **Article** peut porter des liens facultatifs vers une **Matière** et un **Niveau** (ex. un manuel de Langue arabe Niveau 2) ; sa quantité en stock est la somme de ses **Mouvements de stock**.
_Avoid_: Produit, Fourniture (seul), Matériel (seul), Livre (seul)

**Mouvement de stock**:
Écriture historisée (entrée, sortie, ajustement motivé) qui modifie le stock d'un **Article** ; la quantité est toujours la somme des mouvements, jamais un compteur modifié directement.
_Avoid_: Écriture de stock, Ajustement (seul)

**Prêt**:
Sortie d'un **Article** au profit d'une **Personne**, d'une **Activité** ou d'un **Groupe**, avec date de retour attendue facultative (absente = affectation durable) ; le retour clôt le prêt et génère le **Mouvement de stock** inverse. C'est par lui que se trace l'usage d'un livre par une **Activité** ou un **Groupe** ; à la différence de la **Vente**, la sortie est réversible.
_Avoid_: Affectation (réservé aux Groupes), Attribution, Emprunt

## Ventes d'articles

**Vente**:
Cession définitive d'un ou plusieurs **Articles** (quantité) à une **Personne**, rattachée à une **Inscription** Acceptée et à un **Tarif de vente** choisi explicitement ; elle génère un **Mouvement de stock** de sortie définitif et une **Ligne de vente** sur la **Somme due** de l'**Inscription**. Elle est refusée si le stock disponible est insuffisant et n'est enregistrée que par l'administration.
_Avoid_: Achat (pour l'opération de l'association), Commande, Distribution

**Tarif de vente**:
**Tarif** versionné rattaché à un **Article** (montant et période de validité) servant à calculer le montant d'une **Vente** ; il est choisi explicitement et figé sur la **Ligne de vente**.
_Avoid_: Prix (seul), Tarif d'activité

**Ligne de vente**:
Ligne de la **Somme due** d'une **Inscription** détaillant un **Article** vendu : quantité, **Tarif de vente** retenu (référence et version) et montant. Une **Inscription** gratuite (sans **Somme due**) en acquiert une à sa première **Ligne de vente**. Elle reste due si l'**Inscription** est annulée ou si une **Activité** est retirée, sa remise en cause étant une décision distincte.
_Avoid_: Ligne d'achat, Ligne de facture

**Proposition IA**:
Production d'une IA (requête tracée, contexte autorisé, fournisseur/modèle/version, coût, contenu proposé) portant un statut (*proposée, validée, rejetée, appliquée*). L'IA n'écrit jamais directement dans le domaine : seule la validation d'une **Personne** habilitée l'applique, avec trace auteur/date.
_Avoid_: Réponse IA (seule), Suggestion automatique

**Fournisseur IA**:
Référentiel versionné de fournisseurs et modèles (commerciaux ou hébergés localement) derrière une couche d'abstraction ; le routage ne choisit que des fournisseurs autorisés pour la classification des données, et chaque requête est tracée (finalité, modèle, coût, quotas). Aucun module métier ne référence un fournisseur en propre.
_Avoid_: Modèle (seul), Provider

## Imports, recherche, configuration et audit

**Import**:
Opération persistée et historisée d'intégration de données (fichier CSV/Excel/JSON, **Modèle d'import**, aperçu et validation préalables, détection des doublons par clé configurable, rapport d'erreurs ligne à ligne, exécution asynchrone, résultat, annulation/correction si possible). Aucune écriture en masse hors d'un **Import** tracé, qui est reprenable sans doublon.
_Avoid_: Script d'import, Chargement

**Modèle d'import**:
Correspondance réutilisable, validée et versionnée, des colonnes d'un fichier vers les champs d'un référentiel ou module cible.
_Avoid_: Mapping, Gabarit d'import

**Export**:
Opération journalisée (demandeur, filtres, format, date) restituant uniquement les données du périmètre et des permissions du demandeur, vérifiés côté serveur, et produisant un fichier PDF, Excel, CSV ou JSON. Les rapports périodiques envoyés reposent sur le même mécanisme.
_Avoid_: Extraction, Dump

**Favori de recherche**:
Ensemble nommé de critères de recherche appartenant à son auteur, partageable sans transférer de droits ; son exécution réapplique toujours les permissions de celui qui le lance.
_Avoid_: Recherche sauvegardée, Vue

**Configuration**:
Référentiels et paramètres métier (types, statuts, catégories, champs personnalisés, formulaires, modèles, règles paramétrables) : chaque définition suit *brouillon* → *activée* (après validation explicite par une **Personne** habilitée, permission dédiée) → *désactivée* ou *archivée* ; modifier une définition activée crée une nouvelle version en brouillon sans effet avant activation. Toute version est conservée et auditée (auteur, date, avant/après) ; elle ne peut jamais contourner les invariants du domaine ni les contrôles de sécurité, garantis par le code.
_Avoid_: Paramétrage libre, Réglages

**Écriture d'audit**:
Trace en ajout seul d'une action sensible (qui, quand, quoi, avant/après pour les champs sensibles, acteur, corrélation), protégée contre l'altération et jamais modifiable ni supprimable par un utilisateur, même administrateur.
_Avoid_: Log (seul), Historique (seul), Journal applicatif

**Champ personnalisé**:
Attribut descriptif ajouté à une entité d'une liste fermée (**Personne**, **Adhésion**, **Inscription**, **Activité**, **Famille**), de type texte court ou long, nombre, date, booléen ou liste de valeurs (choix unique ou multiple), avec contraintes de saisie (obligatoire — sans blocage rétroactif des données existantes —, valeur par défaut, bornes, valeurs autorisées) et visibilité par profil/permission vérifiée côté serveur. Doté d'une clé technique stable, versionné et migré avec le modèle de données, il se désactive ou s'archive sans perte s'il porte des valeurs ; il ne remplace jamais un champ cœur du domaine, ne porte d'invariant métier ni de contrôle de sécurité, et aucune règle métier du code n'en dépend. Les « champs adhérent, élève, intervenant » sont des champs **Personne**.
_Avoid_: Champ libre, Attribut dynamique

**Référentiel**:
Ensemble configurable de valeurs ou de définitions (types, statuts, catégories, priorités, motifs, listes de valeurs…) dont chaque élément porte une clé technique stable et un libellé renommable ; un élément utilisé par des données ne se supprime jamais, il se désactive (masqué des choix futurs, conservé pour l'affichage et l'historique). Toute modification est versionnée et auditée ; aucune règle paramétrable ne peut assouplir un invariant garanti par le code (unicité, capacité, sécurité, permissions).
_Avoid_: Liste (seule), Nomenclature, Dictionnaire

**Formulaire**:
Composition des champs affichés pour une entité : champs cœur figés + **Champs personnalisés** activés, dont l'administration règle l'ordre, les groupes, les libellés d'aide et la visibilité des champs personnalisés. Elle ne retire jamais un champ cœur obligatoire, ne le rend jamais facultatif, ne contourne aucune validation serveur et ne comporte pas de logique conditionnelle ni de validation personnalisée.
_Avoid_: Écran de saisie, Gabarit de formulaire, Form builder

## Finances

**Tarif**:
Référentiel versionné (libellé, montant et période de validité) servant à calculer une **Somme due** : type de cotisation (standard, réduite, famille, solidaire), tarification d'une **Inscription** — un seul **Tarif** pour le package que forment ses **Activités** (standard, réduit, famille, solidaire…), sans rattachement à une **Activité** ni mode de calcul — ou **Tarif de vente** d'un **Article**. Une **Somme due** ne se confond jamais avec le **Tarif** qui l'a calculée. Le choix du **Tarif** applicable est explicite et justifié, figé sur la **Somme due** ; aucune règle automatique de calcul n'est codée en dur. Choisir aucun **Tarif** à l'**Acceptation** d'une **Inscription** la rend gratuite.
_Avoid_: Prix, Grille tarifaire, Définition tarifaire

**Somme due**:
Montant qu'une **Personne** doit à l'association, rattaché à une **Adhésion** (cotisation) ou à une **Inscription** (frais d'inscription : un unique **Tarif** pour le package de ses **Activités**, et **Lignes de vente** des **Articles** achetés). Elle naît à la **Validation d'adhésion**, ou à l'**Acceptation** de l'**Inscription** si un **Tarif** est choisi — une **Inscription** acceptée sans **Tarif** est gratuite et n'a pas de **Somme due**, sauf si une **Ligne de vente** ultérieure en crée une — et il n'y en a qu'une par **Inscription** ; son solde net est suivi individuellement, les réductions et exonérations justifiées s'y appliquent et l'excédent déjà imputé devient un **Acompte**.
_Avoid_: Dette, Créance, Dû, Frais

**Échéance**:
Fraction d'une **Somme due** (montant partiel et date d'exigibilité) sur laquelle porte l'**Imputation** d'un **Paiement** ; un paiement comptant correspond à une **Échéance** unique. Le solde est suivi par **Échéance** puis agrégé sur la **Somme due**. Son statut (*ouverte*, *partiellement imputée*, *soldée*, *échue non soldée*) est dérivé de son solde et de sa date d'exigibilité, jamais saisi ; une **Échéance** soldée n'est jamais réécrite.
_Avoid_: Tranche, Mensualité, Versement, Traite

**Échéancier**:
Découpage d'une **Somme due** en une ou plusieurs **Échéances** (dates et montants), choisi explicitement à la création de la **Somme due** — comptant par défaut, modèle configurable ou saisie manuelle — dont la somme égale toujours le montant net dû ; comptant = **Échéancier** à une seule **Échéance**.
_Avoid_: Plan de paiement, Mensualités, Tableau d'amortissement

**Ligne de réduction**:
Ajustement porté par une **Somme due** (remise, réduction ou exonération) : montant, motif, justification, auteur, date et validation par une **Personne** habilitée. Elle recalcule le net dû et les **Échéances** non soldées à due concurrence sans jamais écraser le **Tarif** ; l'excédent déjà imputé devient un **Acompte**.
_Avoid_: Remise (seule), Avoir, Exonération (seule)

**Paiement**:
Mouvement d'argent reçu par l'association (espèces, chèque, virement, paiement en ligne). Un **Paiement** est imputé, partiellement ou totalement, à une ou plusieurs **Échéances** ; un paiement manuel enregistré vaut argent reçu immédiatement ; un impayé (chèque, virement rejeté) est traité par une **Imputation inverse** datée et motivée.
_Avoid_: Transaction (pour un paiement), Règlement, Encaissement, Versement

**Transaction**:
Tentative de paiement en ligne auprès d'un fournisseur (référence fournisseur, identifiant externe, montant, statut *initiée / succès / échec / annulée*, événements webhook traités de façon idempotente). Le payeur cible une **Somme due** (montant libre ≤ solde) ou une **Échéance** précise ; seule une **Transaction** au statut *succès* crée un **Paiement** en ligne ; le fournisseur reste derrière une abstraction.
_Avoid_: Paiement en ligne (pour la tentative), Commande

**Acompte**:
Crédit d'une **Personne** correspondant à un **Paiement** non imputé (trop-perçu), imputable manuellement plus tard sur toute **Échéance** ouverte de la même **Personne** ; aucune imputation automatique multi-dettes, aucun remboursement automatique.
_Avoid_: Avance, Provision, Solde créditeur

**Imputation**:
Affectation explicite d'un **Paiement**, ou d'une partie de celui-ci, à une ou plusieurs **Échéances** ouvertes d'une même **Personne**, décidée à l'enregistrement du **Paiement**. Un paiement en ligne se répartit sur les **Échéances** ouvertes de la seule **Somme due** visée, par ordre de date d'exigibilité ; le trop-perçu va en **Acompte**.
_Avoid_: Affectation, Rapprochement, Allocation

**Imputation inverse**:
Écriture négative, datée et motivée, annulant tout ou partie d'une **Imputation** antérieure (impayé, remboursement) ; le solde dû est recalculé en net.
_Avoid_: Contre-passation, Annulation de paiement (seule)

**Remboursement**:
Mouvement d'argent sortant, décidé par l'administration (motif et trace), inscrit en sens inverse des **Imputations** d'origine (montant négatif) et borné par le net effectivement payé. Il ne change pas le net dû par lui-même : il suit en principe une **Ligne de réduction** (exonération) ; sans réduction préalable, il réouvre le solde dû à due concurrence. L'**annulation** ou l'**exonération** d'une **Somme due** est une décision distincte, sans mouvement d'argent nécessaire.
_Avoid_: Ristourne, Retour de paiement
