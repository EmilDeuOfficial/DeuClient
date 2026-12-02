'use strict';
/**
 * Erfahrungsleiste im DeuClient-Stil: ersetzt die beiden Minecraft-Grafiken (182 x 5 Punkte).
 *
 *   node tools/generate-xp-bar.cjs
 *
 * Die Gruentoene liegen im Bereich der Themefarbe: die Mod dreht sie beim Laden auf das gewaehlte Theme.
 */
const fs = require('fs');
const path = require('path');
const { PNG } = require('pngjs');

const OUT = path.resolve(__dirname, '..', 'mod', 'mc26', 'src', 'main', 'resources', 'assets', 'minecraft', 'textures', 'gui', 'sprites', 'hud');
const W = 182;
const H = 5;

/** rows: Farbe je Zeile innerhalb des 1 Punkt breiten Randes; tick: Farbe der Teilstriche alle 10 Punkte */
function bar(name, rows, tick) {
  const png = new PNG({ width: W, height: H });
  png.data.fill(0);
  const set = (x, y, color) => {
    const n = parseInt(color.slice(1), 16);
    png.data.set([(n >> 16) & 255, (n >> 8) & 255, n & 255, 255], (y * W + x) * 4);
  };
  for (let y = 0; y < H; y++) {
    for (let x = 0; x < W; x++) {
      const corner = (x === 0 || x === W - 1) && (y === 0 || y === H - 1);
      if (corner) continue;
      const edge = x === 0 || x === W - 1 || y === 0 || y === H - 1;
      if (edge) set(x, y, '#0c0d10');
      else set(x, y, x % 10 === 1 && x > 1 && x < W - 2 ? tick[y - 1] : rows[y - 1]);
    }
  }
  fs.writeFileSync(path.join(OUT, name + '.png'), PNG.sync.write(png));
  console.log(name);
}

fs.mkdirSync(OUT, { recursive: true });
bar('experience_bar_background', ['#2e333b', '#1b1e24', '#121418'], ['#1b1e24', '#121418', '#0c0d10']);
bar('experience_bar_progress', ['#8affb8', '#2eff7a', '#1f9a4c'], ['#2eff7a', '#27d86a', '#1f7a40']);
