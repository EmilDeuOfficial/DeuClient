'use strict';
/**
 * Rezeptbuch im DeuClient-Stil: ersetzt die Minecraft-Grafiken (dunkel, flach, gruen).
 *
 *   node tools/generate-recipe-book.cjs
 *
 * Alle Grafiken sind vierfach aufgeloest (glatte runde Ecken).
 * Alle Gruentoene liegen im Bereich der Themefarbe: die Mod dreht sie beim Laden auf das gewaehlte Theme.
 */
const fs = require('fs');
const path = require('path');
const { PNG } = require('pngjs');

const GUI = path.resolve(__dirname, '..', 'mod', 'mc26', 'src', 'main', 'resources', 'assets', 'minecraft', 'textures', 'gui');

const C = {
  panel: '#121418', deep: '#0c0d10', field: '#1b1e24', hover: '#262a31', line: '#2e333b', soft: '#3a3f47',
  text: '#e8ecef', grey: '#8b909a', dim: '#5c6270',
  accent: '#2eff7a', mid: '#27d86a', edge: '#1f7a40', tint: '#173d24', glow: '#1c5a2c',
  red: '#e05563', redEdge: '#7a2a35', redTint: '#34181d',
  wood: '#b0814a', woodDark: '#6f4c29', woodLight: '#d2a468', stone: '#9aa0a8', stoneDark: '#555b64', stoneLight: '#c3c8ce',
};

/** Vergroesserung: runde Ecken werden fein und mit weicher Kante gezeichnet, das Spiel zeigt die Grafik in normaler Groesse */
const S = 4;
/** Eckradien in Punkten fuer die Groessen 1 bis 3, passend zum Dark Mode der Mod */
const RADIUS = [0, 2, 3.5, 4.5];

class Image {
  constructor(w, h) {
    this.png = new PNG({ width: w * S, height: h * S });
    this.png.data.fill(0);
  }

  /** einen Punkt des vergroesserten Bildes mit der Deckung 0..1 uebermalen */
  blend(i, j, color, cover) {
    if (cover <= 0 || i < 0 || j < 0 || i >= this.png.width || j >= this.png.height) return;
    const n = parseInt(color.slice(1), 16), rgb = [(n >> 16) & 255, (n >> 8) & 255, n & 255];
    const at = (j * this.png.width + i) * 4, d = this.png.data;
    const a = Math.min(1, cover), below = (d[at + 3] / 255) * (1 - a), alpha = a + below;
    for (let c = 0; c < 3; c++) d[at + c] = Math.round((rgb[c] * a + d[at + c] * below) / alpha);
    d[at + 3] = Math.round(alpha * 255);
  }

  set(x, y, color) {
    this.rect(x, y, 1, 1, color);
  }

  rect(x, y, w, h, color) {
    for (let j = y * S; j < (y + h) * S; j++) for (let i = x * S; i < (x + w) * S; i++) this.blend(i, j, color, 1);
  }

  /** Rechteck mit runden Ecken; r = Radius in Punkten oder [oben links, oben rechts, unten rechts, unten links] */
  round(x, y, w, h, r, color) {
    const radii = Array.isArray(r) ? r : [r, r, r, r];
    for (let j = y * S; j < (y + h) * S; j++) {
      for (let i = x * S; i < (x + w) * S; i++) {
        const dx = (i + 0.5) / S - (x + w / 2), dy = (j + 0.5) / S - (y + h / 2);
        const rad = radii[dx < 0 ? (dy < 0 ? 0 : 3) : dy < 0 ? 1 : 2];
        const qx = Math.abs(dx) - w / 2 + rad, qy = Math.abs(dy) - h / 2 + rad;
        const dist = Math.hypot(Math.max(qx, 0), Math.max(qy, 0)) + Math.min(Math.max(qx, qy), 0) - rad;
        this.blend(i, j, color, 0.5 - dist * S);
      }
    }
  }

