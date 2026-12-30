---
name: parallel-tickets
description: Traite des tickets du tracker local par lots de un ou deux tickets via des sous-agents en worktrees parallèles, avec intégration linéaire (un commit par ticket, sans merge), estimation des durées par ticket et historique de calibration.
disable-model-invocation: true
argument-hint: "<feature> [plage ou liste de tickets, ex. polices-design-system 01-04 ou 11-19]"
---

# Traitement parallèle de tickets

Traite les tickets demandés par **lots de un ou deux tickets** selon le front de déblocage : quand deux tickets sont débloqués, chacun est implémenté par un sous-agent isolé dans son propre worktree Git, puis leurs changements sont intégrés linéairement dans une nouvelle branche d'intégration — **un commit par ticket, sans commit de merge** ; quand un seul ticket est débloqué, il est implémenté par un unique sous-agent isolé et intégré de la même façon. Chaque lot avance ensuite **`develop` par fast-forward** : `develop` reste linéaire à la fin de chaque lot et peut être rebasé sur `main` sans résolution de merge commits. Jamais de commit sur `main`, jamais de push.

Avant chaque lot, affiche une **estimation de durée par ticket** fondée sur l'historique des lots précédents ; après chaque lot, enregistre les durées réelles dans l'historique pour améliorer les estimations suivantes.

## Entrées

- Numéros ou plage de tickets dans l'argument (sinon demander).
- Tracker local : `.scratch/lot-<N>/<feature>/issues/NN-<slug>.md` (voir `docs/agents/issue-tracker.md`). L'argument `<feature>` est résolu en cherchant ce nom de dossier sous `.scratch/lot-*/` ; un chemin explicite peut aussi être fourni. Chaque fichier porte `**Blocked by:**` et `**Status:**`.
- Historique de calibration : `.scratch/parallel-tickets/history.jsonl` (local, ignoré par Git). Une ligne JSON par ticket traité.

## Choix du lot

Un ticket est **débloqué** quand le statut de son fichier est `ready-for-agent` et que tous les tickets listés dans `Blocked by:` sont `done` dans le tracker.

1. Parmi les tickets demandés, prends les deux premiers débloqués. S'il n'y en a qu'un seul, le lot se limite à ce ticket (traitement solo).
2. Pour limiter les conflits d'intégration, privilégie une paire qui touche des zones différentes (backend vs web) quand plusieurs combinaisons sont possibles.
3. Un lot traité peut débloquer les suivants (ex. 11 + 15 débloquent 16) : recalcule après chaque lot.
4. Continue jusqu'à ce que tous les tickets demandés soient `done`. Si aucun ticket restant n'est débloqué, arrête et rapporte les blocages.

## Estimation du lot (avant lancement)

Affiche cette estimation **avant** de lancer les sous-agents du lot, et conserve-la pour la comparer aux durées réelles à l'étape 4.

Méthode :

