# PRODUCT_DEFINITION.md

# Définition produit --- Unify

> **Statut :** définition produit consolidée à partir des décisions
> validées dans les échanges.
>
> **Langues de lancement :** français et arabe.
>
> **Périmètre :** application privée de gestion d'une association
> unique, accessible aux utilisateurs authentifiés.
>
> **Important :** les décisions explicitement validées sont distinguées
> des recommandations proposées et des points restant à arbitrer. Ne pas
> transformer une recommandation non validée en exigence ferme.

------------------------------------------------------------------------

## 1. Vision et objectifs du produit

Construire une application web et mobile complète permettant à une
association de gérer ses activités administratives, pédagogiques,
humaines, financières et opérationnelles depuis un système centralisé.

L'association propose plusieurs types d'activités, notamment : - cours
de langues ; - accompagnement scolaire ; - ateliers ; - stages ; -
événements et formations ponctuelles.

L'application doit couvrir le cycle de vie des adhérents, élèves,
familles, intervenants bénévoles, activités, cours, séances,
inscriptions, présences, paiements, documents et communications.

La solution doit être configurable, sécurisée, évolutive et maintenable.
Elle doit pouvoir être développée et entretenue avec l'aide d'agents IA
de codage, sans sacrifier la cohérence architecturale, la qualité
logicielle ni la documentation.

### 1.1 Principes directeurs

1.  Une seule association et un seul établissement central.
2.  Pas de gestion de branches, antennes ou établissements multiples.
3.  Pas de portail public : l'application est privée et nécessite une
    authentification.
4.  Adhérent et élève sont deux notions distinctes, avec des statuts
    indépendants.
5.  Les intervenants sont bénévoles dans le périmètre actuel.
6.  Les activités doivent pouvoir représenter aussi bien des cours
    réguliers que des activités ponctuelles.
7.  Les fonctions métier doivent être modulaires et configurables.
8.  La sécurité et la protection des données personnelles doivent être
    intégrées dès la conception.
9.  L'application doit fonctionner en français et en arabe, avec prise
    en charge complète du sens RTL pour l'arabe.
10. L'architecture doit rester simple à exploiter initialement, tout en
    permettant une évolution future.

------------------------------------------------------------------------

## 2. Organisation et utilisateurs

### 2.1 Organisation

-   Une seule association.
-   Un seul établissement central.
-   Aucun système de branches, d'antennes ou de sites multiples.
-   Pas de module de réservation ou de gestion de salles.
-   Un champ textuel facultatif « lieu » peut être associé à une
    activité ou une séance, sans constituer une ressource réservable.

### 2.2 Profils utilisateurs

Les cinq profils retenus sont :

1.  **Administrateur** : administration générale et accès global selon
    les règles de sécurité.
2.  **Personnel administratif** : gestion quotidienne des dossiers,
    inscriptions, paiements, documents et opérations autorisées.
3.  **Intervenant / Enseignant bénévole** : accès aux activités et
    groupes qui lui sont affectés, suivi des séances, présences et
    éléments pédagogiques autorisés.
4.  **Élève / Adhérent** : accès à son propre espace, à ses
    inscriptions, activités, documents et informations autorisées.
5.  **Parent / Responsable légal** : accès aux informations et démarches
    concernant les enfants qui lui sont explicitement rattachés, dans
    les limites des autorisations définies.

Les permissions doivent être contrôlées côté serveur. Les droits d'un
parent ne découlent pas automatiquement du simple lien familial : ils
doivent être définis et vérifiés.

### 2.3 Adhérents et élèves

Adhérent et élève sont deux entités ou statuts métier distincts : - un
adhérent appartient à l'association et peut être soumis à une cotisation
; - un élève participe à une ou plusieurs activités et dispose
éventuellement d'un dossier pédagogique ; - une même personne peut être
à la fois adhérente et élève ; - l'adhésion et le statut d'élève
évoluent indépendamment.

Ne pas fusionner ces notions dans un unique statut générique.

### 2.4 Familles et responsables légaux

Prévoir une gestion complète et configurable : - dossiers famille ; -
rattachement d'un élève à un ou plusieurs responsables légaux ; -
gestion des fratries ; - contacts principaux et d'urgence ; - situations
familiales particulières, notamment séparation et garde alternée ; -
autorisations distinctes par responsable légal : inscription,
consultation, paiement, récupération de l'enfant, etc. ; - historique
des rattachements et des changements d'autorisation.

Les accès doivent être granulaires et vérifiés à chaque opération.

------------------------------------------------------------------------

## 3. Activités, cours et intervenants

### 3.1 Modèle d'activité

Le modèle métier doit distinguer clairement : - **type d'activité** :
langue, accompagnement scolaire, atelier, stage, événement, etc. ; -
**activité / cours** : offre organisée par l'association ; - **séance**
: occurrence datée d'un cours ou d'une activité ; - **inscription** :
participation d'une personne à une activité, un cours ou un événement.

Prendre en charge deux grandes formes : - cours réguliers avec période
de début et de fin, séances récurrentes, plusieurs élèves et suivi des
présences ; - activités ponctuelles (atelier, stage, événement,
formation) comportant une ou plusieurs dates et des participants.

