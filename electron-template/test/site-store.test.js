'use strict';
const test = require('node:test');
const assert = require('node:assert');
const fs = require('fs');
const os = require('os');
const path = require('path');
const { createSiteStore } = require('../src/lib/site-store');

test('saves a page and everything it names', async () => {
  const pages = { 'https://a.test/s/': '<script src="app.js?v=1"></script><a href="https://other.test/x.js">', 'https://a.test/s/app.js?v=1': 'go()' };
  const fetch = async (u) => new Response(pages[u] || '', { status: pages[u] ? 200 : 404, headers: { 'content-type': u.includes('.js') ? 'text/javascript' : 'text/html' } });
  const store = createSiteStore({ dir: fs.mkdtempSync(path.join(os.tmpdir(), 'ss-')), home: 'https://a.test/s/', fetch });
  store.save('https://a.test/s/');
  await store.idle();
  assert.strictEqual(store.read('https://a.test/s/app.js?v=1').body.toString(), 'go()');
  assert.strictEqual(store.has('https://other.test/x.js'), false);
});
