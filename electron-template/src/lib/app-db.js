'use strict';

/**
 * Desktop twin of the Android AppDbSync + DbBridge: keeps the site's page CODE and its database DATA on the computer, as
 * if both had been built into the app.
 *
 *  1. Page code - asks the site's app_db.php?action=pages for every page and a short version of its code. A page is
 *     downloaded again only when its version changed (or its saved copy is missing). Pages the site no longer lists are
 *     removed. They are stored by the normal PageCache, so offline use, the cached-page viewer and everything else that
 *     already reads the cache just works.
 *  2. Data - asks app_db.php?action=bundle (app_db.php includes the site's db.php) for the datasets the signed-in person
 *     may read and writes each to <dir>/data/<set>.json. kn_db.js (loaded by the pages) reads them through
 *     window.AndroidDB.cached(), so pages fill instantly and work offline.
 *  3. Writes - buildWriteItem() turns a page's write into an OfflineQueue item (sent with the live login once internet is
 *     back; X-KN-Id makes the server apply it only once).
 *
 * All requests are background requests (X-App-DB: bg) and never extend the person's session timeout.
 * No Electron dependency: the network is injected as `requester(url) -> Promise<{status, body}>`.
 */

const fs = require('fs');
const path = require('path');

const SAFE_NAME = /^[A-Za-z0-9_.-]{1,80}$/;
const MIN_GAP_MS = 60 * 1000;

function dirOf(homeUrl) {
  const u = new URL(String(homeUrl).replace('#chrome', ''));
  return u.pathname.slice(0, u.pathname.lastIndexOf('/') + 1);
}
function originOf(homeUrl) {
  return new URL(String(homeUrl).replace('#chrome', '')).origin;
}

/** Turn one page write (name + fields) into an OfflineQueue item. Returns null when invalid. */
function buildWriteItem(endpoint, name, fieldsJson, id) {
  if (typeof name !== 'string' || !/^[A-Za-z0-9_.-]{1,60}$/.test(name)) return null;
  let input;
  try { input = JSON.parse(fieldsJson && fieldsJson.length ? fieldsJson : '{}'); } catch (e) { return null; }
  if (!input || typeof input !== 'object' || Array.isArray(input)) return null;
  const fields = [{ type: 'text', key: 'name', value: name }];
  for (const [k, v] of Object.entries(input)) {
    if (!/^[A-Za-z0-9_]{1,40}$/.test(k) || k === 'name') continue;
    if (v === null || typeof v === 'object' || v === undefined) continue;
    fields.push({ type: 'text', key: k, value: String(v).slice(0, 4000) });
  }
  const headers = { 'X-App-DB': 'bg' };
  if (typeof id === 'string' && /^[A-Za-z0-9._-]{1,64}$/.test(id)) headers['X-KN-Id'] = id;
  return { url: endpoint, method: 'POST', enctype: 'application/x-www-form-urlencoded', fields, headers, ts: Date.now() };
}

class AppDb {
  /**
   * @param {object} o
   * @param {string} o.dir        folder for versions + data (created if missing)
   * @param {string} o.homeUrl    the app's address
   * @param {function} o.requester (url) => Promise<{status:number, body:Buffer|string}>  (sends X-App-DB: bg + the login cookies)
   * @param {object} o.cache      PageCache (fetchAndCache/replaceFromNetwork/has/remove)
   */
  constructor(o) {
    this.dir = o.dir;
    this.homeUrl = String(o.homeUrl).replace('#chrome', '');
    this.requester = o.requester;
    this.cache = o.cache;
    this.running = false;
    this.lastRun = 0;
    this.dataDir = path.join(this.dir, 'data');
    this.versionsFile = path.join(this.dir, 'pages_versions.json');
    this.stateFile = path.join(this.dir, 'state.json');
    try { fs.mkdirSync(this.dataDir, { recursive: true }); } catch (e) { /* surfaced on first write */ }
  }

  endpoint() { return originOf(this.homeUrl) + dirOf(this.homeUrl) + 'app_db.php'; }