Les paramètres doivent rester suffisamment flexibles pour les
différentes formes d'activités.

### 3.2 Intervenants

-   Tous les intervenants sont bénévoles dans le périmètre actuel.
-   Un intervenant peut animer plusieurs activités et plusieurs cours.
-   Une activité ou un cours peut être animé par plusieurs intervenants.
-   Prévoir les informations de contact, compétences/spécialités,
    disponibilités, activités associées et historique d'intervention.
-   Ne pas inclure de paie, de facturation de prestations ou de gestion
    de salariés intervenants dans le périmètre actuel.

La notion d'intervenant principal et secondaire peut être prévue si elle
est utile, mais doit rester configurable ou être confirmée lors de la
conception détaillée.

### 3.3 Groupes et classes

Gestion avancée des groupes : - groupes et classes ; - niveaux
pédagogiques ; - capacité minimale et maximale ; - un ou plusieurs
intervenants ; - périodes de validité ; - sous-groupes et groupes
temporaires ; - regroupements ponctuels ; - transfert d'élèves ; -
listes d'attente ; - historique des affectations.

### 3.4 Calendrier et planification

Calendrier complet avec : - vues jour, semaine et mois ; - calendrier
des cours et séances ; - disponibilités des intervenants ; - détection
des conflits de disponibilité et de double affectation ; - déplacement,
annulation et report de séances ; - notifications des personnes
concernées.

**Exclusion explicite :** aucun module de gestion des salles,
réservation de salles ou contrôle de disponibilité des salles.

------------------------------------------------------------------------

## 4. Inscriptions, adhésions et présences

### 4.1 Inscriptions

Deux canaux sont retenus : - inscription réalisée directement par le
personnel administratif ; - demande d'inscription en ligne par l'élève
ou le parent depuis son espace authentifié.

Aucun formulaire public anonyme n'est prévu puisque le portail public
est exclu.

Prévoir la capacité, la validation administrative et les listes
d'attente. Les statuts détaillés proposés (brouillon, en attente,
accepté, refusé, annulé, liste d'attente) devront être confirmés et
formalisés lors de la conception fonctionnelle.

### 4.2 Gestion des adhésions

Cycle de vie complet : - demande d'adhésion en ligne depuis un compte
authentifié ; - validation ou refus par l'administration ; - période de
validité ; - renouvellement ; - rappels ; - suspension ou fin d'adhésion
avec motif et historique ; - suivi de la cotisation associée.

L'adhésion est distincte de l'inscription à une activité.

### 4.3 Présences et absences

Gestion semi-automatisée complète : - l'intervenant marque présent,
absent, en retard, absence justifiée ou non justifiée ; - commentaires
possibles ; - l'élève ou le parent peut signaler une absence passée ou à
venir ; - motif et pièce justificative facultative ; - consultation et
traitement des justificatifs par les personnes habilitées ; - historique
des présences et absences ; - statistiques de présence et d'absence.

Les règles exactes de validation des justificatifs et de clôture des
feuilles de présence restent à préciser dans les workflows détaillés.

------------------------------------------------------------------------

## 5. Tarification, cotisations et paiements

### 5.1 Cotisations

Plusieurs types de cotisations configurables : - annuelle standard ; -
tarif réduit ; - tarif famille ; - tarif solidaire ; - tarifs par profil
ou situation.

Gérer : - montants et périodes de validité ; - association de la
cotisation à un adhérent ; - paiements complets ou partiels ; - soldes
restant dus ; - historique ; - exonérations et réductions avec
justification ; - reçus et justificatifs.

### 5.2 Tarification des activités

Tarification flexible : - gratuit ; - prix fixe ; - tarifs réduits ou
par profil ; - prix par séance ; - forfait mensuel, trimestriel ou
annuel ; - tarifs de stages ou cycles ; - tarifs famille et solidaires.

Gérer les paiements complets, partiels et échelonnés, les montants
réglés et restants, les réductions/exonérations justifiées et les reçus.

### 5.3 Séparation financière

La cotisation d'adhésion et le paiement d'une activité sont deux
concepts financiers distincts. Leur suivi, leurs écritures, leurs
justificatifs et leurs états ne doivent pas être confondus.

### 5.4 Moyens de paiement

Les deux modes sont nécessaires : - paiement en ligne ; - enregistrement
manuel d'un paiement.

Moyens manuels à prendre en charge : espèces, chèque, virement et autres
moyens configurables.

Le fournisseur de paiement en ligne n'est pas encore choisi. Concevoir
une abstraction de prestataire permettant d'en intégrer plusieurs sans
coupler le domaine métier à un fournisseur particulier.

Prévoir : - webhooks ; - traçabilité des transactions ; - statuts
succès, échec et annulation ; - remboursements et remboursements
partiels ; - rapprochement entre paiement et dette concernée.

------------------------------------------------------------------------

## 6. Communication et notifications

### 6.1 Canaux

Canaux retenus : - e-mail ; - notifications push mobiles ; - SMS ; -
notifications dans l'application.

