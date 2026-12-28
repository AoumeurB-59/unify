# Tableau de bord projet (`dashboard/`)

Page HTML statique (sans dépendance externe, utilisable hors ligne) qui synthétise l’avancement
du lot en cours, la consommation de tokens des sessions Claude Code et la santé du dépôt.

## Utilisation

Ouvrir directement `dashboard/index.html` dans un navigateur, ou régénérer le snapshot puis
rafraîchir la page :

```bash
node dashboard/generate.mjs
```

Le générateur n’utilise que Node.js (modules natifs) et lit :

- `.scratch/lot-*/<feature>/issues/*.md` : avancement des tickets ;
- `.scratch/parallel-tickets/history.jsonl` : calibration des lots parallèles ;
- les transcripts Claude Code locaux du projet (`~/.claude/projects/<projet>/*.jsonl`, ou
  `CLAUDE_PROJECTS_DIR=/chemin/vers/.claude/projects`) : tokens agrégés par jour, modèle et
  session, `cost-state` pour le coût estimé ;
- le dépôt Git local : commits, fichiers suivis, tests, ADR, migrations, documentation.

`dashboard/data.js` est le snapshot généré et versionné pour que la page fonctionne sans
exécuter le script.

## Mise à jour automatique après un merge sur `main`

Installer une fois les hooks Git locaux :

```bash
node dashboard/setup-hooks.mjs
```

Cela configure `core.hooksPath = .githooks`. Le hook `.githooks/post-merge` détecte les
merge/pull sur la branche `main` et relance automatiquement `node dashboard/generate.mjs` :
`dashboard/data.js` est actualisé localement (sans commit automatique, à commiter si tu veux
versionner le changement). Sur une autre machine, relancer la commande d’installation.
`git pull --rebase` ne passe pas par `post-merge`.

## Confidentialité

Seuls des agrégats sont écrits dans `data.js` (compteurs, montants, dates). Aucun contenu de
conversation, chemin local, nom d’utilisateur ou identifiant de session n’est inclus.

## Indicateurs affichés

- **Avancement** : tickets terminés par chantier, progression du lot, spec de référence.
- **Tokens** : entrée, sortie, cache lu, cache créé, détail par jour et par modèle, nombre de
  sessions principales et de sous-agents, coût estimé par Claude Code (partiel si certaines
  sessions ne sont pas encore chiffrées).
- **Calibration des lots** : temps agents et intégration cumulés, fichiers et tests modifiés,
  lignes ajoutées/supprimées, contention machine, estimations vs réel.
- **Dépôt** : commits, fichiers suivis, fichiers de test, ADR, migrations SQL, documentation,
  derniers commits.

## Ajouter un lot

Créer `.scratch/lot-2/` avec ses chantiers (`spec.md` et `issues/NN-*.md`), relancer
`node dashboard/generate.mjs` : les nouveaux chantiers apparaissent automatiquement.
