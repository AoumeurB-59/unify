# Amorçage du premier Administrateur

Aucune auto-inscription n'existe (glossaire). Le tout premier **Compte utilisateur** Administrateur est créé par une **commande d'initialisation** exécutée au déploiement, qui crée l'utilisateur dans **Keycloak** (via l'API Admin, avec lien d'activation à usage unique — ADR 0034) **et** le Compte utilisateur correspondant (lié par `sub`, avec le Profil Administrateur) dans l'application. Aucun compte ni mot de passe n'est codé en dur en production ; les données de démonstration (comptes, personnes fictives) ne sont chargées qu'en développement et en test.

## Considered Options

- Seed SQL avec mot de passe par défaut en production : écarté — secret par défaut inacceptable.
- Assistant d'installation dans l'interface Web : écarté — surface d'attaque sur un système non encore protégé.

## Consequences

- La commande est idempotente : relancée alors qu'un Administrateur existe, elle ne crée rien (ou signale l'état).
- Le lien ou mot de passe d'activation initial expire comme une invitation (ADR 0021).
- La création des comptes suivants passe uniquement par l'invitation par un Administrateur.