**Exclusion explicite :** pas de messagerie instantanée ni de chat
interne entre utilisateurs.

### 6.2 Notifications événementielles

Prévoir des notifications configurables pour : - confirmation, refus ou
évolution d'une inscription ; - rappels de cours et séances ; - absences
; - changements, reports et annulations ; - échéances de cotisations et
paiements ; - annonces de l'association.

Gérer les modèles, préférences, consentements lorsque requis,
historique, erreurs de livraison et ciblage par profil.

### 6.3 Annonces et campagnes

Système complet de communication : - annonces et campagnes par e-mail,
SMS, push et notification in-app ; - ciblage par profil, activité,
cours, groupe, intervenant, famille ou élève ; - programmation des
envois ; - modèles personnalisables ; - historique des envois ; -
erreurs de livraison ; - statistiques de consultation/ouverture lorsque
le canal le permet ; - préférences et consentements.

------------------------------------------------------------------------

## 7. Événements associatifs

Module complet distinct des cours réguliers, mais réutilisant les
mécanismes communs d'inscription, paiement, notification et présence : -
événements accessibles aux utilisateurs authentifiés ; - visibilité
possible pour tous les utilisateurs connectés ou limitée aux membres
selon la configuration ; - inscription en ligne depuis l'espace
authentifié ; - gestion des invités externes si autorisée par
l'administration ; - capacité et liste d'attente ; - événements gratuits
ou payants ; - invitations personnalisées ; - notifications et rappels
; - contrôle de présence par QR code ; - liste des participants et suivi
des présences ; - documents associés ; - statistiques de participation.

**Contrainte :** aucun portail public. La notion d'événement « ouvert »
ne signifie pas publication sur un site public ni inscription anonyme.
L'accès reste dans l'application authentifiée.

------------------------------------------------------------------------

## 8. Pédagogie et évaluations

### 8.1 Dossier pédagogique

Suivi individuel complet, activable selon le type d'activité : - dossier
de l'élève ; - objectifs ; - compétences et niveaux ; - évaluations et
appréciations ; - historique de progression ; - bilans périodiques ; -
bulletins PDF ; - partage contrôlé avec les responsables légaux ; -
objectifs acquis, en cours et à améliorer.

Le module pédagogique peut être désactivé pour les ateliers ou activités
qui n'en ont pas besoin.

### 8.2 Examens et évaluations

Module complet, optionnel selon l'activité : - planification ; -
convocations et notifications ; - évaluations écrites, orales et
pratiques ; - barèmes et grilles personnalisables ; - compétences et
appréciations ; - calcul automatique des moyennes selon des règles
définies ; - historique des résultats ; - relevés de résultats ; -
intégration aux bilans et bulletins ; - gestion des absences et
rattrapages.

------------------------------------------------------------------------

## 9. Gestion opérationnelle

### 9.1 Tâches

Gestion des tâches opérationnelles de l'association : - création et
affectation aux administrateurs, personnel administratif et bénévoles
; - priorité, catégorie, échéance et statut ; - tâches récurrentes ; -
commentaires et pièces jointes ; - circuits de validation ; - vue Kanban
; - notifications et rappels ; - historique ; - tableaux de bord et
statistiques ; - liens avec les inscriptions à valider, documents à
vérifier, paiements à suivre et documents arrivant à expiration.

Ce module ne doit pas devenir un outil généraliste de gestion de
projets.

### 9.2 Inventaire

Gestion avancée des matériels et fournitures : - catégories ; -
quantités ; - état ; - affectation à des bénévoles ou activités ; -
prêts et retours ; - disponibilité ; - alertes de stock bas ; -
historique des mouvements et affectations.

**Exclusions actuelles :** gestion des fournisseurs, achats et
maintenance.

------------------------------------------------------------------------

## 10. Documents

Gestion documentaire avancée : - catégories ; - versions ; - dates
d'expiration ; - visibilité selon permissions ; - historique ; -
téléchargement ; - suppression contrôlée ; - génération automatique de
PDF depuis des modèles configurables.

Exemples de documents : reçus, attestations, certificats, formulaires
d'inscription, bulletins et rapports.

Prévoir la gestion des polices et de la mise en page françaises et
arabes, y compris le sens RTL.

------------------------------------------------------------------------

## 11. RGPD, consentements et autorisations

Le choix validé est une gestion RGPD complète : - consentements
distincts par finalité ; - dates, versions des textes et historique ; -
registre des traitements ; - finalités et durées de conservation ; -
demandes d'accès, rectification, portabilité et effacement ; - droits à
l'image (prise et diffusion de photos/vidéos) ; - autorisations
parentales (sorties, activités, déplacements) ; - pièces justificatives
et dates d'expiration ; - audit des modifications, révocations et
validations ; - alertes avant expiration ou échéance de conservation ; -
protection des données dès la conception et contrôle strict des accès.

La mise en œuvre doit distinguer les demandes d'effacement des
obligations légales de conservation et prévoir une procédure documentée
de traitement des demandes. Ne pas promettre un effacement absolu
lorsqu'une obligation légale impose une conservation.

