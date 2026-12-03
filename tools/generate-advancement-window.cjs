'use strict';
/**
 * Fenster und Hinweiskaesten der Fortschritte im DeuClient-Stil, vierfach aufgeloest mit glatten runden Ecken.
 *
 *   node tools/generate-advancement-window.cjs
 *
 * Der gruene Rand liegt im Bereich der Themefarbe: die Mod dreht ihn beim Laden auf das gewaehlte Theme.
 */
const fs = require('fs');
const path = require('path');
const { PNG } = require('pngjs');

const FILE = path.resolve(__dirname, '..', 'mod', 'mc26', 'src', 'main', 'resources', 'assets', 'minecraft', 'textures', 'gui', 'advancements', 'window.png');
const S = 4;
const EDGE = [0x2e, 0xbe, 0x68], FRAME = [0x10, 0x17, 0x12], RIM = [0x06, 0x0a, 0x07], BLACK = [0, 0, 0];
/** Schatten am inneren Rand: Deckung je Punkt Abstand */
const SHADOW = [140, 109, 78, 52, 31, 15, 0];

const png = new PNG({ width: 256 * S, height: 256 * S });
png.data.fill(0);

/** Abstand zur Kante eines Rechtecks mit runden Ecken (negativ innen), in Punkten */
function distance(u, v, x, y, w, h, r) {
  const qx = Math.abs(u - (x + w / 2)) - w / 2 + r, qy = Math.abs(v - (y + h / 2)) - h / 2 + r;
  return Math.hypot(Math.max(qx, 0), Math.max(qy, 0)) + Math.min(Math.max(qx, qy), 0) - r;
}

const cover = (d) => Math.max(0, Math.min(1, 0.5 - d * S));

/** zwei Farben mit Deckung [r, g, b, a] mischen */
function mix(a, b, t) {
  const wa = a[3] * (1 - t), wb = b[3] * t, alpha = wa + wb;
  if (alpha <= 0) return [0, 0, 0, 0];
  return [0, 1, 2].map((c) => (a[c] * wa + b[c] * wb) / alpha).concat(alpha);
}

function shadow(depth) {
  const k = Math.max(0, Math.min(SHADOW.length - 1.001, depth));
  const i = Math.floor(k);
  return SHADOW[i] + (SHADOW[i + 1] - SHADOW[i]) * (k - i);
}

for (let j = 0; j < 140 * S; j++) {
  for (let i = 0; i < 252 * S; i++) {
    const u = (i + 0.5) / S, v = (j + 0.5) / S;
    const outer = distance(u, v, 0, 0, 252, 140, 7);
    const rim = distance(u, v, 8, 17, 236, 115, 4);
    const hole = distance(u, v, 9, 18, 234, 113, 3);
    let color = mix([...EDGE, 255], [...FRAME, 255], cover(outer + 1));
    color = mix(color, [...RIM, 255], cover(rim));
    color = mix(color, [...BLACK, shadow(-hole)], cover(hole));
    color[3] *= cover(outer);
    png.data.set(color.map(Math.round), (j * 256 * S + i) * 4);
  }
}

fs.writeFileSync(FILE, PNG.sync.write(png));

/* Hinweiskaesten beim Ueberfahren: 200 x 26, sichtbar sind die Zeilen 3 bis 22; der feste Rand der gedehnten Grafik ist 10 */
const BOXES = {
  title_box: [[0x03, 0x06, 0x04], [0x0a, 0x10, 0x0c], [0x06, 0x0a, 0x07]],
  box_obtained: [[0x1b, 0x4d, 0x2b]],
  box_unobtained: [[0x26, 0x2a, 0x31]],
};
for (const [name, [outline, ring = outline, fill = ring]] of Object.entries(BOXES)) {
  const box = new PNG({ width: 200 * S, height: 26 * S });
  for (let j = 0; j < 26 * S; j++) {
    for (let i = 0; i < 200 * S; i++) {
      const d = distance((i + 0.5) / S, (j + 0.5) / S, 0, 3, 200, 20, 5);
      let color = mix([...outline, 255], [...ring, 255], cover(d + 1));
      color = mix(color, [...fill, 255], cover(d + 2));
      color[3] *= cover(d);
      box.data.set(color.map(Math.round), (j * 200 * S + i) * 4);
    }
  }
  fs.writeFileSync(path.join(path.dirname(FILE), '..', 'sprites', 'advancements', `${name}.png`), PNG.sync.write(box));
}
console.log('Fortschritte-Fenster und Hinweiskaesten geschrieben');