1. **Classer chaque ticket** par `kind` (réutilise les catégories de l'historique : par ex. `socle-configurable`, `theme-statique`, `bibliotheque-ui`, `refonte-ecrans`, `docs-verification`, `backend-migration`).
2. **Baseline historique** : lis `.scratch/parallel-tickets/history.jsonl` s'il existe. Pour chaque ticket, prends les tickets comparables (même `kind`, même zone du dépôt) et calcule la **médiane** et l'intervalle **P25–P75** de `actual_agent_min` (P25/P75 : quartiles par position dans la liste triée). Si la catégorie a moins de 3 échantillons, utilise la médiane de tous les tickets d'implémentation avec un coefficient de catégorie explicite (par ex. ×0,5 pour `docs-verification`, ×1,1 pour un nouveau socle/bibliothèque), et baisse la confiance.
3. **Ajustements explicites** : ajuste la fourchette selon la surface prévisible du ticket (nombre d'écrans/composants/fichiers, fichiers de test concernés, nouvelles dépendances, complexité RTL/accessibilité/dialogues, nombre probable de cycles revue + vérification complète). Chaque ajustement est écrit dans la colonne « Ajustements » ; reste modéré et arrondis la fourchette à 5 ou 10 minutes.
4. **Confiance** : `haute` (≥ 5 échantillons comparables), `moyenne` (3–4), `faible` (< 3 ou historique absent).
5. **Coûts annexes** : ajoute l'intégration estimée par lot (médiane de `integration_min` des lots de l'historique, dédupliquée par `lot` ; à défaut 10–15 min). Pour une paire, la **durée d'horloge du lot** est `max(estimations agents) + intégration` ; pour un solo, `estimation agent + intégration`.
6. **Si l'historique est absent** : base l'estimation sur l'expérience du dépôt et indique `confiance faible`, sans inventer de statistiques.

Format d'affichage :

```
## Estimation du lot <a>-<b> (historique : <N> tickets)
| Ticket | Catégorie | Base historique | Ajustements | Estimé | Confiance |
| <id> <titre> | <kind> | médiane X min (P25–P75, n=Y) | ... | [min–max] min | <...> |
Horloge lot : ~[min–max] min (agents en parallèle : max ; solo : somme) + intégration ~Z min → fin estimée ~[min–max] min
```

## Contention machine (anti-allongement)

Les sous-agents parallèles, la pile de développement et les suites de tests complètes saturent CPU, RAM et disque : timeouts, échecs de tests non liés, voire arrêt des commandes en arrière-plan par le gestionnaire de mémoire. Appliquer systématiquement ces mesures :

- **Pile de développement arrêtée pendant les lots d'implémentation** : avant de lancer les sous-agents, exécute `docker compose --env-file .env stop` (volumes conservés, Docker Desktop reste actif). Ne relance la pile (`docker compose --env-file .env up -d --wait`) que pour la validation manuelle du ticket qui en a besoin (en général le dernier ticket de documentation/validation), puis arrête-la à nouveau avant la vérification complète. Jamais `docker compose down -v`.
- **Sous-agents : tests ciblés uniquement** :
  - backend : tests ciblés (`./mvnw -B test -Dtest=<Classes>` ou `-pl <module> -am`), **jamais** `./mvnw -B verify` ;
  - web : vérifications rapides autorisées (`npm test -- <fichiers>`, `npm run typecheck`, `npm run lint`), pas `npm run build` sauf besoin explicite du ticket ;
  - la vérification complète (`./mvnw -B verify`, `npm run build`) est réservée à l'étape 3 et à la vérification finale, exécutée par l'orchestrateur.
- **Une seule vérification lourde à la fois** : ne lance jamais Maven et Web en parallèle, ni deux `npm ci` simultanés avec une suite Maven. En intégration/vérification finale, exécute les suites séquentiellement et de préférence au premier plan ; si une commande longue tourne en arrière-plan, vérifie son code de sortie et sa sortie complète (elle peut être tuée par le gestionnaire de mémoire), puis relance-la si nécessaire.
- **Machine éveillée pendant les longues vérifications** : garde `utils/keep-awake.ps1` (dossier `utils/` ignoré par Git) qui appelle `SetThreadExecutionState(0x80000001)` toutes les 60 s, sans modifier les réglages d'alimentation Windows. S'il est absent, crée-le :

  ```powershell
  $signature = @'
  [DllImport("kernel32.dll", SetLastError = true)]
  public static extern uint SetThreadExecutionState(uint esFlags);
  '@
  Add-Type -MemberDefinition $signature -Name Native -Namespace Win32
  while ($true) {
    [Win32.Native]::SetThreadExecutionState(0x80000001) | Out-Null
    Start-Sleep -Seconds 60
  }
  ```

  Lance-le en arrière-plan avec `powershell -NoProfile -ExecutionPolicy Bypass -File utils/keep-awake.ps1` avant une longue vérification et arrête-le à la fin de la session ; il peut lui-même être arrêté par le gestionnaire de mémoire, ce n'est pas une garantie.

## Stabilisation des tests Web volumineux (anti-flakiness)

Un fichier de test Web est **à risque** s'il cumule au moins deux des critères suivants : plus de 25 tests ou 400 lignes, rendu de page ou de plusieurs composants complets, nombreuses séquences `userEvent.type`/`userEvent.click`, frappes de chaînes longues ou dans des boucles, test isolé de plus de 2,5 s (ou plus de la moitié du timeout par défaut), timeout ou échec non reproductible seul en suite complète.

Pour ces fichiers :

- **Sous-agents** : éviter les frappes longues via `userEvent.type` quand le clavier n'est pas ce qui est testé (préférer `fireEvent.change` pour remplir un champ) ; poser un timeout explicite (par exemple `15_000` ou `20_000` ms) sur les tests lourds ; ne jamais utiliser un timeout pour masquer un test anormalement lent (signaler un test > 10 s seul) ; éviter qu'un test annulé par timeout ne contamine le suivant (états et `userEvent` indépendants) ; au-delà d'environ 30 tests ou 500 lignes dans un même fichier, envisager un découpage par domaine ou signaler la dette dans le rapport.
- **Intégration** : avant la suite Web complète, relancer seuls les fichiers de test Web touchés par le lot. La configuration Vitest du dépôt plafonne déjà les workers (`maxWorkers`) et relève le timeout global (`testTimeout`) ; en complément, la suite complète d'intégration peut être lancée avec `npm test -- --maxWorkers=2`. En cas d'échec en suite complète, relancer seuls les fichiers en échec : s'ils passent seuls et que l'échec était un timeout, le classer comme **flaky sous charge** ; s'il a été touché par le ticket, appliquer une stabilisation ciblée dans le commit unique du ticket ; sinon le signaler. Ne faire qu'**une seule relance complète** après stabilisation ou avec des workers réduits ; tout échec reproductible seul ou toute assertion fonctionnelle en échec reste bloquant.
- **Interdits** : supprimer un test, le marquer `skip` ou ajouter un `retry` global pour faire passer la suite ; tout classement flaky doit être justifié dans le rapport et dans `notes`.
- **Historique** : consigner dans `notes` le fichier/test flaky, le timeout et la stabilisation appliquée ; renseigner éventuellement la clé `flaky_tests` (tableau de chaînes).

## Itération

### 1. Préparation (critère : worktrees propres, base saine, pile de développement arrêtée)

- Vérifie `git branch --show-current` : la base est `develop` (ou la dernière branche d'intégration si `develop` n'est pas encore avancé), jamais `main`.
- **Alignement de `develop` sur `main` après une fusion de PR** : exécute `git fetch origin` puis vérifie `git merge-base --is-ancestor origin/main develop`. Si ce n'est pas le cas, aligne `develop` avant de lancer le moindre sous-agent : `git switch develop && git merge --ff-only origin/main` quand `develop` est simplement en retard, ou, si `main` et `develop` portent les mêmes changements avec des hashes différents (historique réécrit par un *rebase/squash and merge* GitHub), rejoue uniquement les commits propres au lot sur `origin/main` avec `git rebase --onto origin/main <dernier commit dupliqué ou point commun> develop`, vérifie que l'arbre final est identique avant de pousser avec `git push --force-with-lease origin develop`. Sans cet alignement, la PR `develop -> main` peut être *mergeable* mais refusée au *rebase and merge* (« This branch cannot be rebased due to conflicts ») car GitHub rejoue les commits dupliqués par-dessus les mêmes fichiers déjà présents sur `main`. Ne force jamais `main` ; ne purge que des doublons dont l'équivalence avec `main` a été vérifiée (`git diff`/`git cherry`).
- `git worktree list` : supprime les worktrees résiduels (`git worktree remove <chemin>`, puis `git branch -D <branche>`), après avoir vérifié qu'ils sont propres.
- Le répertoire de travail principal ne doit pas contenir de modifications non liées aux tickets.
- Arrête la pile de développement si elle tourne : `docker compose --env-file .env stop` (volumes conservés, Docker Desktop reste actif). Signale-le dans le compte rendu.

### 2. Lancement des sous-agents (critère : un ou deux sous-agents terminés, chacun avec des commits)

Lance le lot avec l'outil Agent :

- **lot de deux tickets** : lance les deux tickets dans **le même message**, avec un appel Agent par ticket ;
- **lot d'un seul ticket** : lance un unique appel Agent avec la même tâche type.

Chaque ticket est confié à un sous-agent avec :

- `subagent_type: "general-purpose"`
- `isolation: "worktree"` (chaque agent a sa branche `worktree-agent-*`)
- un prompt par ticket contenant :
  - la **base d'intégration** à utiliser : le harnais peut créer le worktree depuis `main` plutôt que depuis la branche courante ; le sous-agent doit d'abord vérifier `git rev-parse HEAD` et, s'il diffère de la base, exécuter `git reset --hard <base>` avant toute modification ;
  - le **chemin absolu** du fichier du ticket dans le dépôt principal (`.scratch/` est ignoré et absent des worktrees) ;
  - l'instruction de lire et suivre le `SKILL.md` du skill `implement` trouvé sous `~/.claude/plugins/` (chemin à localiser avec `find`), car ce skill a `disable-model-invocation: true` et ne peut pas être appelé par un modèle ; il utilise les skills `tdd` et `code-review` ;
  - la lecture de `PRODUCT_DEFINITION.md`, `GLOSSARY.md` et des ADR pertinentes ;
  - copier le `.env` du dépôt principal dans le worktree (`cp "<racine>/.env" .env`) ;
  - pour le web, `npm ci` dans `web/` avant les tests ;
  - **tests ciblés uniquement** : backend avec `./mvnw -B test -Dtest=<Classes>` (jamais `./mvnw -B verify`) ; web avec vérifications rapides (`npm test -- <fichiers>`, `npm run typecheck`, `npm run lint`), pas `npm run build` sauf besoin explicite du ticket ; ne pas lancer de suite Maven et Web en parallèle dans le même agent ; la vérification complète est laissée à l'orchestrateur ;
  - **stabilisation des tests Web volumineux** : pour tout fichier de test créé ou modifié correspondant aux critères de la section « Stabilisation des tests Web volumineux », éviter les frappes longues via `userEvent.type` (préférer `fireEvent.change`), poser un timeout explicite sur les tests lourds, ne pas laisser un test annulé contaminer le suivant et signaler la dette de taille/découpage dans le rapport ;
  - interdiction de lancer `docker compose up` ou toute commande `docker compose` de démarrage (la pile est arrêtée par l'orchestrateur, ports fixes partagés) ;
  - pas de push, pas de commit sur `main`, commit sur la branche courante du worktree ;
  - rapport final : branche, commits, commandes de test ciblées et résultats, points de vigilance (dont toute contention/timeout constatée).

Attends la fin de tous les sous-agents du lot. Si l'un échoue, n'intègre rien et rapporte.

### 3. Vérification et intégration linéaire (critère : branche d'intégration linéaire créée, un commit par ticket, vérification verte)

- Vérifie que chaque branche de worktree contient bien des commits et que son worktree est propre.
- Crée la branche d'intégration depuis la base courante : `git switch -c integration/tickets-<a>-<b>` pour une paire (ex. `integration/tickets-11-15`), ou `git switch -c integration/tickets-<a>` pour un ticket seul (ex. `integration/tickets-02`).
- Intègre les tickets du lot **un par un**, dans l'ordre numérique (ou dans l'ordre qui limite les conflits), en **un seul commit par ticket** et **sans aucun commit de merge** :
  - pour chaque ticket : `git merge --squash worktree-agent-*` (n'écrit pas de commit et ne crée pas de `MERGE_HEAD`), puis un unique `git commit` avec le message du ticket ; si la branche du worktree se réduit à un commit unique, `git cherry-pick <commit>` est équivalent et conserve l'auteur ;
  - ne jamais utiliser `git merge --no-ff` ni créer de commit de merge ;
  - en cas de conflit entre deux tickets du lot ou avec la base : résous-le en conservant les comportements des tickets concernés, `git add` les fichiers résolus, puis termine par l'unique `git commit` du ticket en cours ;
  - si une branche a malgré tout été créée depuis `main` (historique divergé), intègre uniquement ses changements sur la base d'intégration (`git merge --squash` ou `git cherry-pick`).
- Avant la suite Web complète, relance seuls les fichiers de test Web touchés par le lot pour distinguer un échec fonctionnel d'un aléa de charge.
- Relance la vérification complète selon les zones touchées : `./mvnw -B verify` si le backend/worker est touché, `npm test && npm run typecheck && npm run lint` dans `web/` si le web est touché. Vérifie que la pile de développement est arrêtée (`docker compose --env-file .env stop` si besoin), exécute les suites **séquentiellement** (une seule à la fois, de préférence au premier plan) et garde la machine éveillée avec `utils/keep-awake.ps1` pendant les longues vérifications. La configuration Vitest du dépôt plafonne déjà les workers (`maxWorkers`) et le timeout global (`testTimeout`).
- En cas d'échec de la suite Web complète : relance seuls les fichiers en échec. S'ils passent seuls et que l'échec était un timeout, classe-le comme flaky sous charge ; s'il a été touché par le ticket, applique une stabilisation ciblée (timeout explicite, `fireEvent.change` au lieu de `userEvent.type` long, etc.) dans le commit unique du ticket ; sinon signale-le. Ne fais qu'une seule relance complète (avec workers réduits, par exemple `npm test -- --maxWorkers=2`) après stabilisation ; tout échec reproductible seul ou toute assertion fonctionnelle en échec reste bloquant. Interdit de supprimer/skip un test ou d'ajouter un `retry` global pour masquer un échec.
- Si l'intégration ou la vérification échoue : conserve les branches, ne passe pas au lot suivant, rapporte l'échec. En cas d'échec ou de timeout suspect (contention machine), vérifie que la pile est bien arrêtée et qu'aucune autre suite lourde ne tourne avant de relancer.

### 4. Nettoyage, clôture, avancement de develop et calibration (critère : plus qu'un worktree, tickets marqués, `develop` linéaire avancé, historique mis à jour)

- Avance `develop` par **fast-forward** : `git switch develop && git merge --ff-only integration/tickets-<lot>`. La branche d'intégration doit être un descendant de `develop` ; si `develop` a divergé, rebase-la linéairement (`git switch integration/tickets-<lot> && git rebase develop`), refais la vérification complète, puis fast-forward. Aucun commit de merge n'est créé : `develop` reste linéaire avec un commit par ticket.
- Supprime le ou les worktrees et leurs branches devenues inutiles : `git worktree remove <chemin>` puis `git branch -d <branche>`. Supprime aussi la branche d'intégration du lot devenue identique à `develop` (`git branch -d integration/tickets-<lot>`), si tu n'as pas besoin de la conserver.
- `git worktree list` ne doit montrer que le worktree principal.
- Passe le `**Status:**` de chaque ticket traité à `done` dans `.scratch` (fichier local, non versionné).
- **Enregistre les durées réelles** pour la calibration :
  - pour chaque ticket, `actual_agent_min` = `duration_ms` de la notification de fin du sous-agent divisé par 60 000 (arrondi à 0,1 ; `null` si indisponible, en le signalant dans `notes`) ;
  - `integration_min` = temps écoulé entre la fin du dernier sous-agent du lot et la fin de l'étape 3 (valeur approximative assumée, identique pour tous les tickets d'un même `lot`) ;
  - calcule les métriques Git du ticket entre la base du lot et la tête de la branche du sous-agent (avant squash) : `git diff --shortstat <base> <tête>` (fichiers, insertions, suppressions) et le nombre de fichiers de test modifiés ; relève le nombre de commits et de commits de correctifs de revue (commits après le premier commit d'implémentation) ;
  - ajoute **une ligne JSON** par ticket à `.scratch/parallel-tickets/history.jsonl` (crée le dossier si besoin), avec les clés : `feature`, `ticket`, `title`, `kind`, `lot`, `estimated_min` (tableau `[min, max]` de l'estimation affichée au lot, ou `null`), `actual_agent_min`, `integration_min`, `parallel_agents` (1 ou 2), `files_changed`, `insertions`, `deletions`, `test_files_changed`, `commits`, `review_fix_commits`, `host_contention` (booléen : timeouts/forte charge constatés), `flaky_tests` (tableau optionnel des fichiers/tests flaky constatés), `notes` (y compris fichier/test flaky, timeout et stabilisation appliquée le cas échéant) ;
  - ne modifie jamais une ligne passée ; ajoute uniquement ;
  - affiche l'écart estimation/réel pour chaque ticket estimé (`dans la fourchette` ou `hors fourchette de X min`) afin de calibrer le lot suivant.
- La nouvelle base de l'itération suivante est `develop`.

## Vérification finale

Une fois tous les tickets demandés passés `done` :

1. `develop` a déjà été avancé linéairement à chaque lot par fast-forward ; vérifie qu'il contient tous les tickets demandés et qu'aucun commit de merge n'a été introduit sur la plage du lot (`git log --oneline --merges <base>..develop` doit être vide).
2. Relance la vérification complète verte (`./mvnw -B verify` ; côté web `npm ci && npm test && npm run typecheck && npm run lint && npm run build`), pile de développement arrêtée, suites séquentielles, machine maintenue éveillée par `utils/keep-awake.ps1` (arrête le processus à la fin).
3. Si l'avancée de `develop` a été volontairement différée : intègre chaque branche d'intégration de lot par fast-forward dans l'ordre (`git switch develop && git merge --ff-only integration/tickets-<lot>`), ou, si elles ne forment pas une chaîne, cherry-picke les commits de ticket linéairement ; jamais de `git merge --no-ff`.
4. Nettoie les éventuels worktrees et branches de travail restants, arrête le processus `keep-awake` s'il tourne encore, puis rapporte : commits par ticket sur `develop`, conflits résolus, vérifications et résultats de tests, état de la pile de développement (arrêtée ou relancée pour validation manuelle).

## Garde-fous

- Aucun commit sur `main`, aucun push.
- Intégration toujours linéaire : jamais de `git merge --no-ff` ni de commit de merge ; un seul commit par ticket sur `develop`, qui avance par `--ff-only`.
- Ne jamais enchaîner un lot sur un `develop` divergent de `main` : après chaque PR fusionnée, réaligne `develop` sur `origin/main` (fast-forward ou rebase des seuls commits du lot) ; consigne cette vérification dans le compte rendu.
- Un seul `docker compose up` à la fois sur la machine ; la pile de développement est arrêtée (`docker compose --env-file .env stop`, volumes conservés) pendant les lots d'implémentation et les vérifications complètes, et n'est relancée que pour une validation manuelle qui en a besoin.
- Un sous-agent ne lance jamais `./mvnw -B verify` ni `npm run build` : il s'arrête aux tests ciblés et aux vérifications Web rapides.
- Un échec de test lié à un timeout ne doit jamais être masqué par suppression, `skip` ou `retry` global ; seul le classement « flaky sous charge » après vérification isolée et stabilisation ciblée est autorisé, avec justification dans le rapport et `notes`.
- Les fichiers de test Web volumineux suivent les règles de stabilisation : timeout explicite sur les tests lourds, pas de frappe longue via `userEvent.type`, workers plafonnés par la configuration Vitest.
- Ne jamais lancer deux suites lourdes en parallèle (Maven + Web, plusieurs `npm ci` pendant Maven) ; privilégier les commandes au premier plan pour les longues vérifications.
- `utils/keep-awake.ps1` ne modifie pas les réglages d'alimentation Windows et doit être arrêté à la fin.
- Ne supprime un worktree qu'après intégration réussie et vérification verte.
- N'invente jamais une durée réelle ni une statistique : en cas de donnée manquante, écris `null` et signale-le.