Les données des mineurs et les données pédagogiques/familiales
nécessitent une protection renforcée et une minimisation stricte.

------------------------------------------------------------------------

## 12. Authentification, rôles et autorisations

### 12.1 Authentification

Méthodes retenues : - e-mail et mot de passe ; - authentification
multifacteur (MFA).

Le mécanisme précis de MFA (TOTP, e-mail, SMS ou combinaison) et son
caractère obligatoire selon les profils restent à définir.

Prévoir également : - vérification d'adresse e-mail ; - réinitialisation
de mot de passe ; - protection contre les tentatives répétées ; -
gestion et expiration des sessions ; - historique des connexions ; -
déconnexion à distance.

### 12.2 Autorisations

Gestion avancée par profil et périmètre : - droits par module,
fonctionnalité et action (lecture, création, modification, suppression,
validation, export) ; - limitation du périmètre des données ; -
administrateur avec droits globaux ; - personnel administratif selon ses
responsabilités ; - intervenant limité à ses activités, séances et
élèves associés ; - élève limité à ses propres données ; - parent limité
aux enfants et autorisations qui lui sont rattachés.

Prévoir une possibilité d'évolution vers des rôles personnalisés, sans
contourner les cinq profils métier initiaux.

Les autorisations doivent être appliquées et testées côté backend, pas
seulement masquées dans l'interface.

------------------------------------------------------------------------

## 13. Tableaux de bord, statistiques et rapports

Gestion analytique complète : - tableaux de bord par profil ; -
statistiques adhérents, élèves, intervenants, inscriptions et activités
; - présences, absences et participation ; - cotisations, paiements,
impayés, recettes et réductions ; - filtres par période, activité,
intervenant et catégorie ; - graphiques interactifs ; - rapports
personnalisables ; - export PDF, Excel et CSV ; - génération et envoi
périodiques de rapports ; - comparaisons entre périodes.

Les données affichées doivent respecter les permissions et le périmètre
de l'utilisateur.

------------------------------------------------------------------------

## 14. Imports et exports

Gestion complète des échanges de données : - formats CSV, Excel et JSON
; - assistant d'import et correspondance des colonnes ; -
prévisualisation et validation avant exécution ; - détection et gestion
des doublons ; - rapport d'erreurs détaillé ; - import/export par module
; - imports volumineux exécutés en arrière-plan par les workers ; -
historique des opérations ; - annulation ou correction lorsque
techniquement possible ; - modèles d'import réutilisables ; - exports
filtrés et personnalisés ; - pièces jointes et documents associés.

**Hors périmètre initial :** synchronisation planifiée avec des
logiciels tiers, connecteurs génériques et gestion avancée de conflits
de synchronisation.

------------------------------------------------------------------------

## 15. Recherche et navigation

Recherche avancée : - recherche globale dans les adhérents, élèves,
intervenants, activités, inscriptions et documents ; - filtres
multicritères combinables ; - recherche par dates, statuts, catégories
et relations ; - recherche dans le contenu des documents lorsque le
format le permet ; - recherches et filtres favoris ; - export des
résultats selon les permissions.

La recherche en langage naturel et la recherche sémantique ne sont pas
incluses initialement.

La recherche doit impérativement appliquer les permissions avant de
présenter les résultats ou extraits.

------------------------------------------------------------------------

## 16. Intelligence artificielle

### 16.1 Fonctionnalités IA

Plateforme IA avancée : - assistant conversationnel tenant compte du
contexte autorisé de l'association ; - aide à la rédaction des
communications, comptes rendus et bilans pédagogiques ; - synthèse des
statistiques et rapports ; - analyse de documents ; - suggestions
d'organisation des activités, groupes et effectifs ; - détection
d'anomalies ; - assistance aux tâches administratives ; - suggestions
prédictives concernant les inscriptions et effectifs ; - automatisation
de workflows avec validation humaine ; - traçabilité des requêtes,
propositions, validations et actions ; - suivi des coûts et quotas.

L'IA ne doit jamais prendre seule une décision sensible concernant un
élève, un adhérent, un paiement ou une autorisation. Toute action
sensible doit être validée par une personne habilitée.

### 16.2 Architecture IA indépendante

Plateforme IA indépendante et extensible : - fournisseurs commerciaux
(par exemple OpenAI, Anthropic, Google) ; - modèles open source ; -
possibilité d'hébergement local ; - couche d'abstraction commune ; -
routage selon coût, performance, confidentialité et complexité ; -
gestion des versions de modèles ; - évaluation comparative ; - gestion
des erreurs et basculement ; - observabilité et traçabilité ; - ajout
d'un fournisseur sans modification des modules métier.

Aucun fournisseur particulier n'est imposé. La sélection des modèles
doit respecter la classification des données et les règles de transfert
définies.

------------------------------------------------------------------------

## 17. Langues et paramètres régionaux

### 17.1 Langues

Langues de lancement : - français ; - arabe.

Le français est la langue de référence initiale. Chaque utilisateur peut
choisir sa langue dans son profil.

