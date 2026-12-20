# Spec — Lot 1 : socle technique, identité, authentification et autorisations

> Statut : prêt pour implémentation (`ready-for-agent`).
> Source : décisions des ADR 0018 à 0037, glossaire (`GLOSSARY.md`), `PRODUCT_DEFINITION.md` §§2, 12, 17, 20–28, 31–34.

## Problem Statement

L'association ne dispose aujourd'hui d'aucun outil centralisé : adhérents, inscriptions, séances, paiements et communications sont gérés de manière dispersée. Le cadrage produit a défini une application privée de gestion associative, mais aucun code n'existe encore.

Avant tout module métier (adhérents, élèves, familles, inscriptions, finances, pédagogie, événements…), l'association a besoin d'une base fiable sur laquelle tous les modules s'appuieront :

- savoir **qui** se connecte (une **Personne**), avec quels accès (**Compte utilisateur**, **Profils** cumulables) et quelles **permissions** vérifiées côté serveur ;
- disposer d'un serviteur d'identité robuste (mots de passe, MFA, sessions, réinitialisation) sans réinventer l'authentification ;
- disposer d'un socle technique exécutable (monorepo, base de données avec migrations, worker asynchrone, conteneurs, CI bloquante, observabilité, internationalisation français/arabe avec RTL) ;
- tracer de manière inaltérable les actions sensibles.

Sans ce lot, chaque module métier réinventerait l'authentification, les permissions et les fondations techniques, avec un risque élevé d'incohérence et de failles de sécurité.

## Solution

Un premier lot vertical et testable de bout en bout, livré dans un monorepo unique :

1. **Socle technique** — backend Java LTS / Spring Boot en architecture hexagonale (Maven multi-modules par contexte), PostgreSQL avec migrations Flyway, worker asynchrone adossé à des tables de jobs PostgreSQL, frontend Web React + TypeScript, squelette React Native, Docker Compose de développement, CI GitHub Actions bloquante, observabilité OpenTelemetry + pile Grafana auto-hébergée, interface en français et en arabe (RTL).
2. **Authentification déléguée à Keycloak** auto-hébergé : connexion, MFA TOTP, codes de secours, sessions, vérification d'e-mail, réinitialisation, invitations — avec un thème Keycloak personnalisé français/arabe RTL. L'application valide les jetons Keycloak et ne stocke ni mot de passe ni secret TOTP.
3. **Module Identité / Autorisations** dans l'application : **Compte utilisateur** lié au sujet Keycloak, **Profils** cumulables, catalogue de permissions en code et matrice profils → permissions seedée et auditée en base, vérification serveur systématique, journal d'audit append-only à chaîne de hachage.
4. **Personne minimale** : identité civile et coordonnées, avec une administration minimale (créer, consulter) pour rattacher les comptes.
5. **Administration** par l'Administrateur : inviter un compte depuis une fiche Personne, gérer les Profils, désactiver/révoquer un compte, consulter/modifier la matrice des permissions, consulter le journal d'audit.
6. **Interfaces** : API REST versionnée documentée par OpenAPI, espace Web en français et arabe/RTL (profil, langue, thème clair/sombre, administration des comptes et des Personnes), écrans de connexion/MFA/mot de passe rendus par le thème Keycloak.

