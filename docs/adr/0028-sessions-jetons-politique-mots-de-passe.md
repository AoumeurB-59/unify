# Durées de session, jetons et politique de mot de passe

> **Transposé dans la configuration du realm Keycloak (ADR 0034) : Access Token Lifespan, SSO Session Idle, SSO Session Max, politique de mot de passe et durée des liens d'action.**

Valeurs retenues : **jeton d'accès 15 minutes** ; **session inactive 30 jours** avec rotation des jetons de rafraîchissement et **plafond absolu de 90 jours** ; **mot de passe de 12 caractères minimum** (phrase de passe acceptée), pas de changement périodique imposé, refus des mots de passe compromis via une **liste locale** (aucun appel externe), hachage **Argon2id** ; **lien de réinitialisation valable 1 heure**, à usage unique.

## Considered Options

- Jeton d'accès de longue durée : écarté — fenêtre d'exploitation trop large en cas de vol.
- Jeton de rafraîchissement sans plafond absolu : écarté — une session peut vivre indéfiniment.
- Changement de mot de passe imposé tous les N mois : écarté — pratique déconseillée par les référentiels actuels (ANSSI/OWASP).
- Vérification des mots de passe compromis en ligne (HIBP) : écartée — flux sortant incompatible avec le contrôle des flux et la souveraineté ; liste locale mise à jour périodiquement.

## Consequences

- La rotation détecte le rejeu d'un jeton de rafraîchissement et révoque la famille de jetons concernée.
- La liste locale de mots de passe compromis est une donnée de configuration versionnée dans l'infrastructure.
- Les paramètres Argon2id sont documentés et réévalués selon les recommandations courantes.