Prévoir : - architecture entièrement internationalisable ; - traduction
de l'interface, notifications, e-mails, SMS et documents PDF ; - prise
en charge RTL pour les écrans arabes ; - polices adaptées ; - mise en
page et composants compatibles RTL ; - possibilité d'ajouter d'autres
langues ultérieurement.

### 17.2 Paramètres régionaux

Les paramètres régionaux restent français/France, quelle que soit la
langue choisie : - fuseau horaire : Europe/Paris ; - date : JJ/MM/AAAA
; - heure : format 24 heures ; - formats numériques français ; - devise
: EUR ; - calendrier grégorien.

Les documents PDF doivent afficher correctement le français et l'arabe,
y compris le sens d'écriture.

------------------------------------------------------------------------

## 18. Portail et accès

-   Aucun portail public.
-   Pas de site vitrine intégré.
-   Pas de catalogue public d'activités.
-   Pas de pages publiques d'actualités.
-   Pas de formulaire public anonyme d'inscription.
-   Accès réservé aux comptes authentifiés et autorisés.
-   Les élèves et parents effectuent leurs démarches depuis leur espace
    privé.

------------------------------------------------------------------------

## 19. UX/UI et personnalisation

### 19.1 Expérience utilisateur

Expérience premium : - design system centralisé ; - composants
réutilisables ; - thèmes clair et sombre ; - identité visuelle
personnalisable ; - tableaux de bord adaptés aux profils ; - parcours
adaptés aux permissions ; - micro-interactions et animations maîtrisées
; - recherche globale et navigation contextuelle ; - interfaces
responsive ; - états de chargement, erreurs et notifications soignés ; -
expérience cohérente Web/mobile ; - fonctionnement hors ligne lorsque
pertinent, avec synchronisation maîtrisée.

### 19.2 Personnalisation administrateur

Personnalisation poussée et configurable : - logo, nom, coordonnées et
identité visuelle ; - champs personnalisés des adhérents, élèves et
intervenants ; - formulaires configurables ; - statuts et catégories ; -
paramètres métier ; - tableaux de bord ; - règles métier paramétrables
sans modifier le code ; - workflows ; - modèles de notifications et
documents ; - référentiels ; - vues, filtres et indicateurs ; -
historique et audit des changements.

Les configurations doivent être validées, versionnées lorsque nécessaire
et protégées contre les incohérences. Les changements de configuration
ne doivent pas permettre de contourner les contrôles de sécurité.

### 19.3 Accessibilité

Niveau validé : accessibilité de base : - contrastes lisibles ; - textes
suffisamment grands ; - navigation claire ; - libellés explicites.

Ne pas présenter WCAG 2.2 AA comme un engagement de conformité validé.
Les bonnes pratiques d'accessibilité restent souhaitables, en
particulier pour les composants essentiels.

------------------------------------------------------------------------

## 20. Architecture technique

### 20.1 Architecture générale

-   Monolithe modulaire pour le backend métier.
-   Workers indépendants pour les traitements asynchrones.
-   Architecture préparée à une évolution future, sans imposer des
    microservices dès le départ.
-   API REST commune au Web et au mobile.
-   Modules métier clairement séparés.
-   Communication explicite et documentée entre backend et workers.

### 20.2 Technologies retenues

  -----------------------------------------------------------------------
  Couche                              Technologie
  ----------------------------------- -----------------------------------
  Backend                             Java avec Spring Boot

  API                                 REST

  Base de données                     PostgreSQL

  ORM                                 Spring Data JPA / Hibernate, à
                                      confirmer dans le cadrage technique

  Frontend Web                        React avec TypeScript

  Application mobile                  React Native avec TypeScript

  Conteneurisation                    Docker

  Orchestration initiale              Docker Compose

  Orchestration future possible       Kubernetes

  Dépôt                               Monorepo complet

  Observabilité                       OpenTelemetry
  -----------------------------------------------------------------------

Le choix entre Flyway et Liquibase pour les migrations n'est pas encore
arrêté.

### 20.3 Modules métier à structurer

Au minimum : - identité, authentification et autorisations ; - adhérents
; - élèves ; - familles et responsables légaux ; - intervenants ; -
activités et types d'activités ; - cours et séances ; - groupes et
classes ; - inscriptions et listes d'attente ; - calendrier et
disponibilités ; - présences et absences ; - adhésions et cotisations
; - tarification des activités et paiements ; - documents ; -
consentements et autorisations ; - pédagogie ; - examens et évaluations
; - événements ; - tâches ; - inventaire ; - notifications et campagnes
; - statistiques et rapports ; - imports et exports ; - recherche ; -
configuration et référentiels ; - plateforme IA ; - audit et sécurité.

Éviter de créer un microservice par module. Les frontières doivent être
logiques, explicites et testables dans le monolithe modulaire.

### 20.4 Workers indépendants

Les workers doivent prendre en charge les traitements adaptés à
l'asynchronisme, par exemple : - envois d'e-mails, SMS et push ; -
génération de PDF ; - imports/exports volumineux ; - campagnes de
communication ; - traitements périodiques et rappels ; - tâches IA
longues ; - calculs et rapports.

