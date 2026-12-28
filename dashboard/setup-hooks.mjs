#!/usr/bin/env node
/**
 * Active les hooks Git versionnés du dépôt (`.githooks/`), dont `post-merge` qui
 * actualise `dashboard/data.js` après un merge/pull sur `main`.
 *
 * Usage : node dashboard/setup-hooks.mjs
 */
import { execFileSync } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const hook = path.join(root, '.githooks', 'post-merge');

if (!fs.existsSync(hook)) {
  console.error('Hook introuvable : .githooks/post-merge');
  process.exit(1);
}

try {
  fs.chmodSync(hook, 0o755);
} catch {
  // Windows : le mode exécutable est géré par Git.
}

try {
  execFileSync('git', ['-C', root, 'config', 'core.hooksPath', '.githooks'], { stdio: 'inherit' });
  console.log('Hooks Git activés : core.hooksPath = .githooks');
  console.log('Le tableau de bord sera actualisé après chaque merge/pull sur main.');
} catch {
  console.error('Impossible de configurer core.hooksPath. Vérifie que Git est disponible.');
  process.exit(1);
}
