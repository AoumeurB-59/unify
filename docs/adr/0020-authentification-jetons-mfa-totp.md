# Authentification par jetons et MFA TOTP

> **Statut : remplacé par l'ADR 0034 (authentification déléguée à Keycloak).**

L'authentification retenue est **e-mail + mot de passe** avec vérification d'adresse e-mail et réinitialisation de mot de passe. Web et mobile consomment la même API REST : un **jeton d'accès JWT courte durée** signé, accompagné d'un **jeton de rafraîchissement opaque** stocké haché en base, **rotatif** (le rejeu d'un ancien jeton est détecté) et **révocable**. Sont prévus l'historique des connexions, la déconnexion à distance, l'expiration des sessions et la protection contre les tentatives répétées. Le MFA est un **TOTP** (application d'authentification) avec **codes de secours** à usage unique : obligatoire pour **Administrateur** et **Personnel administratif**, facultatif pour Intervenant, Élève / Adhérent et Parent / Responsable légal. Contrôles assurés par Spring Security.

## Considered Options

- **Sessions serveur** (cookie) : écarté — moins adapté à l'application mobile et à l'API commune.
- **Serveur d'autorisation OAuth2/OIDC** (Spring Authorization Server ou Keycloak) : écarté — surcoût d'exploitation sans besoin de fédération d'identité.
- **MFA par e-mail** : écarté — dépend d'un canal e-mail et protège moins fort les comptes à privilèges.
- **TOTP obligatoire pour tous les profils** : écarté — friction disproportionnée pour les élèves et les parents.

## Consequences

- Un jeton d'accès volé reste exploitable au plus jusqu'à son expiration courte ; la révocation immédiate passe par le jeton de rafraîchissement et la liste de révocation.
- Aucune dépendance à un fournisseur SMS ou payant pour le MFA.
- Les codes de secours sont affichés une seule fois à l'activation et remplacés à la régénération.
- Les comptes sans MFA obligatoire peuvent l'activer volontairement.
