# Issue tracker : Local Markdown

Les issues et les specs de ce dépôt vivent sous forme de fichiers Markdown dans `.scratch/`.

## Conventions

- Un lot ou une fonctionnalité par répertoire : `.scratch/<feature-slug>/`
- La spec est `.scratch/<feature-slug>/spec.md`
- Les issues d'implémentation sont un fichier par ticket dans `.scratch/<feature-slug>/issues/<NN>-<slug>.md`, numérotées à partir de `01`, jamais un fichier combiné
- L'état de triage est porté par une ligne `**Status:**` près du haut de chaque fichier d'issue (voir `docs/agents/triage-labels.md` pour les chaînes de rôles)
- Les commentaires et l'historique de conversation s'ajoutent en bas du fichier sous un titre `## Comments`

Convention déjà en place pour le lot 1 : `.scratch/lot-1-identite-autorisations/issues/01-*.md` à `21-*.md`.
`.scratch/` est ignoré par Git (sauvegarde locale uniquement).

## Quand un skill demande de « publier dans le tracker d'issues »

Créer un nouveau fichier dans `.scratch/<feature-slug>/` (en créant le répertoire si besoin).

## Quand un skill demande de « récupérer le ticket concerné »

Lire le fichier au chemin référencé. L'utilisateur passe normalement le chemin ou le numéro de l'issue directement.

## Opérations Wayfinding

Utilisées par `/wayfinder`.

- **Carte** : un fichier `.scratch/<effort>/map.md` (corps Notes / Décisions prises / Brouillard)
- **Ticket enfant** : un fichier par ticket `.scratch/<effort>/issues/NN-<slug>.md`, numéroté à partir de `01`, avec la question dans le corps. Une ligne `Type:` enregistre le type (`research`/`prototype`/`grilling`/`task`) ; une ligne `Status:` enregistre `claimed`/`resolved`.
- **Blocage** : une ligne `Blocked by: NN, NN` près du haut. Un ticket est débloqué quand chaque fichier bloquant est `resolved`.
- **Frontier** : parcourir `.scratch/<effort>/issues/` pour les fichiers ouverts, non bloqués et non pris ; le premier numéro gagne.
- **Prendre** : passer `Status: claimed` et sauvegarder avant tout travail.
- **Résoudre** : ajouter la réponse sous un titre `## Answer`, passer `Status: resolved`, puis ajouter un pointeur de contexte sous le titre `## Decisions so far` de `map.md`.
