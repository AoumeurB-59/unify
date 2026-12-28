#!/usr/bin/env node
/**
 * Génère le snapshot local `dashboard/data.js` consommé par la page statique `dashboard/index.html`.
 *
 * Sources lues (aucune requête réseau) :
 *   - `.scratch/lot-*\/<feature>/issues/*.md` : avancement des tickets ;
 *   - `.scratch/parallel-tickets/history.jsonl` : calibration des lots parallèles ;
 *   - transcripts Claude Code du projet (`~/.claude/projects/<projet>/*.jsonl`, ou
 *     `CLAUDE_PROJECTS_DIR`) : consommation agrégée de tokens, sans aucun contenu de conversation ;
 *   - dépôt Git local : commits, fichiers suivis, ADR, migrations, fichiers de test.
 *
 * Usage : node dashboard/generate.mjs
 */
import { execFileSync } from 'node:child_process';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const dashboardDir = path.join(root, 'dashboard');
const scratchDir = path.join(root, '.scratch');

const FEATURE_NAMES = {
  'identite-autorisations': 'Identité & autorisations',
  'web-design-system': 'Design system Web',
  'themes-design-system': 'Thèmes du design system',
  'polices-design-system': 'Polices du design system',
  'modification-personne': 'Modification de la Personne',
  'modification-identite-email': 'Modification de l’identité e-mail',
  'socle-technique-java-25': 'Socle technique Java 25',
};

function readJsonLines(file) {
  if (!fs.existsSync(file)) return [];
  const out = [];
  for (const line of fs.readFileSync(file, 'utf8').split(/\r?\n/)) {
    if (!line.trim()) continue;
    try {
      out.push(JSON.parse(line));
    } catch {
      // ligne locale corrompue : ignorée
    }
  }
  return out;
}

/* -------------------------------------------------------------------------- */
/* Avancement du projet                                                       */
/* -------------------------------------------------------------------------- */

function readProgress() {
  const features = [];
  if (fs.existsSync(scratchDir)) {
    const lots = fs
      .readdirSync(scratchDir, { withFileTypes: true })
      .filter((entry) => entry.isDirectory() && /^lot-\d+$/.test(entry.name))
      .map((entry) => entry.name)
      .sort();

    for (const lot of lots) {
      const lotDir = path.join(scratchDir, lot);
      const featureDirs = fs
        .readdirSync(lotDir, { withFileTypes: true })
        .filter((entry) => entry.isDirectory() && entry.name !== 'issues')
        .map((entry) => entry.name)
        .sort();

      for (const slug of featureDirs) {
        const issuesDir = path.join(lotDir, slug, 'issues');
        if (!fs.existsSync(issuesDir)) continue;
        const issueFiles = fs.readdirSync(issuesDir).filter((name) => /^\d+.*\.md$/.test(name));
        let done = 0;
        for (const issueFile of issueFiles) {
          const content = fs.readFileSync(path.join(issuesDir, issueFile), 'utf8');
          const match = content.match(/^\*\*Status:\*\*\s*(.+)$/m);
          if (match && /^done\b/i.test(match[1].trim())) done += 1;
        }
        features.push({
          slug,
          lot,
          name: FEATURE_NAMES[slug] || slug,
          tickets: issueFiles.length,
          done,
          percent: issueFiles.length ? Math.round((done / issueFiles.length) * 100) : 0,
        });
      }
    }
  }

  const totalTickets = features.reduce((sum, feature) => sum + feature.tickets, 0);
  const doneTickets = features.reduce((sum, feature) => sum + feature.done, 0);
  return {
    lots: [...new Set(features.map((feature) => feature.lot))],
    features,
    totalFeatures: features.length,
    doneFeatures: features.filter((feature) => feature.tickets > 0 && feature.done === feature.tickets).length,
    totalTickets,
    doneTickets,
    percent: totalTickets ? Math.round((doneTickets / totalTickets) * 100) : 0,
  };
}

/* -------------------------------------------------------------------------- */
/* Calibration des lots parallèles                                            */
/* -------------------------------------------------------------------------- */

