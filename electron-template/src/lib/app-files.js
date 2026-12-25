'use strict';
// Desktop twin of Android's StorageBridge (the calls sites use to keep a second copy of data).
const fs = require('fs');
const path = require('path');

function fileOp(root, op, name, data) {
  const fail = op === 'readText' ? '' : false;
  try {
    const full = path.resolve(root, String(name || ''));
    if (!full.startsWith(path.resolve(root) + path.sep)) return fail; // never outside the folder
    if (op === 'exists') return fs.existsSync(full);
    if (op === 'readText') return fs.readFileSync(full, 'utf8');
    if (op === 'remove') { fs.rmSync(full, { recursive: true, force: true }); return true; }
    if (op !== 'saveText' && op !== 'saveBase64') return fail;
    fs.mkdirSync(path.dirname(full), { recursive: true });
    const body = op === 'saveText' ? String(data) : Buffer.from(String(data).replace(/^data:[^,]*,/, ''), 'base64');
    fs.writeFileSync(full + '.part', body);
    fs.renameSync(full + '.part', full); // a power cut can't leave half a file
    return true;
  } catch (e) {
    return fail;
  }
}

module.exports = { fileOp };
