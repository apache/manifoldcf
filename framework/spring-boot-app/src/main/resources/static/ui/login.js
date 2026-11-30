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

const COLOR_SCHEME_KEY = 'color-scheme';
const darkSchemeQuery = window.matchMedia('(prefers-color-scheme: dark)');

const el = (id) => document.getElementById(id);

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
    // Still apply visually even if storage persistence is unavailable.
  }
  applyColorSchemeMeta(nextStored);
}

function resolveSafeNextUrl() {
  const params = new URLSearchParams(window.location.search);
  const raw = params.get('next');
  if (raw && raw.startsWith('/ui/') && !raw.startsWith('//')) {
    return raw;
  }
  return '/ui/index.html';
}

function encodeBasicAuth(user, pass) {
  const bytes = new TextEncoder().encode(`${user}:${pass}`);
  let binary = '';
  for (const byte of bytes) {
    binary += String.fromCharCode(byte);
  }
  return 'Basic ' + btoa(binary);
}

function showNotice(message) {
  const box = el('login-notice');
  const text = el('login-notice-text');
  if (!box || !text) return;
  text.textContent = message;
  box.hidden = false;
}

function showError(message) {
  const box = el('login-error');
  const text = el('login-error-text');
  if (!box || !text) return;
  text.textContent = message;
  box.hidden = false;
  el('login-username')?.setAttribute('aria-invalid', 'true');
  el('login-password')?.setAttribute('aria-invalid', 'true');
  el('login-username')?.setAttribute('aria-describedby', 'login-error');
  el('login-password')?.setAttribute('aria-describedby', 'login-error');
}

function clearError() {
  const box = el('login-error');
  if (box) box.hidden = true;
  el('login-username')?.removeAttribute('aria-invalid');
  el('login-password')?.removeAttribute('aria-invalid');
  el('login-username')?.removeAttribute('aria-describedby');
  el('login-password')?.removeAttribute('aria-describedby');
}

async function loadHealth() {
  const pill = el('login-health-pill');
  if (!pill) return;
  try {
    const data = await fetch('/api/v2/health').then((r) => r.json());
    pill.textContent = `Status: ${data.status} (${data.version})`;
    pill.className = 'pill pill-ok';
  } catch {
    pill.textContent = 'Service unreachable';
    pill.className = 'pill pill-err';
  }
}

function initQueryNotices() {
  const params = new URLSearchParams(window.location.search);
  if (params.get('signedOut') === '1') {
    showNotice('You have been signed out.');
  } else if (params.get('reason') === 'unauthorized') {
    showNotice('Authentication required. Please sign in to continue.');
  }
}

function bindEvents() {
  el('btn-theme-toggle')?.addEventListener('click', toggleColorScheme);
  window.addEventListener('storage', (e) => {
    if (e.key === COLOR_SCHEME_KEY || e.key === null) {
      applyColorSchemeMeta(e.newValue);
    }
  });

  const userInput = el('login-username');
  const passInput = el('login-password');
  const toggleBtn = el('toggle-password');
  const form = el('login-page-form');
  const submitBtn = el('login-submit');

  userInput?.addEventListener('input', clearError);
  passInput?.addEventListener('input', clearError);

  toggleBtn?.addEventListener('click', () => {
    const revealing = passInput.type === 'password';
    passInput.type = revealing ? 'text' : 'password';
    toggleBtn.setAttribute('aria-pressed', String(revealing));
    toggleBtn.setAttribute('aria-label', revealing ? 'Hide password' : 'Show password');
    toggleBtn.querySelector('.ico-eye').hidden = revealing;
    toggleBtn.querySelector('.ico-eye-off').hidden = !revealing;
  });

  form?.addEventListener('submit', async (e) => {
    e.preventDefault();
    clearError();
    if (!form.reportValidity()) {
      const firstInvalid = form.querySelector(':invalid');
      firstInvalid?.focus();
      return;
    }

    const user = userInput.value.trim();
    const pass = passInput.value;
    if (!user) {
      showError('Please enter your username.');
      userInput.focus();
      return;
    }

    const header = encodeBasicAuth(user, pass);
    submitBtn.disabled = true;
    const originalLabel = submitBtn.textContent;
    submitBtn.textContent = 'Signing in...';

    try {
      const resp = await fetch('/api/v2/metrics', {
        credentials: 'omit',
        headers: {
          Authorization: header,
          'X-Requested-With': 'XMLHttpRequest',
        },
      });
      if (!resp.ok) {
        showError('Invalid username or password. Please check your credentials and try again.');
        passInput.value = '';
        passInput.focus();
        return;
      }
      sessionStorage.setItem('mcf_v2_auth', header);
      sessionStorage.setItem('mcf_v2_user', user);
      window.location.replace(resolveSafeNextUrl());
    } catch (err) {
      showError(`Unable to reach ManifoldCF API: ${err.message}`);
    } finally {
      submitBtn.disabled = false;
      submitBtn.textContent = originalLabel;
    }
  });
}

bindEvents();
initQueryNotices();
loadHealth();
