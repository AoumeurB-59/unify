# Mails techniques du lot 1 : SMTP configurable et envoi par le worker

Les e-mails techniques du lot 1 (vérification d'adresse à l'invitation, réinitialisation de mot de passe, invitation) sont émis par **Keycloak** (ADR 0034) via un **transport SMTP configurable** : **Mailpit** en développement (capture locale, aucun envoi réel) et un **relais SMTP français** en production, avec domaine expéditeur dédié ; le relais précis sera choisi au lot déploiement. Les modèles sont traduits en français et en arabe (thème Keycloak). La vérification d'un changement d'e-mail d'une **Personne** et sa notification à l'ancienne adresse font exception : elles sont émises par le **worker** via le même relais SMTP (ADR 0040). Les futurs e-mails métier (campagnes, notifications) passeront, eux aussi, par des jobs du worker.

## Considered Options

- Envoi synchrone dans la requête : écarté — latence et couplage à la disponibilité du relais.
- Service transactionnel SaaS étranger (type SendGrid/Mailgun) : écarté — flux de données et souveraineté.
- Serveur SMTP entièrement auto-hébergé : écarté pour le MVP — délivrabilité difficile ; un relais français reste maîtrisé.

## Consequences

- Les e-mails d'authentification sont envoyés par Keycloak, à l'exception de la vérification d'un changement d'e-mail et de sa notification à l'ancienne adresse, émises par le worker (ADR 0040) ; les futurs envois métier bénéficieront de la reprise et de l'idempotence des files PostgreSQL (ADR 0019).
- En développement, tous les e-mails sont inspectables dans Mailpit, sans risque d'envoi réel.
- Le relais de production et le domaine expéditeur sont des paramètres d'environnement, hors code source.
