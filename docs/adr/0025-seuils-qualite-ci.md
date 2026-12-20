# Seuils qualité et contrôles bloquants de CI

La CI bloque la fusion si l'un des contrôles suivants échoue :

- **Backend** : Spotless + Checkstyle ; **ArchUnit** pour les frontières de modules, les règles de dépendance du monorepo et l'architecture hexagonale (aucune dépendance Spring/JPA dans `domain`, dépendances vers l'intérieur — ADR 0035) ; **JaCoCo ≥ 80 %** de lignes et de branches sur le code métier (hors DTO et code généré) ; complexité cyclomatique **≤ 10** par méthode.
- **Frontend** : ESLint + Prettier en mode strict ; **Vitest ≥ 80 %** de couverture.
- **Dépendances** : analyse bloquante sur les vulnérabilités critiques (backend et npm).
- **Bout en bout** : **Playwright** dès le lot 1 sur la tranche d'authentification.

## Considered Options

- Pas de seuils chiffrés : écarté — §22.2 exige des seuils explicites, adaptés au code réel.
- SonarQube auto-hébergé : écarté pour le MVP — la combinaison JaCoCo/ArchUnit/ESLint couvre les contrôles demandés sans composant supplémentaire.

## Consequences

- Les seuils sont une base de départ : ils seront réévalués à mesure que le code réel arrive, sans jamais baisser silencieusement.
- La couverture est mesurée sur le code métier, pas sur les générateurs ni les DTO.
- Les dérogations éventuelles sont justifiées en revue de code.