À l'issue du lot, une Personne peut être créée, un Compte utilisateur invité, l'invité définit son mot de passe via Keycloak, se connecte (avec MFA TOTP si son Profil l'exige), accède à son espace selon ses Profils, et toutes les actions sensibles sont tracées.

## User Stories

### Administration des Personnes et des comptes

1. En tant qu'Administrateur, je veux que la commande d'initialisation crée le premier Administrateur dans Keycloak et dans l'application, afin de disposer d'un accès au premier déploiement sans aucun mot de passe codé en dur.
2. En tant qu'Administrateur, je veux que la commande d'initialisation soit idempotente, afin de pouvoir la relancer sans créer de doublon.
3. En tant qu'Administrateur, je veux créer une **Personne** (nom, prénom, date de naissance, e-mail, téléphone), afin de disposer d'une identité à laquelle rattacher un Compte utilisateur.
4. En tant qu'Administrateur, je veux consulter la liste des Personnes et la fiche détaillée d'une Personne, afin de vérifier son identité.
5. En tant qu'Administrateur, je veux rechercher une Personne par nom, prénom ou e-mail, afin de la retrouver rapidement.
6. En tant qu'Administrateur, je veux inviter un **Compte utilisateur** depuis la fiche d'une Personne en choisissant ses **Profils**, afin que la personne reçoive un e-mail pour définir son mot de passe.
7. En tant qu'Administrateur, je veux que le lien d'invitation soit à usage unique et à durée limitée, afin de limiter les risques en cas d'e-mail intercepté.
8. En tant qu'Administrateur, je veux renvoyer une invitation non encore acceptée, afin de débloquer un invité qui n'a pas reçu ou pas traité l'e-mail.
9. En tant qu'Administrateur, je veux qu'une Personne ne puisse avoir qu'un seul Compte utilisateur, afin d'éviter les doublons de connexion.
10. En tant qu'Administrateur, je veux que le Profil « Élève / Adhérent » soit automatiquement attribué à toute Personne dotée d'un Compte utilisateur, conformément au glossaire.
11. En tant qu'Administrateur, je veux attribuer plusieurs Profils au même Compte utilisateur, afin qu'une Personne cumule ses qualités (par exemple Parent et Intervenant).
12. En tant qu'Administrateur, je veux retirer un Profil à un Compte utilisateur, afin que ses droits effectifs suivent l'évolution de sa situation.
13. En tant qu'Administrateur, je veux désactiver un Compte utilisateur, afin qu'il ne puisse plus se connecter ni utiliser son espace.
14. En tant qu'Administrateur, je veux réactiver un Compte utilisateur désactivé, afin de rétablir l'accès en cas de besoin.
15. En tant qu'Administrateur, je veux révoquer les sessions actives d'un Compte utilisateur (déconnexion à distance), afin de couper un accès suspect immédiatement.
16. En tant qu'Administrateur, je veux supprimer un Compte utilisateur ou anonymiser les données personnelles d'une Personne sur demande RGPD, afin de respecter les droits des personnes.
17. En tant qu'Administrateur, je veux consulter les Profils et leurs permissions depuis la matrice profils → permissions, afin de comprendre les droits effectifs de chaque Profil.
18. En tant qu'Administrateur, je veux modifier la matrice profils → permissions (attribuer ou retirer une permission à un Profil), afin d'ajuster les droits sans changer le code.
19. En tant qu'Administrateur, je veux que toute modification de la matrice soit historisée et tracée dans le journal d'audit, afin de savoir qui a changé quoi et quand.
20. En tant qu'Administrateur, je veux consulter le journal d'audit avec des filtres par période, type d'événement et personne, afin de suivre les actions sensibles.
21. En tant qu'Administrateur, je veux que le journal d'audit soit inaltérable (append-only + chaîne de hachage), afin qu'une altération soit détectable.
22. En tant qu'Administrateur, je veux qu'aucun autre Profil ne puisse gérer les comptes au lot 1, afin que le principe du moindre privilège soit respecté.

### Authentification, MFA et session (tous les utilisateurs)

23. En tant qu'utilisateur invité, je veux recevoir un e-mail d'invitation et définir mon mot de passe, afin d'activer mon Compte utilisateur.
24. En tant qu'utilisateur, je veux me connecter par e-mail et mot de passe via Keycloak, afin d'accéder à mon espace.
25. En tant qu'utilisateur, je veux que mon adresse e-mail soit vérifiée, afin que mon compte soit rattaché à une adresse fiable.
26. En tant qu'utilisateur, je veux demander la réinitialisation de mon mot de passe et recevoir un lien valable 1 heure à usage unique, afin de récupérer l'accès à mon compte.
27. En tant qu'utilisateur, je veux que mon mot de passe respecte la politique de 12 caractères minimum et ne soit pas un mot de passe compromis connu, afin de protéger mon compte.
28. En tant qu'utilisateur, je veux activer le MFA TOTP (application d'authentification) avec un QR code et une confirmation, afin de renforcer la sécurité de mon compte.
29. En tant qu'Administrateur ou Personnel administratif, je veux que le MFA TOTP soit obligatoire, afin de protéger les comptes à privilèges.
30. En tant qu'Intervenant, Élève / Adhérent ou Parent / Responsable légal, je veux pouvoir activer le MFA TOTP volontairement, afin de renforcer la sécurité de mon compte si je le souhaite.
31. En tant qu'utilisateur avec MFA, je veux recevoir des codes de secours à usage unique affichés une seule fois, afin de ne pas être bloqué en cas de perte de mon application d'authentification.
32. En tant qu'utilisateur, je veux pouvoir régénérer mes codes de secours, afin de remplacer ceux que j'ai utilisés ou égarés.
33. En tant qu'utilisateur, je veux être protégé contre les tentatives répétées de connexion (limitation / verrouillage temporaire), afin d'empêcher les attaques par force brute.
34. En tant qu'utilisateur, je veux voir l'historique de mes connexions, afin de repérer une activité suspecte.
35. En tant qu'utilisateur, je veux me déconnecter, afin de fermer ma session.
36. En tant qu'utilisateur, je veux que ma session expire après 30 jours d'inactivité et au plus tard après 90 jours, afin de limiter la durée de vie d'un accès.
37. En tant qu'utilisateur, je veux que les écrans de connexion, MFA et mot de passe soient disponibles en français et en arabe avec RTL, afin d'utiliser l'application dans ma langue.

