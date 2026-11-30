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

import { getLocale, setLocale, getAcceptLanguage, applyDomTranslations } from '/ui/i18n.js';
import {
  renderPipelineDiagram,
  renderReportChart,
  renderGitOpsDiffSummary,
  renderOnboardingChecklist,
} from '/ui/visuals.js';

const VIEWS = {
  dashboard: { title: 'Overview', category: 'Dashboard', kind: 'dashboard' },
  'transformation-connections': { title: 'Transformation Connections', category: 'Outputs', kind: 'connection', connectorType: 'transformation', hasStatus: true },
  'output-connections': { title: 'Output Connections', category: 'Outputs', kind: 'connection', connectorType: 'output', hasStatus: true, clearVersions: true, removeAll: true },
  'authority-groups': { title: 'Authority Groups', category: 'Authorities', kind: 'connection', connectorType: null, hasStatus: false },
  'mapping-connections': { title: 'User Mapping Connections', category: 'Authorities', kind: 'connection', connectorType: 'mapping', hasStatus: true, hasPrereq: true },
  'authority-connections': { title: 'Authority Connections', category: 'Authorities', kind: 'connection', connectorType: 'authority', hasStatus: true, hasAuthGroup: true, hasAuthDomain: true, hasPrereq: true },
  'repository-connections': { title: 'Repository Connections', category: 'Repositories', kind: 'connection', connectorType: 'repository', hasStatus: true, hasAuthGroup: true, clearHistory: true },
  'notification-connections': { title: 'Notification Connections', category: 'Repositories', kind: 'connection', connectorType: 'notification', hasStatus: true },
  jobs: { title: 'List All Jobs', category: 'Jobs', kind: 'jobs' },
  'job-statuses': { title: 'Status & Job Management', category: 'Jobs', kind: 'job-statuses' },
  'report-document': { title: 'Document Status Report', category: 'Status Reports', kind: 'report', endpoint: 'queue', reportType: 'document', filterParam: 'idmatch', defaultSort: 'identifier' },
  'report-queue': { title: 'Queue Status Report', category: 'Status Reports', kind: 'report', endpoint: 'queue', reportType: 'status', filterParam: 'idmatch', defaultSort: 'idbucket' },
  'report-simple': { title: 'Simple History Report', category: 'History Reports', kind: 'report', endpoint: 'history', reportType: 'simple', filterParam: 'entitymatch', defaultSort: 'starttime' },
  'report-maxactivity': { title: 'Maximum Activity Report', category: 'History Reports', kind: 'report', endpoint: 'history', reportType: 'maxactivity', filterParam: 'entitymatch', defaultSort: 'activitycount' },
  'report-maxbandwidth': { title: 'Maximum Bandwidth Report', category: 'History Reports', kind: 'report', endpoint: 'history', reportType: 'maxbandwidth', filterParam: 'entitymatch', defaultSort: 'bytecount' },
  'report-result': { title: 'Result Histogram Report', category: 'History Reports', kind: 'report', endpoint: 'history', reportType: 'result', filterParam: 'entitymatch', defaultSort: 'eventcount' },
  config: { title: 'Configuration-as-Code', category: 'GitOps', kind: 'config' },
};

const state = {
  view: 'dashboard',
  authHeader: sessionStorage.getItem('mcf_v2_auth') || null,
  username: sessionStorage.getItem('mcf_v2_user') || null,
  capabilities: {
    viewConnections: true,
    editConnections: true,
    viewJobs: true,
    editJobs: true,
    runJobs: true,
    viewReports: true,
  },
  editingId: null,
  editorKind: null,
  activeTab: null,
  autoRefreshTimer: null,
  tailTimer: null,
  cache: { outputs: [], transforms: [], notifications: [] },
  entityIndex: [],
  entityIndexLoaded: false,
  report: { startRow: 0, sortColumn: null, sortDir: 'descending', lastItems: [], errorsOnly: false, activeRange: '1h' },
  connectorUi: {
    mode: null,
    tabs: [],
    activeTab: '',
    activeSeq: 0,
    configuration: null,
    documentSpecification: null,
    stageSpecifications: [],
    hasRenderedPanel: false,
  },
};

const el = (id) => document.getElementById(id);

/* ============================================================================
 * Theme Toggle (modern-web-guidance: dark-mode-toggle)
 * ============================================================================ */
const COLOR_SCHEME_KEY = 'color-scheme';
const darkSchemeQuery = window.matchMedia('(prefers-color-scheme: dark)');

function applyColorSchemeMeta(stored) {
  const meta = document.querySelector('meta[name="color-scheme"]');
  if (meta) {
    meta.content = (stored === 'light' || stored === 'dark') ? stored : 'light dark';
  }
}

function toggleColorScheme() {
  let stored = null;
  try {
    stored = localStorage.getItem(COLOR_SCHEME_KEY);
  } catch {
    const currentMeta = document.querySelector('meta[name="color-scheme"]')?.content;
    stored = (currentMeta === 'light' || currentMeta === 'dark') ? currentMeta : null;
  }
  const system = darkSchemeQuery.matches ? 'dark' : 'light';
  const rendered = (stored === 'light' || stored === 'dark') ? stored : system;
  const target = rendered === 'dark' ? 'light' : 'dark';
  const nextStored = target === system ? null : target;

  try {
    if (nextStored === null) {
      localStorage.removeItem(COLOR_SCHEME_KEY);
    } else {
      localStorage.setItem(COLOR_SCHEME_KEY, nextStored);
    }
  } catch {
    // Theme still applies visually via <meta> even if persistence is blocked.
  }
  applyColorSchemeMeta(nextStored);
}

/* ============================================================================
 * Top-Layer Exit Animation Fallback (modern-web-guidance: animate-to-from-top-layer)
 * ============================================================================ */
let supportsDisplayTransition;

function canTransitionDisplay() {
  if (supportsDisplayTransition !== undefined) return supportsDisplayTransition;
  if (!window.CSS?.supports?.('transition-behavior', 'allow-discrete') || !document.body) {
    return false;
  }
  const probe = document.createElement('div');
  probe.style.cssText = 'transition: display 1s allow-discrete !important; display: block;';
  document.body.appendChild(probe);
  getComputedStyle(probe).display;
  probe.style.display = 'none';
  supportsDisplayTransition = getComputedStyle(probe).display === 'block';
  probe.remove();
  return supportsDisplayTransition;
}

function supportsTopLayerExit() {
  return Boolean(window.CSS?.supports?.('overlay', 'auto')) && canTransitionDisplay();
}

async function closeTopLayer(element, returnValue) {
  if (!element) return;
  const isDialog = element.tagName === 'DIALOG';
  if (isDialog && !element.open) return;

  if (!supportsTopLayerExit()) {
    if (element.hasAttribute('data-closing')) return;
    element.setAttribute('data-closing', '');
    const animations = typeof element.getAnimations === 'function'
      ? element.getAnimations({ subtree: true })
      : [];
    if (animations.length > 0) {
      await Promise.race([
        Promise.allSettled(animations.map((a) => a.finished)),
        new Promise((r) => setTimeout(r, 2000)),
      ]);
    }
    if (!element.hasAttribute('data-closing')) return;
    element.removeAttribute('data-closing');
  }

  if (isDialog) {
    if (element.open) {
      if (returnValue !== undefined) {
        element.close(returnValue);
      } else {
        element.close();
      }
    }
  } else if (typeof element.hidePopover === 'function' && element.matches(':popover-open')) {
    element.hidePopover();
  } else {
    element.classList.remove('toast-visible');
  }
}

/* ============================================================================
 * Toast Notification Stack & Inline Banners (modern-web-guidance: persistent-toast-notifications)
 * ============================================================================ */
const SUPPORTS_POPOVER = Object.hasOwn(HTMLElement.prototype, 'popover');
let toastSeq = 0;

function announceToast(message) {
  if (typeof document.ariaNotify === 'function') {
    document.ariaNotify(message);
    return;
  }
  const live = el('toast-live');
  if (!live) return;
  live.textContent = '';
  requestAnimationFrame(() => {
    live.textContent = message;
  });
}

function repositionToasts() {
  const region = el('toast-region');
  if (!region) return;
  const active = [...region.querySelectorAll('.toast')].filter((node) => !node.hasAttribute('data-removing'));
  let offset = 0;
  for (let i = active.length - 1; i >= 0; i -= 1) {
    const node = active[i];
    node.style.setProperty('--toast-offset', `${offset}px`);
    offset += node.offsetHeight + 10;
  }
}

function showToast(message, type = 'ok') {
  const region = el('toast-region');
  if (!region) return false;
  // Never surface a toast behind an open modal dialog.
  if (document.querySelector('dialog[open]')) {
    return false;
  }

  // Cap stacked toasts at 3 so rapid actions never climb over table action buttons.
  const MAX_VISIBLE_TOASTS = 3;
  const activeToasts = [...region.querySelectorAll('.toast:not([data-removing])')];
  while (activeToasts.length >= MAX_VISIBLE_TOASTS) {
    const oldest = activeToasts.shift();
    oldest.setAttribute('data-removing', '');
    try {
      oldest.hidePopover?.();
    } catch {
      // Ignore if popover is already closed.
    }
    oldest.remove();
  }

  const toastId = `mcf-toast-${++toastSeq}`;
  const toast = document.createElement('div');
  toast.id = toastId;
  toast.className = `toast ${type}`;
  if (SUPPORTS_POPOVER) {
    toast.setAttribute('popover', 'manual');
  }

  const body = document.createElement('span');
  body.className = 'toast-body';
  body.textContent = message;

  const closeBtn = document.createElement('button');
  closeBtn.type = 'button';
  closeBtn.className = 'btn btn-sm toast-close';
  closeBtn.textContent = 'Close';
  closeBtn.setAttribute('aria-label', 'Dismiss notification');
  if (SUPPORTS_POPOVER) {
    closeBtn.setAttribute('popovertarget', toastId);
    closeBtn.setAttribute('popovertargetaction', 'hide');
  }

  toast.append(body, closeBtn);
  region.append(toast);

  let timer = null;
  let paused = false;
  let removed = false;
  let manualClose = false;
  const priorFocus = document.activeElement instanceof HTMLElement ? document.activeElement : null;

  const finalizeRemove = (restoreFocus) => {
    if (removed) return;
    removed = true;
    if (timer) clearTimeout(timer);
    toast.setAttribute('data-removing', '');
    toast.remove();
    repositionToasts();

    if (restoreFocus) {
      const remaining = [...region.querySelectorAll('.toast:not([data-removing]) .toast-close')];
      if (remaining.length > 0) {
        remaining[remaining.length - 1].focus();
      } else if (priorFocus && priorFocus.isConnected) {
        priorFocus.focus();
      }
    }
  };

  const dismiss = async (manual = false) => {
    if (removed) return;
    if (timer) clearTimeout(timer);
    const shouldRestoreFocus = manual || toast.contains(document.activeElement);
    toast.setAttribute('data-removing', '');
    repositionToasts();
    await closeTopLayer(toast);
    finalizeRemove(shouldRestoreFocus);
  };

  const scheduleAutoDismiss = () => {
    if (type !== 'ok' || paused || removed) return;
    if (timer) clearTimeout(timer);
    timer = setTimeout(() => {
      if (!paused && !toast.contains(document.activeElement)) {
        dismiss(false);
      }
    }, 5000);
  };

  toast.addEventListener('focusin', () => {
    paused = true;
    if (timer) clearTimeout(timer);
  });
  toast.addEventListener('focusout', (e) => {
    if (!toast.contains(e.relatedTarget)) {
      paused = false;
      scheduleAutoDismiss();
    }
  });
  toast.addEventListener('pointerenter', () => {
    paused = true;
    if (timer) clearTimeout(timer);
  });
  toast.addEventListener('pointerleave', () => {
    if (!toast.contains(document.activeElement)) {
      paused = false;
      scheduleAutoDismiss();
    }
  });

  if (SUPPORTS_POPOVER) {
    closeBtn.addEventListener('click', (e) => {
      manualClose = true;
      if (!supportsTopLayerExit()) {
        e.preventDefault();
        dismiss(true);
      }
    });
    toast.addEventListener('toggle', (e) => {
      if (e.newState === 'closed') {
        const shouldRestoreFocus = manualClose || toast.contains(document.activeElement);
        toast.setAttribute('data-removing', '');
        repositionToasts();
        setTimeout(() => finalizeRemove(shouldRestoreFocus), supportsTopLayerExit() ? 240 : 0);
      }
    });
    toast.showPopover();
  } else {
    closeBtn.addEventListener('click', () => dismiss(true));
    requestAnimationFrame(() => toast.classList.add('toast-visible'));
  }

  repositionToasts();
  announceToast(message);
  scheduleAutoDismiss();
  return true;
}

function showBanner(message, type = 'ok', { inline = false } = {}) {
  const banner = el('status-banner');
  if (type === 'ok' && !inline && showToast(message, 'ok')) {
    banner.hidden = true;
    return;
  }
  banner.textContent = message;
  banner.className = `banner ${type}`;
  banner.hidden = false;
}

function clearBanner() {
  el('status-banner').hidden = true;
}

function redirectToLogin(params = '') {
  const qs = params ? `?${params}` : '';
  window.location.replace(`/ui/login.html${qs}`);
}

async function apiFetch(path, options = {}) {
  const headers = new Headers(options.headers || {});
  headers.set('X-Requested-With', 'XMLHttpRequest');
  if (state.authHeader) {
    headers.set('Authorization', state.authHeader);
  }
  if (path.startsWith('/api/v2/connector-ui/')) {
    headers.set('Accept-Language', getAcceptLanguage());
  }
  const resp = await fetch(path, { credentials: 'omit', ...options, headers });
  if (resp.status === 401) {
    state.authHeader = null;
    state.username = null;
    sessionStorage.removeItem('mcf_v2_auth');
    sessionStorage.removeItem('mcf_v2_user');
    const next = encodeURIComponent(window.location.pathname + window.location.search + window.location.hash);
    redirectToLogin(`reason=unauthorized&next=${next}`);
    throw new Error('Unauthorized (401)');
  }
  if (resp.status === 204) {
    return null;
  }
  const ct = resp.headers.get('content-type') || '';
  const body = ct.includes('json') ? await resp.json() : await resp.text();
  if (!resp.ok) {
    const detail = (body && typeof body === 'object') ? (body.detail || body.title || JSON.stringify(body)) : body;
    throw new Error(`HTTP ${resp.status}: ${detail}`);
  }
  return body;
}

function updateAuthUI() {
  const signedIn = Boolean(state.authHeader);
  el('auth-user').textContent = signedIn ? `Signed in as ${state.username}` : 'Not signed in';
  el('btn-signin').hidden = signedIn;
  el('btn-signout').hidden = !signedIn;
}

async function loadHealth() {
  const pill = el('health-pill');
  try {
    const data = await fetch('/api/v2/health').then((r) => r.json());
    pill.textContent = `Status: ${data.status} (${data.version})`;
    pill.className = 'pill pill-ok';
    return data;
  } catch {
    pill.textContent = 'Offline';
    pill.className = 'pill pill-err';
    return null;
  }
}

async function loadUserCapabilities() {
  if (!state.authHeader) return;
  try {
    const info = await apiFetch('/api/v2/auth/me');
    if (info && info.capabilities) {
      state.capabilities = { ...state.capabilities, ...info.capabilities };
    }
    const maint = el('maintenance-banner');
    if (maint) maint.hidden = !info?.maintenanceUnderway;
    for (const btn of document.querySelectorAll('.nav-btn[data-view^="report-"]')) {
      btn.hidden = state.capabilities.viewReports === false;
    }
  } catch {
    // Keep permissive defaults if older API version without /auth/me
  }
}

function updateRunningJobsBadge(statuses) {
  const badge = el('nav-running-badge');
  if (!badge) return;
  const activeCount = (statuses || []).filter((raw) => {
    const st = String(flattenMcfNode(raw).status || '').toLowerCase();
    return st === 'running' || st === 'running no connector' || st === 'starting up' || st === 'restarting' || st === 'resuming';
  }).length;
  badge.textContent = String(activeCount);
  badge.hidden = activeCount === 0;
}

function renderTableSkeleton(tbody, colCount, rowCount = 4) {
  tbody.replaceChildren();
  for (let r = 0; r < rowCount; r += 1) {
    const tr = document.createElement('tr');
    for (let c = 0; c < colCount; c += 1) {
      const td = document.createElement('td');
      const bar = document.createElement('span');
      bar.className = 'skeleton-bar';
      bar.style.maxWidth = c === 0 ? '140px' : (c === colCount - 1 ? '180px' : '220px');
      td.append(bar);
      tr.append(td);
    }
    tbody.append(tr);
  }
}

function formatMb(bytes) {
  return `${Math.round(Number(bytes || 0) / (1024 * 1024))} MB`;
}