  /** abgerundete Flaeche mit 1 Punkt breitem Rand; r = Groesse 1..3 oder eigene Radien */
  box(x, y, w, h, r, fill, border) {
    const radii = Array.isArray(r) ? r : Array(4).fill(RADIUS[r] ?? r);
    this.round(x, y, w, h, radii, border);
    this.round(x + 1, y + 1, w - 2, h - 2, radii.map((v) => Math.max(0, v - 1)), fill);
  }

  /** Zeichen-Bild: jedes Zeichen ein Punkt, Farben aus palette */
  art(x, y, rows, palette) {
    rows.forEach((row, j) => {
      for (let i = 0; i < row.length; i++) if (palette[row[i]]) this.set(x + i, y + j, palette[row[i]]);
    });
  }

  save(name) {
    const file = path.join(GUI, `${name}.png`);
    fs.mkdirSync(path.dirname(file), { recursive: true });
    fs.writeFileSync(file, PNG.sync.write(this.png));
  }
}

const sprite = (name, w, h, draw) => {
  const img = new Image(w, h);
  draw(img);
  img.save(`sprites/recipe_book/${name}`);
};

/* ---------------- Fenster (147 x 166 ab Punkt 1,1 der 256er-Textur) ---------------- */
{
  const img = new Image(256, 256);
  img.box(1, 1, 147, 166, [7, 7, 7, 7], C.panel, C.edge);
  // Lupe vor dem Suchfeld (das Feld selbst zeichnet das Textfeld)
  img.art(11, 13, [
    '...###....',
    '..#...#...',
    '.#.....#..',
    '.#.....#..',
    '.#.....#..',
    '..#...#...',
    '...###.#..',
    '........#.',
    '.........#',
  ], { '#': C.accent });
  // Flaeche hinter den Rezepten
  img.box(9, 29, 131, 107, 2, C.deep, C.line);
  img.save('recipe_book');
}

/* ---------------- Knopf neben dem Inventar ---------------- */
for (const [name, hover] of [['button', false], ['button_highlighted', true]]) {
  sprite(name, 20, 18, (img) => {
    img.box(0, 0, 20, 18, 3, hover ? C.hover : C.field, hover ? C.accent : C.line);
    // Buch mit Ruecken, Funkeln auf dem Deckel und Seiten unten
    img.art(4, 4, [
      '..########..',
      '.#ssgggggg#.',
      '.#ssgggwgg#.',
      '.#ssggwwwg#.',
      '.#ssgggwgg#.',
      '.#ssgggggg#.',
      '.#ss#######.',
      '.#sstttttt#.',
      '..########..',
    ], { '#': C.deep, s: C.edge, g: hover ? C.accent : C.mid, w: C.text, t: C.text });
  });
}

/* ---------------- Rezept-Felder ---------------- */
for (const [name, fill, border, many] of [
  ['slot_craftable', C.field, C.edge, false],
  ['slot_many_craftable', C.field, C.edge, true],
  ['slot_uncraftable', C.redTint, C.redEdge, false],
  ['slot_many_uncraftable', C.redTint, C.redEdge, true],
]) {
  sprite(name, 25, 25, (img) => {
    if (many) img.box(2, 2, 23, 23, 3, fill, border); // zweites Blatt dahinter
    img.box(0, 0, many ? 23 : 24, many ? 23 : 24, 3, fill, border);
  });
}

