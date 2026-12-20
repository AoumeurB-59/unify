# Mails techniques du lot 1 : SMTP configurable et envoi par le worker

Les e-mails techniques du lot 1 (vérification d'adresse, réinitialisation de mot de passe, invitation) sont émis par **Keycloak** (ADR 0034) via un **transport SMTP configurable** : **Mailpit** en développement (capture locale, aucun envoi réel) et un **relais SMTP français** en production, avec domaine expéditeur dédié ; le relais précis sera choisi au lot déploiement. Les modèles sont traduits en français et en arabe (thème Keycloak). Les futurs e-mails métier (campagnes, notifications) passeront, eux, par des jobs du worker.

## Considered Options

- Envoi synchrone dans la requête : écarté — latence et couplage à la disponibilité du relais.
- Service transactionnel SaaS étranger (type SendGrid/Mailgun) : écarté — flux de données et souveraineté.
- Serveur SMTP entièrement auto-hébergé : écarté pour le MVP — délivrabilité difficile ; un relais français reste maîtrisé.

## Consequences

- Les e-mails d'authentification sont envoyés par Keycloak ; les futurs envois métier bénéficieront de la reprise et de l'idempotence des files PostgreSQL (ADR 0019).
- En développement, tous les e-mails sont inspectables dans Mailpit, sans risque d'envoi réel.
- Le relais de production et le domaine expéditeur sont des paramètres d'environnement, hors code source.