function readCalibration() {
  const entries = readJsonLines(path.join(scratchDir, 'parallel-tickets', 'history.jsonl'));
  const byFeature = new Map();
  for (const entry of entries) {
    const key = entry.feature || 'inconnu';
    const current =
      byFeature.get(key) ||
      {
        feature: key,
        name: FEATURE_NAMES[key] || key,
        tickets: 0,
        agentMin: 0,
        integrationMin: 0,
        filesChanged: 0,
        insertions: 0,
        deletions: 0,
        testFilesChanged: 0,
        contention: 0,
      };
    current.tickets += 1;
    current.agentMin += entry.actual_agent_min || 0;
    current.integrationMin += entry.integration_min || 0;
    current.filesChanged += entry.files_changed || 0;
    current.insertions += entry.insertions || 0;
    current.deletions += entry.deletions || 0;
    current.testFilesChanged += entry.test_files_changed || 0;
    if (entry.host_contention) current.contention += 1;
    byFeature.set(key, current);
  }

  const estimated = entries
    .filter((entry) => Array.isArray(entry.estimated_min) && typeof entry.actual_agent_min === 'number')
    .map((entry) => {
      const [min, max] = entry.estimated_min;
      const actual = entry.actual_agent_min;
      let status = 'dans la fourchette';
      if (actual < min) status = 'surestimé';
      else if (actual > max) status = 'sous-estimé';
      return {
        feature: entry.feature,
        featureName: FEATURE_NAMES[entry.feature] || entry.feature,
        ticket: entry.ticket,
        title: entry.title,
        estimatedMin: min,
        estimatedMax: max,
        actualAgentMin: actual,
        status,
        offByMin: actual < min ? actual - min : actual > max ? actual - max : 0,
      };
    });

  const sum = (key) => entries.reduce((total, entry) => total + (entry[key] || 0), 0);
  const values = (key) => entries.map((entry) => entry[key]).filter((value) => typeof value === 'number');

  return {
    tickets: entries.length,
    features: [...byFeature.values()].sort((a, b) => b.agentMin - a.agentMin),
    totalAgentMin: Number(sum('actual_agent_min').toFixed(1)),
    totalIntegrationMin: Number(sum('integration_min').toFixed(1)),
    totalFilesChanged: sum('files_changed'),
    totalInsertions: sum('insertions'),
    totalDeletions: sum('deletions'),
    testFilesChanged: sum('test_files_changed'),
    contentionCount: entries.filter((entry) => entry.host_contention).length,
    flakyCount: entries.filter((entry) => Array.isArray(entry.flaky_tests) && entry.flaky_tests.length).length,
    parallelTickets: entries.filter((entry) => entry.parallel_agents === 2).length,
    estimatedTickets: estimated.length,
    estimatedInRange: estimated.filter((entry) => entry.status === 'dans la fourchette').length,
    estimated,
    maxAgentMin: Math.max(0, ...values('actual_agent_min')),
  };
}

/* -------------------------------------------------------------------------- */
/* Consommation de tokens (transcripts locaux Claude Code)                    */
/* -------------------------------------------------------------------------- */

function transcriptRoot() {
  const projectsDir = process.env.CLAUDE_PROJECTS_DIR || path.join(os.homedir(), '.claude', 'projects');
  const expected = projectSlug(root);
  const direct = path.join(projectsDir, expected);
  if (fs.existsSync(direct)) return direct;
  // Claude Code remplace tous les caractères non alphanumériques du chemin par « - » ;
  // on retrouve le dossier par correspondance normalisée si la règle évolue.
  if (fs.existsSync(projectsDir)) {
    const match = fs
      .readdirSync(projectsDir, { withFileTypes: true })
      .filter((entry) => entry.isDirectory())
      .map((entry) => entry.name)
      .find((name) => projectSlug(name).toLowerCase() === projectSlug(expected).toLowerCase());
    if (match) return path.join(projectsDir, match);
  }
  return direct;
}

function projectSlug(cwd) {
  return path.resolve(cwd).replace(/[^A-Za-z0-9]/g, '-');
}

function walkJsonl(dir) {
  const out = [];
  if (!fs.existsSync(dir)) return out;
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    const full = path.join(dir, entry.name);
    if (entry.isDirectory()) out.push(...walkJsonl(full));
    else if (entry.name.endsWith('.jsonl')) out.push(full);
  }
  return out;
}

