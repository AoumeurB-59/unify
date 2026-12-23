# Stratégie de tests : CI par PR rapide, validation réelle à la demande

Complète l'ADR 0025 sur le **rythme** des contrôles lourds (sans réduire leurs seuils).

## Contexte

La suite de tests du socle est devenue lente au fil du lot 1 :

- le `verify` backend mesure ~1 230 s (~20 min), dominés par les tests d'intégration Testcontainers : chaque classe de test démarre sa propre instance PostgreSQL (parfois Keycloak réel + Mailpit) et son propre contexte Spring (`KeycloakRealmIntegrationTest` ~278 s à lui seul, `AuditLogIntegrationTest` ~120 s…) ;
- l'analyse OWASP Dependency-Check (`-Psecurity`) télécharge la base NVD à chaque exécution ;
- un parcours Playwright complet sur la pile Docker Compose réelle (construire les images backend/worker/web — donc Maven/npm — puis démarrer PostgreSQL, Keycloak, Mailpit, backend, worker, web) dépasse largement le temps de feedback acceptable pour chaque PR.

Ces contrôles doivent rester possibles, mais pas tous à chaque PR.

## Décision

1. **CI par PR rapide et bloquante** : tests unitaires et d'intégration backend sur **pile Testcontainers mutualisée** (une instance PostgreSQL partagée, Keycloak et Mailpit mutualisés pour les tests qui en ont besoin), réutilisation du contexte Spring, parallélisme Surefire ; Vitest + Testing Library ; ESLint, Prettier, typecheck, JaCoCo ≥ 80 %, ArchUnit, Spotless, Checkstyle, `npm audit` critique ; Playwright rapide sur le build de prévisualisation **avec API interceptée** (sans Docker) couvrant les écrans d'authentification, l'espace authentifié et la bascule arabe/RTL.
2. **Parcours Playwright complet sur la pile Docker Compose réelle : à la demande uniquement.** Il est porté par un workflow GitHub Actions manuel `e2e-complet` (`workflow_dispatch`), jamais déclenché par `push` ou `pull_request`. Lancé, il reste bloquant et part d'une pile fraîche.
3. **Tests de performance (k6 + mesure d'affichage Web) : à la demande** sur la même pile réelle, via workflow manuel `performance` (`workflow_dispatch`) et commandes documentées ; leurs seuils (p95 < 300 ms, p99 < 1 s, affichage < 2 s) restent bloquants à l'exécution.
4. **Analyse des dépendances backend (OWASP Dependency-Check) : hors chemin PR**, en workflow planifié et manuel bloquant ; `npm audit --audit-level=critical` reste sur chaque PR.

## Options considérées et écartées

- **Tout garder bloquant à chaque PR** : temps de boucle rédhibitoire, incite à contourner la CI.
- **Filtres de chemins seuls** : ne règlent pas la durée du job backend (~20 min) ni le coût du build Docker à chaque PR touchant le code.
- **E2E réel seulement en nocturne** : diffère la détection sans permettre de le déclencher à la demande avant une livraison.
- **Retirer les tests lourds** : écarté — les seuils de l'ADR 0025 et 0026 restent exigés.

## Conséquences

- Le feedback par PR redescend à quelques minutes (cible à mesurer et suivre après mutualisation des conteneurs).
- La tranche verticale réelle et les seuils de performance restent vérifiés, mais sur décision explicite (workflow manuel) et dans un workflow planifié pour les dépendances : une régression d'intégration Web ↔ Keycloak ↔ backend n'est détectée qu'au prochain lancement manuel/planifié.
- Les dérogations aux rythmes de l'ADR 0025 sont celles décrites ci-dessus ; aucun seuil de couverture, d'architecture ou de qualité n'est abaissé.
- La création d'un nouveau test doit viser le niveau le plus rapide qui couvre le comportement (unitaire → intégration sur pile mutualisée → navigateur rapide → E2E réel à la demande).