### Profil, langue et thème (tous les utilisateurs)

38. En tant qu'utilisateur authentifié, je veux consulter mon profil (identité, e-mail, Profils attribués), afin de vérifier mes informations.
39. En tant qu'utilisateur authentifié, je veux choisir la langue de l'interface (français ou arabe avec RTL), afin d'utiliser l'application dans ma langue.
40. En tant qu'utilisateur authentifié, je veux basculer entre thème clair et thème sombre, afin d'adapter l'affichage à ma préférence.
41. En tant qu'utilisateur authentifié, je veux un tableau de bord adapté à mes Profils, afin d'atterrir sur un espace cohérent avec mes droits.
42. En tant qu'utilisateur authentifié, je veux que l'interface respecte les paramètres régionaux français (date JJ/MM/AAAA, heure 24 h, EUR, Europe/Paris), quelle que soit la langue choisie.

### Autorisations et contrôle d'accès

43. En tant qu'utilisateur authentifié, je veux que chaque appel d'API vérifie côté serveur la permission requise, afin que masquer un élément d'interface ne suffise pas à contourner un droit.
44. En tant qu'utilisateur authentifié, je veux qu'un refus d'autorisation renvoie une erreur explicite (403), afin de comprendre pourquoi l'action est refusée.
45. En tant qu'utilisateur cumulant plusieurs Profils, je veux bénéficier de l'union des permissions de mes Profils, chacune bornée à son périmètre, afin de ne pas perdre d'accès.
46. En tant que membre de l'équipe (développeur / agent IA), je veux que le catalogue des permissions soit déclaré dans le code de chaque module et que la matrice seedée soit vérifiée par test contre ce catalogue, afin qu'aucune permission fantôme n'existe.
47. En tant que membre de l'équipe, je veux qu'un module ne puisse pas utiliser une permission non déclarée, afin de garder le modèle cohérent.
48. En tant qu'Intervenant, je veux me connecter et accéder à mon espace avec mon Profil, afin de disposer de l'espace prévu pour mes futures activités.
49. En tant qu'Élève / Adhérent (profil self-service), je veux me connecter et accéder à mon espace, afin de disposer de l'espace prévu pour mes futures démarches.
50. En tant que Parent / Responsable légal, je veux me connecter et accéder à mon espace, afin de disposer de l'espace prévu pour mes futures démarches.

