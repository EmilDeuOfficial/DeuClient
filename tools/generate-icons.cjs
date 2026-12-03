/**
 * Rendert das DeuClient-Logo (SVG) in alle benötigten Formate:
 *  - build/icon.png + build/icon.ico   → Fenster-, Taskleisten- und EXE-Icon
 *  - src/assets/emblem.png             → Logo in der Launcher-Oberfläche
 */
const fs = require('node:fs');
const path = require('node:path');
const { Resvg } = require('@resvg/resvg-js');
const { PNG } = require('pngjs');
const pngToIco = require('png-to-ico').default ?? require('png-to-ico');

const root = path.resolve(__dirname, '..');

/** Skaliert das Pixel-Emblem (img/emblem-tile.png): hoch = scharf (nearest), runter = gemittelt */
function scaleEmblem(size) {
  const src = PNG.sync.read(fs.readFileSync(path.join(root, 'img', 'emblem-tile.png')));
  const out = new PNG({ width: size, height: size });
  const k = src.width / size;
  for (let y = 0; y < size; y++) {
    for (let x = 0; x < size; x++) {
      const o = (y * size + x) * 4;
      if (k <= 1) {
        const i = (Math.min(src.height - 1, Math.floor(y * k)) * src.width + Math.min(src.width - 1, Math.floor(x * k))) * 4;
        for (let c = 0; c < 4; c++) out.data[o + c] = src.data[i + c];
      } else {
        const x0 = Math.floor(x * k), x1 = Math.max(x0 + 1, Math.floor((x + 1) * k)), y0 = Math.floor(y * k), y1 = Math.max(y0 + 1, Math.floor((y + 1) * k));
        let r = 0, g = 0, b = 0, a = 0, n = 0;
        for (let yy = y0; yy < y1; yy++) for (let xx = x0; xx < x1; xx++) {
          const i = (yy * src.width + xx) * 4;
          const al = src.data[i + 3];
          r += src.data[i] * al; g += src.data[i + 1] * al; b += src.data[i + 2] * al; a += al; n++;
        }
        out.data[o] = a ? r / a : 0; out.data[o + 1] = a ? g / a : 0; out.data[o + 2] = a ? b / a : 0; out.data[o + 3] = a / n;
      }
    }
  }
  return PNG.sync.write(out);
}

function render(svgFile, width) {
  const svg = fs.readFileSync(path.join(root, 'img', svgFile), 'utf8');
  const resvg = new Resvg(svg, {
    fitTo: { mode: 'width', value: width },
    font: { loadSystemFonts: true, defaultFontFamily: 'Segoe UI' },
  });
  return resvg.render().asPng();
}

/** Schreibt ein 24-Bit-BMP (Format, das der NSIS-Installer für Seiten-/Kopfbilder verlangt) */
function renderBmp(svgFile, width) {
  const svg = fs.readFileSync(path.join(root, 'img', svgFile), 'utf8');
  const img = new Resvg(svg, { fitTo: { mode: 'width', value: width }, font: { loadSystemFonts: true, defaultFontFamily: 'Segoe UI' } }).render();
  const { width: w, height: h, pixels } = img;
  const rowSize = Math.ceil((w * 3) / 4) * 4;
  const buf = Buffer.alloc(54 + rowSize * h);
  buf.write('BM', 0);
  buf.writeUInt32LE(buf.length, 2);
  buf.writeUInt32LE(54, 10);
  buf.writeUInt32LE(40, 14);
  buf.writeInt32LE(w, 18);
  buf.writeInt32LE(h, 22);
  buf.writeUInt16LE(1, 26);
  buf.writeUInt16LE(24, 28);
  buf.writeUInt32LE(rowSize * h, 34);
  for (let y = 0; y < h; y++) {
    for (let x = 0; x < w; x++) {
      const i = (y * w + x) * 4;
      const a = pixels[i + 3] / 255;
      const o = 54 + (h - 1 - y) * rowSize + x * 3; // BMP ist von unten nach oben gespeichert
      buf[o] = Math.round(pixels[i + 2] * a); // B
      buf[o + 1] = Math.round(pixels[i + 1] * a); // G
      buf[o + 2] = Math.round(pixels[i] * a); // R
    }
  }
  return buf;
}

function write(file, buf) {
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, buf);
  console.log('  ✓', path.relative(root, file));
}

(async () => {
  console.log('Erzeuge DeuClient-Icons ...');
  const icon256 = scaleEmblem(256);
  write(path.join(root, 'build', 'icon.png'), scaleEmblem(512));
  write(path.join(root, 'public', 'icon.png'), scaleEmblem(256));
  write(path.join(root, 'src', 'assets', 'emblem.png'), icon256);
  // ICO mit mehreren Größen für Explorer/Taskleiste
  const ico = await pngToIco([16, 24, 32, 48, 64, 128, 256].map((s) => scaleEmblem(s)));
  write(path.join(root, 'build', 'icon.ico'), ico);
  // Bilder für den Setup-Installer
  write(path.join(root, 'build', 'installerSidebar.bmp'), renderBmp('installer-sidebar.svg', 164));
  write(path.join(root, 'build', 'installerHeader.bmp'), renderBmp('installer-header.svg', 150));


  console.log('Fertig.');
})().catch((e) => {
  console.error(e);
  process.exit(1);
});
