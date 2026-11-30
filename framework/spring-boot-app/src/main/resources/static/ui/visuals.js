/*
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements. See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

const SVG_NS = 'http://www.w3.org/2000/svg';

function svgEl(tag, attrs = {}) {
  const node = document.createElementNS(SVG_NS, tag);
  for (const [k, v] of Object.entries(attrs)) {
    node.setAttribute(k, String(v));
  }
  return node;
}

function formatBytes(val) {
  const n = Number(val || 0);
  if (!Number.isFinite(n)) return '0 B';
  if (n >= 1024 * 1024 * 1024) return `${(n / (1024 * 1024 * 1024)).toFixed(2)} GB`;
  if (n >= 1024 * 1024) return `${(n / (1024 * 1024)).toFixed(2)} MB`;
  if (n >= 1024) return `${(n / 1024).toFixed(1)} KB`;
  return `${Math.round(n)} B`;
}

function formatCompact(val) {
  const n = Number(val || 0);
  if (!Number.isFinite(n)) return '0';
  if (n >= 1_000_000) return `${(n / 1_000_000).toFixed(1)}M`;
  if (n >= 1_000) return `${(n / 1_000).toFixed(1)}k`;
  return String(Math.round(n));
}

function truncate(str, max = 30) {
  const s = String(str ?? '');
  return s.length > max ? `${s.slice(0, max - 1)}…` : s;
}

/* ============================================================================
 * 1. Visual Pipeline Flow Diagram (Repository -> Transforms -> Outputs + Notifs)
 * ============================================================================ */
export function renderPipelineDiagram(container, { repoConn, stages = [], notifications = [] }) {
  if (!container) return;
  container.replaceChildren();

  if (!repoConn && stages.length === 0) {
    const empty = document.createElement('p');
    empty.className = 'dialog-hint';
    empty.textContent = 'Select a repository connection and add pipeline stages to preview the crawl flow.';
    container.append(empty);
    return;
  }

  const flow = document.createElement('div');
  flow.className = 'pipeline-flow';
  flow.setAttribute('role', 'list');
  flow.setAttribute('aria-label', 'Crawl pipeline stages');

  const makeStageNode = (kind, stepLabel, name, subtitle = '') => {
    const card = document.createElement('div');
    card.className = `pipe-node pipe-${kind}`;
    card.setAttribute('role', 'listitem');

    const badge = document.createElement('div');
    badge.className = 'pipe-badge';
    badge.textContent = stepLabel;

    const title = document.createElement('div');
    title.className = 'pipe-name';
    title.textContent = name || '(Unselected)';

    card.append(badge, title);
    if (subtitle) {
      const sub = document.createElement('div');
      sub.className = 'pipe-sub';
      sub.textContent = subtitle;
      card.append(sub);
    }
    return card;
  };

  const makeArrow = () => {
    const arrow = document.createElement('div');
    arrow.className = 'pipe-arrow';
    arrow.setAttribute('aria-hidden', 'true');
    const svg = svgEl('svg', { viewBox: '0 0 28 16', width: 28, height: 16, fill: 'none' });
    svg.append(
      svgEl('line', { x1: 2, y1: 8, x2: 22, y2: 8, stroke: 'currentColor', 'stroke-width': 2, 'stroke-linecap': 'round' }),
      svgEl('polyline', { points: '17,3 23,8 17,13', stroke: 'currentColor', 'stroke-width': 2, 'stroke-linecap': 'round', 'stroke-linejoin': 'round' }),
    );
    arrow.append(svg);
    return arrow;
  };

  flow.append(makeStageNode('repo', '1 · Repository', repoConn || '(None selected)', 'Seed & Fetch'));

  // Always present Transformation stages before terminal Output stages in the flow
  const indexedStages = stages.map((st, origIdx) => ({ ...st, origIdx }));
  const transforms = indexedStages.filter((st) => !st.isOutput);
  const outputs = indexedStages.filter((st) => st.isOutput);

  let stepNum = 2;
  transforms.forEach((st, tIdx) => {
    flow.append(makeArrow());
    const label = `${stepNum++} · Transform`;
    const prereqHint = st.prerequisite !== undefined && st.prerequisite !== '' && Number(st.prerequisite) !== (tIdx === 0 ? -1 : transforms[tIdx - 1].origIdx)
      ? `from stage ${Number(st.prerequisite) + 2}`
      : (st.description || 'Enrich / Filter');
    flow.append(makeStageNode('transform', label, st.connectionName, prereqHint));
  });

  if (outputs.length === 1) {
    const out = outputs[0];
    flow.append(makeArrow());
    flow.append(makeStageNode('output', `${stepNum++} · Output`, out.connectionName, out.description || 'Index / Sink'));
  } else if (outputs.length > 1) {
    flow.append(makeArrow());
    const group = document.createElement('div');
    group.className = 'pipe-outputs-group';
    outputs.forEach((out) => {
      group.append(makeStageNode('output', `${stepNum++} · Output`, out.connectionName, out.description || 'Index / Sink'));
    });
    flow.append(group);
  }

  container.append(flow);

  if (notifications.length > 0) {
    const notifBar = document.createElement('div');
    notifBar.className = 'pipeline-notifs';
    const lbl = document.createElement('span');
    lbl.className = 'pipe-notif-label';
    lbl.textContent = 'On Job Completion:';
    notifBar.append(lbl);
    for (const n of notifications) {
      const chip = document.createElement('span');
      chip.className = 'pipe-notif-chip';
      chip.textContent = n.connectionName + (n.description ? ` (${n.description})` : '');
      notifBar.append(chip);
    }
    container.append(notifBar);
  }
}

