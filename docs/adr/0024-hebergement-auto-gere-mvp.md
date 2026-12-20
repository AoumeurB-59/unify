# Hébergement auto-géré pour le MVP

Pour le MVP, l'hébergement est **entièrement auto-géré** sur une infrastructure en France (serveur dédié ou machine virtuelle louée nue) : PostgreSQL, reverse proxy et TLS, stockage des documents, sauvegardes externalisées et gestion des secrets sont opérés par l'équipe. **Aucun service managé** n'est utilisé ; l'orchestration reste Docker Compose, avec une migration Kubernetes possible plus tard.

## Considered Options

- **Scaleway Paris** avec services managés (PostgreSQL managé, stockage objet, secrets) : recommandé par l'agent mais écarté par le commanditaire pour le MVP.
- **OVHcloud** avec services managés : même écart.
- **Dédié auto-géré** : retenu.

## Consequences

- Souveraineté et maîtrise maximales, coût direct maîtrisé, aucune dépendance à un prestataire de services managés.
- L'exploitation (mises à jour, sauvegardes, supervision, renouvellement TLS) repose sur l'équipe ; les procédures doivent être documentées (§23).
- L'infrastructure auto-gérée inclut aussi Keycloak et sa base (ADR 0034), à exploiter et à mettre à jour.
- Les sauvegardes sont reportées hors du MVP (voir ADR 0033) : la §28.1 reste l'exigence cible non satisfaite pendant le MVP, avec le risque de perte définitive accepté explicitement.
- Le prestataire d'infrastructure (dédié ou VM) reste à préciser ; il doit être situé en France (§25).