async function renderDashboard() {
  const health = await loadHealth();
  const cards = el('metric-cards');
  const details = el('runtime-details');
  const heapWrap = el('heap-meter-wrap');
  const jobsList = el('dashboard-jobs-list');
  const onboarding = el('dashboard-onboarding');
  cards.replaceChildren();
  details.replaceChildren();
  jobsList.replaceChildren();
  heapWrap.hidden = true;
  if (onboarding) onboarding.hidden = true;

  if (health) {
    addKv(details, 'Service Status', health.status);
    addKv(details, 'ManifoldCF Version', health.version);
    addKv(details, 'Virtual Threads', String(health.virtualThreadsEnabled));
    addKv(details, 'Checked At', health.timestamp);
  }

  if (!state.authHeader) {
    const hint = document.createElement('p');
    hint.className = 'dialog-hint';
    hint.textContent = 'Sign in to view live crawl jobs and execution status.';
    jobsList.append(hint);
    showBanner('Sign in with your ManifoldCF API credentials to view metrics and manage resources.', 'ok', { inline: true });
    return;
  }

  try {
    const [metrics, statusData, jobsData] = await Promise.all([
      apiFetch('/api/v2/metrics'),
      apiFetch('/api/v2/jobs/statuses').catch(() => ({ items: [] })),
      apiFetch('/api/v2/jobs').catch(() => ({ items: [] })),
    ]);

    renderOnboardingChecklist(onboarding, metrics.resources, (targetView) => switchView(targetView));

    for (const [key, count] of Object.entries(metrics.resources || {})) {
      const card = document.createElement('button');
      card.type = 'button';
      card.className = 'card metric-card';
      const top = document.createElement('div');
      top.className = 'metric-top';
      const val = document.createElement('div');
      val.className = 'metric-value';
      val.textContent = String(count);
      const arrow = document.createElement('span');
      arrow.className = 'metric-arrow';
      arrow.setAttribute('aria-hidden', 'true');
      arrow.textContent = '→';
      top.append(val, arrow);
      const lbl = document.createElement('div');
      lbl.className = 'metric-label';
      lbl.textContent = VIEWS[key]?.title || key;
      card.append(top, lbl);
      if (VIEWS[key]) {
        card.addEventListener('click', () => switchView(key));
      }
      cards.append(card);
    }

    if (metrics.jvm) {
      addKv(details, 'Java Version', String(metrics.jvm.javaVersion || ''));
      addKv(details, 'Available CPUs', String(metrics.jvm.availableProcessors || ''));
      addKv(details, 'Active Threads', String(metrics.jvm.activeThreads || ''));

      const totalBytes = Number(metrics.jvm.totalMemoryBytes || 0);
      const freeBytes = Number(metrics.jvm.freeMemoryBytes || 0);
      const maxBytes = Number(metrics.jvm.maxMemoryBytes || totalBytes);
      const usedBytes = Math.max(0, totalBytes - freeBytes);
      if (maxBytes > 0) {
        const pct = Math.min(100, Math.max(2, Math.round((usedBytes / maxBytes) * 100)));
        el('heap-meter-label').textContent = `${formatMb(usedBytes)} / ${formatMb(maxBytes)} (${pct}%)`;
        el('heap-meter-bar').style.width = `${pct}%`;
        heapWrap.hidden = false;
      }
    }

    const nameMap = new Map();
    for (const j of jobsData.items || []) {
      const fj = flattenMcfNode(j);
      if (fj.id) nameMap.set(String(fj.id), fj.description || '');
    }
    const statuses = statusData.items || [];
    updateRunningJobsBadge(statuses);

    if (statuses.length === 0) {
      const empty = document.createElement('p');
      empty.className = 'dialog-hint';
      empty.textContent = 'No crawl jobs configured yet. Create a repository & output connection, then add a job.';
      jobsList.append(empty);
    } else {
      for (const raw of statuses.slice(0, 6)) {
        const s = flattenMcfNode(raw);
        const id = String(s.job_id || '');
        const desc = nameMap.get(id) || `Job #${id}`;
        const statusRaw = String(s.status || 'unknown').toLowerCase();
        const row = document.createElement('div');
        row.className = 'mini-job-row';

        const left = document.createElement('div');
        left.style.flex = '1 1 auto';
        const nameEl = document.createElement('div');
        nameEl.className = 'mini-job-name';
        nameEl.textContent = desc;
        const inQueue = Number(s.documents_in_queue || 0);
        const processed = Number(s.documents_processed || 0);
        const metaEl = document.createElement('div');
        metaEl.className = 'mini-job-meta';
        metaEl.textContent = `#${id} • Processed: ${processed} / ${inQueue} • Active: ${s.documents_outstanding ?? 0}`;
        left.append(nameEl, metaEl);

        if (inQueue > 0) {
          const track = document.createElement('div');
          track.className = 'job-progress-track';
          track.style.marginBlockStart = '0.3rem';
          const fill = document.createElement('div');
          fill.className = 'job-progress-fill';
          fill.style.width = `${Math.min(100, Math.round((processed / inQueue) * 100))}%`;
          track.append(fill);
          left.append(track);
        }

        const right = document.createElement('div');
        right.className = 'mini-job-right';
        const badge = document.createElement('span');
        badge.className = statusRaw === 'error' ? 'pill pill-err'
          : (statusRaw === 'done' || statusRaw === 'running' ? 'pill pill-ok' : 'pill pill-muted');
        badge.textContent = s.status || 'unknown';
        right.append(badge);

        if (state.capabilities.runJobs) {
          const isIdle = statusRaw === 'not yet run' || statusRaw === 'done' || statusRaw === 'error';
          const isPaused = statusRaw === 'paused';
          if (isIdle) {
            right.append(makeBtn('Start', 'btn btn-sm', async () => {
              await runJobAction(id, 'start');
              await renderDashboard();
            }));
          } else if (isPaused) {
            right.append(makeBtn('Resume', 'btn btn-sm', async () => {
              await runJobAction(id, 'resume');
              await renderDashboard();
            }));
          } else {
            right.append(makeBtn('Pause', 'btn btn-sm', async () => {
              await runJobAction(id, 'pause');
              await renderDashboard();
            }));
            right.append(makeBtn('Abort', 'btn btn-sm btn-danger', async () => {
              await runJobAction(id, 'stop');
              await renderDashboard();
            }));
          }
        }

        row.append(left, right);
        jobsList.append(row);
      }
    }
  } catch (err) {
    showBanner(err.message, 'error');
  }
}

function addKv(dl, key, value) {
  const dt = document.createElement('dt');
  dt.textContent = key;
  const dd = document.createElement('dd');
  dd.textContent = value;
  dl.append(dt, dd);
}

function applyTableFilter() {
  const searchEl = el('table-search');
  const pill = el('table-count-pill');
  const tbody = el('resource-tbody');
  if (!searchEl || !pill || !tbody) return;

  const query = searchEl.value.trim().toLowerCase();
  const dataRows = [...tbody.querySelectorAll('tr')].filter((tr) => tr.querySelector('th'));
  if (dataRows.length === 0) {
    pill.hidden = true;
    return;
  }

  let visible = 0;
  for (const tr of dataRows) {
    const match = query === '' || tr.textContent.toLowerCase().includes(query);
    tr.hidden = !match;
    if (match) visible += 1;
  }

  pill.textContent = query
    ? `${visible} of ${dataRows.length}`
    : `${dataRows.length} ${dataRows.length === 1 ? 'item' : 'items'}`;
  pill.hidden = false;
}

async function testAllConnectionsInTable() {
  const viewKey = state.view;
  const meta = VIEWS[viewKey];
  if (!meta || !meta.hasStatus) return;

  const btn = el('btn-test-all');
  const rows = [...el('resource-tbody').querySelectorAll('tr[data-resource-id]')];
  if (rows.length === 0) return;

  btn.disabled = true;
  let healthy = 0;
  let failed = 0;

  await Promise.all(rows.map(async (tr) => {
    const id = tr.dataset.resourceId;
    const cell = tr.querySelector('.conn-status-cell');
    if (!cell) return;
    cell.textContent = 'Checking...';
    const t0 = performance.now();
    try {
      const res = await apiFetch(`/api/v2/${viewKey}/${encodeURIComponent(id)}/status`);
      const ms = Math.max(1, Math.round(performance.now() - t0));
      const statusText = String(res.status || 'Unknown');
      const isOk = statusText.toLowerCase().includes('working') || statusText.toLowerCase() === 'ok';
      if (isOk) healthy += 1;
      else failed += 1;
      const badge = document.createElement('span');
      badge.className = isOk ? 'pill pill-ok' : 'pill pill-err';
      badge.title = statusText;
      badge.textContent = `${isOk ? 'Working' : statusText.slice(0, 28)} · ${ms} ms`;
      cell.replaceChildren(badge);
    } catch (err) {
      failed += 1;
      const badge = document.createElement('span');
      badge.className = 'pill pill-err';
      badge.title = err.message;
      badge.textContent = 'Error';
      cell.replaceChildren(badge);
    }
  }));

  btn.disabled = false;
  showBanner(`Checked ${rows.length} connection(s): ${healthy} healthy, ${failed} issue(s).`, failed === 0 ? 'ok' : 'error');
}

async function renderTableView(viewKey) {
  const meta = VIEWS[viewKey];
  el('resource-table-caption').textContent = meta.title;
  const canEdit = meta.kind === 'jobs' ? state.capabilities.editJobs : state.capabilities.editConnections;
  el('btn-create').hidden = meta.kind === 'job-statuses' || !canEdit;
  el('btn-test-all').hidden = !meta.hasStatus;
  el('auto-refresh-wrap').hidden = meta.kind !== 'job-statuses';

  const thead = el('resource-thead');
  const tbody = el('resource-tbody');
  thead.replaceChildren();
  tbody.replaceChildren();

  if (!state.authHeader) {
    redirectToLogin();
    return;
  }

  if (meta.kind === 'job-statuses') {
    await renderJobStatusesTable(thead, tbody);
    return;
  }

  const isJobs = meta.kind === 'jobs';
  const headers = isJobs
    ? ['ID', 'Description', 'Repository', 'Run Mode', 'Actions']
    : (meta.hasStatus ? ['Name', 'Class / Description', 'Live Status', 'Actions'] : ['Name', 'Class / Description', 'Actions']);

  appendHeaderRow(thead, headers);
  renderTableSkeleton(tbody, headers.length, 4);

  try {
    const data = await apiFetch(`/api/v2/${viewKey}`);
    const items = data.items || [];
    tbody.replaceChildren();
    if (items.length === 0) {
      appendEmptyRow(tbody, headers.length, `No ${meta.title.toLowerCase()} configured yet.`);
      applyTableFilter();
      return;
    }

    for (const rawItem of items) {
      const item = flattenMcfNode(rawItem);
      const tr = document.createElement('tr');
      const id = isJobs ? String(item.id || '') : String(item.name || '');
      tr.dataset.resourceId = id;

      const rowHeader = document.createElement('th');
      rowHeader.scope = 'row';
      rowHeader.textContent = id;
      tr.append(rowHeader);

      if (isJobs) {
        tr.append(makeCell('Description', String(item.description || '')));
        tr.append(makeCell('Repository', String(item.repository_connection || '')));
        tr.append(makeCell('Run Mode', String(item.run_mode || '')));
      } else {
        const info = item.class_name || item.description || '';
        tr.append(makeCell('Class / Description', String(info)));
        if (meta.hasStatus) {
          const statusTd = makeCell('Live Status', '—');
          statusTd.className = 'conn-status-cell';
          tr.append(statusTd);
        }
      }

      const actionsTd = document.createElement('td');
      actionsTd.dataset.label = 'Actions';
      const actions = document.createElement('div');
      actions.className = 'row-actions';

      actions.append(makeBtn('View', 'btn btn-sm', () => openResourceViewDialog(viewKey, id, item)));

      if (isJobs) {
        if (state.capabilities.editJobs) {
          actions.append(makeBtn('Copy', 'btn btn-sm', () => openEditorDialog('jobs', null, item, true)));
        }
        if (state.capabilities.runJobs) {
          for (const [label, act] of [['Start', 'start'], ['Start Minimal', 'start-minimal'], ['Pause', 'pause'], ['Resume', 'resume'], ['Abort', 'stop']]) {
            actions.append(makeBtn(label, 'btn btn-sm', () => runJobAction(id, act)));
          }
          actions.append(makeBtn('Reset Seeding', 'btn btn-sm', () => confirmAction(
            'Reset Seeding',
            `Reset seeding for job '${item.description || id}'? The next run will re-seed all documents.`,
            'Reset Seeding',
            () => runJobAction(id, 'reseed'),
          )));
        }
        actions.append(makeBtn('Status', 'btn btn-sm', () => showJobStatus(id)));
      } else if (meta.hasStatus) {
        actions.append(makeBtn('Status', 'btn btn-sm', () => checkConnectionStatus(viewKey, id, tr.querySelector('.conn-status-cell'))));
      }

      if (canEdit && meta.clearVersions) {
        actions.append(makeBtn('Re-ingest All', 'btn btn-sm', () => confirmAction(
          'Re-ingest All Associated Documents',
          `Force all documents associated with output connection '${id}' to be re-ingested on the next crawl?`,
          'Re-ingest All',
          () => runMaintenanceAction(`/api/v2/${viewKey}/${encodeURIComponent(id)}/clear-versions`, `Queued re-ingest of all documents for '${id}'.`),
        )));
      }
      if (canEdit && meta.removeAll) {
        actions.append(makeBtn('Remove All', 'btn btn-sm', () => confirmAction(
          'Remove All Associated Documents',
          `Forget all document ingestion records associated with output connection '${id}'?`,
          'Remove All',
          () => runMaintenanceAction(`/api/v2/${viewKey}/${encodeURIComponent(id)}/remove-all`, `Removed all document records for '${id}'.`),
        )));
      }
      if (canEdit && meta.clearHistory) {
        actions.append(makeBtn('Clear History', 'btn btn-sm', () => confirmAction(
          'Clear Connection History',
          `Clear all recorded history data associated with repository connection '${id}'?`,
          'Clear History',
          () => runMaintenanceAction(`/api/v2/${viewKey}/${encodeURIComponent(id)}/clear-history`, `Cleared history for '${id}'.`),
        )));
      }

      if (canEdit) {
        actions.append(makeBtn('Edit', 'btn btn-sm', () => openEditorDialog(viewKey, id, item)));
        actions.append(makeBtn('Delete', 'btn btn-sm btn-danger', () => confirmDelete(viewKey, id)));
      }
      actionsTd.append(actions);
      tr.append(actionsTd);
      tbody.append(tr);
    }
    applyTableFilter();
  } catch (err) {
    tbody.replaceChildren();
    showBanner(err.message, 'error');
  }
}

function makeExactCountCell(label, count, exactFlag) {
  const td = document.createElement('td');
  td.dataset.label = label;
  const isApprox = exactFlag === false || exactFlag === 'false';
  if (isApprox) {
    const gt = document.createElement('span');
    gt.className = 'approx-badge';
    gt.title = 'Approximate count (capped by org.apache.manifoldcf.ui.maxstatuscount)';
    gt.textContent = '> ';
    td.append(gt);
  }
  td.append(document.createTextNode(count !== undefined && count !== null ? String(count) : '-'));
  return td;
}

