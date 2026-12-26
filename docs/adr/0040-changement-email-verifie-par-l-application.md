# Changement d'e-mail vérifié par l'application

**Keycloak** reste le fournisseur d'identité et porte l'authentification, les mots de passe, le MFA, les sessions et l'identité de connexion (`username` = e-mail) (ADR 0034). En revanche, la **vérification d'un changement d'e-mail** d'une **Personne** est portée par l'application et le **worker** : l'API crée une demande en attente (ni `Personne.email` ni Keycloak ne changent, l'ancien e-mail reste actif) et publie dans l'**outbox** (ADR 0036), dans la transaction, un job ne portant que l'identifiant de la demande. Le worker génère un jeton à usage unique (seule son empreinte SHA-256 est conservée, expiration 24 h), envoie l'e-mail de vérification à la nouvelle adresse et une notification à l'ancienne via le relais SMTP existant (ADR 0029). La confirmation passe par une page publique du Web et un endpoint public : elle met à jour `Personne.email`, synchronise Keycloak (`email`, `username`, `emailVerified`), révoque les sessions et renvoie l'e-mail d'activation si l'invitation du **Compte utilisateur** est encore en attente. Une **Personne** sans **Compte utilisateur** voit son e-mail modifié directement par l'**Administrateur**, sans vérification.

## Considered Options

- **Changement immédiat avec vérification Keycloak (`VERIFY_EMAIL`)** : écarté — l'identifiant de connexion changerait avant la preuve de possession de la nouvelle adresse (une faute de frappe verrouille l'accès), et Keycloak ne sait envoyer son e-mail de vérification qu'à l'adresse déjà enregistrée.
- **Envoi synchrone dans la requête** : écarté — dépendance à la disponibilité du relais et latence (ADR 0029).
- **Jeton et adresses e-mail dans la charge utile du job** : écarté — la table `jobs` n'est pas purgée et conserverait un jeton valide et des données personnelles après expiration de la demande.
- **E-mail de contact distinct de l'e-mail de connexion** : écarté — deux vérités à maintenir ; `Personne.email` reste la source de vérité, synchronisée avec le `username`/`email` Keycloak à la confirmation.
- **Événement d'audit dédié à la modification effective** : écarté — l'e-mail devient un champ modifiable de la **Personne** ; `PERSON_UPDATED` avec `fields=email` garde le filtre des modifications complet, complété par `PERSON_EMAIL_CHANGE_REQUESTED` et `PERSON_EMAIL_CHANGE_CANCELLED` (jamais de valeur d'e-mail dans les détails).

## Consequences

- Les ADR 0029 et 0034 sont ajustés : Keycloak émet toujours les e-mails d'activation, de vérification d'invitation et de réinitialisation ; la vérification d'un changement d'e-mail et sa notification à l'ancienne adresse sont émises par le worker.
- Le worker acquiert l'envoi SMTP (Spring Mail) et un handler de job dont la charge utile est minimale ; le relais et l'expéditeur restent des variables d'environnement.
- Une table de demandes en attente porte la nouvelle adresse (donnée personnelle) et son empreinte de jeton ; elle est purgée à l'expiration et vidée par l'anonymisation d'une **Personne**.
- Le flux d'audit ajoute `PERSON_EMAIL_CHANGE_REQUESTED` (création ou changement de cible) et `PERSON_EMAIL_CHANGE_CANCELLED` ; la confirmation écrit `PERSON_UPDATED` (`fields=email`) au nom du demandeur d'origine.
- Aucun changement du glossaire : l'e-mail reste une coordonnée de la **Personne**, la demande en attente est un état interne.
