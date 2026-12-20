# Sauvegardes reportées hors du MVP

Le commanditaire a décidé qu'**aucune sauvegarde n'est mise en place pour le MVP** : sauvegardes de la base, des documents, copies externalisées, RTO/RPO et procédure de restauration sont reportés à un lot ultérieur. La §28.1 (niveau C — avancé) reste l'exigence cible, non satisfaite pendant le MVP.

## Considered Options

- Sauvegarde quotidienne complète chiffrée, rétention 30 jours, second emplacement en France, RPO 24 h / RTO 4 h : recommandée par l'agent mais reportée par le commanditaire pour le MVP.
- Sauvegarde locale non externalisée : écartée — ne satisfait pas la §28.1 et crée une fausse assurance.

## Consequences

- **Risque accepté explicitement** : pendant le MVP, une perte ou corruption du serveur entraîne une perte définitive des données. Le MVP doit être considéré comme un environnement de mise au point / démonstration : ne pas y saisir de données réelles non reproductibles avant la mise en place des sauvegardes.
- Avant toute exploitation réelle, un lot « sauvegardes » doit être réalisé (ADR 0024) et le déploiement revu.
- Les migrations Flyway et les données de démonstration permettent de reconstruire un environnement de développement, pas les données saisies en production.