async function renderJobStatusesTable(thead, tbody) {
  const headers = ['Job Name / ID', 'Status', 'Start Time', 'End Time', 'Queued', 'Active', 'Processed', 'Progress', 'Actions'];
  appendHeaderRow(thead, headers);
  renderTableSkeleton(tbody, headers.length, 4);

  try {
    const [statusData, jobsData] = await Promise.all([
      apiFetch('/api/v2/jobs/statuses'),
      apiFetch('/api/v2/jobs').catch(() => ({ items: [] })),
    ]);
    const nameMap = new Map();
    for (const j of jobsData.items || []) {
      const fj = flattenMcfNode(j);
      if (fj.id) nameMap.set(String(fj.id), fj.description || '');
    }

    const items = statusData.items || [];
    updateRunningJobsBadge(items);
    tbody.replaceChildren();

    if (items.length === 0) {
      appendEmptyRow(tbody, headers.length, 'No jobs found.');
      applyTableFilter();
      return;
    }

    for (const raw of items) {
      const s = flattenMcfNode(raw);
      const id = String(s.job_id || '');
      const desc = nameMap.get(id);
      const tr = document.createElement('tr');

      const th = document.createElement('th');
      th.scope = 'row';
      th.textContent = desc ? `${desc} (#${id})` : id;
      tr.append(th);

      const statusRaw = String(s.status || 'unknown').toLowerCase();
      const statusTd = document.createElement('td');
      statusTd.dataset.label = 'Status';
      const badge = document.createElement('span');
      const pillClass = statusRaw === 'error' ? 'pill pill-err'
        : (statusRaw === 'done' || statusRaw === 'running' || statusRaw === 'starting up' || statusRaw === 'resuming' ? 'pill pill-ok' : 'pill pill-muted');
      badge.className = pillClass;
      badge.textContent = s.status || 'unknown';
      statusTd.append(badge);
      if (s.errortext) {
        const errSpan = document.createElement('span');
        errSpan.className = 'status-err-text';
        errSpan.textContent = String(s.errortext);
        statusTd.append(errSpan);
      }
      tr.append(statusTd);

      const startEmpty = !s.start_time || Number(s.start_time) <= 0;
      const endEmpty = !s.end_time || Number(s.end_time) <= 0;
      tr.append(startEmpty ? makeCell('Start Time', 'Not started') : makeTimeCell('Start Time', s.start_time));
      if (startEmpty) {
        tr.append(makeCell('End Time', 'Never run'));
      } else if (endEmpty) {
        tr.append(makeCell('End Time', statusRaw === 'done' ? 'Aborted' : 'Running...'));
      } else {
        tr.append(makeTimeCell('End Time', s.end_time));
      }

      tr.append(makeExactCountCell('Queued', s.documents_in_queue, s.queue_exact));
      tr.append(makeExactCountCell('Active', s.documents_outstanding, s.outstanding_exact));
      tr.append(makeExactCountCell('Processed', s.documents_processed, s.processed_exact));

      const progTd = document.createElement('td');
      progTd.dataset.label = 'Progress';
      const inQ = Number(s.documents_in_queue || 0);
      const proc = Number(s.documents_processed || 0);
      const pct = inQ > 0 ? Math.min(100, Math.round((proc / inQ) * 100)) : (statusRaw === 'done' ? 100 : 0);
      const progWrap = document.createElement('div');
      progWrap.className = 'job-progress-wrap';
      const track = document.createElement('div');
      track.className = 'job-progress-track';
      const fill = document.createElement('div');
      fill.className = 'job-progress-fill';
      fill.style.width = `${pct}%`;
      track.append(fill);
      const pctLbl = document.createElement('span');
      pctLbl.className = 'mini-job-meta';
      pctLbl.textContent = `${pct}%`;
      progWrap.append(track, pctLbl);
      progTd.append(progWrap);
      tr.append(progTd);

      const actionsTd = document.createElement('td');
      actionsTd.dataset.label = 'Actions';
      const actions = document.createElement('div');
      actions.className = 'row-actions';

      const isIdle = statusRaw === 'not yet run' || statusRaw === 'done' || statusRaw === 'error';
      const isPaused = statusRaw === 'paused';
      const isActive = statusRaw === 'running' || statusRaw === 'running no connector' || statusRaw === 'waiting' || statusRaw === 'starting up';

      if (state.capabilities.runJobs) {
        const jobBtns = [];
        if (isIdle) {
          jobBtns.push(['Start', 'start'], ['Start Minimal', 'start-minimal']);
        } else {
          if (isPaused) {
            jobBtns.push(['Resume', 'resume']);
          } else if (isActive) {
            jobBtns.push(['Pause', 'pause']);
          }
          jobBtns.push(['Restart', 'restart'], ['Restart Minimal', 'restart-minimal'], ['Abort', 'stop']);
        }
        for (const [label, action] of jobBtns) {
          actions.append(makeBtn(label, 'btn btn-sm', async () => {
            await runJobAction(id, action);
            await renderTableView('job-statuses');
          }));
        }
        if (isIdle) {
          actions.append(makeBtn('Reset Seeding', 'btn btn-sm', () => confirmAction(
            'Reset Seeding',
            `Reset seeding for job '${desc || id}'?`,
            'Reset Seeding',
            async () => {
              await runJobAction(id, 'reseed');
              await renderTableView('job-statuses');
            },
          )));
        }
      }
      actions.append(makeBtn('Details', 'btn btn-sm', () => openViewDialog(`Job Status: ${desc || id}`, s)));
      actionsTd.append(actions);
      tr.append(actionsTd);
      tbody.append(tr);
    }
    applyTableFilter();
  } catch (err) {
    tbody.replaceChildren();
    showBanner(err.message, 'error');
  }
}

function toLocalDateTimeInput(date) {
  const pad = (n) => String(n).padStart(2, '0');
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}`;
}

function applyReportRangePreset(rangeKey) {
  state.report.activeRange = rangeKey;
  for (const btn of document.querySelectorAll('#report-range-presets .chip-btn')) {
    btn.classList.toggle('active', btn.dataset.range === rangeKey);
  }
  const now = new Date();
  const offsets = { '15m': 15 * 60_000, '1h': 60 * 60_000, '24h': 24 * 60 * 60_000, '7d': 7 * 24 * 60 * 60_000 };
  if (offsets[rangeKey]) {
    el('report-start').value = toLocalDateTimeInput(new Date(now.getTime() - offsets[rangeKey]));
    el('report-end').value = '';
  } else {
    el('report-start').value = '';
    el('report-end').value = '';
  }
}

function getMultiPickerValues(listId) {
  const container = el(listId);
  if (!container) return [];
  return [...container.querySelectorAll('input[type="checkbox"]:checked')].map((cb) => cb.value);
}

function syncMultiPickerSummary(listId, summaryId, allLabel) {
  const vals = getMultiPickerValues(listId);
  const summary = el(summaryId);
  if (!summary) return;
  summary.textContent = vals.length === 0 ? allLabel : `${vals.length} selected`;
}

function clearMultiPicker(listId, summaryId, allLabel) {
  const container = el(listId);
  if (!container) return;
  for (const cb of container.querySelectorAll('input[type="checkbox"]')) {
    cb.checked = false;
  }
  syncMultiPickerSummary(listId, summaryId, allLabel);
}

function downloadBlob(filename, content, mimeType) {
  const blob = new Blob([content], { type: mimeType });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  a.click();
  URL.revokeObjectURL(url);
}

function exportReportData(format) {
  const items = state.report.lastItems || [];
  if (items.length === 0) return;
  const baseName = `${state.view}-${new Date().toISOString().slice(0, 19).replace(/[:T]/g, '-')}`;
  if (format === 'json') {
    downloadBlob(`${baseName}.json`, JSON.stringify(items, null, 2), 'application/json');
    showBanner(`Exported ${items.length} row(s) as JSON.`, 'ok');
    return;
  }
  const cols = Object.keys(items[0]);
  const esc = (v) => {
    const s = String(v ?? '');
    return /[",\r\n]/.test(s) ? `"${s.replace(/"/g, '""')}"` : s;
  };
  const lines = [cols.map(esc).join(','), ...items.map((r) => cols.map((c) => esc(r[c])).join(','))];
  downloadBlob(`${baseName}.csv`, lines.join('\r\n'), 'text/csv;charset=utf-8');
  showBanner(`Exported ${items.length} row(s) as CSV.`, 'ok');
}

async function renderReportView(viewKey) {
  const meta = VIEWS[viewKey];
  state.report = {
    startRow: 0,
    sortColumn: meta.defaultSort || null,
    sortDir: meta.endpoint === 'history' ? 'descending' : 'ascending',
    lastItems: [],
    errorsOnly: false,
    activeRange: '1h',
  };
  el('report-table-caption').textContent = meta.title;
  el('report-thead').replaceChildren();
  el('report-tbody').replaceChildren();
  el('report-chart-host').hidden = true;
  el('report-chart-host').replaceChildren();
  el('report-page-info').textContent = '';
  el('report-prev').disabled = true;
  el('report-next').disabled = true;
  el('report-export-csv').disabled = true;
  el('report-export-json').disabled = true;

  const isQueue = meta.endpoint === 'queue';
  const isHistory = meta.endpoint === 'history';
  el('report-filter-label').textContent = isQueue ? 'Identifier Regexp' : 'Entity Regexp';
  el('report-filter').value = '';
  el('report-offset').value = '';
  el('report-resultcode').value = '';
  el('report-insensitive').checked = false;
  el('btn-report-errors-only')?.classList.remove('active');

  clearMultiPicker('report-state-list', 'report-state-summary', '(All states)');
  clearMultiPicker('report-status-list', 'report-status-summary', '(All statuses)');

  el('report-quick-bar').hidden = !isHistory;
  el('report-job-wrap').hidden = !isQueue;
  el('report-activity-wrap').hidden = !isHistory;
  el('report-state-wrap').hidden = !isQueue;
  el('report-status-wrap').hidden = !isQueue;
  el('report-offset-wrap').hidden = !isQueue;
  el('report-start-wrap').hidden = !isHistory;
  el('report-end-wrap').hidden = !isHistory;
  el('report-resultcode-wrap').hidden = !isHistory;
  el('report-idbucket-wrap').hidden = !(meta.reportType === 'status' || meta.reportType === 'maxactivity' || meta.reportType === 'maxbandwidth' || meta.reportType === 'result');
  el('report-rcbucket-wrap').hidden = meta.reportType !== 'result';
  el('report-interval-wrap').hidden = !(meta.reportType === 'maxactivity' || meta.reportType === 'maxbandwidth');

  if (isHistory) {
    applyReportRangePreset('1h');
  } else {
    el('report-start').value = '';
    el('report-end').value = '';
  }

  if (!state.authHeader) {
    redirectToLogin();
    return;
  }

  await populateSelectFromApi('report-conn', '/api/v2/repository-connections');
  await refreshReportConnectionFilters();
  if (el('report-conn').options.length === 0) {
    appendEmptyRow(el('report-tbody'), 1, 'Create a Repository Connection first to run reports.');
  }
}

async function refreshReportConnectionFilters() {
  const meta = VIEWS[state.view];
  if (!meta || meta.kind !== 'report') return;
  const conn = el('report-conn').value;
  if (meta.endpoint === 'queue') {
    await populateJobCheckboxes('report-job-list', 'report-job-summary', conn);
  } else {
    await populateActivityCheckboxes('report-activity-list', 'report-activity-summary', conn);
  }
}

async function populateJobCheckboxes(listId, summaryId, connectionName = '') {
  const box = el(listId);
  if (!box) return;
  box.replaceChildren();
  try {
    const data = await apiFetch('/api/v2/jobs');
    for (const item of data.items || []) {
      const flat = flattenMcfNode(item);
      if (flat.id && (!connectionName || flat.repository_connection === connectionName)) {
        const lbl = document.createElement('label');
        const cb = document.createElement('input');
        cb.type = 'checkbox';
        cb.value = String(flat.id);
        cb.addEventListener('change', () => syncMultiPickerSummary(listId, summaryId, '(All jobs)'));
        lbl.append(cb, document.createTextNode(`${flat.id} — ${flat.description || ''}`));
        box.append(lbl);
      }
    }
    if (box.children.length === 0) {
      const empty = document.createElement('span');
      empty.className = 'dialog-hint';
      empty.textContent = 'No jobs for this connection';
      box.append(empty);
    }
  } catch {
    // Ignore
  }
  syncMultiPickerSummary(listId, summaryId, '(All jobs)');
}

async function populateActivityCheckboxes(listId, summaryId, connectionName) {
  const box = el(listId);
  if (!box) return;
  box.replaceChildren();
  if (!connectionName) {
    syncMultiPickerSummary(listId, summaryId, '(All activities)');
    return;
  }
  try {
    const data = await apiFetch(`/api/v2/reports/activities/${encodeURIComponent(connectionName)}`);
    for (const act of data.activities || []) {
      const lbl = document.createElement('label');
      const cb = document.createElement('input');
      cb.type = 'checkbox';
      cb.value = act;
      cb.addEventListener('change', () => syncMultiPickerSummary(listId, summaryId, '(All activities)'));
      lbl.append(cb, document.createTextNode(act));
      box.append(lbl);
    }
    if (box.children.length === 0) {
      const empty = document.createElement('span');
      empty.className = 'dialog-hint';
      empty.textContent = 'No activities registered';
      box.append(empty);
    }
  } catch {
    // Ignore
  }
  syncMultiPickerSummary(listId, summaryId, '(All activities)');
}

async function executeReport(resetPage = true) {
  const meta = VIEWS[state.view];
  const conn = el('report-conn').value;
  if (!conn) {
    showBanner('Select a repository connection.', 'error');
    return;
  }
  if (resetPage) {
    state.report.startRow = 0;
  }
  const rows = Math.max(1, Number(el('report-rows').value || '20'));
  const insensitive = el('report-insensitive').checked;
  const qs = new URLSearchParams({
    report: meta.reportType,
    startrow: String(state.report.startRow),
    rowcount: String(rows),
  });
  if (state.report.sortColumn) {
    qs.set('sortcolumn', state.report.sortColumn);
    qs.set('sortcolumn_direction', state.report.sortDir);
  }
  const filterVal = el('report-filter').value.trim();
  if (filterVal) {
    qs.set(insensitive ? `${meta.filterParam}_insensitive` : meta.filterParam, filterVal);
  }

  if (meta.endpoint === 'queue') {
    for (const j of getMultiPickerValues('report-job-list')) qs.append('job', j);
    for (const st of getMultiPickerValues('report-state-list')) qs.append('statematch', st);
    for (const ss of getMultiPickerValues('report-status-list')) qs.append('statusmatch', ss);
    const offsetStr = el('report-offset').value.trim();
    if (offsetStr !== '') {
      const offsetMin = Number(offsetStr);
      if (!Number.isNaN(offsetMin)) {
        qs.set('now', String(Math.max(0, Date.now() + offsetMin * 60_000)));
      }
    }
  } else {
    for (const act of getMultiPickerValues('report-activity-list')) qs.append('activity', act);
    if (el('report-start').value) qs.set('starttime', String(new Date(el('report-start').value).getTime()));
    if (el('report-end').value) qs.set('endtime', String(new Date(el('report-end').value).getTime()));
    const rcVal = el('report-resultcode').value.trim();
    if (rcVal) qs.set(insensitive ? 'resultcodematch_insensitive' : 'resultcodematch', rcVal);
    if (!el('report-rcbucket-wrap').hidden && el('report-rcbucket').value.trim()) qs.set('resultcodebucket', el('report-rcbucket').value.trim());
    if (!el('report-interval-wrap').hidden && el('report-interval').value) qs.set('interval', el('report-interval').value);
  }
  if (!el('report-idbucket-wrap').hidden && el('report-idbucket').value.trim()) {
    qs.set('idbucket', el('report-idbucket').value.trim());
  }

  const thead = el('report-thead');
  const tbody = el('report-tbody');
  thead.replaceChildren();
  renderTableSkeleton(tbody, 5, 4);

  try {
    const data = await apiFetch(`/api/v2/reports/${meta.endpoint}/${encodeURIComponent(conn)}?${qs.toString()}`);
    const items = data.items || [];
    state.report.lastItems = items;
    tbody.replaceChildren();

    el('report-prev').disabled = state.report.startRow <= 0;
    el('report-next').disabled = items.length < rows;
    el('report-export-csv').disabled = items.length === 0;
    el('report-export-json').disabled = items.length === 0;
    el('report-page-info').textContent = items.length > 0
      ? `Showing rows ${state.report.startRow + 1}–${state.report.startRow + items.length}`
      : '0 rows';

    const chartHost = el('report-chart-host');
    if (el('report-show-chart')?.checked && items.length > 0) {
      renderReportChart(chartHost, {
        reportType: meta.reportType,
        items,
        onFilterResultCode: meta.endpoint === 'history' ? (code) => {
          el('report-resultcode').value = code.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
          executeReport(true);
        } : null,
      });
    } else {
      chartHost.hidden = true;
      chartHost.replaceChildren();
    }

    if (items.length === 0) {
      appendEmptyRow(tbody, 1, 'No report rows returned for the selected criteria.');
      return;
    }

    const cols = Object.keys(items[0]);
    const htr = document.createElement('tr');
    for (const col of cols) {
      const th = document.createElement('th');
      th.scope = 'col';
      th.className = 'sortable';
      const arrow = state.report.sortColumn === col ? (state.report.sortDir === 'ascending' ? ' ▲' : ' ▼') : '';
      th.textContent = col + arrow;
      th.addEventListener('click', () => {
        if (state.report.sortColumn === col) {
          state.report.sortDir = state.report.sortDir === 'ascending' ? 'descending' : 'ascending';
        } else {
          state.report.sortColumn = col;
          state.report.sortDir = 'ascending';
        }
        executeReport(true);
      });
      htr.append(th);
    }
    thead.append(htr);

    for (const row of items) {
      const tr = document.createElement('tr');
      cols.forEach((col, idx) => {
        const rawVal = row[col] ?? '';
        const isTimeCol = (col === 'starttime' || col === 'endtime' || col === 'scheduled') && rawVal;
        if (idx === 0) {
          const th = document.createElement('th');
          th.scope = 'row';
          th.textContent = isTimeCol ? formatTimestamp(rawVal) : String(rawVal);
          tr.append(th);
        } else if (isTimeCol) {
          tr.append(makeTimeCell(col, rawVal));
        } else {
          tr.append(makeCell(col, String(rawVal)));
        }
      });
      tbody.append(tr);
    }
    showBanner(`Loaded ${items.length} row(s) for ${meta.title}.`, 'ok');
  } catch (err) {
    tbody.replaceChildren();
    showBanner(err.message, 'error');
  }
}

// ---- Dynamic Native Connector UI Bridge ----

function resetConnectorUiState() {
  state.connectorUi = {
    mode: null,
    tabs: [],
    activeTab: '',
    activeSeq: 0,
    configuration: null,
    documentSpecification: null,
    stageSpecifications: [],
    hasRenderedPanel: false,
  };
  el('connector-ui-host').replaceChildren();
  el('connector-ui-scripts').replaceChildren();
  el('connector-ui-status').hidden = true;
  window.checkConfig = undefined;
  window.checkConfigForSave = undefined;
  window.checkSpecification = undefined;
  window.checkSpecificationForSave = undefined;
}

