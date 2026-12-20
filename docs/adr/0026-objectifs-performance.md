# Objectifs de performance : niveau C — avancé

La question 64 (§31) est tranchée : le niveau retenu est **C — avancé**, avec les objectifs chiffrés suivants pour une association unique (volumétrie de référence : quelques milliers de Personnes, quelques centaines de comptes, dizaines d'utilisateurs simultanés en pointe) :

- **API** : latence p95 < 300 ms et p99 < 1 s hors traitements lourds (imports, génération de PDF, IA) ;
- **Web** : affichage du contenu principal < 2 s sur connexion correcte ;
- **Capacité** : 100 utilisateurs simultanés, 5 000 Personnes, 10 000 inscriptions ;
- **Disponibilité cible** : 99,5 % hors maintenance planifiée.

## Considered Options

- **A — standard** : pas d'objectifs chiffrés — écarté, incohérent avec le niveau global du produit.
- **B — optimisée** : exigences mesurées mais modestes — écarté au profit du niveau C.
- **D — professionnelle** : cache et indexation poussés, tests de charge réguliers — écarté, disproportionné pour une association unique.

## Consequences

- Les tests de performance et de non-régression (§22.1) vérifient ces seuils sur les parcours critiques.
- Les traitements lourds passent par les workers (ADR 0019) et ne sont pas comptés dans la latence API.
- Les objectifs sont mesurés avec OpenTelemetry (ADR 0023) et réévalués si la volumétrie réelle diverge.