Les choix de broker, file de messages, stratégie de reprise, idempotence
et ordonnanceur restent à définir dans la conception technique. Prévoir
traçabilité, reprise sur erreur, limites et mécanismes anti-doublons.

------------------------------------------------------------------------

## 21. Déploiement, environnements et dépôt

### 21.1 Conteneurisation

Architecture évolutive : - Docker pour les composants ; - Docker Compose
pour développement, tests et premiers déploiements ; - architecture
préparée à une migration Kubernetes ultérieure ; - configurations
séparées par environnement ; - secrets gérés hors du code source ; -
health checks et redémarrage contrôlé.

### 21.2 Environnements

Environnements retenus : - développement ; - intégration continue (CI)
; - tests ; - préproduction (staging) ; - production.

### 21.3 Monorepo

Un seul dépôt Git contient : - backend ; - workers ; - frontend Web ; -
application mobile ; - bibliothèques et types partagés ; -
configurations Docker ; - scripts ; - documentation ; - pipelines CI/CD.

Organiser le dépôt de manière claire, par composants et domaines, avec
règles de dépendance explicites.

------------------------------------------------------------------------

## 22. Tests et qualité logicielle

### 22.1 Stratégie de tests

Niveau validé : tests avancés : - tests unitaires ; - tests
d'intégration backend et base de données ; - tests des API REST ; -
tests des composants frontend ; - tests des parcours mobiles essentiels
; - tests end-to-end des parcours utilisateurs ; - tests de sécurité
automatisés ; - tests de performance ; - tests de non-régression ; -
mesure de couverture avec seuils minimaux.

Les tests de charge/résilience à grande échelle et les tests automatisés
de restauration ne sont pas des exigences initiales validées.

### 22.2 Qualité industrielle

Exigences : - conventions de code et formatage automatiques ; - analyse
statique ; - détection des vulnérabilités et dépendances obsolètes ; -
contrôles automatisés de l'architecture ; - limites de complexité et
maintenabilité ; - couverture minimale ; - revues de code ; - contrôles
bloquants avant fusion ; - ADR ; - documentation maintenue avec le code
; - contrôles de sécurité et performance.

Les seuils précis (couverture, complexité, qualité) seront définis dans
les règles du dépôt et adaptés au code réel, sans seuil arbitraire non
justifié.

------------------------------------------------------------------------

## 23. Documentation

Documentation exhaustive et évolutive : - documentation fonctionnelle
; - documentation technique ; - guides d'installation et déploiement ; -
guides utilisateurs par profil ; - documentation détaillée des modules
; - workflows métier ; - modèle de données, UML et dictionnaire de
données ; - architecture C4 ; - ADR ; - contrats API OpenAPI ; -
sécurité et RGPD ; - procédures d'exploitation, sauvegarde, restauration
et incidents ; - workers, événements et traitements asynchrones.

La documentation doit être versionnée avec le code et vérifiée dans la
CI/CD lorsque possible.

------------------------------------------------------------------------

## 24. Sécurité

Niveau validé : sécurité professionnelle : - approche Zero Trust ; -
défense en profondeur ; - HTTPS ; - chiffrement des données sensibles au
repos ; - gestion centralisée des clés et secrets ; - MFA ; -
autorisations granulaires ; - protection contre les attaques OWASP et
les abus ; - audit des actions sensibles avec journaux protégés contre
l'altération ; - détection et alertes de sécurité ; - gestion des
incidents ; - séparation des responsabilités administratives ; - analyse
des dépendances et de la chaîne d'approvisionnement ; - référence OWASP
ASVS.

Les exigences de sécurité doivent être traduites en contrôles
vérifiables et tests. Ne pas prétendre à une certification ou conformité
formelle sans audit indépendant.

------------------------------------------------------------------------

## 25. Hébergement et souveraineté

Choix validé : souveraineté et maîtrise complète : - hébergement en
France ; - données, documents et sauvegardes conservés en France ; -
maîtrise des clés de chiffrement ; - isolation renforcée des
environnements ; - possibilité d'héberger des modèles IA localement ; -
contrôle des flux sortants vers les fournisseurs ; - journalisation des
accès administrateurs et transferts ; - portabilité permettant de
changer d'hébergeur.

Le choix du prestataire, de la région d'hébergement, des services
managés et de la stratégie de clés reste à faire. La localisation
française ne suffit pas à elle seule à garantir la conformité RGPD ou la
souveraineté juridique du prestataire.

------------------------------------------------------------------------

## 26. Observabilité

Niveau validé : observabilité professionnelle : - OpenTelemetry ; - logs
centralisés et structurés ; - métriques CPU, RAM, disque, réseau et
PostgreSQL ; - traces distribuées ; - suivi des API ; - suivi des
performances frontend/mobile ; - surveillance des workers et files ; -
alertes configurables et détection d'anomalies ; - indicateurs SLI/SLO
; - suivi des coûts d'infrastructure et IA ; - historique des incidents
et analyse des causes racines ; - tableaux de bord techniques et métier.

Les outils précis de collecte, stockage et visualisation restent à
sélectionner.

------------------------------------------------------------------------

## 27. Livraison et cycle de vie

### 27.1 Déploiements