function mountConnectorHtml(headerHtml, bodyHtml) {
  window.checkConfig = undefined;
  window.checkConfigForSave = undefined;
  window.checkSpecification = undefined;
  window.checkSpecificationForSave = undefined;

  const host = el('connector-ui-host');
  host.innerHTML = bodyHtml || '<p class="dialog-hint">No connector-specific settings for this tab.</p>';

  const scriptsContainer = el('connector-ui-scripts');
  scriptsContainer.replaceChildren();

  const temp = document.createElement('div');
  temp.innerHTML = headerHtml || '';
  const scriptNodes = [...temp.querySelectorAll('script'), ...host.querySelectorAll('script')];
  for (const s of scriptNodes) {
    const code = (s.textContent || '')
      .replace(/^\s*<!--/, '')
      .replace(/\/\/-->\s*$/, '')
      .replace(/-->\s*$/, '');
    if (code.trim()) {
      const fresh = document.createElement('script');
      fresh.type = 'text/javascript';
      fresh.textContent = code;
      scriptsContainer.append(fresh);
    }
    if (s.parentNode === host) {
      s.remove();
    }
  }
  state.connectorUi.hasRenderedPanel = true;
}

async function collectConnectorFormFields() {
  const host = el('connector-ui-host');
  const formFields = {};
  const binaryFieldsBase64 = {};

  const elements = host.querySelectorAll('input, select, textarea');
  for (const field of elements) {
    const name = field.name;
    if (!name || field.disabled) continue;

    if (field.tagName === 'INPUT') {
      const type = (field.type || 'text').toLowerCase();
      if (type === 'button' || type === 'submit' || type === 'reset' || type === 'image') continue;
      if ((type === 'checkbox' || type === 'radio') && !field.checked) continue;
      if (type === 'file') {
        if (field.files && field.files.length > 0) {
          const buf = await field.files[0].arrayBuffer();
          const bytes = new Uint8Array(buf);
          let bin = '';
          for (let i = 0; i < bytes.length; i++) bin += String.fromCharCode(bytes[i]);
          binaryFieldsBase64[name] = btoa(bin);
        }
        continue;
      }
      if (!formFields[name]) formFields[name] = [];
      formFields[name].push(field.value);
    } else if (field.tagName === 'SELECT') {
      const vals = [...field.selectedOptions].map((o) => o.value);
      if (vals.length > 0) {
        if (!formFields[name]) formFields[name] = [];
        formFields[name].push(...vals);
      }
    } else if (field.tagName === 'TEXTAREA') {
      if (!formFields[name]) formFields[name] = [];
      formFields[name].push(field.value);
    }
  }
  return { formFields, binaryFieldsBase64 };
}

function collectJobStagesForConnectorUi() {
  const stages = [];
  let idx = 0;
  for (const row of el('job-pipeline-list').querySelectorAll('.dynamic-row')) {
    const isOutput = row.dataset.isOutput === 'true';
    const conn = row.querySelector('select').value;
    stages.push({
      stageType: isOutput ? 'output' : 'transformation',
      connectionName: conn,
      specification: state.connectorUi.stageSpecifications[idx] || {},
    });
    idx++;
  }
  for (const row of el('job-notifications-list').querySelectorAll('.dynamic-row')) {
    const conn = row.querySelector('select').value;
    stages.push({
      stageType: 'notification',
      connectionName: conn,
      specification: state.connectorUi.stageSpecifications[idx] || {},
    });
    idx++;
  }
  return stages;
}

async function loadConnectionConnectorUi(requestedTab = null, keepCurrentNonConnectorTab = true) {
  const meta = VIEWS[state.view];
  if (!meta || !meta.connectorType) return;
  const className = el('conn-class').value;
  if (!className) return;

  const statusEl = el('connector-ui-status');
  statusEl.textContent = 'Loading connector configuration panel...';
  statusEl.hidden = false;

  try {
    const res = await apiFetch('/api/v2/connector-ui/connection/render', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        resourceType: state.view,
        className,
        connectionName: state.editingId,
        configuration: state.connectorUi.configuration,
        activeTab: requestedTab,
      }),
    });
    state.connectorUi.mode = 'connection';
    state.connectorUi.tabs = res.tabs || [];
    state.connectorUi.activeTab = res.activeTab || '';
    state.connectorUi.configuration = res.configuration || {};
    mountConnectorHtml(res.headerHtml, res.bodyHtml);
    statusEl.hidden = true;
    rebuildConnectionEditorTabs(keepCurrentNonConnectorTab ? state.activeTab : null);
    syncEditorFormToJson();
  } catch (err) {
    statusEl.textContent = `Connector UI unavailable: ${err.message}`;
    statusEl.hidden = false;
  }
}

async function processConnectionConnectorUi(nextTab = null, anchor = null) {
  const className = el('conn-class').value;
  if (!className || !state.connectorUi.hasRenderedPanel) return true;
  const { formFields, binaryFieldsBase64 } = await collectConnectorFormFields();

  const res = await apiFetch('/api/v2/connector-ui/connection/process', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      resourceType: state.view,
      className,
      connectionName: state.editingId,
      configuration: state.connectorUi.configuration,
      formFields,
      binaryFieldsBase64,
      nextTab: nextTab || state.connectorUi.activeTab,
    }),
  });
  state.connectorUi.tabs = res.tabs || [];
  state.connectorUi.activeTab = res.activeTab || '';
  state.connectorUi.configuration = res.configuration || {};
  mountConnectorHtml(res.headerHtml, res.bodyHtml);
  if (res.error) {
    el('editor-error').textContent = res.error;
    el('editor-error').hidden = false;
    return false;
  }
  el('editor-error').hidden = true;
  if (anchor) {
    const target = el('connector-ui-host').querySelector(`[name="${CSS.escape(anchor)}"], #${CSS.escape(anchor)}`);
    if (target) target.scrollIntoView({ block: 'nearest' });
  }
  syncEditorFormToJson();
  return true;
}

async function loadJobConnectorUi(requestedTab = null, requestedSeq = null, keepCurrentNonConnectorTab = true) {
  const repoConn = el('job-repo').value;
  const stages = collectJobStagesForConnectorUi();
  if (!repoConn && stages.length === 0) return;

  const statusEl = el('connector-ui-status');
  statusEl.textContent = 'Loading connector job specification panel...';
  statusEl.hidden = false;

  try {
    const res = await apiFetch('/api/v2/connector-ui/job/render', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        jobId: state.editingId,
        repositoryConnectionName: repoConn,
        documentSpecification: state.connectorUi.documentSpecification,
        stages,
        activeTab: requestedTab,
        activeSequenceNumber: requestedSeq,
      }),
    });
    state.connectorUi.mode = 'job';
    state.connectorUi.tabs = res.tabs || [];
    state.connectorUi.activeTab = res.activeTab || '';
    state.connectorUi.activeSeq = res.activeSequenceNumber ?? 0;
    state.connectorUi.documentSpecification = res.documentSpecification || {};
    state.connectorUi.stageSpecifications = res.stageSpecifications || [];
    renderHopFilterInputs(res.relationshipTypes || []);
    mountConnectorHtml(res.headerHtml, res.bodyHtml);
    statusEl.hidden = true;
    rebuildJobEditorTabs(keepCurrentNonConnectorTab ? state.activeTab : null);
    syncEditorFormToJson();
  } catch (err) {
    statusEl.textContent = `Job connector UI unavailable: ${err.message}`;
    statusEl.hidden = false;
  }
}

async function processJobConnectorUi(nextTab = null, nextSeq = null, anchor = null) {
  if (!state.connectorUi.hasRenderedPanel) return true;
  const repoConn = el('job-repo').value;
  const stages = collectJobStagesForConnectorUi();
  const { formFields, binaryFieldsBase64 } = await collectConnectorFormFields();

  const res = await apiFetch('/api/v2/connector-ui/job/process', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      jobId: state.editingId,
      repositoryConnectionName: repoConn,
      documentSpecification: state.connectorUi.documentSpecification,
      stages,
      formFields,
      binaryFieldsBase64,
      nextTab: nextTab ?? state.connectorUi.activeTab,
      nextSequenceNumber: nextSeq ?? state.connectorUi.activeSeq,
    }),
  });
  state.connectorUi.tabs = res.tabs || [];
  state.connectorUi.activeTab = res.activeTab || '';
  state.connectorUi.activeSeq = res.activeSequenceNumber ?? 0;
  state.connectorUi.documentSpecification = res.documentSpecification || {};
  state.connectorUi.stageSpecifications = res.stageSpecifications || [];
  mountConnectorHtml(res.headerHtml, res.bodyHtml);
  if (res.error) {
    el('editor-error').textContent = res.error;
    el('editor-error').hidden = false;
    return false;
  }
  el('editor-error').hidden = true;
  if (anchor) {
    const target = el('connector-ui-host').querySelector(`[name="${CSS.escape(anchor)}"], #${CSS.escape(anchor)}`);
    if (target) target.scrollIntoView({ block: 'nearest' });
  }
  syncEditorFormToJson();
  return true;
}

// Legacy ManifoldCF JS shims invoked by connector-rendered buttons & validators
window.isInteger = (val) => /^-?\d+$/.test(String(val ?? '').trim());
window.isRegularExpression = (val) => {
  try {
    new RegExp(String(val ?? ''));
    return true;
  } catch {
    return false;
  }
};
window.postForm = () => {
  if (state.connectorUi.mode === 'connection') {
    processConnectionConnectorUi(state.connectorUi.activeTab);
  } else if (state.connectorUi.mode === 'job') {
    processJobConnectorUi(state.connectorUi.activeTab, state.connectorUi.activeSeq);
  }
};
window.postFormSetAnchor = (anchor) => {
  if (state.connectorUi.mode === 'connection') {
    processConnectionConnectorUi(state.connectorUi.activeTab, anchor);
  } else if (state.connectorUi.mode === 'job') {
    processJobConnectorUi(state.connectorUi.activeTab, state.connectorUi.activeSeq, anchor);
  }
};
window.SelectTab = (tabName) => {
  if (state.connectorUi.mode === 'connection' && state.connectorUi.tabs.includes(tabName)) {
    activateEditorTab(`connector:${tabName}`);
  }
};
window.SelectSequencedTab = (tabName, seq) => {
  if (state.connectorUi.mode === 'job') {
    activateEditorTab(`connector:${seq}:${tabName}`);
  }
};

// ---- Tabbed Editor (Connections & Jobs) ----

function rebuildConnectionEditorTabs(preserveTabId = null) {
  const meta = VIEWS[state.view];
  const tabs = [{ id: 'conn-general', label: 'Name & Type' }];
  if (meta.connectorType) {
    tabs.push({ id: 'conn-throttling', label: 'Throttling' });
    for (const ctab of state.connectorUi.tabs) {
      tabs.push({ id: `connector:${ctab}`, label: ctab, connectorTab: ctab });
    }
    tabs.push({ id: 'conn-params', label: 'Raw Parameters' });
  }
  tabs.push({ id: 'json', label: 'Advanced JSON' });
  setupEditorTabs(tabs, preserveTabId || 'conn-general');
}

function rebuildJobEditorTabs(preserveTabId = null) {
  const tabs = [
    { id: 'job-general', label: 'Name & Pipeline' },
    { id: 'job-schedule', label: 'Scheduling' },
    { id: 'job-spec', label: 'Hop Filters' },
  ];
  for (const td of state.connectorUi.tabs) {
    const suffix = td.stageType === 'repository' ? '' : ` (${td.connectionName})`;
    tabs.push({
      id: `connector:${td.sequenceNumber}:${td.tabName}`,
      label: `${td.tabName}${suffix}`,
      connectorTab: td.tabName,
      connectorSeq: td.sequenceNumber,
    });
  }
  tabs.push({ id: 'json', label: 'Advanced JSON' });
  setupEditorTabs(tabs, preserveTabId || 'job-general');
}

function setupEditorTabs(tabs, initialTabId = null) {
  const bar = el('editor-tabs');
  bar.replaceChildren();
  for (const t of tabs) {
    const btn = document.createElement('button');
    btn.type = 'button';
    btn.role = 'tab';
    btn.className = 'tab-btn';
    btn.dataset.tab = t.id;
    if (t.connectorTab !== undefined) btn.dataset.connectorTab = t.connectorTab;
    if (t.connectorSeq !== undefined) btn.dataset.connectorSeq = String(t.connectorSeq);
    btn.textContent = t.label;
    btn.addEventListener('click', () => activateEditorTab(t.id));
    bar.append(btn);
  }
  const target = initialTabId && tabs.some((t) => t.id === initialTabId) ? initialTabId : tabs[0].id;
  activateEditorTab(target, true);
}

async function activateEditorTab(tabId, skipFlush = false) {
  const prevTab = state.activeTab;
  const isConnectorTab = tabId.startsWith('connector:');
  const wasConnectorTab = prevTab && prevTab.startsWith('connector:');

  // Flush current connector tab inputs before switching away
  if (!skipFlush && wasConnectorTab && prevTab !== tabId && state.connectorUi.hasRenderedPanel) {
    try {
      if (state.connectorUi.mode === 'connection') {
        const nextConnectorTab = isConnectorTab ? tabId.slice('connector:'.length) : state.connectorUi.activeTab;
        await processConnectionConnectorUi(nextConnectorTab);
      } else if (state.connectorUi.mode === 'job') {
        if (isConnectorTab) {
          const rest = tabId.slice('connector:'.length);
          const colon = rest.indexOf(':');
          const nextSeq = Number(rest.slice(0, colon));
          const nextTab = rest.slice(colon + 1);
          await processJobConnectorUi(nextTab, nextSeq);
        } else {
          await processJobConnectorUi(state.connectorUi.activeTab, state.connectorUi.activeSeq);
        }
      }
    } catch (err) {
      el('editor-error').textContent = err.message;
      el('editor-error').hidden = false;
    }
  } else if (!skipFlush && isConnectorTab && !wasConnectorTab) {
    try {
      if (state.connectorUi.mode === 'connection') {
        const nextTab = tabId.slice('connector:'.length);
        if (nextTab !== state.connectorUi.activeTab) {
          await loadConnectionConnectorUi(nextTab, true);
        }
      } else if (state.connectorUi.mode === 'job') {
        const rest = tabId.slice('connector:'.length);
        const colon = rest.indexOf(':');
        const nextSeq = Number(rest.slice(0, colon));
        const nextTab = rest.slice(colon + 1);
        if (nextTab !== state.connectorUi.activeTab || nextSeq !== state.connectorUi.activeSeq) {
          await loadJobConnectorUi(nextTab, nextSeq, true);
        }
      }
    } catch (err) {
      el('editor-error').textContent = err.message;
      el('editor-error').hidden = false;
    }
  }

  state.activeTab = tabId;
  for (const btn of el('editor-tabs').querySelectorAll('.tab-btn')) {
    btn.setAttribute('aria-selected', String(btn.dataset.tab === tabId));
  }
  const panelKey = isConnectorTab ? 'connector-native' : tabId;
  for (const panel of el('editor-form').querySelectorAll('.tab-panel')) {
    panel.hidden = panel.dataset.tab !== panelKey;
  }
  if (tabId === 'json') {
    syncEditorFormToJson();
  }
}

function renderHopFilterInputs(relationshipTypes, initialValues = null) {
  const wrap = el('job-hopfilters-wrap');
  const list = el('job-hopfilters-list');
  const existing = initialValues || {};
  if (!initialValues) {
    for (const row of list.querySelectorAll('.dynamic-row')) {
      const lt = row.dataset.linkType;
      const val = row.querySelector('input')?.value?.trim();
      if (lt && val !== undefined) existing[lt] = val;
    }
  }
  list.replaceChildren();
  if (!relationshipTypes || relationshipTypes.length === 0) {
    wrap.hidden = true;
    return;
  }
  wrap.hidden = false;
  for (const linkType of relationshipTypes) {
    const row = document.createElement('div');
    row.className = 'dynamic-row';
    row.dataset.linkType = linkType;
    const lbl = document.createElement('span');
    lbl.className = 'pill pill-muted';
    lbl.textContent = linkType;
    const inp = makeInput('maxhops', 'Unlimited (leave blank) or integer', existing[linkType] ?? '');
    row.append(lbl, inp);
    list.append(row);
  }
}

