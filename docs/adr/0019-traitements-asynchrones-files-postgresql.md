# Traitements asynchrones par files portées par PostgreSQL

Les workers indépendants (§20.4) et l'ordonnanceur sont adossés à des **tables de jobs dans PostgreSQL**, consommées par un worker Spring Boot séparé dans le monorepo (ordonnanceur intégré, type JobRunr ou équivalent). L'émission d'un job se fait dans la même transaction que l'écriture métier (outbox) ; chaque job est idempotent, repris après erreur, limité en tentatives et protégé contre les doublons. Les appelants passent par une interface interne pour qu'un changement de broker n'affecte pas le code métier.

## Considered Options

- **RabbitMQ** + ordonnanceur séparé : écarté — composant d'infrastructure supplémentaire à exploiter pour une association unique.
- **Kafka** ou **Redis Streams** : écarté — disproportionné pour le volume et la charge visés.
- Traitements synchrones dans l'API : écarté — contredit l'exigence de workers indépendants et la reprise sur erreur.

## Consequences

- Aucun composant d'infrastructure en plus du PostgreSQL et du worker ; les jobs sont couverts par les sauvegardes de la base.
- La cohérence transactionnelle entre l'écriture métier et la mise en file est immédiate (pas de double écriture).
- La migration ultérieure vers un broker dédié (préparation Kubernetes) reste possible derrière l'interface interne.
- Le worker et l'API partagent la base ; les volumes devront être surveillés si les traitements lourds (imports, PDF, IA) augmentent.
- Les événements de domaine sont publiés via le port et l'outbox décrits dans l'ADR 0036 ; aucun bus d'événements séparé n'est introduit.
