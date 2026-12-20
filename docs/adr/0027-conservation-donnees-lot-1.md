# Conservation des données du lot 1

Durées retenues pour le lot 1 : l'**historique des connexions** et les journaux techniques sont conservés **6 mois** (aligné sur les recommandations CNIL) ; le **journal d'audit des actions sensibles** est conservé **5 ans** ; un compte est désactivé immédiatement à la demande, et les données personnelles sont anonymisées ou supprimées selon la procédure RGPD du module identité. Les durées propres aux modules métier (financier, pédagogique, documents) seront fixées avec chacun d'eux.

## Considered Options

- Conservation illimitée : écartée — principe de minimisation RGPD.
- Durées identiques pour tous les journaux : écartée — un journal de connexion n'a pas la même finalité qu'une trace d'action sensible.

## Consequences

- La purge des historiques est planifiée (traitement périodique) et testée.
- Les actions RGPD (accès, rectification, effacement, portabilité) disposent d'un point d'entrée dans le module identité.
- Le journal d'audit doit rester lisible pendant toute sa durée de conservation malgré la purge des données personnelles associées (référence pseudonymisée).