async function openEditorDialog(viewKey, existingId = null, existingObj = null, isCopy = false) {
  const meta = VIEWS[viewKey];
  state.editingId = isCopy ? null : existingId;
  state.editorKind = meta.kind;
  resetConnectorUiState();
  el('editor-form').name = meta.kind === 'jobs' ? 'editjob' : 'editconnection';
  el('editor-dialog-title').textContent = isCopy
    ? `Copy ${meta.title}`
    : (existingId ? `Edit ${meta.title}: ${existingId}` : `Create ${meta.title}`);
  el('editor-error').hidden = true;

  const flat = existingObj ? flattenMcfNode(existingObj) : {};

  if (meta.kind === 'connection') {
    rebuildConnectionEditorTabs('conn-general');

    el('conn-name').value = flat.name || '';
    el('conn-name').readOnly = Boolean(existingId);
    el('conn-desc').value = flat.description || '';
    el('conn-class-wrap').hidden = !meta.connectorType;
    el('conn-authgroup-wrap').hidden = !meta.hasAuthGroup;
    el('conn-authdomain-wrap').hidden = !meta.hasAuthDomain;
    el('conn-prereq-wrap').hidden = !meta.hasPrereq;

    if (meta.connectorType) {
      await populateConnectorsSelect('conn-class', meta.connectorType, flat.class_name);
      el('conn-class').disabled = Boolean(existingId);
    }
    if (meta.hasAuthGroup) {
      await populateSelectFromApi('conn-authgroup', '/api/v2/authority-groups', true, flat.acl_authority || flat.authgroup || '');
    }
    if (meta.hasAuthDomain) {
      await populateAuthorizationDomainsSelect('conn-authdomain', flat.authdomain || '');
    }
    if (meta.hasPrereq) {
      await populateSelectFromApi('conn-prereq', '/api/v2/mapping-connections', true, flat.prerequisite || '');
    }

    el('conn-maxconn').value = flat.max_connections || '10';
    el('conn-throttles-list').replaceChildren();
    for (const th of asArray(flat.throttle)) {
      const ft = flattenMcfNode(th);
      addThrottleRow(ft.match || '', ft.match_description || '', ft.rate || '');
    }

    el('conn-params-list').replaceChildren();
    const cfg = flat.configuration && typeof flat.configuration === 'object' ? flattenMcfNode(flat.configuration) : {};
    for (const p of asArray(cfg._parameter)) {
      const fp = flattenMcfNode(p);
      addParamRow(fp.name || fp._attribute_name || '', fp._value_ || fp.value || '');
    }

    if (existingObj) {
      el('editor-json').value = JSON.stringify(flat, null, 2);
    } else {
      syncEditorFormToJson();
    }

    el('editor-dialog').showModal();
    if (meta.connectorType) {
      await loadConnectionConnectorUi(null, true);
    }
    return;
  } else if (meta.kind === 'jobs') {
    rebuildJobEditorTabs('job-general');

    const [repos, outputs, transforms, notifs] = await Promise.all([
      fetchList('/api/v2/repository-connections'),
      fetchList('/api/v2/output-connections'),
      fetchList('/api/v2/transformation-connections'),
      fetchList('/api/v2/notification-connections'),
    ]);
    state.cache.outputs = outputs;
    state.cache.transforms = transforms;
    state.cache.notifications = notifs;

    fillSelectOptions('job-repo', repos, false, flat.repository_connection || '');
    el('job-description').value = isCopy
      ? `Copy of ${flat.description || 'Job'}`
      : (flat.description || '');
    el('job-start-mode').value = flat.start_mode || 'manual';
    el('job-priority').value = flat.priority || '5';
    el('job-run-mode').value = flat.run_mode || 'scan once';
    el('job-recrawl').value = flat.recrawl_interval || '86400000';
    el('job-max-recrawl').value = flat.max_recrawl_interval || 'infinite';
    el('job-expiration').value = flat.expiration_interval || 'infinite';
    el('job-reseed').value = flat.reseed_interval || '3600000';
    setDurationControls('job-recrawl', el('job-recrawl').value);
    setDurationControls('job-max-recrawl', el('job-max-recrawl').value);
    setDurationControls('job-expiration', el('job-expiration').value);
    setDurationControls('job-reseed', el('job-reseed').value);
    el('job-hopcount-mode').value = flat.hopcount_mode || 'accurate';

    // Preserve specifications for Edit or Copy
    if (existingObj) {
      if (flat.document_specification && typeof flat.document_specification === 'object') {
        state.connectorUi.documentSpecification = flat.document_specification;
      }
      const initialStageSpecs = [];
      for (const st of asArray(flat.pipelinestage)) {
        const fs = flattenMcfNode(st);
        initialStageSpecs.push(fs.stage_specification || {});
      }
      for (const n of asArray(flat.notificationstage)) {
        const fn = flattenMcfNode(n);
        initialStageSpecs.push(fn.stage_specification || {});
      }
      state.connectorUi.stageSpecifications = initialStageSpecs;
    }

    el('job-pipeline-list').replaceChildren();
    const stages = asArray(flat.pipelinestage);
    if (stages.length > 0) {
      for (const st of stages) {
        const fs = flattenMcfNode(st);
        addPipelineStageRow(
          fs.stage_isoutput === 'true' || fs.stage_isoutput === true,
          fs.stage_connectionname || '',
          fs.stage_description || '',
          fs.stage_prerequisite !== undefined ? String(fs.stage_prerequisite) : '',
        );
      }
    } else if (outputs.length > 0) {
      addPipelineStageRow(true, outputs[0].name);
    }

    el('job-notifications-list').replaceChildren();
    for (const n of asArray(flat.notificationstage)) {
      const fn = flattenMcfNode(n);
      addNotificationRow(fn.stage_connectionname || '', fn.stage_description || '');
    }

    el('job-schedules-list').replaceChildren();
    for (const sc of asArray(flat.schedule)) {
      const fsc = flattenMcfNode(sc);
      const extractEnum = (node) => {
        if (!node) return '*';
        if (typeof node === 'string') return node;
        if (Array.isArray(node.value)) return node.value.join(',');
        if (node.value !== undefined) return String(node.value);
        if (node._value_ !== undefined) return String(node._value_);
        return '*';
      };
      addScheduleRow({
        dow: extractEnum(fsc.dayofweek),
        hour: extractEnum(fsc.hourofday),
        min: extractEnum(fsc.minutesofhour),
        month: extractEnum(fsc.monthofyear),
        dom: extractEnum(fsc.dayofmonth),
        tz: fsc.timezone || '',
        dur: fsc.duration || '60',
        minimal: fsc.requestminimum === 'true' || fsc.requestminimum === true,
      });
    }

    // Seed existing hop filters
    const hopMap = {};
    for (const hc of asArray(flat.hopcount)) {
      const fhc = flattenMcfNode(hc);
      if (fhc.linktype) hopMap[fhc.linktype] = fhc.count ?? '';
    }
    renderHopFilterInputs(Object.keys(hopMap), hopMap);

    el('job-paths-list').replaceChildren();
    const docSpec = flat.document_specification && typeof flat.document_specification === 'object'
      ? flattenMcfNode(flat.document_specification) : {};
    for (const sp of asArray(docSpec.startpoint)) {
      const fsp = flattenMcfNode(sp);
      addPathRow(fsp.path || fsp._attribute_path || '');
    }

    syncEditorFormToJson();
    updateJobPipelinePreview();
    el('editor-dialog').showModal();
    await loadJobConnectorUi(null, null, true);
    return;
  }

  el('editor-dialog').showModal();
}

function syncEditorFormToJson() {
  if (state.editorKind === 'connection') {
    const meta = VIEWS[state.view];
    const payload = {
      name: el('conn-name').value.trim(),
      description: el('conn-desc').value.trim(),
    };
    if (meta.connectorType) {
      payload.class_name = el('conn-class').value || '';
      payload.max_connections = el('conn-maxconn').value || '10';
    }
    if (meta.hasAuthGroup && el('conn-authgroup').value) {
      payload[state.view === 'repository-connections' ? 'acl_authority' : 'authgroup'] = el('conn-authgroup').value;
    }
    if (meta.hasAuthDomain && el('conn-authdomain').value) {
      payload.authdomain = el('conn-authdomain').value;
    }
    if (meta.hasPrereq && el('conn-prereq').value) {
      payload.prerequisite = el('conn-prereq').value;
    }

    const throttles = [];
    for (const row of el('conn-throttles-list').querySelectorAll('.dynamic-row')) {
      const match = row.querySelector('[data-f="match"]').value.trim();
      const desc = row.querySelector('[data-f="desc"]').value.trim();
      const rate = row.querySelector('[data-f="rate"]').value.trim();
      if (match) {
        throttles.push({ match, match_description: desc, rate: rate || '10' });
      }
    }
    if (throttles.length > 0) {
      payload.throttle = throttles;
    }

    if (state.connectorUi.mode === 'connection' && state.connectorUi.configuration && Object.keys(state.connectorUi.configuration).length > 0) {
      payload.configuration = state.connectorUi.configuration;
    } else {
      const params = [];
      for (const row of el('conn-params-list').querySelectorAll('.dynamic-row')) {
        const name = row.querySelector('[data-f="name"]').value.trim();
        const value = row.querySelector('[data-f="value"]').value;
        if (name) {
          params.push({ _type_: '_parameter', _attribute_name: name, _value_: value });
        }
      }
      if (params.length > 0) {
        payload.configuration = { _children_: params };
      }
    }
    el('editor-json').value = JSON.stringify(payload, null, 2);
  } else if (state.editorKind === 'jobs') {
    const stages = [];
    let idx = 0;
    let lastTransformIdx = -1;
    for (const row of el('job-pipeline-list').querySelectorAll('.dynamic-row')) {
      const isOutput = row.dataset.isOutput === 'true';
      const conn = row.querySelector('select').value;
      const stageDesc = row.querySelector('[data-f="stageDesc"]')?.value?.trim() || '';
      const prereqInput = row.querySelector('[data-f="prereq"]')?.value?.trim() ?? '';
      if (!conn) continue;
      const stage = {
        stage_id: String(idx),
        stage_isoutput: String(isOutput),
        stage_connectionname: conn,
        stage_specification: (state.connectorUi.mode === 'job' && state.connectorUi.stageSpecifications[idx])
          ? state.connectorUi.stageSpecifications[idx]
          : {},
      };
      if (stageDesc) stage.stage_description = stageDesc;
      if (prereqInput !== '') {
        stage.stage_prerequisite = prereqInput;
      } else if (lastTransformIdx >= 0) {
        stage.stage_prerequisite = String(lastTransformIdx);
      }
      stages.push(stage);
      if (!isOutput) {
        lastTransformIdx = idx;
      }
      idx++;
    }

    const notifications = [];
    let notifIdx = idx;
    for (const row of el('job-notifications-list').querySelectorAll('.dynamic-row')) {
      const conn = row.querySelector('select').value;
      const stageDesc = row.querySelector('[data-f="stageDesc"]')?.value?.trim() || '';
      if (conn) {
        const ns = {
          stage_connectionname: conn,
          stage_specification: (state.connectorUi.mode === 'job' && state.connectorUi.stageSpecifications[notifIdx])
            ? state.connectorUi.stageSpecifications[notifIdx]
            : {},
        };
        if (stageDesc) ns.stage_description = stageDesc;
        notifications.push(ns);
        notifIdx++;
      }
    }

    const buildEnum = (raw) => {
      const parts = raw.split(',').map((s) => s.trim()).filter(Boolean);
      if (parts.length === 0) return null;
      return parts.length === 1 ? { value: parts[0] } : { value: parts };
    };
    const schedules = [];
    for (const row of el('job-schedules-list').querySelectorAll('.dynamic-row')) {
      const dow = row.querySelector('[data-f="dow"]').value.trim();
      const hour = row.querySelector('[data-f="hour"]').value.trim();
      const min = row.querySelector('[data-f="min"]')?.value?.trim() || '*';
      const month = row.querySelector('[data-f="month"]')?.value?.trim() || '*';
      const dom = row.querySelector('[data-f="dom"]')?.value?.trim() || '*';
      const tz = row.querySelector('[data-f="tz"]')?.value?.trim() || '';
      const dur = row.querySelector('[data-f="dur"]').value.trim();
      const minimal = row.querySelector('[data-f="minimal"]')?.value === 'true';
      const sc = { requestminimum: String(minimal) };
      if (dur) sc.duration = dur;
      if (tz) sc.timezone = tz;
      if (dow && dow !== '*') sc.dayofweek = buildEnum(dow);
      if (hour && hour !== '*') sc.hourofday = buildEnum(hour);
      if (min && min !== '*') sc.minutesofhour = buildEnum(min);
      if (month && month !== '*') sc.monthofyear = buildEnum(month);
      if (dom && dom !== '*') sc.dayofmonth = buildEnum(dom);
      schedules.push(sc);
    }

    const hopcounts = [];
    for (const row of el('job-hopfilters-list').querySelectorAll('.dynamic-row')) {
      const linktype = row.dataset.linkType;
      const count = row.querySelector('[data-f="maxhops"]')?.value?.trim();
      if (linktype && count !== '') {
        hopcounts.push({ linktype, count });
      }
    }

    let docSpecObj = {};
    if (state.connectorUi.mode === 'job' && state.connectorUi.documentSpecification && Object.keys(state.connectorUi.documentSpecification).length > 0) {
      docSpecObj = state.connectorUi.documentSpecification;
    } else {
      const pathNodes = [];
      for (const row of el('job-paths-list').querySelectorAll('.dynamic-row')) {
        const p = row.querySelector('[data-f="path"]').value.trim();
        if (p) {
          pathNodes.push({
            _type_: 'startpoint',
            _attribute_path: p,
            _children_: [{ _type_: 'include', _attribute_type: 'file', _attribute_match: '*' }],
          });
        }
      }
      if (pathNodes.length > 0) {
        docSpecObj = { _children_: pathNodes };
      }
    }

    const payload = {
      description: el('job-description').value.trim() || 'New Crawl Job',
      repository_connection: el('job-repo').value || '',
      document_specification: docSpecObj,
      pipelinestage: stages,
      start_mode: el('job-start-mode').value || 'manual',
      run_mode: el('job-run-mode').value || 'scan once',
      hopcount_mode: el('job-hopcount-mode').value || 'accurate',
      priority: el('job-priority').value || '5',
      recrawl_interval: el('job-recrawl').value.trim() || '86400000',
      max_recrawl_interval: el('job-max-recrawl').value.trim() || 'infinite',
      expiration_interval: el('job-expiration').value.trim() || 'infinite',
      reseed_interval: el('job-reseed').value.trim() || '3600000',
    };
    if (notifications.length > 0) payload.notificationstage = notifications;
    if (schedules.length > 0) payload.schedule = schedules;
    if (hopcounts.length > 0) payload.hopcount = hopcounts;
    if (state.editingId) payload.id = state.editingId;
    el('editor-json').value = JSON.stringify(payload, null, 2);
    updateJobPipelinePreview();
  }
}

const DURATION_UNITS = { min: 60_000, hr: 3_600_000, day: 86_400_000 };

function setDurationControls(prefix, rawMs) {
  const valInp = el(`${prefix}-val`);
  const unitSel = el(`${prefix}-unit`);
  const hiddenInp = el(prefix);
  if (!valInp || !unitSel || !hiddenInp) return;

  const s = String(rawMs ?? 'infinite').trim().toLowerCase();
  if (!s || s === 'infinite') {
    unitSel.value = 'infinite';
    valInp.value = '';
    valInp.disabled = true;
    hiddenInp.value = 'infinite';
    return;
  }
  const ms = Number(s);
  valInp.disabled = false;
  if (!Number.isNaN(ms) && ms > 0 && ms % DURATION_UNITS.day === 0) {
    unitSel.value = 'day';
    valInp.value = String(ms / DURATION_UNITS.day);
  } else if (!Number.isNaN(ms) && ms > 0 && ms % DURATION_UNITS.hr === 0) {
    unitSel.value = 'hr';
    valInp.value = String(ms / DURATION_UNITS.hr);
  } else {
    unitSel.value = 'min';
    valInp.value = String(Math.max(0, Math.round((Number.isNaN(ms) ? 60_000 : ms) / DURATION_UNITS.min)));
  }
  hiddenInp.value = String(ms);
}

function syncDurationToHidden(prefix) {
  const valInp = el(`${prefix}-val`);
  const unitSel = el(`${prefix}-unit`);
  const hiddenInp = el(prefix);
  if (!valInp || !unitSel || !hiddenInp) return;

  if (unitSel.value === 'infinite') {
    valInp.disabled = true;
    hiddenInp.value = 'infinite';
  } else {
    valInp.disabled = false;
    const n = Math.max(0, Number(valInp.value || '0'));
    hiddenInp.value = String(n * (DURATION_UNITS[unitSel.value] || DURATION_UNITS.min));
  }
  syncEditorFormToJson();
}

function updateJobPipelinePreview() {
  const box = el('job-pipeline-diagram');
  if (!box) return;
  const repoConn = el('job-repo')?.value || '';
  const stages = [...el('job-pipeline-list').querySelectorAll('.dynamic-row')].map((row) => ({
    isOutput: row.dataset.isOutput === 'true',
    connectionName: row.querySelector('select')?.value || '',
    description: row.querySelector('[data-f="stageDesc"]')?.value?.trim() || '',
    prerequisite: row.querySelector('[data-f="prereq"]')?.value?.trim() ?? '',
  }));
  const notifications = [...el('job-notifications-list').querySelectorAll('.dynamic-row')].map((row) => ({
    connectionName: row.querySelector('select')?.value || '',
    description: row.querySelector('[data-f="stageDesc"]')?.value?.trim() || '',
  })).filter((n) => n.connectionName);
  renderPipelineDiagram(box, { repoConn, stages, notifications });
}