  async _json(url) {
    try {
      const res = await this.requester(url);
      const text = Buffer.isBuffer(res.body) ? res.body.toString('utf8') : String(res.body || '');
      return JSON.parse(text);
    } catch (e) {
      return null;               // offline, not JSON (a login page) or the site has no app_db.php
    }
  }

  _readJson(file) { try { return JSON.parse(fs.readFileSync(file, 'utf8')); } catch (e) { return null; } }
  _writeAtomic(file, text) {
    fs.mkdirSync(path.dirname(file), { recursive: true });
    const tmp = file + '.tmp';
    fs.writeFileSync(tmp, text);
    fs.renameSync(tmp, file);
  }
  _state() { return this._readJson(this.stateFile) || {}; }
  _setState(patch) { try { this._writeAtomic(this.stateFile, JSON.stringify(Object.assign(this._state(), patch))); } catch (e) { /* best-effort */ } }

  /** Version-aware page sync. false = the site has no usable app_db.php. */
  async syncPages(force, onProgress) {
    const m = await this._json(this.endpoint() + '?action=pages');
    if (!m || !m.ok || !Array.isArray(m.pages)) return false;
    const shared = String(m.shared || '');
    const old = this._readJson(this.versionsFile) || {};
    const oldPages = old.pages && typeof old.pages === 'object' ? old.pages : {};
    const sharedChanged = shared !== String(old.shared || '');
    const base = originOf(this.homeUrl) + dirOf(this.homeUrl);
    const next = {};
    const listed = new Set();
    const pages = m.pages.slice(0, 300);
    let saved = 0;
    for (let i = 0; i < pages.length; i++) {
      const p = pages[i] || {};
      const name = String(p.name || '');
      const v = String(p.v || '');
      if (!name || /[\/?\\]|\.\./.test(name)) { if (onProgress) onProgress(i + 1, pages.length); continue; }
      listed.add(name);
      const url = base + name;
      const need = force || sharedChanged || v !== String(oldPages[name] || '') || !this.cache.has(url);
      if (need) {
        let r = null;
        try { r = await this.cache.replaceFromNetwork(url); } catch (e) { r = null; }
        if (r && r.stored) { next[name] = v; saved++; }
      } else {
        next[name] = v;           // code unchanged: nothing to download
      }
      if (onProgress) onProgress(i + 1, pages.length);
    }
    for (const gone of Object.keys(oldPages)) {
      if (!listed.has(gone) && !/[\/?\\]|\.\./.test(gone)) { try { this.cache.remove(base + gone); } catch (e) { /* ignore */ } }
    }
    try { this._writeAtomic(this.versionsFile, JSON.stringify({ shared, pages: next, at: Date.now() })); } catch (e) { /* ignore */ }
    this._setState({ pagesAt: Date.now(), pagesCount: Object.keys(next).length });
    this.lastSaved = saved;
    return true;
  }

  /**
   * Update check for ONE page, run when the person leaves it: compares the site's current code version of that page
   * with the stored one and downloads it again only if it changed (or is missing). A site without app_db.php, or a page
   * it does not list, falls back to a plain re-download. Returns true when the saved copy was replaced.
   */
  async checkPage(url) {
    let name = '';
    try { name = new URL(url).pathname.split('/').pop(); } catch (e) { return false; }
    const now = Date.now();
    let m = this._manifest && now - this._manifestAt < 20000 ? this._manifest : null;
    if (!m) {
      m = await this._json(this.endpoint() + '?action=pages');
      if (m && m.ok && Array.isArray(m.pages)) { this._manifest = m; this._manifestAt = now; } else { m = null; }
    }
    const entry = m && name ? m.pages.find((p) => p && p.name === name) : null;
    if (!entry) {
      const r = await this.cache.replaceFromNetwork(url);
      return !!(r && r.stored);
    }
    const v = String(entry.v || '');
    const old = this._readJson(this.versionsFile) || {};
    const pagesNow = old.pages && typeof old.pages === 'object' ? old.pages : {};
    if (this.cache.has(url) && pagesNow[name] === v && String(old.shared || '') === String(m.shared || '')) return false;   // already the newest
    const r = await this.cache.replaceFromNetwork(url);
    if (r && r.stored) {
      pagesNow[name] = v;
      try { this._writeAtomic(this.versionsFile, JSON.stringify({ shared: old.shared || String(m.shared || ''), pages: pagesNow, at: Date.now() })); } catch (e) { /* ignore */ }
      return true;
    }
    return false;
  }