function readTokens() {
  const dir = transcriptRoot();
  const files = walkJsonl(dir);
  if (!files.length) {
    return { available: false, reason: 'Aucun transcript Claude Code trouvé pour ce projet.' };
  }

  const seenMessageIds = new Set();
  const byDay = new Map();
  const byModel = new Map();
  const sessions = new Map();
  const costStates = new Map();

  const bump = (bucket, usage) => {
    bucket.input += usage.input_tokens || 0;
    bucket.output += usage.output_tokens || 0;
    bucket.cacheRead += usage.cache_read_input_tokens || 0;
    bucket.cacheCreate += usage.cache_creation_input_tokens || 0;
    bucket.messages += 1;
  };

  for (const file of files) {
    const content = fs.readFileSync(file, 'utf8');
    for (const line of content.split(/\r?\n/)) {
      if (!line.trim()) continue;
      let entry;
      try {
        entry = JSON.parse(line);
      } catch {
        continue;
      }

      if (entry.type === 'cost-state' && entry.sessionId) {
        costStates.set(entry.sessionId, {
          costUsd: Number(entry.totalCostUSD) || 0,
          models: entry.modelUsage ? Object.keys(entry.modelUsage).length : 0,
        });
        continue;
      }

      if (entry.type !== 'assistant' || !entry.message || !entry.message.usage) continue;
      const messageId = entry.message.id;
      if (messageId) {
        if (seenMessageIds.has(messageId)) continue;
        seenMessageIds.add(messageId);
      }

      const usage = entry.message.usage;
      const dayKey = (entry.timestamp || '').slice(0, 10) || 'inconnu';
      const model = entry.message.model || 'inconnu';
      if (!byDay.has(dayKey)) byDay.set(dayKey, { date: dayKey, input: 0, output: 0, cacheRead: 0, cacheCreate: 0, messages: 0 });
      if (!byModel.has(model)) byModel.set(model, { model, input: 0, output: 0, cacheRead: 0, cacheCreate: 0, messages: 0 });
      bump(byDay.get(dayKey), usage);
      bump(byModel.get(model), usage);

      const sessionId = entry.sessionId || 'inconnu';
      const session = sessions.get(sessionId) || {
        sessionId,
        messages: 0,
        sidechainMessages: 0,
        first: entry.timestamp,
        last: entry.timestamp,
      };
      session.messages += 1;
      if (entry.isSidechain) session.sidechainMessages += 1;
      if (entry.timestamp && (!session.first || entry.timestamp < session.first)) session.first = entry.timestamp;
      if (entry.timestamp && (!session.last || entry.timestamp > session.last)) session.last = entry.timestamp;
      sessions.set(sessionId, session);
    }
  }

  const addTotal = (bucket) => ({ ...bucket, total: bucket.input + bucket.output + bucket.cacheRead + bucket.cacheCreate });
  const days = [...byDay.values()].sort((a, b) => a.date.localeCompare(b.date)).map(addTotal);
  const models = [...byModel.values()]
    .map(addTotal)
    .filter((entry) => entry.total > 0)
    .sort((a, b) => b.total - a.total);

  const totals = days.reduce(
    (acc, day) => {
      acc.input += day.input;
      acc.output += day.output;
      acc.cacheRead += day.cacheRead;
      acc.cacheCreate += day.cacheCreate;
      acc.messages += day.messages;
      return acc;
    },
    { input: 0, output: 0, cacheRead: 0, cacheCreate: 0, messages: 0 },
  );
  totals.total = totals.input + totals.output + totals.cacheRead + totals.cacheCreate;

  const sessionList = [...sessions.values()].sort((a, b) => String(a.first).localeCompare(String(b.first)));
  const mainSessions = sessionList.filter((session) => session.sidechainMessages === 0).length;
  const costUsd = [...costStates.values()].reduce((sum, state) => sum + state.costUsd, 0);
  const sessionsWithCost = sessionList.filter(
    (session) => costStates.get(session.sessionId) && costStates.get(session.sessionId).costUsd > 0,
  ).length;
  const sessionsWithoutCost = sessionList.length - sessionsWithCost;

  return {
    available: true,
    period: { start: days[0]?.date || null, end: days[days.length - 1]?.date || null, days: days.length },
    totals,
    days,
    models,
    sessions: {
      total: sessionList.length,
      main: mainSessions,
      subagents: sessionList.length - mainSessions,
      withCost: sessionsWithCost,
      withoutCost: sessionsWithoutCost,
    },
    cost: {
      usd: Number(costUsd.toFixed(2)),
      available: costStates.size > 0 && costUsd > 0,
      partial: sessionsWithoutCost > 0,
    },
  };
}

