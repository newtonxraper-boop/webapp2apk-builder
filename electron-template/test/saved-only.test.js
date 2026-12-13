'use strict';
const test = require('node:test');
const assert = require('node:assert');
const fs = require('fs');
const os = require('os');
const path = require('path');
const { isSavedOnlyUrl } = require('../src/lib/saved-only');
const { AppDb } = require('../src/lib/app-db');
const { PageCache } = require('../src/lib/offline-cache');

const APP = 'https://site.test/m/';
const ok = () => true;

test('saved-only applies to plain same-site pages only', () => {
  assert.ok(isSavedOnlyUrl('https://site.test/m/hm.php', APP, ok));
  assert.ok(isSavedOnlyUrl('https://site.test/m/', APP, ok));
  assert.ok(isSavedOnlyUrl('https://site.test/m/about', APP, ok));
  assert.ok(!isSavedOnlyUrl('https://site.test/m/results.php?year=2026', APP, ok));   // ?query
  assert.ok(!isSavedOnlyUrl('https://site.test/m/report.pdf', APP, ok));              // download
  assert.ok(!isSavedOnlyUrl('https://other.test/m/hm.php', APP, ok));                 // another site
  assert.ok(!isSavedOnlyUrl('https://site.test/m/login.php', APP, (u) => !/login/.test(u)));
  assert.ok(!isSavedOnlyUrl('not a url', APP, ok));
});

function mkDb(manifestRef) {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'so-'));
  const stored = new Set(); const fetched = [];
  const cache = { has: (u) => stored.has(u), remove() {}, replaceFromNetwork: async (u) => { fetched.push(u); stored.add(u); return { stored: true }; } };
  const requester = async () => { if (!manifestRef.m) throw new Error('offline'); return { status: 200, body: Buffer.from(JSON.stringify(manifestRef.m)) }; };
  return { db: new AppDb({ dir, homeUrl: APP, requester, cache }), fetched, stored };
}

test('leave check: downloads only when the page version changed', async () => {
  const ref = { m: { ok: true, shared: 's', pages: [{ name: 'hm.php', v: '1' }] } };
  const t = mkDb(ref);
  const url = 'https://site.test/m/hm.php';
  assert.strictEqual(await t.db.checkPage(url), true);          // not saved yet -> saved
  t.db._manifestAt = 0;
  assert.strictEqual(await t.db.checkPage(url), false);         // same version -> nothing downloaded
  assert.strictEqual(t.fetched.length, 1);
  ref.m = { ok: true, shared: 's', pages: [{ name: 'hm.php', v: '2' }] };
  t.db._manifestAt = 0;
  assert.strictEqual(await t.db.checkPage(url), true);          // new version -> updated
  assert.strictEqual(t.fetched.length, 2);
});

test('leave check: site without app_db.php falls back to a plain refresh', async () => {
  const t = mkDb({ m: null });
  assert.strictEqual(await t.db.checkPage('https://site.test/m/x.php'), true);
});

test('PageCache never stores a page that redirected to another path (login)', async () => {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'pc-'));
  const fetcher = async () => ({ status: 200, headers: { 'content-type': 'text/html' }, body: Buffer.from('<html>' + 'x'.repeat(300) + '</html>'), finalUrl: 'https://site.test/m/login.php' });
  const c = new PageCache({ dir, homeUrl: APP, fetcher });
  const r = await c.fetchAndCache('https://site.test/m/hm.php');
  assert.strictEqual(r.stored, false);
  assert.strictEqual(r.reason, 'redirected');
});