/* ============================================================================
 * 2. Zero-Dependency Interactive SVG Report Charts
 * ============================================================================ */
export function renderReportChart(container, { reportType, items = [], onFilterResultCode = null }) {
  if (!container) return;
  container.replaceChildren();
  if (!items || items.length === 0) {
    container.hidden = true;
    return;
  }

  container.hidden = false;
  const wrapper = document.createElement('div');
  wrapper.className = 'chart-card';

  if (reportType === 'result') {
    buildResultHistogramChart(wrapper, items, onFilterResultCode);
  } else if (reportType === 'maxactivity' || reportType === 'maxbandwidth') {
    buildPeakBarChart(wrapper, reportType, items);
  } else if (reportType === 'status') {
    buildQueueStatusChart(wrapper, items);
  } else if (reportType === 'simple') {
    buildSimpleHistorySummary(wrapper, items, onFilterResultCode);
  } else {
    buildDocumentStatusSummary(wrapper, items);
  }

  container.append(wrapper);
}

function buildResultHistogramChart(wrapper, items, onFilterResultCode) {
  const title = document.createElement('div');
  title.className = 'chart-header';
  title.textContent = 'Result Code Distribution (click a bar to filter by Result Code)';
  wrapper.append(title);

  const grouped = new Map();
  let total = 0;
  for (const row of items) {
    const code = String(row.resultcode || row.resultcodebucket || 'UNKNOWN');
    const count = Number(row.eventcount ?? row.count ?? 0);
    grouped.set(code, (grouped.get(code) || 0) + count);
    total += count;
  }
  const entries = [...grouped.entries()].sort((a, b) => b[1] - a[1]).slice(0, 10);
  const maxVal = Math.max(1, ...entries.map((e) => e[1]));

  const rowH = 30;
  const svgH = Math.max(60, entries.length * rowH + 12);
  const svg = svgEl('svg', {
    viewBox: `0 0 700 ${svgH}`,
    class: 'chart-svg',
    role: 'img',
    'aria-label': 'Result code histogram bar chart',
  });

  entries.forEach(([code, count], idx) => {
    const y = idx * rowH + 6;
    const barW = Math.max(6, Math.round((count / maxVal) * 390));
    const pct = total > 0 ? Math.round((count / total) * 100) : 0;
    const upper = code.toUpperCase();
    const fill = upper === 'OK' ? 'var(--ok)'
      : (upper.includes('ERR') || upper.includes('FAIL') || upper.includes('EXCEP') ? 'var(--danger)' : 'var(--brand)');

    const g = svgEl('g', { class: onFilterResultCode ? 'chart-bar-group clickable' : 'chart-bar-group' });
    const label = svgEl('text', { x: 4, y: y + 16, class: 'chart-label' });
    label.textContent = truncate(code, 24);

    const track = svgEl('rect', { x: 185, y: y + 4, width: 390, height: 18, rx: 5, class: 'chart-track' });
    const bar = svgEl('rect', { x: 185, y: y + 4, width: barW, height: 18, rx: 5, fill });

    const val = svgEl('text', { x: 585, y: y + 16, class: 'chart-value' });
    val.textContent = `${formatCompact(count)} (${pct}%)`;

    g.append(label, track, bar, val);
    if (onFilterResultCode) {
      g.addEventListener('click', () => onFilterResultCode(code));
    }
    svg.append(g);
  });

  wrapper.append(svg);
}