### Traitements asynchrones et audit

51. En tant qu'exploitant, je veux que les événements d'authentification Keycloak (connexions réussies/échouées, activation/désactivation MFA, codes de secours utilisés, réinitialisations, invitations envoyées/acceptées) soient transmis par un listener SPI à un endpoint interne authentifié de l'application et écrits dans le journal d'audit, afin d'avoir une source de vérité applicative en temps réel.
52. En tant qu'exploitant, je veux que les événements restent aussi activés dans Keycloak en secours, afin de ne rien perdre si l'application est indisponible.
53. En tant qu'exploitant, je veux que le worker purge automatiquement l'historique des connexions et journaux techniques au-delà de 6 mois, afin de respecter la minimisation RGPD.
54. En tant qu'exploitant, je veux que le worker vérifie périodiquement l'intégrité de la chaîne de hachage du journal d'audit, afin de détecter toute altération.
55. En tant qu'exploitant, je veux que les journaux d'audit soient conservés 5 ans et référencent les personnes par identifiant pseudonymisé, afin qu'ils restent lisibles après purge RGPD.
56. En tant que développeur, je veux un port de publication d'événements de domaine avec un adaptateur outbox écrivant dans la même transaction que l'écriture métier, afin que les traitements asynchrones soient fiables et reprenables.

### E-mails techniques

57. En tant qu'utilisateur, je veux recevoir les e-mails de vérification, réinitialisation et invitation en français ou en arabe selon ma langue, afin de comprendre les démarches.
58. En tant que développeur, je veux qu'en développement tous les e-mails soient capturés par Mailpit sans envoi réel, afin de tester les parcours sans risque.
59. En tant qu'exploitant, je veux configurer le relais SMTP de production hors code source, afin de changer de relais sans reconstruire l'application.

### Socle technique, qualité et exploitation

60. En tant que développeur, je veux un monorepo unique (backend, workers, web, mobile, infra, docs) organisé par contexte délimité et architecture hexagonale, afin que chaque module reste testable et découplé.
61. En tant que développeur, je veux que les règles ArchUnit interdisent Spring/JPA dans `domain` et tout contournement des ports, afin que l'architecture ne s'érode pas.
62. En tant que développeur, je veux des migrations Flyway versionnées en SQL, afin que le schéma soit reproductible et relu en revue.
63. En tant que développeur, je veux une CI GitHub Actions bloquante (formatage/lint, ArchUnit, couverture ≥ 80 % code métier, complexité ≤ 10, analyse de dépendances critiques, Vitest, Playwright), afin que les régressions qualité soient arrêtées avant fusion.
64. En tant que développeur, je veux une spécification OpenAPI versionnée de l'API REST, afin que Web, mobile et tests s'appuient sur un contrat explicite.
65. En tant que développeur, je veux des traces, métriques et logs OpenTelemetry dans le backend et le worker, collectés par OTel Collector vers la pile Grafana auto-hébergée, afin d'observer le système sans SaaS.
66. En tant que développeur, je veux des jeux de démonstration fictifs (Personnes, comptes, Profils) chargés uniquement en développement et en test, afin de ne jamais mettre de données réelles dans le dépôt.
67. En tant qu'exploitant, je veux démarrer l'ensemble du socle (PostgreSQL, Keycloak, Mailpit, backend, worker, web, observabilité) avec Docker Compose, afin de disposer d'un environnement local reproductible.
68. En tant qu'exploitant, je veux un health check par composant et des redémarrages contrôlés, afin que l'état du système soit vérifiable.
69. En tant qu'équipe, je veux que la documentation (README, architecture C4, dictionnaire de données, contrats OpenAPI, procédures d'exploitation) soit versionnée avec le code, afin que le projet reste maintenable par des agents IA.
70. En tant que membre de l'équipe, je veux des tests E2E Playwright couvrant le parcours d'invitation → définition du mot de passe → connexion → MFA → autorisations, afin que la tranche verticale soit vérifiée de bout en bout.