  /** Stores the datasets this person may read. false = site did not answer. */
  async syncData() {
    const have = [];
    let names = [];
    try { names = fs.readdirSync(this.dataDir); } catch (e) { names = []; }
    for (const fn of names) {
      if (!fn.endsWith('.json') || fn.startsWith('_') || fn.includes('__')) continue;
      const set = fn.slice(0, -5);
      const j = this._readJson(path.join(this.dataDir, fn));
      const h = j && typeof j.hash === 'string' ? j.hash : '';
      if (h && h !== 'local' && SAFE_NAME.test(set)) have.push(set + ':' + h);
    }
    const url = this.endpoint() + '?action=bundle' + (have.length ? '&have=' + encodeURIComponent(have.join(',')) : '');
    const b = await this._json(url);
    if (!b) return false;
    if (!b.ok) return true;                       // answered, but nobody is signed in: keep what is stored
    const who = String(b.who || '');
    const whoFile = path.join(this.dataDir, '_who.txt');
    let prev = '';
    try { prev = fs.readFileSync(whoFile, 'utf8'); } catch (e) { prev = ''; }
    if (prev && prev !== who) this._wipeData();   // a different person signed in: drop the earlier person's data
    this._writeAtomic(whoFile, who);
    const sets = b.sets && typeof b.sets === 'object' ? b.sets : {};
    for (const [key, e] of Object.entries(sets)) {
      if (!SAFE_NAME.test(key) || !e || e.error || e.unchanged || !Array.isArray(e.rows)) continue;
      this._writeAtomic(path.join(this.dataDir, key + '.json'),
        JSON.stringify({ ok: true, set: key, rows: e.rows, hash: String(e.hash || ''), who, at: Math.floor(Date.now() / 1000) }));
    }
    // sets this person can no longer read (role changed): remove them
    try {
      for (const fn of fs.readdirSync(this.dataDir)) {
        if (!fn.endsWith('.json') || fn.startsWith('_') || fn.includes('__')) continue;
        if (!Object.prototype.hasOwnProperty.call(sets, fn.slice(0, -5))) fs.unlinkSync(path.join(this.dataDir, fn));
      }
    } catch (e) { /* ignore */ }
    this._setState({ dataAt: Date.now(), who });
    return true;
  }

  async runAll(force) {
    const now = Date.now();
    if (this.running || (!force && now - this.lastRun < MIN_GAP_MS)) return false;
    this.running = true;
    try {
      await this.syncPages(false);
      await this.syncData();
      this.lastRun = Date.now();
      return true;
    } catch (e) {
      return false;
    } finally {
      this.running = false;
    }
  }

  _wipeData() {
    try { for (const fn of fs.readdirSync(this.dataDir)) { try { fs.unlinkSync(path.join(this.dataDir, fn)); } catch (e) { /* ignore */ } } } catch (e) { /* ignore */ }
  }

  /** Sign-out / "Clear offline cache": forget every stored dataset. */
  clearData() { this._wipeData(); this._setState({ dataAt: 0, who: '' }); }

  /** Stored copy of a dataset as JSON text ("" when none). */
  cached(set) {
    if (typeof set !== 'string' || !SAFE_NAME.test(set)) return '';
    try { return fs.readFileSync(path.join(this.dataDir, set + '.json'), 'utf8'); } catch (e) { return ''; }
  }

  status(queueSize) {
    const s = this._state();
    let datasets = 0;
    try { datasets = fs.readdirSync(this.dataDir).filter((f) => f.endsWith('.json') && !f.startsWith('_')).length; } catch (e) { /* ignore */ }
    return JSON.stringify({
      pages: s.pagesCount || 0, pagesAt: s.pagesAt || 0, dataAt: s.dataAt || 0, who: s.who || '',
      datasets, waitingWrites: queueSize || 0, running: this.running,
    });
  }
}

module.exports = { AppDb, buildWriteItem };