/* -------------------------------------------------------------------------- */
/* Métriques du dépôt Git                                                     */
/* -------------------------------------------------------------------------- */

function git(args) {
  try {
    return execFileSync('git', args, { cwd: root, encoding: 'utf8', maxBuffer: 64 * 1024 * 1024 }).trim();
  } catch {
    return '';
  }
}

function readRepository() {
  const commitLog = git(['log', '--format=%H%x09%aI%x09%s']);
  const commitLines = commitLog ? commitLog.split(/\r?\n/).filter(Boolean) : [];
  const commits = commitLines.map((line) => {
    const [hash, date, ...subjectParts] = line.split('\t');
    return { hash: hash.slice(0, 7), date, subject: subjectParts.join('\t') };
  });

  const numstat = git(['log', '--numstat', '--format=']);
  let additions = 0;
  let deletions = 0;
  if (numstat) {
    for (const line of numstat.split(/\r?\n/)) {
      const [added, removed, ...rest] = line.split('\t');
      if (!rest.length || added === '-' || removed === '-') continue;
      additions += Number(added) || 0;
      deletions += Number(removed) || 0;
    }
  }

  const files = git(['ls-files']).split(/\r?\n/).filter(Boolean);
  const testFiles = files.filter((file) => /(^|\/).*(\.test\.tsx?|\.spec\.tsx?|Test\.java)$/.test(file)).length;
  const adrFiles = files.filter((file) => /^docs\/adr\/.*\.md$/.test(file) && !/readme/i.test(file)).length;
  const migrations = files.filter((file) => /\/db\/migration\/.*\.sql$/.test(file)).length;
  const docFiles = files.filter((file) => /^docs\/.*\.md$/.test(file)).length;

  return {
    commits: commits.length,
    firstCommit: commits[commits.length - 1] || null,
    lastCommit: commits[0] || null,
    recentCommits: commits.slice(0, 8),
    trackedFiles: files.length,
    testFiles,
    adrFiles,
    migrations,
    docFiles,
    linesAdded: additions,
    linesDeleted: deletions,
  };
}

/* -------------------------------------------------------------------------- */
/* Assemblage et écriture                                                     */
/* -------------------------------------------------------------------------- */

const data = {
  generatedAt: new Date().toISOString(),
  project: {
    name: 'Unify',
    lot: 'Lot 1 — Identité, authentifications et autorisations',
    lotSpec: 'docs/specs/lot-1-identite-autorisations.md',
  },
  progress: readProgress(),
  calibration: readCalibration(),
  tokens: readTokens(),
  repository: readRepository(),
};

const target = path.join(dashboardDir, 'data.js');
const output = `/* Fichier généré par dashboard/generate.mjs — ne pas modifier à la main. */\nwindow.UNIFY_DASHBOARD_DATA = ${JSON.stringify(data, null, 2)};\n`;
fs.writeFileSync(target, output, 'utf8');

console.log(`Dashboard généré : ${path.relative(root, target)}`);
console.log(
  `- Avancement : ${data.progress.doneTickets}/${data.progress.totalTickets} tickets (${data.progress.percent} %), ${data.progress.totalFeatures} chantiers`,
);
console.log(
  `- Tokens : ${data.tokens.available ? `${data.tokens.totals.total} tokens sur ${data.tokens.sessions.total} sessions` : 'transcripts indisponibles'}`,
);
console.log(`- Calibration : ${data.calibration.tickets} tickets suivis ; dépôt : ${data.repository.commits} commits`);