function addThrottleRow(match = '', desc = '', rate = '10') {
  const row = document.createElement('div');
  row.className = 'dynamic-row';
  row.append(
    makeInput('match', 'Bin regexp (e.g. .*)', match),
    makeInput('desc', 'Description', desc),
    makeInput('rate', 'Fetches/min', rate),
    makeRemoveBtn(row),
  );
  el('conn-throttles-list').append(row);
}

function addParamRow(name = '', value = '') {
  const row = document.createElement('div');
  row.className = 'dynamic-row';
  row.append(
    makeInput('name', 'Parameter name', name),
    makeInput('value', 'Parameter value', value),
    makeRemoveBtn(row),
  );
  el('conn-params-list').append(row);
}

function addPipelineStageRow(isOutput, selectedConn = '', stageDesc = '', prereq = '', insertBeforeOutputs = false) {
  const list = el('job-pipeline-list');
  const row = document.createElement('div');
  row.className = 'dynamic-row';
  row.dataset.isOutput = String(isOutput);
  const badge = document.createElement('span');
  badge.className = isOutput ? 'pill pill-ok' : 'pill pill-muted';
  badge.textContent = isOutput ? 'Output' : 'Transform';
  const sel = document.createElement('select');
  const source = isOutput ? state.cache.outputs : state.cache.transforms;
  for (const c of source) {
    const opt = document.createElement('option');
    opt.value = c.name;
    opt.textContent = c.description ? `${c.name} — ${c.description}` : c.name;
    if (c.name === selectedConn) opt.selected = true;
    sel.append(opt);
  }
  sel.addEventListener('change', () => {
    syncEditorFormToJson();
    loadJobConnectorUi(null, null, true);
  });
  const descInp = makeInput('stageDesc', 'Stage description (optional)', stageDesc);
  const prereqInp = makeInput('prereq', 'Prereq stage # (blank=auto)', prereq);
  prereqInp.style.maxWidth = '155px';
  const rm = makeBtn('Remove', 'btn btn-sm btn-danger', () => {
    const rows = [...list.querySelectorAll('.dynamic-row')];
    const rowIdx = rows.indexOf(row);
    if (rowIdx >= 0 && Array.isArray(state.connectorUi.stageSpecifications)) {
      state.connectorUi.stageSpecifications.splice(rowIdx, 1);
    }
    row.remove();
    syncEditorFormToJson();
    loadJobConnectorUi(null, null, true);
  });
  row.append(badge, sel, descInp, prereqInp, rm);

  if (!isOutput && insertBeforeOutputs) {
    const firstOutput = list.querySelector('.dynamic-row[data-is-output="true"]');
    if (firstOutput) {
      const insertIdx = [...list.querySelectorAll('.dynamic-row')].indexOf(firstOutput);
      list.insertBefore(row, firstOutput);
      if (insertIdx >= 0 && Array.isArray(state.connectorUi.stageSpecifications)) {
        state.connectorUi.stageSpecifications.splice(insertIdx, 0, {});
      }
      return;
    }
  }
  list.append(row);
}

function addNotificationRow(selectedConn = '', stageDesc = '') {
  const row = document.createElement('div');
  row.className = 'dynamic-row';
  const sel = document.createElement('select');
  for (const c of state.cache.notifications) {
    const opt = document.createElement('option');
    opt.value = c.name;
    opt.textContent = c.name;
    if (c.name === selectedConn) opt.selected = true;
    sel.append(opt);
  }
  sel.addEventListener('change', () => {
    syncEditorFormToJson();
    loadJobConnectorUi(null, null, true);
  });
  const descInp = makeInput('stageDesc', 'Notification description (optional)', stageDesc);
  const rm = makeBtn('Remove', 'btn btn-sm btn-danger', () => {
    row.remove();
    syncEditorFormToJson();
    loadJobConnectorUi(null, null, true);
  });
  row.append(sel, descInp, rm);
  el('job-notifications-list').append(row);
}

function addScheduleRow(opts = {}) {
  const {
    dow = '*', hour = '*', min = '*', month = '*', dom = '*', tz = '', dur = '60', minimal = false,
  } = typeof opts === 'object' ? opts : { dow: opts };
  const row = document.createElement('div');
  row.className = 'dynamic-row';

  const dowHidden = makeInput('dow', '', dow);
  dowHidden.type = 'hidden';

  const dayNames = ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'];
  const activeDays = new Set(
    dow === '*' || !dow
      ? ['0', '1', '2', '3', '4', '5', '6']
      : String(dow).split(',').map((s) => s.trim()).filter(Boolean),
  );

  const chipWrap = document.createElement('div');
  chipWrap.className = 'dow-chips';
  chipWrap.setAttribute('role', 'group');
  chipWrap.setAttribute('aria-label', 'Days of week');

  const syncDowChips = () => {
    const selected = [...chipWrap.querySelectorAll('.dow-chip[aria-pressed="true"]')].map((b) => b.dataset.day);
    dowHidden.value = (selected.length === 0 || selected.length === 7) ? '*' : selected.join(',');
    syncEditorFormToJson();
  };

  dayNames.forEach((lbl, idx) => {
    const b = document.createElement('button');
    b.type = 'button';
    b.className = 'dow-chip';
    b.dataset.day = String(idx);
    b.setAttribute('aria-pressed', String(activeDays.has(String(idx))));
    b.textContent = lbl;
    b.addEventListener('click', () => {
      b.setAttribute('aria-pressed', String(b.getAttribute('aria-pressed') !== 'true'));
      syncDowChips();
    });
    chipWrap.append(b);
  });

  const invSel = document.createElement('select');
  invSel.dataset.f = 'minimal';
  invSel.innerHTML = '<option value="false">Complete</option><option value="true">Minimal</option>';
  invSel.value = String(Boolean(minimal));
  invSel.addEventListener('change', syncEditorFormToJson);
  row.append(
    dowHidden,
    chipWrap,
    makeInput('hour', 'Hour (0-23 or *)', hour),
    makeInput('min', 'Minutes (0-59 or *)', min),
    makeInput('month', 'Month (0-11 or *)', month),
    makeInput('dom', 'Day of month (0-30 or *)', dom),
    makeInput('tz', 'Timezone (e.g. UTC)', tz),
    makeInput('dur', 'Duration (min)', dur),
    invSel,
    makeRemoveBtn(row),
  );
  el('job-schedules-list').append(row);
}

async function populateAuthorizationDomainsSelect(selectId, selectedDomain = '') {
  const select = el(selectId);
  select.replaceChildren();
  const none = document.createElement('option');
  none.value = '';
  none.textContent = '(Default / None)';
  select.append(none);
  try {
    const data = await apiFetch('/api/v2/authorization-domains');
    for (const d of data.items || []) {
      const fd = flattenMcfNode(d);
      const val = fd.domain || fd.domainname || fd.name || '';
      if (!val) continue;
      const opt = document.createElement('option');
      opt.value = val;
      opt.textContent = fd.description ? `${val} — ${fd.description}` : val;
      if (val === selectedDomain) opt.selected = true;
      select.append(opt);
    }
  } catch {
    // Ignore
  }
}

function addPathRow(path = '') {
  const row = document.createElement('div');
  row.className = 'dynamic-row';
  row.append(makeInput('path', 'Root filesystem path (e.g. /tmp/docs)', path), makeRemoveBtn(row));
  el('job-paths-list').append(row);
}

function makeInput(fieldKey, placeholder, value) {
  const inp = document.createElement('input');
  inp.type = 'text';
  inp.dataset.f = fieldKey;
  inp.placeholder = placeholder;
  inp.value = value;
  inp.addEventListener('input', syncEditorFormToJson);
  return inp;
}

function makeRemoveBtn(row) {
  return makeBtn('Remove', 'btn btn-sm btn-danger', () => {
    row.remove();
    syncEditorFormToJson();
  });
}

async function fetchList(path) {
  try {
    const data = await apiFetch(path);
    return (data.items || []).map(flattenMcfNode).filter((i) => i.name);
  } catch {
    return [];
  }
}

function fillSelectOptions(selectId, items, includeEmpty = false, selectedValue = '') {
  const select = el(selectId);
  select.replaceChildren();
  if (includeEmpty) {
    const none = document.createElement('option');
    none.value = '';
    none.textContent = '(None)';
    select.append(none);
  }
  for (const item of items) {
    const opt = document.createElement('option');
    opt.value = item.name;
    opt.textContent = item.description ? `${item.name} — ${item.description}` : item.name;
    if (item.name === selectedValue) opt.selected = true;
    select.append(opt);
  }
}

async function populateSelectFromApi(selectId, path, includeEmpty = false, selectedValue = '') {
  const items = await fetchList(path);
  fillSelectOptions(selectId, items, includeEmpty, selectedValue);
}

async function populateConnectorsSelect(selectId, connectorType, selectedClass = '') {
  const select = el(selectId);
  select.replaceChildren();
  try {
    const reg = await apiFetch(`/api/v2/connectors/${connectorType}`);
    for (const c of reg.items || []) {
      const flat = flattenMcfNode(c);
      const cls = flat.class_name || '';
      const desc = flat.description || '';
      const opt = document.createElement('option');
      opt.value = cls;
      opt.textContent = desc ? `${desc} (${cls})` : cls;
      if (cls === selectedClass) opt.selected = true;
      select.append(opt);
    }
  } catch {
    // Ignore
  }
}

function asArray(val) {
  if (!val) return [];
  return Array.isArray(val) ? val : [val];
}

function appendHeaderRow(thead, headers) {
  const htr = document.createElement('tr');
  for (const h of headers) {
    const th = document.createElement('th');
    th.scope = 'col';
    th.textContent = h;
    htr.append(th);
  }
  thead.append(htr);
}

function appendEmptyRow(tbody, colSpan, message) {
  const tr = document.createElement('tr');
  const td = document.createElement('td');
  td.colSpan = colSpan;
  td.textContent = message;
  tr.append(td);
  tbody.append(tr);
}

function formatTimestamp(val) {
  if (!val) return '-';
  const num = Number(val);
  if (!Number.isNaN(num) && num > 0) {
    return new Date(num).toLocaleString();
  }
  return String(val);
}

function formatRelativeTime(ms) {
  const diffSec = Math.round((Date.now() - ms) / 1000);
  const abs = Math.abs(diffSec);
  if (abs < 45) return diffSec >= 0 ? 'just now' : 'in moments';
  if (abs < 3600) {
    const m = Math.round(abs / 60);
    return diffSec >= 0 ? `${m}m ago` : `in ${m}m`;
  }
  if (abs < 86400) {
    const h = Math.round(abs / 3600);
    return diffSec >= 0 ? `${h}h ago` : `in ${h}h`;
  }
  return new Date(ms).toLocaleDateString();
}

function makeTimeCell(label, val) {
  const td = document.createElement('td');
  td.dataset.label = label;
  const num = Number(val);
  if (!val || Number.isNaN(num) || num <= 0) {
    td.textContent = val ? String(val) : '-';
    return td;
  }
  const d = new Date(num);
  const tEl = document.createElement('time');
  tEl.dateTime = d.toISOString();
  tEl.title = d.toLocaleString();
  tEl.textContent = formatRelativeTime(num);
  td.append(tEl);
  return td;
}

function flattenMcfNode(node) {
  if (!node || typeof node !== 'object') {
    return {};
  }
  const out = { ...node };
  if (Array.isArray(node._children_)) {
    for (const child of node._children_) {
      if (child && child._type_ && child._value_ !== undefined) {
        out[child._type_] = child._value_;
      }
    }
  }
  return out;
}

function makeCell(label, text) {
  const td = document.createElement('td');
  td.dataset.label = label;
  td.textContent = text;
  return td;
}

function makeBtn(label, className, onClick) {
  const b = document.createElement('button');
  b.type = 'button';
  b.className = className;
  b.textContent = label;
  b.addEventListener('click', onClick);
  return b;
}

function openViewDialog(title, obj) {
  el('view-dialog-title').textContent = title;
  el('view-pipeline-diagram').hidden = true;
  el('view-summary').hidden = true;
  el('view-connector-html').hidden = true;
  el('view-extra-actions').replaceChildren();
  el('view-raw-details').open = true;
  el('view-json').textContent = JSON.stringify(obj, null, 2);
  el('view-dialog').showModal();
}

function appendSummaryRow(dl, label, value) {
  const dt = document.createElement('dt');
  dt.textContent = label;
  const dd = document.createElement('dd');
  dd.textContent = value;
  dl.append(dt, dd);
}

async function openResourceViewDialog(viewKey, id, item) {
  const meta = VIEWS[viewKey];
  const flat = flattenMcfNode(item);
  el('view-dialog-title').textContent = `${meta.title}: ${flat.description || id}`;
  el('view-json').textContent = JSON.stringify(flat, null, 2);
  el('view-raw-details').open = false;

  const pipeBox = el('view-pipeline-diagram');
  pipeBox.replaceChildren();
  pipeBox.hidden = true;

  const summary = el('view-summary');
  summary.replaceChildren();
  summary.hidden = false;

  const htmlBox = el('view-connector-html');
  htmlBox.replaceChildren();
  htmlBox.hidden = true;

  const extraActions = el('view-extra-actions');
  extraActions.replaceChildren();

  if (meta.kind === 'connection') {
    appendSummaryRow(summary, 'Name', flat.name || id);
    if (flat.description) appendSummaryRow(summary, 'Description', flat.description);
    if (flat.class_name) appendSummaryRow(summary, 'Connector Class', flat.class_name);
    if (flat.max_connections) appendSummaryRow(summary, 'Max Connections', String(flat.max_connections));
    if (flat.acl_authority || flat.authgroup) appendSummaryRow(summary, 'Authority Group', flat.acl_authority || flat.authgroup);
    if (flat.authdomain) appendSummaryRow(summary, 'Authorization Domain', flat.authdomain);
    if (flat.prerequisite) appendSummaryRow(summary, 'Prerequisite Mapping', flat.prerequisite);

    const statusDt = document.createElement('dt');
    statusDt.textContent = 'Connection Status';
    const statusDd = document.createElement('dd');
    statusDd.textContent = meta.connectorType ? 'Checking...' : 'N/A';
    summary.append(statusDt, statusDd);

    extraActions.append(
      makeBtn('Refresh', 'btn btn-secondary', () => openResourceViewDialog(viewKey, id, item)),
      makeBtn('Edit', 'btn btn-secondary', () => {
        el('view-dialog').close();
        openEditorDialog(viewKey, id, item);
      }),
      makeBtn('Delete', 'btn btn-danger', () => {
        el('view-dialog').close();
        confirmDelete(viewKey, id);
      }),
    );

    if (!el('view-dialog').open) el('view-dialog').showModal();

    if (meta.connectorType) {
      try {
        const res = await apiFetch('/api/v2/connector-ui/connection/view', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ resourceType: viewKey, connectionName: id }),
        });
        statusDd.textContent = res.status || 'Unknown';
        if (res.configurationHtml && res.configurationHtml.trim()) {
          htmlBox.innerHTML = res.configurationHtml;
          htmlBox.hidden = false;
        }
      } catch (err) {
        statusDd.textContent = `Error: ${err.message}`;
      }
    }
  } else if (meta.kind === 'jobs') {
    const diagramStages = asArray(flat.pipelinestage).map((st) => {
      const fs = flattenMcfNode(st);
      return {
        isOutput: fs.stage_isoutput === 'true' || fs.stage_isoutput === true,
        connectionName: fs.stage_connectionname || '',
        description: fs.stage_description || '',
        prerequisite: fs.stage_prerequisite !== undefined ? String(fs.stage_prerequisite) : '',
      };
    });
    const diagramNotifs = asArray(flat.notificationstage).map((n) => {
      const fn = flattenMcfNode(n);
      return { connectionName: fn.stage_connectionname || '', description: fn.stage_description || '' };
    });
    renderPipelineDiagram(pipeBox, {
      repoConn: flat.repository_connection || '',
      stages: diagramStages,
      notifications: diagramNotifs,
    });
    pipeBox.hidden = false;

    appendSummaryRow(summary, 'Job ID', id);
    appendSummaryRow(summary, 'Description', flat.description || '');
    appendSummaryRow(summary, 'Repository Connection', flat.repository_connection || '');
    const orderedStages = [
      ...diagramStages.filter((s) => !s.isOutput),
      ...diagramStages.filter((s) => s.isOutput),
    ];
    const stageLabels = orderedStages.map((s, idx) => `${idx + 2}. [${s.isOutput ? 'Output' : 'Transform'}] ${s.connectionName}`);
    appendSummaryRow(summary, 'Pipeline', [`1. [Repository] ${flat.repository_connection || ''}`, ...stageLabels].join(' → '));
    appendSummaryRow(summary, 'Start / Run Mode', `${flat.start_mode || 'manual'} / ${flat.run_mode || 'scan once'}`);
    appendSummaryRow(summary, 'Priority', String(flat.priority || '5'));
    appendSummaryRow(summary, 'Hopcount Mode', flat.hopcount_mode || 'accurate');

    extraActions.append(
      makeBtn('Copy', 'btn btn-secondary', () => {
        el('view-dialog').close();
        openEditorDialog('jobs', null, item, true);
      }),
      makeBtn('Edit', 'btn btn-secondary', () => {
        el('view-dialog').close();
        openEditorDialog('jobs', id, item);
      }),
      makeBtn('Reset Seeding', 'btn btn-secondary', () => {
        el('view-dialog').close();
        confirmAction('Reset Seeding', `Reset seeding for job '${flat.description || id}'?`, 'Reset Seeding', () => runJobAction(id, 'reseed'));
      }),
      makeBtn('Delete', 'btn btn-danger', () => {
        el('view-dialog').close();
        confirmDelete('jobs', id);
      }),
    );

    if (!el('view-dialog').open) el('view-dialog').showModal();

    try {
      const res = await apiFetch('/api/v2/connector-ui/job/view', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ jobId: id }),
      });
      const stageViews = res.stageViews || [];
      if (stageViews.length > 0) {
        htmlBox.replaceChildren();
        for (const sv of stageViews) {
          const h = document.createElement('div');
          h.className = 'view-stage-heading';
          h.textContent = `Stage ${sv.sequenceNumber + 1}: [${sv.stageType}] ${sv.connectionName}`;
          const div = document.createElement('div');
          div.innerHTML = sv.specificationHtml || '<p class="dialog-hint">No specification settings.</p>';
          htmlBox.append(h, div);
        }
        htmlBox.hidden = false;
      }
    } catch (err) {
      appendSummaryRow(summary, 'Specification View', `Unavailable: ${err.message}`);
    }
  }
}

