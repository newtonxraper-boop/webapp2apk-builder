'use strict';
// Desktop twin of Android's SiteStore: every page file of the app's own site, kept without expiry.
const fs = require('fs');
const path = require('path');
const crypto = require('crypto');

const TYPES = {
  html: 'text/html', htm: 'text/html', js: 'application/javascript', mjs: 'application/javascript',
  css: 'text/css', json: 'application/json', svg: 'image/svg+xml', png: 'image/png', jpg: 'image/jpeg',
  jpeg: 'image/jpeg', gif: 'image/gif', webp: 'image/webp', ico: 'image/x-icon', ttf: 'font/ttf',
  woff: 'font/woff', woff2: 'font/woff2',
};
const REF = /["'(]([^"'()\s<>{}$]+\.(?:html|htm|js|mjs|css|svg|png|jpg|jpeg|gif|webp|ico|ttf|woff2?)(?:\?[^"'()\s<>]*)?)["')]/g;
const MAX_FILES = 400;
const MAX_BYTES = 6 * 1024 * 1024;

function createSiteStore({ dir, home, fetch }) {
  const host = new URL(home).host;
  const checked = new Set();
  let chain = Promise.resolve();

  const typeOf = (u) => (u.pathname.endsWith('/') ? 'text/html' : TYPES[u.pathname.split('.').pop().toLowerCase()]);
  function wanted(url) {
    try {
      const u = new URL(url);
      if (u.host !== host || !/^https?:$/.test(u.protocol) || /logout/i.test(u.pathname)) return false;
      const type = typeOf(u);
      return !!type && (type !== 'application/json' || u.pathname.endsWith('manifest.json'));
    } catch (e) { return false; }
  }
  const fileOf = (url) => path.join(dir, crypto.createHash('sha256').update(url.split('#')[0]).digest('hex'));
  const has = (url) => wanted(url) && fs.existsSync(fileOf(url));
  const read = (url) => (has(url) ? { body: fs.readFileSync(fileOf(url)), type: typeOf(new URL(url)) } : null);

  async function download(url) {
    const res = await fetch(url);
    if (res.status !== 200 || res.redirected) return;
    const type = typeOf(new URL(url));
    const html = /text\/html/i.test(res.headers.get('content-type') || '');
    // personal server pages, and error pages answering for a script or picture, are never kept
    if (html && (type !== 'text/html' || /no-store|private/i.test(res.headers.get('cache-control') || ''))) return;
    const body = Buffer.from(await res.arrayBuffer());
    if (body.length > MAX_BYTES) return;
    fs.mkdirSync(dir, { recursive: true });
    fs.writeFileSync(fileOf(url) + '.part', body);
    fs.renameSync(fileOf(url) + '.part', fileOf(url));
    if (/html|javascript|css/.test(type)) {
      for (const m of body.toString('utf8').matchAll(REF)) {
        try { save(new URL(m[1], url).href); } catch (e) { /* not an address */ }
      }
    }
  }

  // once per app run for each address; one at a time so it never competes with the page
  function save(url) {
    const clean = String(url).split('#')[0];
    if (!wanted(clean) || checked.has(clean) || checked.size >= MAX_FILES) return;
    checked.add(clean);
    chain = chain.then(() => download(clean)).catch(() => { checked.delete(clean); });
  }

  async function idle() { let last; do { last = chain; await last; } while (last !== chain); }

  return { save, has, read, idle };
}

module.exports = { createSiteStore };