Niveau professionnel : - pipelines CI/CD ; - Rolling Update, Blue/Green
et Canary lorsque l'infrastructure le permet ; - Feature Flags ; -
migrations compatibles avec plusieurs versions ; - contrôles de santé
; - retour arrière automatisé si sûr ; - déploiements sans interruption
lorsque possible ; - versionnement des composants Web, backend et mobile
; - releases et notes de version ; - activation progressive par profil
ou groupe.

Ne pas activer une stratégie complexe si l'environnement initial ne la
supporte pas. Documenter les limites de Docker Compose et les
différences avec Kubernetes.

### 27.2 Fonctionnalités et Feature Flags

Gestion complète : - activation/désactivation par module et
fonctionnalité ; - ciblage par profil, utilisateur ou groupe ; -
déploiement progressif ; - configuration par environnement ; -
dépendances entre fonctionnalités ; - historique et audit ; -
préparation à d'éventuelles offres ou licences modulaires.

Les Feature Flags ne sont jamais un mécanisme d'autorisation. Les
permissions métier restent indépendantes.

### 27.3 Versions

Gestion professionnelle du cycle de vie : - SemVer ; - versions des API
REST, contrats et événements ; - compatibilité
frontend/backend/mobile/workers ; - compatibilité ascendante et
descendante ; - migrations progressives ; - versionnement des
configurations et workflows ; - dépréciation documentée ; - support des
anciennes versions mobiles ; - traçabilité et retour arrière lorsque
sûr.

------------------------------------------------------------------------

## 28. Sauvegardes et continuité de service

### 28.1 Sauvegardes

Niveau validé : C --- avancé : - sauvegarde de la base de données et des
documents ; - historique configurable ; - copies externalisées hors du
serveur principal ; - possibilité de restaurer un état antérieur.

Le choix ne comprend pas explicitement les exigences de niveau D telles
que PITR, sauvegardes incrémentales, chiffrement systématique, tests
automatisés de restauration et alertes dédiées. Ces mécanismes peuvent
être proposés en conception technique, mais doivent être arbitrés selon
budget et objectifs.

### 28.2 Continuité

Niveau validé : B --- continuité renforcée : - redémarrage automatique
; - sauvegardes régulières ; - surveillance permanente ; - alertes
d'indisponibilité ; - procédures documentées de reprise ; - définition
de RTO et RPO.

Pas d'engagement initial sur réplication automatique, haute
disponibilité complète ou PCA/PRA avancé.

------------------------------------------------------------------------

## 29. Support et onboarding

### 29.1 Support

Niveau minimal : - FAQ ; - documentation utilisateur ; - formulaire de
contact.

Pas de système de tickets, centre d'assistance avancé ou assistant IA de
support dans le périmètre actuel.

### 29.2 Onboarding

Onboarding minimal : - première connexion intuitive ; - quelques
instructions générales ; - accès à la documentation.

Pas de tutoriel interactif obligatoire, parcours personnalisé ou
assistant de configuration.

------------------------------------------------------------------------

## 30. Points explicitement hors périmètre ou non retenus

À ne pas introduire sans décision ultérieure : - portail public ; - site
vitrine intégré ; - formulaires publics anonymes ; - gestion
multi-établissements, antennes ou branches ; - gestion et réservation de
salles ; - chat ou messagerie instantanée interne ; - paie des
intervenants ou facturation de prestations bénévoles ; - fournisseurs,
achats et maintenance d'inventaire ; - synchronisation générique
planifiée avec des logiciels tiers ; - recherche sémantique ou en
langage naturel ; - support par tickets et centre d'assistance avancé
; - onboarding interactif/personnalisé ; - conformité WCAG 2.2 AA comme
engagement validé ; - haute disponibilité complète et PCA/PRA avancé.

------------------------------------------------------------------------

## 31. Décisions précisées et points restant à préciser

État au 20/12/2026 : les points tranchés renvoient à l'ADR correspondant
(dossier `docs/adr/`). Les points restants ne doivent pas être inventés :
l'agent doit les faire ressortir dans un registre de questions et
proposer des options avec recommandations.

### Points tranchés

1.  **Question 64 --- Performance et réactivité :** **C — avancée**
    retenue (ADR 0026).
2.  **Objectifs chiffrés de performance :** API p95 < 300 ms / p99 < 1 s
    hors traitements lourds ; affichage Web < 2 s ; 100 utilisateurs
    simultanés, 5 000 Personnes, 10 000 inscriptions ; disponibilité
    cible 99,5 % (ADR 0026).
3.  **RTO et RPO :** reportés hors MVP avec l'ensemble des sauvegardes ;
    la §28.1 reste l'exigence cible non satisfaite pendant le MVP, avec
    risque de perte définitive accepté (ADR 0033).
4.  **Hébergement en France :** entièrement auto-géré pour le MVP,
    aucun service managé (ADR 0024) ; prestataire d'infrastructure
    (dédié ou VM) restant à préciser.
5.  **Outils de logs, métriques, traces et alertes :** OpenTelemetry +
    pile Grafana OSS auto-hébergée (Grafana, Loki, Tempo,
    Mimir/Prometheus) (ADR 0023).
