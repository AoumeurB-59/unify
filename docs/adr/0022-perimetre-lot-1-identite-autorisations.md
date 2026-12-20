# Périmètre du lot 1 : socle, identité, autorisations et Personne minimale

Le lot 1 livre une tranche verticale testable de bout en bout : le **socle technique** (monorepo, Docker Compose, CI, migrations, jobs, observabilité, i18n FR/AR avec RTL), le module **Identité / Authentification / Autorisations** (comptes invités par l'Administrateur, MFA, jetons, cinq profils cumulables, matrice de permissions, audit des actions sensibles, données fictives de démonstration) et l'entité **Personne** minimale — identité civile (nom, prénom, date de naissance) et coordonnées (e-mail, téléphone) — avec une administration minimale (créer, consulter) pour rattacher les comptes, conformément à l'ADR 0001. Interfaces livrées : API REST versionnée avec OpenAPI ; Web en français et arabe/RTL (écrans de connexion, MFA et mot de passe portés par le thème Keycloak — ADR 0034 ; espace applicatif avec profil, langue, thème clair/sombre, administration des comptes et des Personnes) ; l'application mobile n'est qu'un squelette de monorepo. **Hors lot 1** : toutes les qualités métier (Adhérent, Élève, Intervenant, Responsable légal) et tous les modules métier, les communications multicanales (hors e-mails techniques de vérification/réinitialisation/invitation), les PDF, l'IA, les rapports, le déploiement en production.

## Considered Options

- **Socle seul** : écarté — pas de tranche verticale réellement testable de bout en bout.
- **Socle + identité + premier parcours métier** : écarté — les règles métier concernées sont encore ouvertes (§31).
- **Reporter Personne et accrocher temporairement le compte à des données d'identité** : écarté — dette immédiate sur la fondation de tous les modules.

## Consequences

- Les lots suivants réutilisent Personne, les profils et les permissions sans refonte.
- Les périmètres de données des profils (activités affectées, enfants rattachés) ne sont posés que lorsque leurs modules existent.
- Le lot se termine par des tests d'intégration API/BDD (Testcontainers) et des parcours E2E Playwright sur la tranche d'authentification.