async function checkConnectionStatus(viewKey, name, statusCell = null) {
  const t0 = performance.now();
  try {
    const res = await apiFetch(`/api/v2/${viewKey}/${encodeURIComponent(name)}/status`);
    const ms = Math.max(1, Math.round(performance.now() - t0));
    if (statusCell) {
      const statusText = String(res.status || 'Unknown');
      const isOk = statusText.toLowerCase().includes('working') || statusText.toLowerCase() === 'ok';
      const badge = document.createElement('span');
      badge.className = isOk ? 'pill pill-ok' : 'pill pill-err';
      badge.title = statusText;
      badge.textContent = `${isOk ? 'Working' : statusText.slice(0, 28)} · ${ms} ms`;
      statusCell.replaceChildren(badge);
    }
    showBanner(`${name}: ${res.status}`, 'ok');
  } catch (err) {
    if (statusCell) {
      const badge = document.createElement('span');
      badge.className = 'pill pill-err';
      badge.title = err.message;
      badge.textContent = 'Error';
      statusCell.replaceChildren(badge);
    }
    showBanner(err.message, 'error');
  }
}

async function runMaintenanceAction(path, successMsg) {
  try {
    await apiFetch(path, { method: 'POST' });
    showBanner(successMsg, 'ok');
  } catch (err) {
    showBanner(err.message, 'error');
  }
}

async function runJobAction(jobId, action) {
  try {
    const res = await apiFetch(`/api/v2/jobs/${encodeURIComponent(jobId)}/${action}`, { method: 'POST' });
    showBanner(`Job ${jobId} ${res.action}: ${res.status}`, 'ok');
  } catch (err) {
    showBanner(err.message, 'error');
  }
}

async function showJobStatus(jobId) {
  try {
    const res = await apiFetch(`/api/v2/jobs/${encodeURIComponent(jobId)}/status`);
    showBanner(`Job ${jobId} status: ${res.status || JSON.stringify(res)}`, 'ok');
  } catch (err) {
    showBanner(err.message, 'error');
  }
}

function confirmAction(title, message, confirmLabel, onConfirm) {
  const dlg = el('confirm-dialog');
  el('confirm-dialog-title').textContent = title;
  el('confirm-message').textContent = message;
  el('confirm-ok-btn').textContent = confirmLabel;
  const onClose = async () => {
    const choice = dlg.returnValue;
    dlg.returnValue = '';
    if (choice !== 'confirm') {
      return;
    }
    await onConfirm();
  };
  dlg.addEventListener('close', onClose, { once: true });
  dlg.showModal();
}

function confirmDelete(viewKey, id) {
  confirmAction(
    'Confirm Deletion',
    `Delete '${id}' from ${VIEWS[viewKey].title}? This action cannot be undone.`,
    'Delete',
    async () => {
      try {
        await apiFetch(`/api/v2/${viewKey}/${encodeURIComponent(id)}`, { method: 'DELETE' });
        state.entityIndexLoaded = false;
        showBanner(`Deleted '${id}'.`, 'ok');
        await renderTableView(viewKey);
      } catch (err) {
        showBanner(err.message, 'error');
      }
    },
  );
}

async function loadConfigExport(download = false) {
  const format = el('config-format').value;
  try {
    const text = await apiFetch(`/api/v2/config/export?format=${format}`, {
      headers: { Accept: format === 'yaml' ? 'application/yaml' : 'application/json' },
    });
    const content = typeof text === 'string' ? text : JSON.stringify(text, null, 2);
    el('config-editor').value = content;
    el('config-diff-cards').hidden = true;
    el('config-raw-details').hidden = true;
    showBanner(`Exported current topology as ${format.toUpperCase()}.`, 'ok');

    if (download) {
      downloadBlob(
        `manifoldcf-topology.${format}`,
        content,
        format === 'yaml' ? 'application/yaml' : 'application/json',
      );
    }
  } catch (err) {
    showBanner(err.message, 'error');
  }
}

async function runConfigImport(dryRun) {
  const format = el('config-format').value;
  const manifest = el('config-editor').value;
  try {
    const res = await apiFetch(`/api/v2/config/import?dryRun=${dryRun}`, {
      method: 'POST',
      headers: { 'Content-Type': format === 'yaml' ? 'application/yaml' : 'application/json' },
      body: manifest,
    });
    renderGitOpsDiffSummary(el('config-diff-cards'), res);
    el('config-result').textContent = JSON.stringify(res, null, 2);
    el('config-raw-details').hidden = false;
    state.entityIndexLoaded = false;
    showBanner(dryRun ? 'Dry-run validation completed.' : 'Topology import applied.', res.valid ? 'ok' : 'error');
  } catch (err) {
    showBanner(err.message, 'error');
  }
}

function loadConfigFile(file) {
  if (!file) return;
  const reader = new FileReader();
  reader.onload = () => {
    el('config-editor').value = String(reader.result || '');
    if (file.name.toLowerCase().endsWith('.json')) {
      el('config-format').value = 'json';
    } else {
      el('config-format').value = 'yaml';
    }
    showBanner(`Loaded manifest '${file.name}'.`, 'ok');
  };
  reader.readAsText(file);
}

function openLoginDialog(hint = null) {
  const errEl = el('login-error');
  if (hint) {
    errEl.textContent = hint;
    errEl.hidden = false;
  } else {
    errEl.hidden = true;
  }
  const dlg = el('login-dialog');
  if (!dlg.open) {
    dlg.showModal();
  }
}

function stopAutoRefresh() {
  if (state.autoRefreshTimer) {
    clearInterval(state.autoRefreshTimer);
    state.autoRefreshTimer = null;
  }
  el('auto-refresh-toggle').checked = false;
}

function closeMobileSidebar() {
  const sidebar = el('sidebar');
  const toggle = el('btn-menu-toggle');
  if (sidebar) sidebar.classList.remove('open');
  if (toggle) toggle.setAttribute('aria-expanded', 'false');
}

/* ============================================================================
 * Global Entity Search in Command Palette (Cmd/Ctrl+K)
 * ============================================================================ */
let cmdItems = [];
let cmdSelectedIndex = 0;

async function ensureEntityIndexLoaded() {
  if (state.entityIndexLoaded || !state.authHeader) return;
  state.entityIndexLoaded = true;
  const entityViews = [
    'repository-connections',
    'output-connections',
    'transformation-connections',
    'authority-connections',
    'authority-groups',
    'mapping-connections',
    'notification-connections',
    'jobs',
  ];
  const results = await Promise.all(entityViews.map(async (vk) => {
    try {
      const data = await apiFetch(`/api/v2/${vk}`);
      return (data.items || []).map((raw) => {
        const flat = flattenMcfNode(raw);
        const isJob = vk === 'jobs';
        const id = isJob ? String(flat.id || '') : String(flat.name || '');
        const label = isJob ? `${flat.description || 'Job'} (#${id})` : id;
        return {
          label: `View ${label}`,
          category: VIEWS[vk].title,
          keywords: `${id} ${flat.description || ''} ${flat.class_name || ''} ${vk}`.toLowerCase(),
          run: async () => {
            await switchView(vk);
            await openResourceViewDialog(vk, id, flat);
          },
        };
      });
    } catch {
      return [];
    }
  }));
  state.entityIndex = results.flat();
  if (el('command-dialog')?.open) {
    renderCommandResults(el('command-input')?.value || '');
  }
}

function getCommandList() {
  const items = Object.entries(VIEWS).map(([key, meta]) => ({
    label: meta.title,
    category: meta.category || 'View',
    keywords: `${key} ${meta.title} ${meta.category || ''}`.toLowerCase(),
    run: () => switchView(key),
  }));
  items.push(...state.entityIndex);
  items.push(
    {
      label: 'Toggle Live Activity Tail Drawer',
      category: 'Monitoring',
      keywords: 'activity tail logs stream history live drawer',
      run: () => toggleActivityDrawer(),
    },
    {
      label: 'Toggle Sidebar Icon Rail',
      category: 'Appearance',
      keywords: 'sidebar collapse expand rail navigation layout',
      run: () => toggleSidebarRail(),
    },
    {
      label: 'Toggle Light / Dark Theme',
      category: 'Appearance',
      keywords: 'theme dark light mode color scheme appearance',
      run: () => toggleColorScheme(),
    },
    {
      label: 'Show Keyboard Shortcuts (?)',
      category: 'Help',
      keywords: 'keyboard shortcuts hotkeys help keys',
      run: () => el('shortcuts-dialog')?.showModal(),
    },
    {
      label: state.authHeader ? `Sign Out (${state.username})` : 'Sign In to API v2',
      category: 'Account',
      keywords: 'auth login signin signout logout account credentials',
      run: () => {
        if (state.authHeader) {
          el('btn-signout').click();
        } else {
          redirectToLogin();
        }
      },
    },
    {
      label: 'Open OpenAPI / Swagger UI',
      category: 'External',
      keywords: 'swagger openapi api docs rest v2',
      run: () => window.open('/mcf-api-service/swagger-ui', '_blank', 'noopener'),
    },
    {
      label: 'Open Legacy JSP Console',
      category: 'External',
      keywords: 'legacy jsp crawler ui old classic',
      run: () => { window.location.href = '/index.jsp'; },
    },
  );
  return items;
}

function renderCommandResults(query = '') {
  const box = el('command-results');
  if (!box) return;
  const q = query.trim().toLowerCase();
  cmdItems = getCommandList().filter((it) => !q || it.keywords.includes(q) || it.label.toLowerCase().includes(q));
  cmdSelectedIndex = 0;
  box.replaceChildren();

  if (cmdItems.length === 0) {
    const empty = document.createElement('p');
    empty.className = 'dialog-hint';
    empty.style.padding = '0.75rem 0.9rem';
    empty.textContent = 'No matching views, connections, jobs, or actions.';
    box.append(empty);
    return;
  }

  cmdItems.slice(0, 40).forEach((item, idx) => {
    const btn = document.createElement('button');
    btn.type = 'button';
    btn.className = `cmd-item${idx === 0 ? ' selected' : ''}`;
    btn.setAttribute('role', 'option');
    btn.setAttribute('aria-selected', String(idx === 0));

    const label = document.createElement('span');
    label.textContent = item.label;
    const cat = document.createElement('span');
    cat.className = 'cmd-item-cat';
    cat.textContent = item.category;
    btn.append(label, cat);

    btn.addEventListener('mouseenter', () => setCommandSelection(idx));
    btn.addEventListener('click', () => executeCommand(idx));
    box.append(btn);
  });
}

function setCommandSelection(nextIdx) {
  const buttons = el('command-results')?.querySelectorAll('.cmd-item');
  if (!buttons || buttons.length === 0) return;
  cmdSelectedIndex = (nextIdx + buttons.length) % buttons.length;
  buttons.forEach((b, i) => {
    const active = i === cmdSelectedIndex;
    b.classList.toggle('selected', active);
    b.setAttribute('aria-selected', String(active));
    if (active) b.scrollIntoView({ block: 'nearest' });
  });
}

async function executeCommand(index) {
  const item = cmdItems[index];
  if (!item) return;
  await closeTopLayer(el('command-dialog'));
  item.run();
}

function openCommandPalette() {
  const dlg = el('command-dialog');
  const input = el('command-input');
  if (!dlg || !input) return;
  if (dlg.open) {
    closeTopLayer(dlg);
    return;
  }
  input.value = '';
  renderCommandResults('');
  dlg.showModal();
  input.focus();
  ensureEntityIndexLoaded();
}

/* ============================================================================
 * Collapsible Sidebar Rail & Live Activity Tail Drawer
 * ============================================================================ */
function toggleSidebarRail() {
  const collapsed = document.documentElement.classList.toggle('sidebar-collapsed');
  try {
    localStorage.setItem('mcf_sidebar_collapsed', collapsed ? '1' : '0');
  } catch {
    // Ignore
  }
}

function stopActivityTail() {
  if (state.tailTimer) {
    clearInterval(state.tailTimer);
    state.tailTimer = null;
  }
}

async function pollActivityTail() {
  const conn = el('tail-conn')?.value;
  const list = el('tail-list');
  if (!list) return;
  if (!conn) {
    list.replaceChildren();
    const hint = document.createElement('div');
    hint.className = 'dialog-hint';
    hint.textContent = 'Select a repository connection to stream recent crawl history events.';
    list.append(hint);
    return;
  }
  try {
    const qs = new URLSearchParams({
      report: 'simple',
      startrow: '0',
      rowcount: '25',
      sortcolumn: 'starttime',
      sortcolumn_direction: 'descending',
    });
    const data = await apiFetch(`/api/v2/reports/history/${encodeURIComponent(conn)}?${qs.toString()}`);
    const items = data.items || [];
    list.replaceChildren();
    if (items.length === 0) {
      const empty = document.createElement('div');
      empty.className = 'dialog-hint';
      empty.textContent = `No history events recorded yet for '${conn}'.`;
      list.append(empty);
      return;
    }
    for (const r of items) {
      const row = document.createElement('div');
      row.className = 'tail-row';

      const timeEl = document.createElement('span');
      timeEl.className = 'tail-time';
      timeEl.textContent = formatTimestamp(r.starttime);

      const actBadge = document.createElement('span');
      actBadge.className = 'pill pill-muted';
      actBadge.textContent = String(r.activity || '');

      const rc = String(r.resultcode || '');
      const rcBadge = document.createElement('span');
      rcBadge.className = rc.toUpperCase() === 'OK' ? 'pill pill-ok' : 'pill pill-err';
      rcBadge.textContent = rc || '-';

      const ent = document.createElement('span');
      ent.className = 'tail-entity';
      ent.textContent = String(r.identifier || r.entity || '') + (r.resultdesc ? ` — ${r.resultdesc}` : '');

      row.append(timeEl, actBadge, rcBadge, ent);
      list.append(row);
    }
  } catch (err) {
    list.replaceChildren();
    const errDiv = document.createElement('div');
    errDiv.className = 'error-text';
    errDiv.textContent = err.message;
    list.append(errDiv);
  }
}

async function toggleActivityDrawer(forceState = null) {
  const drawer = el('activity-drawer');
  if (!drawer) return;
  const open = forceState !== null ? forceState : drawer.hidden;
  drawer.hidden = !open;
  if (!open) {
    stopActivityTail();
    return;
  }
  await populateSelectFromApi('tail-conn', '/api/v2/repository-connections');
  await pollActivityTail();
  stopActivityTail();
  if (el('tail-live-toggle')?.checked) {
    state.tailTimer = setInterval(pollActivityTail, 5000);
  }
}

/* ============================================================================
 * View Routing, Hash Deep-Linking & View Transitions API
 * ============================================================================ */
