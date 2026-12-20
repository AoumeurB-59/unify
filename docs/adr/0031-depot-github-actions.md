# Dépôt : GitHub privé et GitHub Actions

Le monorepo est hébergé dans un **dépôt GitHub privé**, avec **GitHub Actions** pour la CI/CD. Aucune donnée personnelle réelle de l'association ne se trouve dans le dépôt (jeux de démonstration fictifs uniquement).

## Considered Options

- **GitLab** (cloud UE ou auto-hébergé) : écarté pour le MVP.
- **Forgejo/Gitea** auto-hébergé : écarté — charge d'exploitation supplémentaire.

## Consequences

- CI gratuite et bien outillée pour les agents IA ; une migration ultérieure reste possible puisque le dépôt est un simple Git.
- Les secrets de déploiement sont stockés dans les secrets GitHub Actions, jamais dans le dépôt.
- Les données de production (base, documents, sauvegardes) restent hors GitHub, en France (§25).