/* ---------------- Filter "nur herstellbare" ---------------- */
const CHECK = ['.......#', '......##', '#....##.', '##..##..', '.####...', '..##....'];
const CROSS = ['##...##', '.##.##.', '..###..', '..###..', '.##.##.', '##...##'];
const TABLE = ['llllllllll', 'ldllddlldl', 'llllllllll', 'dddddddddd', 'dbbbbbbbbd', 'dbddbbddbd', 'dbddbbddbd', 'dbbbbbbbbd', 'dbbbbbbbbd', 'dddddddddd'];
const FURNACE = ['llllllllll', 'lbbbbbbbbl', 'lbkkkkkkbl', 'lbbbbbbbbl', 'dddddddddd', 'dbkkkkkkbd', 'dbkkffkkbd', 'dbkffffkbd', 'dbbbbbbbbd', 'dddddddddd'];
for (const [prefix, icon, palette] of [
  ['filter', TABLE, { l: C.woodLight, d: C.woodDark, b: C.wood }],
  ['furnace_filter', FURNACE, { l: C.stoneLight, d: C.stoneDark, b: C.stone, k: C.deep, f: '#ff9a2e' }],
]) {
  for (const [state, on] of [['enabled', true], ['disabled', false]]) {
    for (const [suffix, hover] of [['', false], ['_highlighted', true]]) {
      sprite(`${prefix}_${state}${suffix}`, 26, 16, (img) => {
        img.box(0, 0, 26, 16, 3, on ? C.tint : hover ? C.hover : C.field, hover ? C.accent : on ? C.edge : C.line);
        img.art(3, 5, on ? CHECK : CROSS, { '#': on ? C.accent : C.red });
        img.art(13, 3, icon, palette);
      });
    }
  }
}

/* ---------------- Auswahl bei mehreren Rezepten ---------------- */
for (const furnace of [false, true]) {
  for (const [suffix, border, fill] of [
    ['', C.line, C.field], ['_highlighted', C.accent, C.hover],
    ['_disabled', C.redEdge, C.redTint], ['_disabled_highlighted', C.red, C.redTint],
  ]) {
    sprite(`${furnace ? 'furnace' : 'crafting'}_overlay${suffix}`, 24, 24, (img) => {
      img.box(0, 0, 24, 24, 3, fill, border);
      if (furnace) {
        img.rect(7, 7, 10, 10, C.soft);
        img.rect(8, 8, 8, 8, fill);
      } else {
        for (const p of [8, 15]) {
          img.rect(p, 3, 1, 18, C.soft);
          img.rect(3, p, 18, 1, C.soft);
        }
      }
    });
  }
}
// Radius hoechstens so gross wie der feste Rand der gedehnten Grafik (4)
sprite('overlay_recipe', 32, 32, (img) => img.box(0, 0, 32, 32, [4, 4, 4, 4], C.panel, C.edge));
fs.writeFileSync(path.join(GUI, 'sprites', 'recipe_book', 'overlay_recipe.png.mcmeta'),
  JSON.stringify({ gui: { scaling: { type: 'nine_slice', width: 32, height: 32, border: 4 } } }, null, 2) + '\n');

/* ---------------- Blaettern ---------------- */
for (const [name, mirror] of [['page_forward', false], ['page_backward', true]]) {
  for (const [suffix, color] of [['', C.grey], ['_highlighted', C.accent]]) {
    sprite(`${name}${suffix}`, 12, 17, (img) => {
      for (let j = 0; j < 13; j++) {
        const reach = 6 - Math.abs(j - 6);
        for (let i = 0; i < 4; i++) img.set(mirror ? 9 - reach - i : 2 + reach + i, 2 + j, color);
      }
    });
  }
}

/* ---------------- Reiter links am Fenster ---------------- */
sprite('tab', 35, 27, (img) => img.box(0, 0, 33, 27, [6, 2, 2, 6], C.deep, C.line));
sprite('tab_selected', 35, 27, (img) => {
  img.box(0, 0, 38, 27, [6, 0, 0, 6], C.panel, C.edge); // rechts offen: geht in das Fenster ueber
  img.rect(1, 5, 2, 17, C.accent);
});

console.log('Rezeptbuch-Grafiken geschrieben:', fs.readdirSync(path.join(GUI, 'sprites', 'recipe_book')).length, 'Sprites + recipe_book.png');