function resolveViewFromHash() {
  const raw = (window.location.hash || '').replace(/^#/, '').split('?')[0];
  return VIEWS[raw] ? raw : 'dashboard';
}

async function switchView(viewKey, { updateHash = true, routeFocus = true } = {}) {
  if (!VIEWS[viewKey]) viewKey = 'dashboard';
  stopAutoRefresh();
  closeMobileSidebar();
  state.view = viewKey;
  clearBanner();

  if (updateHash && window.location.hash !== `#${viewKey}`) {
    history.pushState(null, '', `#${viewKey}`);
  }

  const updateDom = () => {
    const titleEl = el('view-title');
    titleEl.textContent = VIEWS[viewKey].title;
    const searchInput = el('table-search');
    if (searchInput) searchInput.value = '';
    const countPill = el('table-count-pill');
    if (countPill) countPill.hidden = true;

    for (const btn of document.querySelectorAll('.nav-btn')) {
      btn.classList.toggle('active', btn.dataset.view === viewKey);
    }

    const kind = VIEWS[viewKey].kind;
    el('panel-dashboard').hidden = kind !== 'dashboard';
    el('panel-table').hidden = kind !== 'connection' && kind !== 'jobs' && kind !== 'job-statuses';
    el('panel-report').hidden = kind !== 'report';
    el('panel-config').hidden = kind !== 'config';
  };

  if (typeof document.startViewTransition === 'function') {
    const transition = document.startViewTransition(updateDom);
    if (routeFocus) {
      transition.finished.finally(() => el('view-title')?.focus({ preventScroll: true }));
    }
  } else {
    updateDom();
    if (routeFocus) {
      el('view-title')?.focus({ preventScroll: true });
    }
  }

  const kind = VIEWS[viewKey].kind;
  if (kind === 'dashboard') {
    await renderDashboard();
  } else if (kind === 'connection' || kind === 'jobs' || kind === 'job-statuses') {
    await renderTableView(viewKey);
  } else if (kind === 'report') {
    await renderReportView(viewKey);
  }
}

function installClosedByFallback() {
  if ('closedBy' in HTMLDialogElement.prototype) {
    return;
  }
  const outside = (e, dialog) => {
    const r = dialog.getBoundingClientRect();
    return e.clientX < r.left || e.clientX > r.right || e.clientY < r.top || e.clientY > r.bottom;
  };
  for (const dialog of document.querySelectorAll('dialog[closedby="any"]')) {
    let pressedOutside = false;
    dialog.addEventListener('pointerdown', (e) => { pressedOutside = outside(e, dialog); });
    dialog.addEventListener('pointerup', (e) => {
      if (pressedOutside && outside(e, dialog)) {
        closeTopLayer(dialog);
      }
    });
  }
}

function installDialogExitTransitions() {
  for (const dialog of document.querySelectorAll('dialog')) {
    dialog.addEventListener('cancel', (event) => {
      event.preventDefault();
      closeTopLayer(dialog);
    });
  }
  const confirmForm = el('confirm-dialog')?.querySelector('form[method="dialog"]');
  if (confirmForm) {
    confirmForm.addEventListener('submit', (event) => {
      if (!supportsTopLayerExit()) {
        event.preventDefault();
        closeTopLayer(el('confirm-dialog'), event.submitter?.value || '');
      }
    });
  }
}

function bindEvents() {
  el('nav-list').addEventListener('click', (e) => {
    const btn = e.target.closest('.nav-btn');
    if (btn && btn.dataset.view) {
      switchView(btn.dataset.view);
    }
  });

  el('btn-menu-toggle')?.addEventListener('click', () => {
    const sidebar = el('sidebar');
    const isOpen = sidebar.classList.toggle('open');
    el('btn-menu-toggle').setAttribute('aria-expanded', String(isOpen));
  });

  el('content')?.addEventListener('click', () => closeMobileSidebar());

  el('panel-dashboard')?.addEventListener('click', (e) => {
    const jumpBtn = e.target.closest('[data-jump]');
    if (jumpBtn && VIEWS[jumpBtn.dataset.jump]) {
      switchView(jumpBtn.dataset.jump);
    }
  });

  el('btn-theme-toggle')?.addEventListener('click', () => toggleColorScheme());
  window.addEventListener('storage', (e) => {
    if (e.key === COLOR_SCHEME_KEY || e.key === null) {
      applyColorSchemeMeta(e.newValue);
    }
  });

  el('btn-sidebar-collapse')?.addEventListener('click', toggleSidebarRail);
  el('btn-activity-tail')?.addEventListener('click', () => toggleActivityDrawer());
  el('tail-close')?.addEventListener('click', () => toggleActivityDrawer(false));
  el('tail-refresh')?.addEventListener('click', pollActivityTail);
  el('tail-clear')?.addEventListener('click', () => el('tail-list')?.replaceChildren());
  el('tail-conn')?.addEventListener('change', pollActivityTail);
  el('tail-live-toggle')?.addEventListener('change', (e) => {
    stopActivityTail();
    if (e.target.checked) {
      state.tailTimer = setInterval(pollActivityTail, 5000);
    }
  });

  el('btn-shortcuts')?.addEventListener('click', () => el('shortcuts-dialog')?.showModal());
  el('shortcuts-close')?.addEventListener('click', () => closeTopLayer(el('shortcuts-dialog')));

  const localeSel = el('locale-select');
  if (localeSel) {
    localeSel.value = getLocale();
    localeSel.addEventListener('change', (e) => {
      setLocale(e.target.value);
      showBanner(`Language switched to ${e.target.value.toUpperCase()}.`, 'ok');
    });
  }

  window.addEventListener('hashchange', () => {
    const target = resolveViewFromHash();
    if (target !== state.view) {
      switchView(target, { updateHash: false });
    }
  });

  el('btn-command-palette')?.addEventListener('click', () => openCommandPalette());
  el('command-input')?.addEventListener('input', (e) => renderCommandResults(e.target.value));
  el('command-input')?.addEventListener('keydown', (e) => {
    if (e.key === 'ArrowDown') {
      e.preventDefault();
      setCommandSelection(cmdSelectedIndex + 1);
    } else if (e.key === 'ArrowUp') {
      e.preventDefault();
      setCommandSelection(cmdSelectedIndex - 1);
    } else if (e.key === 'Enter') {
      e.preventDefault();
      executeCommand(cmdSelectedIndex);
    }
  });

  let pendingG = false;
  let pendingGTimer = null;
  document.addEventListener('keydown', (e) => {
    if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === 'k') {
      e.preventDefault();
      openCommandPalette();
      return;
    }
    const tag = (e.target?.tagName || '').toLowerCase();
    if (tag === 'input' || tag === 'textarea' || tag === 'select' || e.target?.isContentEditable || document.querySelector('dialog[open]')) {
      return;
    }
    if (e.key === '?') {
      e.preventDefault();
      el('shortcuts-dialog')?.showModal();
      return;
    }
    if (e.key === '[') {
      e.preventDefault();
      toggleSidebarRail();
      return;
    }
    if (e.key === 'r' && !e.metaKey && !e.ctrlKey && !e.altKey) {
      e.preventDefault();
      const kind = VIEWS[state.view]?.kind;
      if (kind === 'dashboard') renderDashboard();
      else if (kind === 'report') executeReport(false);
      else if (kind === 'connection' || kind === 'jobs' || kind === 'job-statuses') renderTableView(state.view);
      return;
    }
    if (e.key === 'g' && !e.metaKey && !e.ctrlKey && !e.altKey) {
      pendingG = true;
      clearTimeout(pendingGTimer);
      pendingGTimer = setTimeout(() => { pendingG = false; }, 900);
      return;
    }
    if (pendingG) {
      pendingG = false;
      clearTimeout(pendingGTimer);
      const map = { d: 'dashboard', j: 'jobs', s: 'job-statuses', r: 'report-simple', c: 'config' };
      if (map[e.key.toLowerCase()]) {
        e.preventDefault();
        switchView(map[e.key.toLowerCase()]);
      }
    }
  });

  el('table-search')?.addEventListener('input', applyTableFilter);
  el('btn-test-all')?.addEventListener('click', testAllConnectionsInTable);

  for (const [listId, summaryId, allLbl] of [
    ['report-state-list', 'report-state-summary', '(All states)'],
    ['report-status-list', 'report-status-summary', '(All statuses)'],
  ]) {
    el(listId)?.addEventListener('change', () => syncMultiPickerSummary(listId, summaryId, allLbl));
  }
  el('report-range-presets')?.addEventListener('click', (e) => {
    const chip = e.target.closest('.chip-btn[data-range]');
    if (chip) {
      applyReportRangePreset(chip.dataset.range);
    }
  });
  el('btn-report-errors-only')?.addEventListener('click', (e) => {
    const active = e.currentTarget.classList.toggle('active');
    state.report.errorsOnly = active;
    if (active) {
      el('report-resultcode').value = '.*(ERROR|FAIL|EXCEPTION|REJECT|TIMEOUT).*';
      el('report-insensitive').checked = true;
    } else {
      el('report-resultcode').value = '';
    }
    executeReport(true);
  });
  el('report-show-chart')?.addEventListener('change', () => {
    const host = el('report-chart-host');
    if (el('report-show-chart').checked && state.report.lastItems.length > 0) {
      renderReportChart(host, { reportType: VIEWS[state.view].reportType, items: state.report.lastItems });
    } else {
      host.hidden = true;
    }
  });
  el('report-export-csv')?.addEventListener('click', () => exportReportData('csv'));
  el('report-export-json')?.addEventListener('click', () => exportReportData('json'));

  el('btn-signin').addEventListener('click', () => redirectToLogin());
  el('btn-signout').addEventListener('click', () => {
    state.authHeader = null;
    state.username = null;
    sessionStorage.removeItem('mcf_v2_auth');
    sessionStorage.removeItem('mcf_v2_user');
    redirectToLogin('signedOut=1');
  });

  el('login-cancel').addEventListener('click', () => closeTopLayer(el('login-dialog')));
  el('view-close').addEventListener('click', () => closeTopLayer(el('view-dialog')));
  el('login-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    const user = el('login-username').value.trim();
    const pass = el('login-password').value;
    const header = 'Basic ' + btoa(`${user}:${pass}`);
    try {
      const resp = await fetch('/api/v2/metrics', {
        credentials: 'omit',
        headers: {
          Authorization: header,
          'X-Requested-With': 'XMLHttpRequest',
        },
      });
      if (!resp.ok) {
        el('login-error').textContent = 'Invalid username or password.';
        el('login-error').hidden = false;
        return;
      }
      state.authHeader = header;
      state.username = user;
      sessionStorage.setItem('mcf_v2_auth', header);
      sessionStorage.setItem('mcf_v2_user', user);
      el('login-password').value = '';
      await closeTopLayer(el('login-dialog'));
      updateAuthUI();
      showBanner(`Signed in as ${user}.`, 'ok');
      await switchView(state.view);
    } catch (err) {
      el('login-error').textContent = err.message;
      el('login-error').hidden = false;
    }
  });

  el('btn-refresh').addEventListener('click', () => renderTableView(state.view));
  el('btn-create').addEventListener('click', () => openEditorDialog(state.view));
  el('auto-refresh-toggle').addEventListener('change', (e) => {
    if (e.target.checked) {
      state.autoRefreshTimer = setInterval(() => renderTableView('job-statuses'), 5000);
    } else {
      stopAutoRefresh();
    }
  });

  el('report-conn').addEventListener('change', () => refreshReportConnectionFilters());
  el('report-form').addEventListener('submit', (e) => {
    e.preventDefault();
    executeReport(true);
  });
  el('report-prev').addEventListener('click', () => {
    const rows = Math.max(1, Number(el('report-rows').value || '20'));
    state.report.startRow = Math.max(0, state.report.startRow - rows);
    executeReport(false);
  });
  el('report-next').addEventListener('click', () => {
    const rows = Math.max(1, Number(el('report-rows').value || '20'));
    state.report.startRow += rows;
    executeReport(false);
  });

  el('editor-cancel').addEventListener('click', () => closeTopLayer(el('editor-dialog')));
  el('btn-add-throttle').addEventListener('click', () => { addThrottleRow(); syncEditorFormToJson(); });
  el('btn-add-param').addEventListener('click', () => { addParamRow(); syncEditorFormToJson(); });
  el('btn-add-transform-stage').addEventListener('click', () => { addPipelineStageRow(false, '', '', '', true); syncEditorFormToJson(); loadJobConnectorUi(null, null, true); });
  el('btn-add-output-stage').addEventListener('click', () => { addPipelineStageRow(true); syncEditorFormToJson(); loadJobConnectorUi(null, null, true); });
  el('btn-add-notification').addEventListener('click', () => { addNotificationRow(); syncEditorFormToJson(); loadJobConnectorUi(null, null, true); });
  el('btn-add-schedule').addEventListener('click', () => { addScheduleRow(); syncEditorFormToJson(); });
  el('btn-add-path').addEventListener('click', () => { addPathRow(); syncEditorFormToJson(); });

  el('conn-class').addEventListener('change', () => {
    state.connectorUi.configuration = null;
    loadConnectionConnectorUi(null, true);
  });
  el('job-repo').addEventListener('change', () => {
    state.connectorUi.documentSpecification = null;
    loadJobConnectorUi(null, null, true);
  });

  for (const id of [
    'conn-name', 'conn-desc', 'conn-class', 'conn-authgroup', 'conn-authdomain', 'conn-prereq', 'conn-maxconn',
    'job-description', 'job-repo', 'job-start-mode', 'job-priority', 'job-run-mode',
    'job-recrawl', 'job-max-recrawl', 'job-expiration', 'job-reseed', 'job-hopcount-mode',
  ]) {
    el(id).addEventListener('input', syncEditorFormToJson);
    el(id).addEventListener('change', syncEditorFormToJson);
  }

  el('editor-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    const errEl = el('editor-error');
    errEl.hidden = true;
    try {
      if (state.activeTab !== 'json') {
        if (state.connectorUi.hasRenderedPanel) {
          if (state.connectorUi.mode === 'connection') {
            if (typeof window.checkConfigForSave === 'function' && !window.checkConfigForSave()) {
              return;
            }
            const ok = await processConnectionConnectorUi(state.connectorUi.activeTab);
            if (!ok) return;
          } else if (state.connectorUi.mode === 'job') {
            if (typeof window.checkSpecificationForSave === 'function' && !window.checkSpecificationForSave()) {
              return;
            }
            const ok = await processJobConnectorUi(state.connectorUi.activeTab, state.connectorUi.activeSeq);
            if (!ok) return;
          }
        }
        syncEditorFormToJson();
      }
      const parsed = JSON.parse(el('editor-json').value);
      const viewKey = state.view;
      let successMsg;
      if (state.editingId) {
        await apiFetch(`/api/v2/${viewKey}/${encodeURIComponent(state.editingId)}`, {
          method: 'PUT',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify(parsed),
        });
        successMsg = `Updated '${state.editingId}'.`;
      } else {
        await apiFetch(`/api/v2/${viewKey}`, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify(parsed),
        });
        successMsg = 'Created resource successfully.';
      }
      await closeTopLayer(el('editor-dialog'));
      state.entityIndexLoaded = false;
      showBanner(successMsg, 'ok');
      await renderTableView(viewKey);
    } catch (err) {
      errEl.textContent = err.message;
      errEl.hidden = false;
    }
  });

  for (const prefix of ['job-recrawl', 'job-max-recrawl', 'job-expiration', 'job-reseed']) {
    el(`${prefix}-val`)?.addEventListener('input', () => syncDurationToHidden(prefix));
    el(`${prefix}-unit`)?.addEventListener('change', () => syncDurationToHidden(prefix));
  }

  for (const presetBtn of document.querySelectorAll('[data-sched-preset]')) {
    presetBtn.addEventListener('click', () => {
      const p = presetBtn.dataset.schedPreset;
      if (p === 'nightly') addScheduleRow({ dow: '*', hour: '2', min: '0', dur: '120' });
      else if (p === 'weekdays') addScheduleRow({ dow: '1,2,3,4,5', hour: '9', min: '0', dur: '480' });
      else if (p === 'weekends') addScheduleRow({ dow: '0,6', hour: '1', min: '0', dur: '360' });
      syncEditorFormToJson();
    });
  }

  el('btn-export-load').addEventListener('click', () => loadConfigExport(false));
  el('btn-export-download').addEventListener('click', () => loadConfigExport(true));
  el('btn-config-copy')?.addEventListener('click', async () => {
    const val = el('config-editor').value;
    if (!val.trim()) return;
    try {
      await navigator.clipboard.writeText(val);
      showBanner('Copied topology manifest to clipboard.', 'ok');
    } catch {
      showBanner('Clipboard access unavailable in this browser context.', 'error');
    }
  });
  el('btn-config-upload')?.addEventListener('click', () => el('config-file-input')?.click());
  el('config-file-input')?.addEventListener('change', (e) => {
    loadConfigFile(e.target.files?.[0]);
    e.target.value = '';
  });
  const dropzone = el('config-dropzone');
  if (dropzone) {
    dropzone.addEventListener('dragover', (e) => {
      e.preventDefault();
      dropzone.classList.add('drag-over');
    });
    dropzone.addEventListener('dragleave', () => dropzone.classList.remove('drag-over'));
    dropzone.addEventListener('drop', (e) => {
      e.preventDefault();
      dropzone.classList.remove('drag-over');
      loadConfigFile(e.dataTransfer?.files?.[0]);
    });
  }
  el('btn-import-dryrun').addEventListener('click', () => runConfigImport(true));
  el('btn-import-apply').addEventListener('click', () => runConfigImport(false));
}

applyDomTranslations();
installClosedByFallback();
installDialogExitTransitions();
bindEvents();
updateAuthUI();
loadUserCapabilities().finally(() => {
  switchView(resolveViewFromHash(), { updateHash: false, routeFocus: false });
});
