# Authentification déléguée à Keycloak

**Keycloak auto-hébergé** (Docker Compose, base PostgreSQL dédiée sur la même instance) est le fournisseur d'identité de l'application. Il porte **uniquement l'authentification** : utilisateurs, identifiants, mots de passe, MFA TOTP et codes de secours, sessions, vérification d'e-mail des invitations et réinitialisations. L'application conserve le **Compte utilisateur** (lié au sujet Keycloak `sub`, clé de liaison stable), les **Profils** cumulables, la matrice de permissions (ADR 0021) et le journal d'audit (ADR 0030) ; elle ne stocke ni mot de passe ni secret TOTP. La vérification d'un changement d'e-mail d'une **Personne** fait exception : elle est portée par l'application et le worker (ADR 0040), Keycloak restant synchronisé à la confirmation.

- **Flux** : Authorization Code + PKCE avec clients publics — SPA React (Web) et React Native (mobile) via une bibliothèque OIDC standard ; l'API Spring Boot est un **resource server** qui valide les JWT Keycloak. Pas de BFF, pas de secret embarqué.
- **Provisionnement** : l'invitation part de l'application (fiche Personne) ; l'API Admin Keycloak crée l'utilisateur et déclenche l'e-mail d'action (définir le mot de passe, vérifier l'e-mail). Auto-inscription désactivée. Le premier Administrateur est créé par la commande d'initialisation dans Keycloak **et** dans l'application (ADR 0032).
- **Thème** : thème Keycloak personnalisé (nom/logo de l'association, français et arabe avec RTL) dès le lot 1 pour les écrans de connexion, MFA et mot de passe oublié.
- **Durées et mots de passe** : transposition de l'ADR 0028 dans la configuration du realm — Access Token Lifespan 15 min, SSO Session Idle 30 jours, SSO Session Max 90 jours, rotation des refresh tokens activée, révocation à distance par l'API Admin ; mot de passe 12 caractères minimum, pas d'expiration périodique, Argon2id, liste locale de mots de passe compromis (blacklist Keycloak).
- **Audit** : un **listener d'événements Keycloak (SPI)** du monorepo envoie les événements (connexions réussies/échouées, MFA, codes de secours, réinitialisations) à un endpoint interne authentifié de l'application, qui les écrit dans le journal append-only à chaîne de hachage ; les événements restent aussi activés côté Keycloak en secours.

## Considered Options

- **Jetons et MFA maison** (ADR 0020) : remplacé par le choix du commanditaire.
- **Spring Authorization Server** ou autre IdP : non retenu.
- **Profils en realm roles Keycloak** : écarté — le modèle métier et les permissions restent dans l'application, indépendants du fournisseur d'identité.
- **Polling de l'API Admin** pour l'audit : écarté — latence et perte de temps réel.
- **BFF ou client confidentiel mobile** : écarté — l'API reste sans état, aucun secret embarqué.

## Consequences

- L'ADR 0020 est remplacé ; les ADR 0021, 0022, 0024, 0028, 0029, 0030 et 0032 sont ajustés en conséquence.
- Keycloak est un composant d'infrastructure supplémentaire à exploiter et à mettre à jour ; sa base est couverte par le même report de sauvegardes que le reste du MVP (ADR 0033).
- Les identifiants de service de l'API Admin Keycloak sont des secrets hors code source (ADR 0021/0031).
- La désactivation ou suppression d'un compte doit être faite dans Keycloak via l'API Admin et dans l'application ; le `sub` reste la clé de liaison.
- Les événements d'authentification transitent par le SPI : en cas d'indisponibilité de l'application, les événements Keycloak restent consultables en secours.
- La vérification d'un changement d'e-mail est portée par l'application et le worker (ADR 0040) ; Keycloak ne fait que synchroniser l'identité de connexion et révoquer les sessions.