6.  **Broker, files de messages et ordonnanceur des workers :** files
    portées par PostgreSQL + worker Spring Boot séparé, outbox et port
    d'événements de domaine ; Kafka et broker externe exclus (ADR 0019,
    ADR 0036).
7.  **Flyway ou Liquibase :** Flyway (ADR 0018).
10. **Méthode MFA et profils obligatoires :** TOTP + codes de secours
    via Keycloak ; obligatoire pour Administrateur et Personnel
    administratif, facultatif pour les autres profils (ADR 0034,
    ADR 0028).
13. **Politique de conservation :** durées du lot 1 fixées (connexions
    et journaux techniques 6 mois, audit 5 ans) (ADR 0027) ; durées des
    modules métier à préciser avec chacun d'eux.
14. **Permissions personnalisées :** modèle préparé (catalogue en code,
    matrice profils → permissions en base, historisée et auditée)
    (ADR 0021) ; processus et interface de création de rôles
    personnalisés restent à préciser.
20. **Seuils qualité :** base fixée et bloquante en CI (ADR 0025) —
    Spotless + Checkstyle, ArchUnit (dont règles hexagonales, ADR 0035),
    JaCoCo ≥ 80 % lignes et branches sur le code métier, complexité
    ≤ 10, ESLint + Prettier strict, Vitest ≥ 80 %, analyse de
    dépendances critiques, Playwright E2E ; seuils ajustables au code
    réel sans baisse silencieuse.
21. **Versions de référence du socle :** Java 25 LTS et Spring Boot
    4.2.1 pour le backend et le worker, images Docker Temurin 25
    (ADR 0037).

### Points restant à préciser

8.  Fournisseur de paiement en ligne.
9.  Fournisseurs et modèles IA retenus, règles de traitement des données
    et budgets.
11. Règles détaillées des statuts d'inscription, validations et listes
    d'attente.
12. Règles de validation des absences et justificatifs.
15. Stratégie de publication et de mise à jour des applications mobiles.
16. Charte graphique, nom et identité visuelle de l'association.
17. Détails de fonctionnement hors ligne et stratégie de synchronisation
    mobile.
18. Formats et modèles exacts des documents PDF.
19. Règles de calcul des cotisations, tarifs, remises, remboursements et
    échéanciers.

------------------------------------------------------------------------

## 32. Consignes de réalisation pour l'équipe ou l'agent IA

-   Lire intégralement ce document avant toute proposition
    d'architecture ou écriture de code.
-   Traiter les décisions validées comme la référence produit.
-   Ne pas ajouter de fonctionnalités exclues ou transformer des
    recommandations en décisions.
-   Maintenir un registre des décisions, questions ouvertes, hypothèses
    et risques.
-   Signaler les contradictions et demander arbitrage avant de prendre
    une décision structurante.
-   Ne pas remplacer le monolithe modulaire par des microservices sans
    autorisation explicite.
-   Respecter les frontières de modules, les permissions backend et les
    règles de confidentialité.
-   Développer de manière incrémentale, avec tests et documentation à
    chaque étape.
-   Ne pas générer une application entière en une seule passe sans
    validation des fondations.
-   Avant chaque lot, préciser le périmètre, les dépendances, les
    critères d'acceptation et les tests.
-   Après chaque lot, fournir un résumé des fichiers modifiés,
    décisions, tests exécutés, résultats et points restants.
-   Ne jamais inventer des secrets, données réelles ou décisions
    produit.
-   Utiliser des données fictives pour les jeux de démonstration et
    tests.
-   Ne pas déclarer une conformité juridique, sécurité ou accessibilité
    sans vérification appropriée.

------------------------------------------------------------------------

## 33. Critères de réussite produit

Le produit sera considéré comme correctement cadré et réalisé lorsque
: - les cinq profils disposent d'espaces adaptés et de permissions
vérifiées côté serveur ; - adhérents, élèves, familles et intervenants
sont correctement modélisés ; - les cours réguliers et activités
ponctuelles sont gérés ; - inscriptions, calendrier, présences et
absences fonctionnent de bout en bout ; - cotisations et paiements
d'activités sont séparés et traçables ; - les documents, consentements
et autorisations sont contrôlés ; - les modules pédagogiques et
événements fonctionnent selon leur périmètre ; - les communications
multicanales sont traçables ; - les interfaces françaises et arabes,
dont RTL, sont cohérentes ; - les imports/exports et rapports respectent
les permissions ; - les fonctionnalités IA appliquent les règles de
confidentialité et de validation humaine ; - l'application est
déployable avec Docker Compose et structurée pour évoluer ; - les tests,
contrôles qualité, documentation et observabilité sont intégrés au cycle
de livraison.

------------------------------------------------------------------------

## 34. Historique et statut

Ce document consolide les choix formulés au cours de la définition
produit. Il doit évoluer avec le projet.

**Règle de gouvernance :** toute modification substantielle doit être
accompagnée d'une mise à jour de ce document ou d'un ADR, avec la
raison, la date, l'impact et l'approbation correspondante.
