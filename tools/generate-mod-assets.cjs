/**
 * Renders the in-game logo assets of the DeuCore mods from img/:
 *   - gui/emblem.png      emblem (img/emblem.svg), 256x256
 *   - gui/wordmark.png    DeuClient logo (img/logo.png), 1024 px wide, used for loading screen and main menu
 *   - icon.png, icon/icon_32.png, icon/icon_64.png   window and mod icons
 *   - font/logo.png       16x16 glyph shown next to the player name (26.3 only)
 */
const fs = require('node:fs');
const path = require('node:path');
const { Resvg } = require('@resvg/resvg-js');
const { PNG } = require('pngjs');

const root = path.resolve(__dirname, '..');
const logoPng = fs.readFileSync(path.join(root, 'img', 'logo.png'));

/** Pixel-Emblem (img/emblem-tile.png) auf size x size: hoch = scharf, runter = gemittelt */
function emblem(size) {
  const src = PNG.sync.read(fs.readFileSync(path.join(root, 'img', 'emblem-tile.png')));
  const out = new PNG({ width: size, height: size });
  const k = src.width / size;
  for (let y = 0; y < size; y++) for (let x = 0; x < size; x++) {
    const o = (y * size + x) * 4;
    const x0 = Math.floor(x * k), x1 = Math.max(x0 + 1, Math.floor((x + 1) * k)), y0 = Math.floor(y * k), y1 = Math.max(y0 + 1, Math.floor((y + 1) * k));
    let r = 0, g = 0, b = 0, a = 0, n = 0;
    for (let yy = y0; yy < y1; yy++) for (let xx = x0; xx < x1; xx++) {
      const i = (yy * src.width + xx) * 4, al = src.data[i + 3];
      r += src.data[i] * al; g += src.data[i + 1] * al; b += src.data[i + 2] * al; a += al; n++;
    }
    out.data[o] = a ? r / a : 0; out.data[o + 1] = a ? g / a : 0; out.data[o + 2] = a ? b / a : 0; out.data[o + 3] = a / n;
  }
  return PNG.sync.write(out);
}

const renderSvg = (svg, width) => new Resvg(svg, { fitTo: { mode: 'width', value: width } }).render().asPng();

/** Scales a PNG to the given width through resvg (smooth, keeps transparency) */
function scalePng(buf, srcW, srcH, width, fixedHeight) {
  const height = fixedHeight ?? Math.round((width * srcH) / srcW);
  const svg = `<svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink" width="${width}" height="${height}" viewBox="0 0 ${width} ${height}">` +
    `<image width="${width}" height="${height}" xlink:href="data:image/png;base64,${buf.toString('base64')}"/></svg>`;
  return { png: renderSvg(svg, width), height };
}

const logoW = logoPng.readUInt32BE(16);
const logoH = logoPng.readUInt32BE(20);
const wordmark = scalePng(logoPng, logoW, logoH, 1024);

for (const v of fs.readdirSync(path.join(root, 'mod')).filter((d) => d.startsWith('mc'))) {
  const assets = path.join(root, 'mod', v, 'src', 'main', 'resources', 'assets', 'deucore');
  const write = (rel, buf) => {
    const f = path.join(assets, rel);
    fs.mkdirSync(path.dirname(f), { recursive: true });
    fs.writeFileSync(f, buf);
  };
  write('textures/gui/emblem.png', emblem(256));
  write('textures/gui/wordmark.png', wordmark.png);
  write('icon.png', emblem(128));
  write('icon/icon_32.png', emblem(32));
  write('icon/icon_64.png', emblem(64));
  console.log(`  ok ${v}: emblem, wordmark ${1024}x${wordmark.height}, icons`);
}
console.log(`WORDMARK_H for the mods: ${wordmark.height}`);
