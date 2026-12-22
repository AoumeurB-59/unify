---
name: parallel-tickets
description: Traite des tickets du tracker local par paires via des sous-agents en worktrees parallèles, avec branche d'intégration par paire puis branche finale de consolidation et gestion des conflits.
disable-model-invocation: true
argument-hint: "[plage ou liste de tickets, ex. 11-19 ou 11,15,12,13]"
---

# Traitement parallèle de tickets

Traite les tickets demandés **en paires**. Chaque ticket est implémenté par un sous-agent isolé dans son propre worktree Git ; les deux branches sont fusionnées dans une nouvelle branche d'intégration qui devient la base de la paire suivante. Jamais de commit sur `main`, jamais de push.

## Entrées

- Numéros ou plage de tickets dans l'argument (sinon demander).
- Tracker local : `.scratch/<feature>/issues/NN-<slug>.md` (voir `docs/agents/issue-tracker.md`). Chaque fichier porte `**Blocked by:**` et `**Status:**`.

## Choix de la paire

Un ticket est **débloqué** quand le statut de son fichier est `ready-for-agent` et que tous les tickets listés dans `Blocked by:` sont `done` dans le tracker.

1. Parmi les tickets demandés, prends les deux premiers débloqués.
2. Pour limiter les conflits de fusion, privilégie une paire qui touche des zones différentes (backend vs web) quand plusieurs combinaisons sont possibles.
3. Une paire traitée peut débloquer les suivants (ex. 11 + 15 débloquent 16) : recalcule après chaque paire.
4. Continue jusqu'à ce que tous les tickets demandés soient `done`. Si aucun ticket restant n'est débloqué, arrête et rapporte les blocages.

## Itération

### 1. Préparation (critère : worktrees propres, base saine)

- Vérifie `git branch --show-current` : la base est la dernière branche d'intégration, jamais `main`.
- `git worktree list` : supprime les worktrees résiduels (`git worktree remove <chemin>`, puis `git branch -D <branche>`), après avoir vérifié qu'ils sont propres.
- Le répertoire de travail principal ne doit pas contenir de modifications non liées aux tickets.

### 2. Lancement parallèle (critère : deux sous-agents terminés, chacun avec des commits)

Lance les deux tickets dans **le même message**, avec l'outil Agent :

- `subagent_type: "general-purpose"`
- `isolation: "worktree"` (chaque agent a sa branche `worktree-agent-*`)
- un prompt par ticket contenant :
  - la **base d'intégration** à utiliser : le harnais peut créer le worktree depuis `main` plutôt que depuis la branche courante ; le sous-agent doit d'abord vérifier `git rev-parse HEAD` et, s'il diffère de la base, exécuter `git reset --hard <base>` avant toute modification ;
  - le **chemin absolu** du fichier du ticket dans le dépôt principal (`.scratch/` est ignoré et absent des worktrees) ;
  - l'instruction de lire et suivre le `SKILL.md` du skill `implement` trouvé sous `~/.claude/plugins/` (chemin à localiser avec `find`), car ce skill a `disable-model-invocation: true` et ne peut pas être appelé par un modèle ; il utilise les skills `tdd` et `code-review` ;
  - la lecture de `PRODUCT_DEFINITION.md`, `GLOSSARY.md` et des ADR pertinentes ;
  - copier le `.env` du dépôt principal dans le worktree (`cp "<racine>/.env" .env`) ;
  - pour le web, `npm ci` dans `web/` avant les tests ;
  - interdiction de lancer `docker compose up` (ports fixes partagés entre agents) ;
  - pas de push, pas de commit sur `main`, commit sur la branche courante du worktree ;
  - rapport final : branche, commits, commandes de test et résultats, points de vigilance.

Attends la fin des deux sous-agents. Si l'un échoue, ne fusionne rien et rapporte.

### 3. Vérification et fusion (critère : branche d'intégration créée, merge et vérification verts)

- Vérifie que chaque branche de worktree contient bien des commits et que son worktree est propre.
- Crée la branche d'intégration depuis la base courante : `git switch -c integration/tickets-<a>-<b>` (ex. `integration/tickets-11-15`).
- Fusionne les deux branches `worktree-agent-*` dans cette branche. Si une branche a malgré tout été créée depuis `main` (historique divergé), cherry-picke uniquement ses commits sur la base d'intégration au lieu de la fusionner. En cas de conflit, résous-le en respectant les deux tickets.
- Relance la vérification complète selon les zones touchées : `./mvnw -B verify` si le backend/worker est touché, `npm test && npm run typecheck && npm run lint` dans `web/` si le web est touché.
- Si le merge ou la vérification échoue : conserve les branches, ne passe pas à la paire suivante, rapporte l'échec.

### 4. Nettoyage et clôture (critère : plus qu'un worktree, tickets marqués, base avancée)

- Supprime les deux worktrees et leurs branches devenues inutiles : `git worktree remove <chemin>` puis `git branch -d <branche>`.
- `git worktree list` ne doit montrer que le worktree principal.
- Passe le `**Status:**` de chaque ticket traité à `done` dans `.scratch` (fichier local, non versionné).
- La nouvelle branche d'intégration est la base de l'itération suivante.

## Branche finale de consolidation

Une fois tous les tickets demandés passés `done` :

1. Crée la branche finale (par défaut `develop`, ou `integration/tickets-<début>-<fin>`) depuis la base initiale du lot.
2. Intègre chaque branche d'intégration de paire dans l'ordre de traitement : `git merge --no-ff integration/tickets-<a>-<b>`. Si une branche est déjà contenue dans la précédente (cas d'une chaîne), le merge est sans effet ; sinon il faut la fusionner explicitement.
3. En cas de conflit :
   - liste les fichiers en conflit (`git diff --name-only --diff-filter=U`) ;
   - résous chaque conflit en conservant le comportement des deux tickets (jamais `ours` ou `theirs` en aveugle) ;
   - vérifie les numérotations de migrations Flyway en double : renumérote la migration la plus récente et mets à jour la documentation associée ;
   - `git add` les fichiers résolus, termine le merge puis relance la vérification complète.
4. Vérifie que la branche finale contient bien tous les tickets demandés, avec la vérification complète verte (`./mvnw -B verify` ; côté web `npm ci && npm test && npm run typecheck && npm run lint && npm run build`).
5. Nettoie les éventuels worktrees et branches de travail restants, puis rapporte : branches d'intégration fusionnées, conflits résolus, commits et résultats de tests.

## Garde-fous

- Aucun commit sur `main`, aucun push.
- Un seul `docker compose up` à la fois sur la machine.
- Ne supprime un worktree qu'après fusion réussie et vérification verte.
