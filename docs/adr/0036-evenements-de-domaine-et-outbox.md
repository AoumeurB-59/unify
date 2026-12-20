# Événements de domaine par outbox et port applicatif

Dans l'architecture hexagonale (ADR 0035), les modules ne communiquent pas par événements Spring in-process : `application` déclare un **port de publication d'événements de domaine** ; l'adaptateur **outbox** écrit l'événement dans la table de jobs PostgreSQL (ADR 0019) **dans la transaction du cas d'usage** ; le worker consomme et exécute les **handlers**, idempotents, avec reprise et protection contre les doublons. Au lot 1, l'outbox ne porte que les **traitements périodiques** du worker : purge de l'historique des connexions de plus de 6 mois (ADR 0027) et vérification périodique de la chaîne de hachage du journal d'audit (ADR 0030). Les **événements d'authentification Keycloak** ne passent pas par l'outbox : c'est un flux entrant dédié (listener SPI → endpoint interne authentifié → journal d'audit, ADR 0034). **Kafka n'est pas nécessaire** : l'échelle du produit, le monolithe modulaire et l'hébergement auto-géré du MVP ne le justifient pas ; un changement de broker futur resterait possible derrière le port.

## Considered Options

- **Événements Spring in-process entre modules** : écarté — couplage implicite entre modules, aucune trace ni reprise en cas d'échec.
- **Kafka** : écarté (déjà ADR 0019) — disproportionné, coût d'exploitation important sur un serveur auto-géré sans sauvegardes.
- **Appels synchrones entre modules pour des effets de bord** : écarté — couplage et latence dans la requête ; les effets de bord passent par l'outbox.
- **Polling de l'API Admin Keycloak** : écarté — préférer la poussée SPI.

## Consequences

- Les modules restent découplés : un module publie, un handler consomme ; aucune dépendance directe d'un module vers un autre.
- Les effets de bord sont exécutés une fois, de façon traçable et reprenable, sans double écriture.
- Les modules suivants (notifications événementielles §6.2, tâches déclenchées par règles — ADR 0016, PDF, imports, IA) réutiliseront le même port et le même worker sans nouvelle infrastructure.
- Les événements métier d'un module ne quittent pas le monorepo ; seule la sortie vers un futur broker passerait par l'adaptateur.