function buildPeakBarChart(wrapper, reportType, items) {
  const isBw = reportType === 'maxbandwidth';
  const title = document.createElement('div');
  title.className = 'chart-header';
  title.textContent = isBw ? 'Peak Bandwidth by Identifier Bucket' : 'Peak Activity Rate by Identifier Bucket';
  wrapper.append(title);

  const slice = items.slice(0, 10);
  const valKey = isBw ? 'bytecount' : 'activitycount';
  const values = slice.map((r) => Number(r[valKey] ?? 0));
  const maxVal = Math.max(1, ...values);

  const rowH = 30;
  const svgH = Math.max(60, slice.length * rowH + 12);
  const svg = svgEl('svg', {
    viewBox: `0 0 700 ${svgH}`,
    class: 'chart-svg',
    role: 'img',
    'aria-label': title.textContent,
  });

  slice.forEach((row, idx) => {
    const y = idx * rowH + 6;
    const n = values[idx];
    const barW = Math.max(6, Math.round((n / maxVal) * 390));
    const bucket = String(row.idbucket || '(All)');

    const label = svgEl('text', { x: 4, y: y + 16, class: 'chart-label' });
    label.textContent = truncate(bucket, 24);
    const track = svgEl('rect', { x: 185, y: y + 4, width: 390, height: 18, rx: 5, class: 'chart-track' });
    const bar = svgEl('rect', {
      x: 185, y: y + 4, width: barW, height: 18, rx: 5,
      fill: isBw ? 'var(--brand-2)' : 'var(--brand)',
    });
    const val = svgEl('text', { x: 585, y: y + 16, class: 'chart-value' });
    val.textContent = isBw ? formatBytes(n) : `${formatCompact(n)} ops`;

    svg.append(label, track, bar, val);
  });

  wrapper.append(svg);
}

function buildQueueStatusChart(wrapper, items) {
  const title = document.createElement('div');
  title.className = 'chart-header';
  title.textContent = 'Queue Distribution Across Document Buckets';
  wrapper.append(title);

  const segments = [
    { key: 'processed', label: 'Processed', color: 'var(--ok)' },
    { key: 'active', label: 'Active', color: 'var(--brand)' },
    { key: 'waitingforprocessing', label: 'Waiting', color: 'var(--warn)' },
    { key: 'inactive', label: 'Inactive', color: 'var(--muted)' },
    { key: 'hopcountexceeded', label: 'Hop Exceeded', color: 'var(--danger)' },
  ];

  const legend = document.createElement('div');
  legend.className = 'chart-legend';
  for (const s of segments) {
    const item = document.createElement('span');
    item.className = 'chart-legend-item';
    const dot = document.createElement('span');
    dot.className = 'chart-dot';
    dot.style.background = s.color;
    item.append(dot, document.createTextNode(s.label));
    legend.append(item);
  }
  wrapper.append(legend);

  const slice = items.slice(0, 8);
  const rowH = 30;
  const svgH = Math.max(60, slice.length * rowH + 12);
  const svg = svgEl('svg', {
    viewBox: `0 0 700 ${svgH}`,
    class: 'chart-svg',
    role: 'img',
    'aria-label': 'Queue status stacked bar chart',
  });

  slice.forEach((row, idx) => {
    const y = idx * rowH + 6;
    const bucket = String(row.idbucket || '(All)');
    const totals = segments.map((s) => Number(row[s.key] ?? 0));
    const sum = totals.reduce((a, b) => a + b, 0);

    const label = svgEl('text', { x: 4, y: y + 16, class: 'chart-label' });
    label.textContent = truncate(bucket, 24);
    const track = svgEl('rect', { x: 185, y: y + 4, width: 410, height: 18, rx: 5, class: 'chart-track' });
    svg.append(label, track);

    let cursorX = 185;
    if (sum > 0) {
      segments.forEach((s, si) => {
        const w = Math.round((totals[si] / sum) * 410);
        if (w > 0) {
          svg.append(svgEl('rect', { x: cursorX, y: y + 4, width: w, height: 18, fill: s.color }));
          cursorX += w;
        }
      });
    }
    const val = svgEl('text', { x: 604, y: y + 16, class: 'chart-value' });
    val.textContent = `${formatCompact(sum)} docs`;
    svg.append(val);
  });

  wrapper.append(svg);
}

