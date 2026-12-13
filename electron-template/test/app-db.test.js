'use strict';
const test = require('node:test');
const assert = require('node:assert');
const fs = require('fs');
const os = require('os');
const path = require('path');
const { AppDb, buildWriteItem } = require('../src/lib/app-db');

function mk(responses) {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'appdb-'));
  const stored = new Set(); const removed = []; const fetched = [];
  const cache = {
    has: (u) => stored.has(u), remove: (u) => { removed.push(u); stored.delete(u); },
    replaceFromNetwork: async (u) => { fetched.push(u); stored.add(u); return { stored: true }; },
  };
  const requester = async (url) => {
    const k = Object.keys(responses).find((x) => url.includes(x));
    if (!k) throw new Error('offline');
    return { status: 200, body: Buffer.from(JSON.stringify(typeof responses[k] === 'function' ? responses[k]() : responses[k])) };
  };
  return { db: new AppDb({ dir, homeUrl: 'https://site.test/m/', requester, cache }), cache, stored, removed, fetched, dir };
}

test('pages: downloads only changed versions and removes dropped pages', async () => {
  let pages = [{ name: 'a.php', v: '1' }, { name: 'b.php', v: '1' }];
  const t = mk({ 'action=pages': () => ({ ok: true, shared: 's1', pages }) });
  assert.strictEqual(await t.db.syncPages(false), true);
  assert.deepStrictEqual(t.fetched, ['https://site.test/m/a.php', 'https://site.test/m/b.php']);
  t.fetched.length = 0;
  pages = [{ name: 'a.php', v: '2' }, { name: 'b.php', v: '1' }];
  await t.db.syncPages(false);
  assert.deepStrictEqual(t.fetched, ['https://site.test/m/a.php']);
  t.fetched.length = 0;
  pages = [{ name: 'b.php', v: '1' }];
  await t.db.syncPages(false);
  assert.deepStrictEqual(t.removed, ['https://site.test/m/a.php']);
  assert.strictEqual(t.fetched.length, 0);
});

test('pages: site without app_db.php returns false', async () => {
  const t = mk({});
  assert.strictEqual(await t.db.syncPages(false), false);
});

test('data: stores sets, skips unchanged, wipes when another person signs in', async () => {
  let body = { ok: true, who: 'prefect:1', sets: { my_tasks: { rows: [{ id: 1 }], hash: 'h1' } } };
  const t = mk({ 'action=bundle': () => body });
  assert.strictEqual(await t.db.syncData(), true);
  assert.strictEqual(JSON.parse(t.db.cached('my_tasks')).rows[0].id, 1);
  body = { ok: true, who: 'prefect:1', sets: { my_tasks: { unchanged: true, hash: 'h1' } } };
  await t.db.syncData();
  assert.strictEqual(JSON.parse(t.db.cached('my_tasks')).hash, 'h1');
  body = { ok: true, who: 'prefect:2', sets: { me: { rows: [{ id: 2 }], hash: 'h2' } } };
  await t.db.syncData();
  assert.strictEqual(t.db.cached('my_tasks'), '');
  assert.strictEqual(JSON.parse(t.db.cached('me')).who, 'prefect:2');
  t.db.clearData();
  assert.strictEqual(t.db.cached('me'), '');
});

test('data: signed-out answer keeps stored data; bad set names are refused', async () => {
  const t = mk({ 'action=bundle': { ok: false, error: 'LOGIN_REQUIRED' } });
  fs.writeFileSync(path.join(t.db.dataDir, 'x.json'), '{"ok":true,"rows":[],"hash":"a"}');
  assert.strictEqual(await t.db.syncData(), true);
  assert.notStrictEqual(t.db.cached('x'), '');
  assert.strictEqual(t.db.cached('../../etc/passwd'), '');
});

test('buildWriteItem validates names/fields and sets the headers', () => {
  const it = buildWriteItem('https://site.test/m/app_db.php', 'task.done', '{"task_id":7,"o":{"x":1}}', 'id-1');
  assert.strictEqual(it.method, 'POST');
  assert.deepStrictEqual(it.fields.map((f) => f.key), ['name', 'task_id']);
  assert.strictEqual(it.headers['X-KN-Id'], 'id-1');
  assert.strictEqual(buildWriteItem('https://x/app_db.php', 'bad name!', '{}', 'i'), null);
  assert.strictEqual(buildWriteItem('https://x/app_db.php', 'a', 'not json', 'i'), null);
});