## Implementation Decisions

### Architecture et emplacement des décisions

Toutes les décisions structurantes sont consignées dans les ADR **0018 à 0037** ; le glossaire (`GLOSSARY.md`) est la référence du vocabulaire (**Personne**, **Compte utilisateur**, **Profil**, qualités dérivées). En cas de divergence, les ADR font foi.

### Modules du backend (hexagonal)

- Un module Maven par contexte délimité : `identity` (comptes, profils, permissions, audit), `person` (**Personne** minimale), `shared` (socle technique : erreurs, outbox, sécurité, i18n, observabilité).
- Structure interne de chaque contexte : `domain` (POJO purs, aucune dépendance Spring/JPA), `application` (cas d'usage, ports entrants/sortants, frontières transactionnelles), `infrastructure` (adaptateurs REST, JPA, API Admin Keycloak, endpoint SPI, jobs/outbox). ArchUnit interdit toute dépendance framework dans `domain` et vérifie le sens des dépendances.
- Séparation stricte domaine ↔ entités JPA : les entités JPA et le mapping vivent dans l'adaptateur de persistance.

### Authentification et identité (Keycloak)

- Keycloak auto-hébergé dans Docker Compose, base PostgreSQL dédiée sur la même instance ; realm unique ; auto-inscription désactivée ; pas de fédération d'identité.
- La colonne de liaison entre l'application et Keycloak est le sujet `sub` (clé stable) porté par le **Compte utilisateur**. L'application ne stocke ni mot de passe ni secret TOTP.
- Clients OIDC : SPA Web et React Native en **Authorization Code + PKCE** (clients publics) ; l'API Spring Boot est **resource server** validant les JWT Keycloak.
- Durées et politique de mot de passe configurées dans le realm : Access Token 15 min, SSO Session Idle 30 jours, SSO Session Max 90 jours, rotation des refresh tokens, révocation à distance via API Admin ; mot de passe 12 caractères minimum, pas d'expiration périodique, Argon2id, blacklist locale de mots de passe compromis ; lien de réinitialisation 1 h à usage unique.
- MFA TOTP : obligatoire pour Administrateur et Personnel administratif, facultatif pour les autres ; codes de secours à usage unique.
- Provisionnement : l'invitation part de la fiche Personne → l'application appelle l'API Admin Keycloak pour créer l'utilisateur et déclencher l'e-mail d'action (définir mot de passe, vérifier e-mail) ; renvoi d'invitation possible ; expiration à usage unique.
- Thème Keycloak personnalisé (nom/logo de l'association, français et arabe RTL) pour connexion, MFA et mot de passe.
- E-mails d'authentification émis par Keycloak via SMTP configurable : Mailpit en développement, relais SMTP français en production (choisi au lot déploiement) ; domaine expéditeur dédié.
- Premier Administrateur : commande d'initialisation idempotente créant l'utilisateur dans Keycloak (via API Admin) et le Compte utilisateur lié par `sub` avec le Profil Administrateur ; aucun seed de production en dur.

### Modèle de domaine et autorisations

- **Personne** : entité unique portant l'identité civile (nom, prénom, date de naissance) et les coordonnées (e-mail, téléphone) ; aucune qualité stockée (pas de booléen Adhérent/Élève). Au lot 1, seules les qualités futures sont hors périmètre ; la Personne existe indépendamment d'un Compte utilisateur.
- **Compte utilisateur** : rattaché à une Personne (au plus un compte par Personne), lié au `sub` Keycloak, état actif/désactivé, date de création, invitation en attente/acceptée ; les sessions et identifiants vivent dans Keycloak.
- **Profil** : cinq valeurs — Administrateur, Personnel administratif, Intervenant, Élève / Adhérent, Parent / Responsable légal ; cumulables sur un Compte utilisateur ; le Profil « Élève / Adhérent » est attribué automatiquement à toute Personne dotée d'un compte.
- **Permissions** : catalogue déclaré dans le code par module (module, fonctionnalité, action : lecture, création, modification, suppression, validation, export) ; matrice **Profil → permissions** stockée en base, seedée par migration, historisée et auditée ; modification par l'Administrateur via l'interface (hors droits nécessaires au fonctionnement du module identité, non supprimables).
- **Contrôle d'accès** : les cas d'usage vérifient les permissions côté serveur (aucun contrôle uniquement côté front) ; les droits effectifs sont l'union des permissions des Profils du compte, bornées au périmètre du module ; les règles de périmètre métier (activités affectées, enfants rattachés…) viendront avec leurs modules.
- **API REST** versionnée (`/api/v1`), documentée par OpenAPI ; les erreurs exposent des codes stables et des messages localisés côté client (français/arabe).

### Journal d'audit et historique des connexions

- Table d'audit **append-only** : l'utilisateur PostgreSQL applicatif n'a ni UPDATE ni DELETE ; chaque entrée porte un hachage chaîné à l'entrée précédente.
- Événements du lot 1 : connexions réussies/échouées, activation/désactivation MFA, utilisation d'un code de secours, invitations envoyées/acceptées, création/désactivation de compte, changement de Profils, modification de la matrice de permissions, accès refusés significatifs.
- Les événements d'authentification arrivent par le listener SPI Keycloak → endpoint interne authentifié (secret de service hors code) → journal d'audit ; les événements Keycloak restent activés en secours.
- Conservation : journal d'audit 5 ans ; historique des connexions et journaux techniques 6 mois, purgés par le worker ; personnes référencées par identifiant pseudonymisé.
- Actions RGPD : désactivation immédiate, anonymisation/suppression des données personnelles sur demande, procédure documentée dans le module identité.

### Traitements asynchrones

- Files de jobs dans PostgreSQL (table de jobs, ordonnanceur intégré, type JobRunr ou équivalent) consommées par un worker Spring Boot séparé ; jobs idempotents, reprise après erreur, limite de tentatives, anti-doublons.
- Port de publication d'événements de domaine dans `application` ; adaptateur outbox écrivant dans la transaction du cas d'usage ; pas d'événements Spring in-process entre modules.
- Au lot 1 : purge périodique de l'historique des connexions (> 6 mois) et contrôle périodique d'intégrité de la chaîne de hachage.
- **Kafka et tout broker externe exclus** ; interface interne pour changer de broker plus tard sans toucher au métier.

### Interfaces Web et mobile

- Web React + TypeScript : espace authentifié (tableau de bord adapté aux Profils, profil, langue FR/AR avec RTL, thème clair/sombre, administration des comptes et des Personnes, matrice des permissions, journal d'audit) ; écrans de connexion/MFA/mot de passe rendus par le thème Keycloak.
- Gabarit RTL complet (direction, polices, mise en page), traductions centralisées, paramètres régionaux français (JJ/MM/AAAA, 24 h, EUR, Europe/Paris) quelle que soit la langue.
- Mobile React Native + TypeScript : squelette de monorepo uniquement, aucun écran au lot 1.

### Socle, infrastructure et qualité

- Backend Java LTS / Spring Boot, Maven multi-modules, Spring Data JPA/Hibernate, Flyway (SQL versionné), PostgreSQL ; frontend Vite/React/TypeScript ; React Native (squelette).
- Docker Compose de développement : PostgreSQL, Keycloak, Mailpit, backend, worker, web, pile d'observabilité (Grafana, Loki, Tempo, Mimir/Prometheus, OTel Collector).
- Observabilité : OpenTelemetry (traces, métriques, logs) dans backend et worker, export OTLP vers le collector.
- Monorepo GitHub privé + GitHub Actions ; secrets CI hors dépôt.
- Qualité bloquante en CI : Spotless + Checkstyle, ArchUnit (frontières + hexagonal), JaCoCo ≥ 80 % lignes et branches sur le code métier, complexité cyclomatique ≤ 10, ESLint + Prettier strict, Vitest ≥ 80 %, analyse de dépendances bloquante sur vulnérabilités critiques, Playwright E2E.
- Objectifs de performance (ADR 0026) vérifiés sur les parcours critiques : API p95 < 300 ms / p99 < 1 s hors traitements lourds ; affichage Web < 2 s ; 100 utilisateurs simultanés, 5 000 Personnes, 10 000 inscriptions ; disponibilité cible 99,5 %.
- Documentation versionnée : README, architecture C4 initiale, dictionnaire de données, OpenAPI, procédures d'exploitation.
- **Sauvegardes reportées hors MVP** (ADR 0033) : risque de perte définitive accepté ; le MVP est un environnement de mise au point, sans données réelles non reproductibles.

## Testing Decisions

**Principe** : un bon test vérifie un **comportement externe observable** (résultat d'un cas d'usage, réponse de l'API, effet en base, événement émis, accès refusé), jamais une structure interne ni une implémentation. Les tests ne doivent pas casser lors d'un refactoring interne tant que le comportement est inchangé. Aucune assertion sur des détails d'implémentation (noms de méthodes privées, formes d'objets internes).

### Niveaux et modules testés

- **Domaine (tests unitaires, sans Spring ni base)** : règles de `identity` (cumul de Profils, union des permissions, attribution automatique du Profil self-service, règle un compte par Personne, transitions de cycle de vie d'un compte/invitation) et `person` (champs obligatoires, unicité, normalisation e-mail). Ce sont les tests les plus nombreux et les plus rapides.
- **Cas d'usage applicatifs (tests unitaires avec ports simulés / doublures)** : autorisation avant action, publication d'événements via l'outbox, comportement en cas d'échec d'un port (Keycloak indisponible, etc.).
- **Architecture (ArchUnit)** : aucune dépendance Spring/JPA dans `domain` ; sens des dépendances `infrastructure → application → domain` ; pas de dépendance directe entre contextes métier ; le catalogue de permissions ne contient que des permissions déclarées.
- **Adaptateurs d'intégration (tests d'intégration avec Testcontainers)** :
  - persistance JPA + migrations Flyway sur PostgreSQL réel (schéma créé par les migrations, contraintes, seed de la matrice vérifié contre le catalogue en code) ;
  - API REST en tant que resource server Spring Security avec un jeton Keycloak de test : 200/201/403/404 selon permissions, validation des entrées, pagination, filtres ;
  - Keycloak via Testcontainers (ou realm de test) : création d'utilisateur par l'API Admin lors de l'invitation, révocation de session, validation des jetons, configuration du realm (durées, politique de mot de passe, MFA) ;
  - listener SPI : envoi d'un événement d'authentification vers l'endpoint interne, authentification du canal, écriture dans le journal d'audit ;
  - journal d'audit : table append-only (UPDATE/DELETE impossible avec le rôle applicatif), chaîne de hachage détecte une altération provoquée en test ;
  - outbox/worker : un job écrit dans la même transaction que l'écriture métier, reprise après échec, idempotence, anti-doublon, purge > 6 mois.
- **Frontend (Vitest + Testing Library, en français et en arabe)** : composants et parcours de l'espace authentifié (profil, choix de langue, RTL, thème, écrans d'administration) avec API simulée ; *snapshot* interdit comme unique vérification ; accessibilité de base (libellés, contrastes, navigation clavier) testée sur les composants essentiels.
- **E2E (Playwright)** : parcours complets sur la pile Docker Compose réelle (Keycloak + Mailpit + backend + worker + web) : première initialisation → création Personne → invitation → lecture de l'e-mail dans Mailpit → définition du mot de passe → connexion → activation MFA TOTP → connexion avec code → vérification d'un accès autorisé et d'un accès refusé (403) → révocation de session → consultation du journal d'audit → changement de langue arabe/RTL.
- **Sécurité et performance** : tests de sécurité automatisés du socle (en-têtes, CSRF/CORS selon le flux OIDC, rate limiting anti-force brute, validation des entrées, IDOR sur les endpoints d'administration) ; tests de performance sur les parcours critiques (connexion, liste Personnes, matrice des permissions, journal d'audit) contre les seuils de l'ADR 0026.

### Antériorité (prior art)

Le dépôt ne contient encore aucun code : il n'existe pas de tests antérieurs. Ce lot établit donc les patrons de test du projet (doublures de ports, Testcontainers, ArchUnit, Playwright) qui serviront de référence à tous les lots suivants.

## Out of Scope

- Toutes les qualités métier dérivées (**Adhérent**, **Élève**, **Intervenant**, **Responsable légal**) et tous les modules métier : adhérents, élèves, familles et rattachements, activités, cours, séances, groupes, inscriptions et listes d'attente, calendrier, présences/absences, adhésions et cotisations, tarification et paiements, documents et PDF, consentements, pédagogie/examens/bulletins, événements associatifs, tâches, inventaire, notifications et campagnes, statistiques et rapports, imports/exports, recherche globale, plateforme IA.
- Règles de périmètre de données métier (activités affectées à un Intervenant, enfants rattachés à un Parent) : elles arrivent avec leurs modules.
- Rôles personnalisés (le modèle de permissions les prépare, l'interface de création n'est pas au lot 1).
- Communications multicanales (SMS, push, campagnes) et e-mails métier : seuls les e-mails techniques d'authentification existent (émis par Keycloak).
- Écrans de l'application mobile (squelette uniquement).
- Déploiement en production : choix du prestataire d'infrastructure (dédié ou VM en France), relais SMTP de production, domaine, TLS, sauvegardes (ADR 0033), procédures de reprise.
- Gestion des salles, réservations, portail public, multi-établissements (hors périmètre produit §30).
- Certifications de conformité (RGPD, sécurité, accessibilité) : les bonnes pratiques sont appliquées, aucune déclaration formelle.

## Further Notes

- **Décisions de référence** : ADR 0018 (socle monorepo), 0019 (files PostgreSQL), 0020 *(remplacé par 0034)*, 0021 (permissions), 0022 (périmètre du lot), 0023 (observabilité), 0024 (hébergement auto-géré), 0025 (seuils CI), 0026 (performance), 0027 (conservation), 0028 (sessions/mots de passe), 0029 (mails techniques), 0030 (audit), 0031 (GitHub), 0032 (amorçage), 0033 (sauvegardes reportées), 0034 (Keycloak), 0035 (hexagonale), 0036 (événements/outbox), 0037 (Java 25 / Spring Boot 4.2.1). Le glossaire n'a pas été modifié par ce lot de décisions.
- **Risque connu** : l'absence de sauvegardes (ADR 0033) rend toute perte de données définitive pendant le MVP. À traiter avant toute exploitation réelle.
- **Points à préciser au lot déploiement** : prestataire d'infrastructure en France (dédié ou VM), relais SMTP français, nom de domaine, identité visuelle/logo de l'association. Les versions de référence sont Java 25 LTS et Spring Boot 4.2.1 (ADR 0037).
- **Détails laissés à l'implémentation** : structure exacte des écrans, pagination et tri des listes, format des identifiants, seuils de rate limiting précis, thème par défaut (suivi du système), jeux de démonstration.
- **Gouvernance** : la §31 de `PRODUCT_DEFINITION.md` a été mise à jour le 20/12/2026 : les points tranchés renvoient aux ADR 0018–0037, les points restants sont listés.
- **Publication** : décision d'équipe — les specs restent des fichiers dans le dépôt (`docs/specs/`) dans un premier temps, avec le statut `ready-for-agent` en tête de fichier ; migration vers GitHub Issues prévue ultérieurement (ADR 0031).