function buildSimpleHistorySummary(wrapper, items, onFilterResultCode) {
  let okCount = 0;
  let errCount = 0;
  let totalBytes = 0;
  for (const r of items) {
    const rc = String(r.resultcode || '').toUpperCase();
    if (rc === 'OK') okCount += 1;
    else if (rc) errCount += 1;
    totalBytes += Number(r.bytes || 0);
  }

  const strip = document.createElement('div');
  strip.className = 'chart-kpi-strip';
  const addKpi = (lbl, val, cls = '', onClick = null) => {
    const box = document.createElement(onClick ? 'button' : 'div');
    if (onClick) {
      box.type = 'button';
      box.addEventListener('click', onClick);
    }
    box.className = `chart-kpi ${cls}`;
    const v = document.createElement('strong');
    v.textContent = val;
    const l = document.createElement('span');
    l.textContent = lbl;
    box.append(v, l);
    strip.append(box);
  };

  addKpi('Visible Events', String(items.length));
  addKpi('OK Events', String(okCount), 'kpi-ok', onFilterResultCode ? () => onFilterResultCode('OK') : null);
  addKpi('Non-OK / Errors', String(errCount), errCount > 0 ? 'kpi-err' : '');
  addKpi('Total Volume', formatBytes(totalBytes));
  wrapper.append(strip);

  if (items.length > 0) {
    const okPct = Math.round((okCount / items.length) * 100);
    const bar = document.createElement('div');
    bar.className = 'ratio-track';
    const fill = document.createElement('div');
    fill.className = 'ratio-fill-ok';
    fill.style.width = `${okPct}%`;
    bar.append(fill);
    wrapper.append(bar);
  }
}

function buildDocumentStatusSummary(wrapper, items) {
  const byStatus = new Map();
  for (const r of items) {
    const st = String(r.status || r.state || 'Unknown');
    byStatus.set(st, (byStatus.get(st) || 0) + 1);
  }
  const strip = document.createElement('div');
  strip.className = 'chart-kpi-strip';
  for (const [st, count] of [...byStatus.entries()].sort((a, b) => b[1] - a[1]).slice(0, 6)) {
    const box = document.createElement('div');
    box.className = 'chart-kpi';
    const v = document.createElement('strong');
    v.textContent = String(count);
    const l = document.createElement('span');
    l.textContent = st;
    box.append(v, l);
    strip.append(box);
  }
  wrapper.append(strip);
}

/* ============================================================================
 * 3. Visual GitOps Dry-Run / Apply Diff Cards
 * ============================================================================ */
