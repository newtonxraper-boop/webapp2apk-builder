'use strict';

/**
 * Draws the branded artwork for the Windows installer / uninstaller:
 *   build/installerSidebar.bmp    164x314  welcome + finish pages (left side panel)
 *   build/uninstallerSidebar.bmp  164x314  same, for the uninstaller
 *   build/installerHeader.bmp     150x57   top-right of the folder / progress pages
 * electron-builder picks these files up by name. NSIS needs 24-bit BMPs, which Jimp
 * does not write reliably, so the BMP encoder below is hand-rolled.
 *
 * Usage:  require('./make_installer_art').makeInstallerArt({ iconPath, appName, primary, outDir })
 *    or:  node make_installer_art.js [icon.png] [AppName] [#hex]   (writes into ../electron-template/build)
 */

const fs = require('fs');
const path = require('path');

function hexToRgb(hex, fallback) {
  const m = /^#?([0-9a-f]{6})$/i.exec(String(hex || '').trim());
  const v = parseInt((m ? m[1] : fallback.replace('#', '')), 16);
  return [(v >> 16) & 255, (v >> 8) & 255, v & 255];
}

const mix = (a, b, t) => a.map((c, i) => Math.round(c + (b[i] - c) * t));

/** Encode raw RGBA (w*h*4) as a 24-bit bottom-up BMP. */
function encodeBmp24(w, h, rgba) {
  const rowSize = Math.ceil((w * 3) / 4) * 4;
  const pixelBytes = rowSize * h;
  const buf = Buffer.alloc(54 + pixelBytes);
  buf.write('BM', 0, 'ascii');
  buf.writeUInt32LE(buf.length, 2);
  buf.writeUInt32LE(54, 10);
  buf.writeUInt32LE(40, 14);
  buf.writeInt32LE(w, 18);
  buf.writeInt32LE(h, 22);
  buf.writeUInt16LE(1, 26);
  buf.writeUInt16LE(24, 28);
  buf.writeUInt32LE(0, 30); // BI_RGB
  buf.writeUInt32LE(pixelBytes, 34);
  buf.writeInt32LE(2835, 38);
  buf.writeInt32LE(2835, 42);
  for (let y = 0; y < h; y++) {
    const dst = 54 + (h - 1 - y) * rowSize;
    for (let x = 0; x < w; x++) {
      const s = (y * w + x) * 4;
      buf[dst + x * 3] = rgba[s + 2];
      buf[dst + x * 3 + 1] = rgba[s + 1];
      buf[dst + x * 3 + 2] = rgba[s];
    }
  }
  return buf;
}

async function makeInstallerArt(opts) {
  const o = opts || {};
  const outDir = o.outDir;
  const appName = String(o.appName || 'App');
  const primary = hexToRgb(o.primary, '#3DDC84');
  const accent = hexToRgb(o.accent || o.primary, '#3DDC84');
  let Jimp = null;
  try { Jimp = require('jimp'); } catch (e) { /* gradient-only artwork */ }

  let icon = null;
  if (Jimp && o.iconPath && fs.existsSync(o.iconPath)) {
    try { icon = await Jimp.read(o.iconPath); } catch (e) { icon = null; }
  }

  // ---------- sidebar 164x314: brand-coloured gradient, soft glow, icon, name ----------
  const SW = 164, SH = 314;
  const top = mix(primary, [255, 255, 255], 0.04);
  const mid = mix(primary, [8, 10, 14], 0.55);
  const bottom = [10, 12, 17];
  const side = Buffer.alloc(SW * SH * 4);
  for (let y = 0; y < SH; y++) {
    const t = y / (SH - 1);
    const base = t < 0.5 ? mix(top, mid, t / 0.5) : mix(mid, bottom, (t - 0.5) / 0.5);
    for (let x = 0; x < SW; x++) {
      // soft radial glow behind the logo
      const dx = x - SW / 2, dy = y - 96;
      const g = Math.max(0, 1 - Math.sqrt(dx * dx + dy * dy) / 120);
      const c = mix(base, accent, g * g * 0.35);
      const i = (y * SW + x) * 4;
      side[i] = c[0]; side[i + 1] = c[1]; side[i + 2] = c[2]; side[i + 3] = 255;
    }
  }
  // thin accent line on the right edge
  for (let y = 0; y < SH; y++) {
    for (let x = SW - 3; x < SW; x++) {
      const i = (y * SW + x) * 4;
      side[i] = accent[0]; side[i + 1] = accent[1]; side[i + 2] = accent[2];
    }
  }

  let sideImg = null;
  if (Jimp) {
    sideImg = new Jimp({ data: side, width: SW, height: SH });
    if (icon) {
      const logo = icon.clone().contain(88, 88);
      // white rounded card so any logo colours stay readable
      const card = new Jimp(104, 104, 0xffffffff);
      const r = 22;
      card.scan(0, 0, 104, 104, function (x, y, idx) {
        const cx = x < r ? r : x >= 104 - r ? 103 - r : x;
        const cy = y < r ? r : y >= 104 - r ? 103 - r : y;
        if ((x - cx) * (x - cx) + (y - cy) * (y - cy) > r * r) this.bitmap.data[idx + 3] = 0;
      });
      card.composite(logo, 8, 8);
      sideImg.composite(card, 30, 44);
    }
    try {
      const font = await Jimp.loadFont(Jimp.FONT_SANS_16_WHITE);
      sideImg.print(font, 10, 168, { text: appName, alignmentX: Jimp.HORIZONTAL_ALIGN_CENTER }, SW - 24);
    } catch (e) { /* no font available - logo only */ }
  }
  const sideRgba = sideImg ? sideImg.bitmap.data : side;

  // ---------- header 150x57 (light, logo on the right) ----------
  const HW = 150, HH = 57;
  let headRgba;
  if (Jimp) {
    const head = new Jimp(HW, HH, 0xffffffff);
    // accent strip along the bottom
    head.scan(0, HH - 3, HW, 3, function (x, y, idx) {
      this.bitmap.data[idx] = primary[0]; this.bitmap.data[idx + 1] = primary[1]; this.bitmap.data[idx + 2] = primary[2];
    });
    if (icon) head.composite(icon.clone().contain(40, 40), HW - 50, 7);
    headRgba = head.bitmap.data;
  } else {
    headRgba = Buffer.alloc(HW * HH * 4, 255);
  }

  fs.mkdirSync(outDir, { recursive: true });
  const sideBmp = encodeBmp24(SW, SH, sideRgba);
  fs.writeFileSync(path.join(outDir, 'installerSidebar.bmp'), sideBmp);
  fs.writeFileSync(path.join(outDir, 'uninstallerSidebar.bmp'), sideBmp);
  fs.writeFileSync(path.join(outDir, 'installerHeader.bmp'), encodeBmp24(HW, HH, headRgba));
  return true;
}

module.exports = { makeInstallerArt, encodeBmp24 };

if (require.main === module) {
  const root = path.join(__dirname, '..', 'electron-template', 'build');
  makeInstallerArt({
    iconPath: process.argv[2] || path.join(root, 'icon.png'),
    appName: process.argv[3] || 'WebApp',
    primary: process.argv[4] || '#3DDC84',
    outDir: root,
  }).then(() => console.log('Installer artwork written to', root)).catch((e) => { console.error(e); process.exit(1); });
}
