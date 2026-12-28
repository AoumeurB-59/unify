/* Page statique du tableau de bord Unify — rendu à partir de window.UNIFY_DASHBOARD_DATA. */
(() => {
  'use strict';

  const DATA = window.UNIFY_DASHBOARD_DATA;

  const intFormat = new Intl.NumberFormat('fr-FR');
  const decimalFormat = new Intl.NumberFormat('fr-FR', { maximumFractionDigits: 1 });
  const percentFormat = new Intl.NumberFormat('fr-FR', { maximumFractionDigits: 0 });

  function esc(value) {
    return String(value ?? '').replace(/[&<>"']/g, (char) => {
      switch (char) {
        case '&':
          return '&amp;';
        case '<':
          return '&lt;';
        case '>':
          return '&gt;';
        case '"':
          return '&quot;';
        default:
          return '&#39;';
      }
    });
  }

  function fmtInt(value) {
    return intFormat.format(Math.round(Number(value) || 0));
  }

  function fmtTokens(value) {
    const n = Number(value) || 0;
    if (n >= 1e9) return `${decimalFormat.format(n / 1e9)} Md`;
    if (n >= 1e6) return `${decimalFormat.format(n / 1e6)} M`;
    if (n >= 1e3) return `${decimalFormat.format(n / 1e3)} k`;
    return fmtInt(n);
  }

  function fmtDuration(minutes) {
    const total = Math.max(0, Math.round(Number(minutes) || 0));
    if (total < 60) return `${total} min`;
    const hours = Math.floor(total / 60);
    const rest = total % 60;
    return rest ? `${hours} h ${String(rest).padStart(2, '0')} min` : `${hours} h`;
  }

  function fmtDay(day) {
    if (!day || day === 'inconnu') return '—';
    const date = new Date(`${day}T12:00:00`);
    if (Number.isNaN(date.getTime())) return day;
    return date.toLocaleDateString('fr-FR', { day: 'numeric', month: 'short' });
  }

  function fmtDate(iso) {
    if (!iso) return '—';
    const date = new Date(iso);
    if (Number.isNaN(date.getTime())) return iso;
    return date.toLocaleDateString('fr-FR', { day: '2-digit', month: '2-digit', year: 'numeric' });
  }

  function fmtDateTime(iso) {
    if (!iso) return '—';
    const date = new Date(iso);
    if (Number.isNaN(date.getTime())) return iso;
    return date.toLocaleString('fr-FR', { dateStyle: 'medium', timeStyle: 'short' });
  }

  function setHTML(id, html) {
    const el = document.getElementById(id);
    if (el) el.innerHTML = html;
  }

  function setText(id, text) {
    const el = document.getElementById(id);
    if (el) el.textContent = text;
  }

  function kpiCard(label, value, subHtml, tone) {
    return `
      <article class="kpi-card" data-tone="${esc(tone || '')}">
        <span class="kpi-label">${esc(label)}</span>
        <span class="kpi-value">${esc(value)}</span>
        <span class="kpi-sub">${subHtml}</span>
      </article>`;
  }

  function statTile(label, value, hint) {
    return `
      <div class="stat-tile">
        <span class="stat-label">${esc(label)}</span>
        <span class="stat-value">${esc(value)}</span>
        ${hint ? `<span class="stat-hint">${hint}</span>` : ''}
      </div>`;
  }

  function emptyState(message) {
    return `<div class="empty-state">${esc(message)}</div>`;
  }

  /* ---------------------------------------------------------------------- */
  /* Thème clair / sombre                                                   */
  /* ---------------------------------------------------------------------- */

  function initTheme() {
    const root = document.documentElement;
    const button = document.getElementById('theme-toggle');
    const icon = document.getElementById('theme-icon');

    const apply = (theme) => {
      root.dataset.theme = theme;
      if (icon) icon.textContent = theme === 'dark' ? '☀' : '☾';
      if (button) {
        button.setAttribute(
          'aria-label',
          theme === 'dark' ? 'Passer au thème clair' : 'Passer au thème sombre',
        );
      }
    };

    let saved = null;
    try {
      saved = localStorage.getItem('unify-dashboard-theme');
    } catch {
      saved = null;
    }
    const prefersDark = window.matchMedia && window.matchMedia('(prefers-color-scheme: dark)').matches;
    apply(saved === 'light' || saved === 'dark' ? saved : prefersDark ? 'dark' : 'light');

    if (button) {
      button.addEventListener('click', () => {
        const next = root.dataset.theme === 'dark' ? 'light' : 'dark';
        apply(next);
        try {
          localStorage.setItem('unify-dashboard-theme', next);
        } catch {
          /* stockage indisponible : le thème reste actif pour la session */
        }
      });
    }
  }

  /* ---------------------------------------------------------------------- */
  /* En-tête et vue d'ensemble                                              */
  /* ---------------------------------------------------------------------- */

  function renderHeader() {
    const progress = DATA.progress;
    const repo = DATA.repository;
    const badge = document.getElementById('lot-badge');
    if (badge) {
      badge.hidden = false;
      badge.textContent = `${DATA.project.lot.split(' — ')[0]} · ${progress.percent === 100 ? 'Terminé' : 'En cours'}`;
    }
    setText('hero-eyebrow', DATA.project.lot);

    const meta = [];
    meta.push(`Généré le ${fmtDateTime(DATA.generatedAt)}`);
    if (repo.lastCommit) meta.push(`Dernier commit ${repo.lastCommit.hash} · ${fmtDate(repo.lastCommit.date)}`);
    meta.push(`${fmtInt(repo.commits)} commits`);
    setHTML(
      'hero-meta',
      meta.map((item) => `<span class="meta-chip">${esc(item)}</span>`).join(''),
    );
  }

  function renderOverview() {
    const progress = DATA.progress;
    const tokens = DATA.tokens;
    const calibration = DATA.calibration;
    const repo = DATA.repository;

    const cards = [];
    cards.push(
      kpiCard(
        'Avancement',
        `${progress.doneTickets}/${progress.totalTickets}`,
        `${progress.percent} % des tickets · ${progress.doneFeatures}/${progress.totalFeatures} chantiers terminés`,
        'success',
      ),
    );

    if (tokens.available) {
      cards.push(
        kpiCard(
          'Tokens traités',
          fmtTokens(tokens.totals.total),
          `Entrée ${fmtTokens(tokens.totals.input)} · Sortie ${fmtTokens(tokens.totals.output)}`,
          '',
        ),
      );
      cards.push(
        kpiCard(
          'Coût suivi',
          tokens.cost.available ? `${fmtInt(tokens.cost.usd)} $` : '—',
          tokens.cost.available
            ? `Estimation Claude Code${tokens.cost.partial ? ' · sessions non chiffrées exclues' : ''}`
            : 'Non disponible dans les transcripts',
          'amber',
        ),
      );
    } else {
      cards.push(kpiCard('Tokens traités', '—', 'Transcripts introuvables', ''));
    }

    cards.push(
      kpiCard(
        'Temps agents',
        fmtDuration(calibration.totalAgentMin),
        `+ ${fmtDuration(calibration.totalIntegrationMin)} d’intégration cumulée`,
        'violet',
      ),
    );
    cards.push(
      kpiCard(
        'Activité Git',
        `${fmtInt(repo.commits)} commits`,
        `+${fmtInt(repo.linesAdded)} / −${fmtInt(repo.linesDeleted)} lignes sur develop`,
        'teal',
      ),
    );
    if (tokens.available) {
      cards.push(
        kpiCard(
          'Sessions',
          fmtInt(tokens.sessions.total),
          `${tokens.sessions.main} principale(s) · ${tokens.sessions.subagents} sous-agent(s)`,
          'teal',
        ),
      );
    }
    setHTML('kpis', cards.join(''));

    const insights = [];
    if (progress.percent === 100) {
      insights.push({
        tone: 'success',
        text: `Lot 1 terminé : ${progress.doneTickets}/${progress.totalTickets} tickets et ${progress.doneFeatures}/${progress.totalFeatures} chantiers`,
      });
    } else {
      insights.push({
        tone: '',
        text: `${progress.totalTickets - progress.doneTickets} ticket(s) restant(s) sur ${progress.totalTickets}`,
      });
    }

    if (tokens.available && tokens.totals.total > 0) {
      const cacheShare = (tokens.totals.cacheRead / tokens.totals.total) * 100;
      insights.push({
        tone: '',
        text: `Cache lu : ${percentFormat.format(cacheShare)} % des tokens consommés`,
      });
    }

    if (calibration.tickets > 0) {
      insights.push({
        tone: calibration.contentionCount > 0 ? 'warn' : 'success',
        text: `Contention machine : ${calibration.contentionCount}/${calibration.tickets} tickets suivis`,
      });
      insights.push({
        tone: '',
        text: `Estimations dans la fourchette : ${calibration.estimatedInRange}/${calibration.estimatedTickets}`,
      });
      const outlier = calibration.estimated
        .filter((entry) => entry.offByMin > 0)
        .sort((a, b) => b.offByMin - a.offByMin)[0];
      if (outlier) {
        insights.push({
          tone: 'warn',
          text: `Plus fort dépassement : ${outlier.featureName} n°${outlier.ticket} (${fmtDuration(outlier.actualAgentMin)} réalisées pour ${outlier.estimatedMax} min estimées max)`,
        });
      }
    }

    setHTML(
      'insights',
      insights.map((item) => `<span class="insight" data-tone="${esc(item.tone)}">${esc(item.text)}</span>`).join(''),
    );
  }

  /* ---------------------------------------------------------------------- */
  /* Avancement                                                             */
  /* ---------------------------------------------------------------------- */

  function renderProgress() {
    const progress = DATA.progress;
    setText('progress-pill', `${progress.doneTickets}/${progress.totalTickets} · ${progress.percent} %`);
    setText(
      'progress-subtitle',
      `Tickets et chantiers du tracker local — spec de référence : ${DATA.project.lotSpec}`,
    );

    if (!progress.features.length) {
      setHTML('progress-content', emptyState('Aucun chantier trouvé sous .scratch/.'));
      return;
    }

    const rows = progress.features
      .map(
        (feature) => `
        <div class="progress-row">
          <div class="progress-top">
            <span class="progress-name">${esc(feature.name)}</span>
            <span class="progress-count">${feature.done}/${feature.tickets} · ${feature.percent} %</span>
          </div>
          <div
            class="progress-track"
            role="progressbar"
            aria-label="${esc(feature.name)}"
            aria-valuemin="0"
            aria-valuemax="100"
            aria-valuenow="${feature.percent}"
          >
            <div class="progress-fill" data-complete="${feature.percent === 100}" style="width: ${feature.percent}%"></div>
          </div>
        </div>`,
      )
      .join('');

    setHTML(
      'progress-content',
      `
      <div class="progress-grid">
        <div class="ring-card">
          <div class="ring" style="--value: ${progress.percent}" role="img" aria-label="${progress.percent} % des tickets terminés">
            <span class="ring-value">${progress.percent} %</span>
          </div>
          <div class="ring-caption">
            ${progress.doneTickets} tickets terminés sur ${progress.totalTickets}<br />
            ${progress.doneFeatures}/${progress.totalFeatures} chantiers clôturés
          </div>
        </div>
        <div class="progress-list">${rows}</div>
      </div>`,
    );
  }

  /* ---------------------------------------------------------------------- */
  /* Consommation de tokens                                                 */
  /* ---------------------------------------------------------------------- */

  function niceCeil(value) {
    if (value <= 0) return 1;
    const exponent = Math.floor(Math.log10(value));
    const fraction = value / 10 ** exponent;
    const nice = fraction <= 1 ? 1 : fraction <= 2 ? 2 : fraction <= 5 ? 5 : 10;
    return nice * 10 ** exponent;
  }

  function tokenChart(days) {
    if (!days.length) return emptyState('Aucune donnée quotidienne.');

    const width = 760;
    const height = 260;
    const padLeft = 56;
    const padRight = 58;
    const padTop = 16;
    const padBottom = 36;
    const plotWidth = width - padLeft - padRight;
    const plotHeight = height - padTop - padBottom;
    const baseY = padTop + plotHeight;

    const maxActive = Math.max(1, ...days.map((day) => day.input + day.output));
    const maxCache = Math.max(1, ...days.map((day) => day.cacheRead));
    const activeScale = niceCeil(maxActive * 1.08);
    const cacheScale = niceCeil(maxCache * 1.08);
    const yActive = (value) => padTop + plotHeight * (1 - value / activeScale);
    const yCache = (value) => padTop + plotHeight * (1 - value / cacheScale);

    const step = plotWidth / days.length;
    const groupWidth = Math.min(48, step * 0.58);
    const barWidth = Math.max(6, groupWidth / 2);

    const gridParts = [];
    const tickCount = 4;
    for (let index = 0; index <= tickCount; index += 1) {
      const ratio = index / tickCount;
      const y = padTop + plotHeight * (1 - ratio);
      gridParts.push(
        `<line class="chart-grid-line" x1="${padLeft}" y1="${y}" x2="${width - padRight}" y2="${y}" />`,
        `<text x="${padLeft - 8}" y="${y + 4}" text-anchor="end">${esc(fmtTokens(activeScale * ratio))}</text>`,
      );
    }

    const rightTicks = [0, 0.5, 1];
    for (const ratio of rightTicks) {
      const y = padTop + plotHeight * (1 - ratio);
      gridParts.push(
        `<text x="${width - padRight + 8}" y="${y + 4}" text-anchor="start" style="fill: var(--chart-cache-read)">${esc(fmtTokens(cacheScale * ratio))}</text>`,
      );
    }

    const bars = [];
    const labels = [];
    const points = [];
    days.forEach((day, index) => {
      const centerX = padLeft + step * (index + 0.5);
      const inputHeight = (day.input / activeScale) * plotHeight;
      const outputHeight = (day.output / activeScale) * plotHeight;
      const inputY = baseY - inputHeight;
      const outputY = inputY - outputHeight;
      const x = centerX - barWidth;

      bars.push(
        `<rect x="${x}" y="${inputY}" width="${barWidth}" height="${Math.max(0, inputHeight)}" rx="2" fill="var(--chart-input)"><title>${esc(fmtDay(day.date))} — entrée : ${esc(fmtInt(day.input))} tokens</title></rect>`,
        `<rect x="${x}" y="${outputY}" width="${barWidth}" height="${Math.max(0, outputHeight)}" rx="2" fill="var(--chart-output)"><title>${esc(fmtDay(day.date))} — sortie : ${esc(fmtInt(day.output))} tokens</title></rect>`,
      );
      labels.push(
        `<text x="${centerX}" y="${height - 12}" text-anchor="middle">${esc(fmtDay(day.date))}</text>`,
      );

      const cacheY = yCache(day.cacheRead);
      points.push({
        x: centerX,
        y: cacheY,
        title: `${fmtDay(day.date)} — cache lu : ${fmtInt(day.cacheRead)} tokens`,
      });
    });

    const linePoints = points.map((point) => `${point.x.toFixed(1)},${point.y.toFixed(1)}`).join(' ');
    const line =
      points.length > 1
        ? `<polyline fill="none" stroke="var(--chart-cache-read)" stroke-width="2.5" stroke-linejoin="round" stroke-linecap="round" points="${linePoints}" />`
        : '';
    const dots = points
      .map(
        (point) =>
          `<circle cx="${point.x.toFixed(1)}" cy="${point.y.toFixed(1)}" r="4" fill="var(--chart-cache-read)" stroke="var(--surface-2)" stroke-width="1.5"><title>${esc(point.title)}</title></circle>`,
      )
      .join('');

    return `
      <div class="chart-legend">
        <span class="legend-item"><span class="legend-dot" style="background: var(--chart-input)"></span>Entrée</span>
        <span class="legend-item"><span class="legend-dot" style="background: var(--chart-output)"></span>Sortie</span>
        <span class="legend-item"><span class="legend-dot" style="background: var(--chart-cache-read)"></span>Cache lu (axe droit)</span>
      </div>
      <div class="chart-wrap">
        <svg
          viewBox="0 0 ${width} ${height}"
          role="img"
          aria-label="Histogramme quotidien des tokens en entrée et sortie, avec courbe du cache lu"
        >
          ${gridParts.join('')}
          ${bars.join('')}
          ${line}
          ${dots}
          ${labels.join('')}
          <line class="chart-axis" x1="${padLeft}" y1="${baseY}" x2="${width - padRight}" y2="${baseY}" />
        </svg>
      </div>`;
  }

  function dailyTable(days) {
    const rows = [...days]
      .reverse()
      .map(
        (day) => `
        <tr>
          <td>${esc(fmtDay(day.date))}</td>
          <td>${esc(fmtInt(day.input))}</td>
          <td>${esc(fmtInt(day.output))}</td>
          <td>${esc(fmtInt(day.cacheRead))}</td>
          <td>${esc(fmtInt(day.cacheCreate))}</td>
          <td>${esc(fmtInt(day.messages))}</td>
        </tr>`,
      )
      .join('');

    return `
      <div class="table-wrap">
        <table class="data-table">
          <caption>Détail quotidien des tokens (du plus récent au plus ancien)</caption>
          <thead>
            <tr>
              <th scope="col">Jour</th>
              <th scope="col">Entrée</th>
              <th scope="col">Sortie</th>
              <th scope="col">Cache lu</th>
              <th scope="col">Cache créé</th>
              <th scope="col">Messages</th>
            </tr>
          </thead>
          <tbody>${rows}</tbody>
        </table>
      </div>`;
  }

  function modelList(models, total) {
    const maxTotal = Math.max(1, ...models.map((model) => model.total));
    return models
      .map((model) => {
        const share = total > 0 ? (model.total / total) * 100 : 0;
        const width = (model.total / maxTotal) * 100;
        return `
        <div class="model-row">
          <div class="model-head">
            <span class="model-name">${esc(model.model)}</span>
            <span class="model-share">${decimalFormat.format(share)} % · ${esc(fmtTokens(model.total))}</span>
          </div>
          <div class="model-bar-track" aria-hidden="true">
            <div class="model-bar-fill" style="width: ${width.toFixed(2)}%"></div>
          </div>
          <div class="model-detail">
            ${esc(fmtInt(model.messages))} messages · entrée ${esc(fmtInt(model.input))} · sortie ${esc(fmtInt(model.output))} · cache lu ${esc(fmtInt(model.cacheRead))}${model.cacheCreate ? ` · cache créé ${esc(fmtInt(model.cacheCreate))}` : ''}
          </div>
        </div>`;
      })
      .join('');
  }

  function renderTokens() {
    const tokens = DATA.tokens;
    if (!tokens.available) {
      setText('tokens-pill', 'Indisponible');
      setHTML('tokens-content', emptyState(tokens.reason || 'Transcripts Claude Code introuvables.'));
      return;
    }

    setText('tokens-pill', `${tokens.sessions.total} sessions · ${tokens.period.days} jours`);

    const totals = tokens.totals;
    const averagePerDay = tokens.period.days > 0 ? totals.total / tokens.period.days : 0;
    const cacheShare = totals.total > 0 ? (totals.cacheRead / totals.total) * 100 : 0;

    const breakdown = `
      <div class="stat-grid">
        ${statTile('Entrée', fmtTokens(totals.input), `${fmtInt(totals.input)} tokens`)}
        ${statTile('Sortie', fmtTokens(totals.output), `${fmtInt(totals.output)} tokens`)}
        ${statTile('Cache lu', fmtTokens(totals.cacheRead), `${percentFormat.format(cacheShare)} % du total`)}
        ${statTile('Cache créé', fmtTokens(totals.cacheCreate), `${fmtInt(totals.cacheCreate)} tokens`)}
      </div>`;

    const chartCard = `
      <div class="chart-card">
        <div class="chart-header">
          <div>
            <div class="chart-title">Activité quotidienne</div>
            <div class="chart-subtitle">Entrée + sortie en barres empilées, cache lu en courbe (échelle de droite)</div>
          </div>
          <span class="meta-chip">${esc(fmtDay(tokens.period.start))} → ${esc(fmtDay(tokens.period.end))}</span>
        </div>
        ${tokenChart(tokens.days)}
        ${dailyTable(tokens.days)}
      </div>`;

    const modelsPanel = `
      <div class="subpanel">
        <div class="chart-header">
          <div>
            <div class="chart-title">Répartition par modèle</div>
            <div class="chart-subtitle">Part du volume total de tokens (cache inclus)</div>
          </div>
        </div>
        <div class="model-list">${modelList(tokens.models, totals.total)}</div>
      </div>`;

    const sessionsPanel = `
      <div class="subpanel">
        <div class="chart-header">
          <div>
            <div class="chart-title">Sessions et repères</div>
            <div class="chart-subtitle">Transcripts Claude Code locaux du projet</div>
          </div>
        </div>
        <div class="stat-grid">
          ${statTile('Sessions', fmtInt(tokens.sessions.total), `${tokens.sessions.main} principale(s) · ${tokens.sessions.subagents} sous-agent(s)`)}
          ${statTile('Messages assistant', fmtInt(totals.messages), 'dédupliqués par identifiant')}
          ${statTile('Moyenne / jour', fmtTokens(averagePerDay), `${tokens.period.days} jours actifs`)}
          ${statTile(
            'Coût suivi',
            tokens.cost.available ? `${fmtInt(tokens.cost.usd)} $` : '—',
            tokens.cost.partial ? 'sessions non chiffrées exclues' : 'estimation Claude Code',
          )}
        </div>
        <p class="stat-hint">
          Période observée : ${esc(fmtDate(tokens.period.start))} → ${esc(fmtDate(tokens.period.end))}.
          Le coût provient des états de coût écrits par Claude Code dans les transcripts ; une session
          encore active peut ne pas y figurer.
        </p>
      </div>`;

    setHTML(
      'tokens-content',
      `${breakdown}${chartCard}<div class="tokens-grid" style="margin-top: 1rem">${modelsPanel}${sessionsPanel}</div>`,
    );
  }

  /* ---------------------------------------------------------------------- */
  /* Calibration                                                            */
  /* ---------------------------------------------------------------------- */

  function renderCalibration() {
    const calibration = DATA.calibration;
    if (!calibration.tickets) {
      setHTML('calibration-content', emptyState('Aucun historique de calibration trouvé.'));
      return;
    }

    const stats = `
      <div class="stat-grid">
        ${statTile('Temps agent cumulé', fmtDuration(calibration.totalAgentMin), `${fmtInt(calibration.totalAgentMin)} minutes`)}
        ${statTile('Intégration cumulée', fmtDuration(calibration.totalIntegrationMin), `${fmtInt(calibration.totalIntegrationMin)} minutes`)}
        ${statTile('Tickets suivis', fmtInt(calibration.tickets), `${calibration.estimatedTickets} avec estimation`)}
        ${statTile(
          'Contention machine',
          `${calibration.contentionCount}/${calibration.tickets}`,
          `${percentFormat.format((calibration.contentionCount / calibration.tickets) * 100)} % des tickets`,
        )}
        ${statTile('Fichiers modifiés', fmtInt(calibration.totalFilesChanged), `+${fmtInt(calibration.totalInsertions)} / −${fmtInt(calibration.totalDeletions)} lignes`)}
        ${statTile('Fichiers de test modifiés', fmtInt(calibration.testFilesChanged), `${calibration.parallelTickets} ticket(s) en binôme`)}
      </div>`;

    const features = [...calibration.features].sort((a, b) => b.agentMin - a.agentMin);
    const maxAgent = Math.max(1, ...features.map((feature) => feature.agentMin));
    const featureBars = `
      <div class="subpanel">
        <div class="chart-header">
          <div>
            <div class="chart-title">Temps agent par chantier</div>
            <div class="chart-subtitle">Somme des durées réelles des sous-agents (tickets présents dans l’historique local)</div>
          </div>
        </div>
        <div class="feature-bars">
          ${features
            .map((feature) => {
              const width = (feature.agentMin / maxAgent) * 100;
              return `
              <div class="feature-bar-row">
                <div class="feature-bar-head">
                  <span class="feature-bar-name">${esc(feature.name)}</span>
                  <span class="feature-bar-value">${esc(fmtDuration(feature.agentMin))} · ${esc(fmtInt(feature.filesChanged))} fichiers</span>
                </div>
                <div class="feature-bar-track" title="${esc(feature.tickets)} ticket(s)">
                  <div class="feature-bar-fill" style="width: ${width.toFixed(2)}%"></div>
                </div>
              </div>`;
            })
            .join('')}
        </div>
      </div>`;

    const sortedEstimates = [...calibration.estimated].sort((a, b) => {
      const aOut = a.status === 'dans la fourchette' ? 0 : 1;
      const bOut = b.status === 'dans la fourchette' ? 0 : 1;
      if (aOut !== bOut) return bOut - aOut;
      return Math.abs(b.offByMin) - Math.abs(a.offByMin);
    });

    const estimateList = `
      <div class="subpanel">
        <div class="chart-header">
          <div>
            <div class="chart-title">Estimations vs réel</div>
            <div class="chart-subtitle">${calibration.estimatedInRange}/${calibration.estimatedTickets} dans la fourchette — hors fourchette en tête</div>
          </div>
        </div>
        <div class="estimate-list">
          ${sortedEstimates
            .map((entry) => {
              const inRange = entry.status === 'dans la fourchette';
              const badgeClass = inRange ? 'badge-success' : 'badge-warn';
              const detail = inRange
                ? 'dans la fourchette'
                : `${entry.status} (${entry.offByMin > 0 ? '+' : ''}${Math.round(entry.offByMin)} min)`;
              return `
              <div class="estimate-row" title="${esc(entry.featureName)} n°${esc(entry.ticket)} — ${esc(entry.title || '')}">
                <span class="estimate-label">
                  <strong>${esc(entry.featureName)} n°${esc(entry.ticket)}</strong>
                  <span>${esc(entry.title || '')}</span>
                </span>
                <span class="estimate-values">est. ${entry.estimatedMin}–${entry.estimatedMax} min · réel ${esc(fmtDuration(entry.actualAgentMin))}</span>
                <span class="badge ${badgeClass}">${esc(detail)}</span>
              </div>`;
            })
            .join('')}
        </div>
      </div>`;

    setHTML(
      'calibration-content',
      `${stats}<div class="calibration-grid">${featureBars}${estimateList}</div>`,
    );
  }

  /* ---------------------------------------------------------------------- */
  /* Dépôt Git                                                              */
  /* ---------------------------------------------------------------------- */

  function renderRepository() {
    const repo = DATA.repository;
    const first = repo.firstCommit;
    const last = repo.lastCommit;

    const stats = `
      <div class="stat-grid">
        ${statTile('Commits', fmtInt(repo.commits), first && last ? `${fmtDate(first.date)} → ${fmtDate(last.date)}` : '')}
        ${statTile('Fichiers suivis', fmtInt(repo.trackedFiles), `${fmtInt(repo.adrFiles)} ADR · ${fmtInt(repo.migrations)} migrations`)}
        ${statTile('Fichiers de test', fmtInt(repo.testFiles), 'Java, Vitest et E2E')}
        ${statTile('Lignes du dépôt', `+${fmtTokens(repo.linesAdded)}`, `−${fmtTokens(repo.linesDeleted)} supprimées`)}
        ${statTile('Documentation', fmtInt(repo.docFiles), 'fichiers Markdown sous docs/')}
        ${statTile('Migrations SQL', fmtInt(repo.migrations), 'Flyway')}
      </div>`;

    const commits = repo.recentCommits
      .map(
        (commit) => `
        <div class="commit-item">
          <span class="commit-hash">${esc(commit.hash)}</span>
          <span class="commit-subject">${esc(commit.subject)}</span>
          <span class="commit-date">${esc(fmtDate(commit.date))}</span>
        </div>`,
      )
      .join('');

    const summary = `
      <div class="subpanel">
        <div class="chart-header">
          <div>
            <div class="chart-title">Repères</div>
            <div class="chart-subtitle">État du dépôt local</div>
          </div>
        </div>
        <div class="summary-list">
          <div class="summary-row">
            <span class="summary-label">Premier commit</span>
            <span class="summary-value">${first ? `${esc(fmtDate(first.date))} · ${esc(first.hash)}` : '—'}</span>
          </div>
          <div class="summary-row">
            <span class="summary-label">Dernier commit</span>
            <span class="summary-value">${last ? `${esc(fmtDate(last.date))} · ${esc(last.hash)}` : '—'}</span>
          </div>
          <div class="summary-row">
            <span class="summary-label">Lignes ajoutées</span>
            <span class="summary-value">+${esc(fmtInt(repo.linesAdded))}</span>
          </div>
          <div class="summary-row">
            <span class="summary-label">Lignes supprimées</span>
            <span class="summary-value">−${esc(fmtInt(repo.linesDeleted))}</span>
          </div>
          <div class="summary-row">
            <span class="summary-label">Part de tests</span>
            <span class="summary-value">${repo.trackedFiles ? decimalFormat.format((repo.testFiles / repo.trackedFiles) * 100) : 0} % des fichiers</span>
          </div>
        </div>
      </div>`;

    setHTML(
      'repository-content',
      `${stats}<div class="two-col"><div class="subpanel"><div class="chart-header"><div><div class="chart-title">Derniers commits</div><div class="chart-subtitle">Branche develop</div></div></div><div class="commits-list">${commits}</div></div>${summary}</div>`,
    );
  }

  function renderAll() {
    if (!DATA) {
      setHTML('kpis', emptyState('Données indisponibles : exécutez node dashboard/generate.mjs.'));
      return;
    }
    renderHeader();
    renderOverview();
    renderProgress();
    renderTokens();
    renderCalibration();
    renderRepository();
  }

  document.addEventListener('DOMContentLoaded', () => {
    initTheme();
    renderAll();
  });
})();