export function renderGitOpsDiffSummary(container, result) {
  if (!container) return;
  container.replaceChildren();
  if (!result || !Array.isArray(result.results)) {
    container.hidden = true;
    return;
  }

  let creates = 0;
  let updates = 0;
  let unchanged = 0;
  let errors = 0;
  for (const entry of result.results) {
    const act = String(entry.action || '').toLowerCase();
    if (act.includes('create')) creates += 1;
    else if (act.includes('update')) updates += 1;
    else if (act.includes('error') || act.includes('invalid') || act.includes('fail')) errors += 1;
    else unchanged += 1;
  }

  const head = document.createElement('div');
  head.className = 'gitops-diff-summary';
  const modePill = document.createElement('span');
  modePill.className = result.valid ? 'pill pill-ok' : 'pill pill-err';
  modePill.textContent = `${result.dryRun ? 'Dry-Run Plan' : 'Applied'} · ${result.valid ? 'Valid' : 'Has Errors'}`;
  head.append(modePill);

  const addBadge = (text, cls) => {
    const sp = document.createElement('span');
    sp.className = `pill ${cls}`;
    sp.textContent = text;
    head.append(sp);
  };
  addBadge(`+${creates} Create`, 'pill-ok');
  addBadge(`~${updates} Update`, 'pill-muted');
  if (unchanged > 0) addBadge(`=${unchanged} Unchanged`, 'pill-muted');
  if (errors > 0) addBadge(`!${errors} Error`, 'pill-err');

  const grid = document.createElement('div');
  grid.className = 'gitops-diff-grid';
  for (const entry of result.results) {
    const act = String(entry.action || 'ok').toLowerCase();
    const kind = act.includes('create') ? 'create'
      : (act.includes('update') ? 'update'
        : (act.includes('error') || act.includes('invalid') || act.includes('fail') ? 'error' : 'neutral'));

    const card = document.createElement('div');
    card.className = `diff-item diff-${kind}`;

    const top = document.createElement('div');
    top.className = 'diff-item-top';
    const tag = document.createElement('span');
    tag.className = 'diff-action-tag';
    tag.textContent = String(entry.action || 'ok').toUpperCase();
    const typeLbl = document.createElement('span');
    typeLbl.className = 'diff-type';
    typeLbl.textContent = String(entry.resourceType || '');
    top.append(tag, typeLbl);

    const name = document.createElement('div');
    name.className = 'diff-name';
    name.textContent = String(entry.name || entry.id || '(unnamed)');

    card.append(top, name);
    if (entry.message) {
      const msg = document.createElement('div');
      msg.className = 'diff-msg';
      msg.textContent = String(entry.message);
      card.append(msg);
    }
    grid.append(card);
  }

  container.append(head, grid);
  container.hidden = false;
}

/* ============================================================================
 * 4. Guided First-Run Onboarding Checklist (Dashboard)
 * ============================================================================ */
export function renderOnboardingChecklist(container, resources, onNavigate) {
  if (!container) return;
  container.replaceChildren();

  const outCount = Number(resources?.['output-connections'] || 0);
  const repoCount = Number(resources?.['repository-connections'] || 0);
  const jobCount = Number(resources?.jobs || 0);

  // Only show onboarding when the instance doesn't yet have a complete crawl setup.
  if (outCount > 0 && repoCount > 0 && jobCount > 0) {
    container.hidden = true;
    return;
  }

  const card = document.createElement('div');
  card.className = 'card onboarding-card';

  const h = document.createElement('h2');
  h.className = 'card-title';
  h.textContent = 'Quick Start Checklist';
  const sub = document.createElement('p');
  sub.className = 'dialog-hint';
  sub.style.marginBlockEnd = '0.85rem';
  sub.textContent = 'Follow these 3 steps to configure and launch your first Apache ManifoldCF crawl pipeline:';

  const steps = [
    { done: outCount > 0, title: '1. Create an Output Connection', desc: 'Configure where indexed documents are delivered (e.g. Null Output, Solr, OpenSearch).', view: 'output-connections' },
    { done: repoCount > 0, title: '2. Create a Repository Connection', desc: 'Connect a content source to crawl (e.g. File System, Web, CMIS, SharePoint).', view: 'repository-connections' },
    { done: jobCount > 0, title: '3. Create & Start a Crawl Job', desc: 'Wire your repository to transformations/outputs and trigger your first crawl.', view: 'jobs' },
  ];

  const list = document.createElement('div');
  list.className = 'onboarding-steps';
  for (const step of steps) {
    const row = document.createElement('div');
    row.className = `onboarding-step${step.done ? ' done' : ''}`;

    const check = document.createElement('span');
    check.className = 'onboarding-check';
    check.setAttribute('aria-hidden', 'true');
    check.textContent = step.done ? '✓' : '•';

    const copy = document.createElement('div');
    copy.className = 'onboarding-copy';
    const stTitle = document.createElement('div');
    stTitle.className = 'onboarding-step-title';
    stTitle.textContent = step.title;
    const stDesc = document.createElement('div');
    stDesc.className = 'onboarding-step-desc';
    stDesc.textContent = step.desc;
    copy.append(stTitle, stDesc);

    const btn = document.createElement('button');
    btn.type = 'button';
    btn.className = step.done ? 'btn btn-sm' : 'btn btn-sm btn-primary';
    btn.textContent = step.done ? 'Review' : 'Configure →';
    btn.addEventListener('click', () => onNavigate(step.view));

    row.append(check, copy, btn);
    list.append(row);
  }

  card.append(h, sub, list);
  container.append(card);
  container.hidden = false;
}
