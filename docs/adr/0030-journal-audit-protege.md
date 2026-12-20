# Journal d'audit : périmètre et protection contre l'altération

Le journal d'audit du lot 1 enregistre (les événements d'authentification arrivant via le listener SPI Keycloak, ADR 0034) : connexions réussies et échouées, activation/désactivation du MFA, utilisation d'un code de secours, invitations envoyées et acceptées, création/désactivation de compte, changement de profils, modification de la matrice de permissions. La table est **append-only** (l'utilisateur applicatif ne dispose ni d'UPDATE ni de DELETE) et chaque entrée est liée à la précédente par une **chaîne de hachage**, permettant de détecter toute modification a posteriori.

## Considered Options

- Table ordinaire avec droits complets pour l'application : écartée — altérable par une compromission de l'application.
- Export immédiat vers un stockage externe WORM : écarté pour le MVP — complexité d'exploitation supplémentaire.
- Journal applicatif (fichier/log) seul : écarté — pas de garantie d'intégrité ni de requêtabilité.

## Consequences

- Toute tentative de mise à jour ou suppression par l'application échoue au niveau des droits PostgreSQL.
- Un contrôle périodique (commande ou job) vérifie l'intégrité de la chaîne de hachage.
- Le journal référence les personnes par identifiant pseudonymisé pour rester lisible après purge RGPD (ADR 0027).
