'use strict';
/**
 * Modpack-Icons als Blockbench-Modelle (Format "free"), ein Modell je Icon-Schluessel.
 *
 *   node tools/pack-icons.cjs            Modelle erzeugen und rendern
 *   node tools/pack-icons.cjs --render   nur die vorhandenen Modelle rendern (nach Aenderungen in Blockbench)
 *
 * Modelle: tools/pack-icons/<key>.bbmodel. Die Bilder des Launchers (src/assets/pack-icons/<key>.png,
 * 256x256, transparent, Motiv mittig) sind Renderings dieser Modelle: orthografisch, flaches Licht (die Schattierung steckt
 * in der Textur), Ansicht "iso" fuer die Bloecke, sonst "front".
 * Zum Rendern dient bb-render aus dem Blockbench-MCP (blockbench-mcp); anderer Ort: Umgebungsvariable BB_RENDER.
 * Achtung: ein Lauf ohne --render ueberschreibt Aenderungen, die in Blockbench gemacht wurden.
 */
const fs = require('fs');
const path = require('path');
const crypto = require('crypto');
const os = require('os');
const { execFileSync } = require('child_process');
const { PNG } = require('pngjs');

const OUT = path.join(__dirname, 'pack-icons');
const PNG_OUT = path.join(__dirname, '..', 'src', 'assets', 'pack-icons');
const RENDERER = process.env.BB_RENDER || path.join(process.env.LOCALAPPDATA || os.homedir(), 'blockbench-mcp-headless', 'render', 'cli.mjs');
const ISO = ['grass', 'tnt', 'creeper', 'package'];
const SIZE = 256;
/** Laengere Seite des sichtbaren Motivs in Bildpunkten (optisch angeglichen) */
const FILL = { deu: 216, grass: 240, diamond: 204, sword: 232, pickaxe: 232, tnt: 240, creeper: 240, ender: 232, package: 240 };
const FACES = ['north', 'east', 'south', 'west', 'up', 'down'];

/* Gruentoene der DeuClient-Oberflaeche: Modpack-Icons bleiben immer gruen */
const GREEN = { 50: '#f0fff6', 100: '#d4ffe4', 200: '#9fffc0', 300: '#6bff9e', 400: '#2eff7a', 500: '#1fd35f', 600: '#17a84a', 700: '#0f7a35', 800: '#0a5526', 900: '#06371a' };

const rgb = (hex) => [1, 3, 5].map((i) => parseInt(hex.slice(i, i + 2), 16));
const hex = (c) => '#' + c.map((v) => Math.max(0, Math.min(255, Math.round(v))).toString(16).padStart(2, '0')).join('');
const shade = (color, f) => hex(rgb(color).map((v) => v * f));
const uuid = (seed) => {
  const h = crypto.createHash('sha1').update(seed).digest('hex');
  return `${h.slice(0, 8)}-${h.slice(8, 12)}-4${h.slice(13, 16)}-8${h.slice(17, 20)}-${h.slice(20, 32)}`;
};

/* ------------------------------------------------------------ Modell */
class Model {
  constructor(key, rotation = [0, 0, 0]) {
    this.key = key;
    this.rotation = rotation;
    this.elements = [];
    this.pixels = new Map(); // "x,y" -> hex
    this.x = 0;
    this.y = 0;
    this.row = 0;
    this.swatches = new Map();
  }

  /** Platz im Atlas (Zeilen-Packer, 1 Pixel Abstand) */
  alloc(w, h) {
    if (this.x + w > 128) {
      this.x = 0;
      this.y += this.row + 1;
      this.row = 0;
    }
    const at = [this.x, this.y];
    this.x += w + 1;
    this.row = Math.max(this.row, h);
    return at;
  }

  /** Einfarbiges Feld, Rueckgabe: Bildpunkt in dessen Mitte */
  swatch(color) {
    if (!this.swatches.has(color)) {
      const [x, y] = this.alloc(3, 3);
      for (let i = 0; i < 3; i++) for (let j = 0; j < 3; j++) this.pixels.set(`${x + i},${y + j}`, color);
      this.swatches.set(color, [x + 1, y + 1]);
    }
    return this.swatches.get(color);
  }

  element(name, data) {
    const id = uuid(`${this.key}/${this.elements.length}/${name}`);
    this.elements.push({ uuid: id, name, color: 0, locked: false, ...data });
  }

  /**
   * Wuerfel. paint(face, x, y, w, h) liefert die Farbe eines Texturpunkts (x/y von links oben, von aussen gesehen),
   * density = Texturpunkte je Einheit.
   */
  cube(name, from, to, paint, density = 1) {
    const [dx, dy, dz] = to.map((v, i) => v - from[i]);
    const size = { north: [dx, dy], south: [dx, dy], east: [dz, dy], west: [dz, dy], up: [dx, dz], down: [dx, dz] };
    const faces = {};
    for (const face of FACES) {
      const w = Math.max(1, Math.round(size[face][0] * density));
      const h = Math.max(1, Math.round(size[face][1] * density));
      const [ax, ay] = this.alloc(w, h);
      for (let x = 0; x < w; x++) for (let y = 0; y < h; y++) this.pixels.set(`${ax + x},${ay + y}`, paint(face, x, y, w, h));
      faces[face] = { uv: [ax, ay, ax + w, ay + h], texture: 0 };
    }
    this.element(name, { type: 'cube', from, to, origin: [0, 0, 0], box_uv: false, rescale: false, autouv: 0, faces });
  }

  /** Einfarbiger Wuerfel mit eigener Farbe je Seitenrichtung */
  solid(name, from, to, color, light) {
    const faces = {};
    for (const face of FACES) {
      const [x, y] = this.swatch(shade(color, light[face] ?? 1));
      faces[face] = { uv: [x, y, x + 0.5, y + 0.5], texture: 0 };
    }
    this.element(name, { type: 'cube', from, to, origin: [0, 0, 0], box_uv: false, rescale: false, autouv: 0, faces });
  }

  /** Facetten-Netz: faces = [{ points: [[x,y,z], ...3 oder 4], color }], Punkte gegen den Uhrzeigersinn von aussen */
  mesh(name, faces) {
    const vertices = {};
    const keys = new Map();
    const key = (p) => {
      const k = p.map((v) => v.toFixed(3)).join(',');
      if (!keys.has(k)) {
        keys.set(k, `v${keys.size}`);
        vertices[keys.get(k)] = p.map((v) => Math.round(v * 1000) / 1000);
      }
      return keys.get(k);
    };
    const out = {};
    faces.forEach((f, i) => {
      const [x, y] = this.swatch(f.color);
      const ids = f.points.map(key);
      out[`f${i}`] = { uv: Object.fromEntries(ids.map((id) => [id, [x, y]])), vertices: ids, texture: 0 };
    });
    this.element(name, { type: 'mesh', origin: [0, 0, 0], rotation: [0, 0, 0], vertices, faces: out });
  }

  save() {
    const height = Math.max(16, 2 ** Math.ceil(Math.log2(this.y + this.row + 1)));
    const png = new PNG({ width: 128, height });
    png.data.fill(0);
    for (const [at, color] of this.pixels) {
      const [x, y] = at.split(',').map(Number);
      png.data.set([...rgb(color), 255], (y * 128 + x) * 4);
    }
    const root = uuid(`${this.key}/root`);
    const model = {
      meta: { format_version: '5.0', model_format: 'free', box_uv: false },
      name: this.key,
      resolution: { width: 128, height },
      elements: this.elements,
      groups: [{ uuid: root, name: this.key, origin: [0, 0, 0], rotation: this.rotation, color: 0, export: true, visibility: true }],
      outliner: [{ uuid: root, isOpen: false, children: this.elements.map((e) => e.uuid) }],
      textures: [{
        uuid: uuid(`${this.key}/texture`), name: `${this.key}.png`, id: '0', width: 128, height, uv_width: 128, uv_height: height,
        render_mode: 'default', visible: true, internal: true,
        source: 'data:image/png;base64,' + PNG.sync.write(png).toString('base64'),
      }],
    };
    fs.writeFileSync(path.join(OUT, `${this.key}.bbmodel`), JSON.stringify(model));
    console.log(`${this.key}: ${this.elements.length} Teile`);
  }
}

/* ------------------------------------------------------------ Bloecke (Ansicht iso) */
/** Helligkeit je Seite: oben hell, Vorderseite mittel, die anderen Seiten dunkel */
const BLOCK_LIGHT = { up: 1, north: 0.86, south: 0.86, east: 0.62, west: 0.62, down: 0.45 };

/* Alle Motive bleiben bewusst schlicht: wenige Flaechen, flache Farben, kein Rauschen */

function grass() {
  const m = new Model('grass');
  const drip = [2, 3, 2, 2, 2, 3, 2, 2];
  m.cube('block', [-8, -8, -8], [8, 8, 8], (face, x, y) => {
    const l = BLOCK_LIGHT[face];
    if (face === 'up') return shade(GREEN[400], l);
    return shade(face !== 'down' && y < drip[x] ? GREEN[500] : '#8a5a2b', l);
  }, 0.5);
  m.save();
}

function creeper() {
  const m = new Model('creeper');
  const faceRows = ['........', '........', '.##..##.', '.##..##.', '...##...', '..####..', '..####..', '..#..#..'];
  m.cube('head', [-8, -8, -8], [8, 8, 8], (face, x, y) => {
    if (face === 'north' && faceRows[y][x] === '#') return '#07100a';
    return shade(GREEN[400], BLOCK_LIGHT[face]);
  }, 0.5);
  m.save();
}

function tnt() {
  const m = new Model('tnt');
  const letters = ['###.#..#.###', '.#..##.#..#.', '.#..#.##..#.', '.#..#..#..#.', '.#..#..#..#.'];
  m.cube('block', [-8, -8, -8], [8, 7, 8], (face, x, y) => {
    const l = BLOCK_LIGHT[face];
    if (face === 'up' || face === 'down') return shade('#e8483f', l);
    if (y >= 4 && y <= 10) {
      const ink = y >= 5 && y <= 9 && x >= 2 && x < 14 && letters[y - 5][x - 2] === '#';
      return shade(ink ? '#17171a' : '#f4f4f5', l);
    }
    return shade('#d83a34', l);
  });
  m.solid('fuse', [-1.2, 7, -1.2], [1.2, 11.5, 1.2], '#9a9aa2', { up: 1.1, north: 0.9, east: 0.65, west: 0.65, south: 0.9, down: 0.5 });
  m.save();
}

function parcel() {
  const m = new Model('package');
  const tape = (face, x, w) => x >= w / 2 - 2 && x < w / 2 + 2 && ['up', 'north', 'south', 'down'].includes(face);
  m.cube('box', [-7, -8, -7], [7, 3, 7], (face, x, y, w) => shade(tape(face, x, w) ? GREEN[100] : GREEN[500], BLOCK_LIGHT[face]));
  m.cube('lid', [-8, 3, -8], [8, 7, 8], (face, x, y, w) => shade(tape(face, x, w) ? GREEN[50] : GREEN[400], BLOCK_LIGHT[face]));
  m.save();
}

/* ------------------------------------------------------------ flache Motive (Ansicht front, +X ist links) */
const sub = (a, b) => a.map((v, i) => v - b[i]);
const cross = (a, b) => [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]];
const dot = (a, b) => a[0] * b[0] + a[1] * b[1] + a[2] * b[2];

/** Netzflaeche, deren Vorderseite in Richtung out zeigt */
function side(points, color, out) {
  const n = cross(sub(points[1], points[0]), sub(points[2], points[0]));
  return { points: dot(n, out) < 0 ? [...points].reverse() : points, color };
}

/** Flaches Vieleck (3 oder 4 Ecken als [x, y]) in der Tiefe z, von vorn sichtbar */
const flat = (points, color, z = 0) => side(points.map(([x, y]) => [x, y, z]), color, [0, 0, -1]);

/** Das DeuClient-Emblem als Smaragd aus vier Flaechen */
function deu() {
  const m = new Model('deu');
  const o = [0, 0], top = [0, 10], left = [8, 0], bottom = [0, -10], right = [-8, 0];
  m.mesh('gem', [
    flat([top, left, o], GREEN[200]), flat([top, o, right], GREEN[400]),
    flat([o, left, bottom], GREEN[500]), flat([right, o, bottom], GREEN[700]),
  ]);
  m.save();
}

function diamond() {
  const m = new Model('diamond');
  const a = [5, 6.5], b = [-5, 6.5], l = [10, 1.5], il = [3.5, 1.5], ir = [-3.5, 1.5], r = [-10, 1.5], tip = [0, -9];
  m.mesh('gem', [
    flat([a, l, il], '#8fe6f4'), flat([a, il, ir, b], '#d2f8ff'), flat([b, ir, r], '#62d3e8'),
    flat([l, il, tip], '#45c8de'), flat([il, ir, tip], '#62d3e8'), flat([ir, r, tip], '#26a8c2'),
  ]);
  m.save();
}

/** Enderauge: drei Kreise und ein Glanzpunkt */
function ender() {
  const m = new Model('ender');
  const disc = (name, cx, cy, r, color, z) => {
    const at = (i) => [cx + Math.cos((i / 32) * Math.PI * 2) * r, cy + Math.sin((i / 32) * Math.PI * 2) * r];
    m.mesh(name, Array.from({ length: 32 }, (_, i) => flat([[cx, cy], at(i), at(i + 1)], color, z)));
  };
  disc('eye', 0, 0, 10, GREEN[500], 0);
  disc('iris', 0, 0, 5.4, '#06180c', -0.3);
  disc('pupil', 0, 0, 2.4, GREEN[200], -0.6);
  disc('glint', 1.5, 1.5, 0.9, '#ffffff', -0.9);
  m.save();
}

/* ------------------------------------------------------------ Werkzeuge (aufrecht gebaut, um 45 Grad gekippt) */
const TOOL_LIGHT = { north: 1, south: 0.8, east: 0.62, west: 0.78, up: 1.15, down: 0.55 };
const WOOD = '#9a6a3a';

function sword() {
  const m = new Model('sword', [0, 0, 45]);
  m.mesh('blade', [
    flat([[2.8, -3], [2.8, 10.5], [0, 15.5], [0, -3]], '#f1f5f9'),
    flat([[0, -3], [0, 15.5], [-2.8, 10.5], [-2.8, -3]], '#c3cfdd'),
  ]);
  m.solid('guard', [-6.5, -5.6, -1.6], [6.5, -2.8, 1.6], GREEN[400], TOOL_LIGHT);
  m.solid('grip', [-1.3, -11.5, -1.2], [1.3, -5.6, 1.2], WOOD, TOOL_LIGHT);
  m.solid('pommel', [-2.2, -14.5, -1.6], [2.2, -11.5, 1.6], GREEN[400], TOOL_LIGHT);
  m.save();
}

function pickaxe() {
  const m = new Model('pickaxe', [0, 0, 45]);
  m.solid('handle', [-1.4, -14.5, -1.3], [1.4, 11, 1.3], WOOD, TOOL_LIGHT);
  // Kopf: ein gebogener Balken mit spitzen Enden in zwei Farben
  const STEPS = 12;
  const at = (i) => {
    const t = (i / STEPS) * 2 - 1;
    const top = 12.6 - 8.4 * t * t;
    const thick = 5.2 * (1 - Math.abs(t) ** 1.7);
    return { x: t * 13.5, top, mid: top - thick * 0.4, bottom: top - thick };
  };
  const faces = [];
  for (let i = 0; i < STEPS; i++) {
    const p = at(i), q = at(i + 1);
    for (const [hi, lo, color] of [['top', 'mid', '#a6ecf8'], ['mid', 'bottom', '#3cc3dc']]) {
      const points = [[p.x, p[hi]], [q.x, q[hi]], [q.x, q[lo]], [p.x, p[lo]]].filter((v, k, list) => list.findIndex((w) => w.join() === v.join()) === k);
      faces.push(flat(points, color, -1.7));
    }
  }
  m.mesh('head', faces);
  m.save();
}

/** Schneidet das Motiv auf seine sichtbare Flaeche zu und setzt es genau in die Mitte (Flaechenmittel beim Verkleinern) */
function centre(source, fill) {
  let left = source.width, top = source.height, right = 0, bottom = 0;
  for (let y = 0; y < source.height; y++) {
    for (let x = 0; x < source.width; x++) {
      if (source.data[(y * source.width + x) * 4 + 3] < 8) continue;
      left = Math.min(left, x);
      top = Math.min(top, y);
      right = Math.max(right, x + 1);
      bottom = Math.max(bottom, y + 1);
    }
  }
  const scale = fill / Math.max(right - left, bottom - top);
  const offX = (SIZE - (right - left) * scale) / 2, offY = (SIZE - (bottom - top) * scale) / 2;
  const out = new PNG({ width: SIZE, height: SIZE });
  out.data.fill(0);
  for (let y = 0; y < SIZE; y++) {
    for (let x = 0; x < SIZE; x++) {
      // Quellbereich dieses Zielpunkts
      const x0 = left + (x - offX) / scale, x1 = x0 + 1 / scale;
      const y0 = top + (y - offY) / scale, y1 = y0 + 1 / scale;
      const sum = [0, 0, 0];
      let alpha = 0;
      for (let v = Math.max(top, Math.floor(y0)); v < Math.min(bottom, Math.ceil(y1)); v++) {
        for (let u = Math.max(left, Math.floor(x0)); u < Math.min(right, Math.ceil(x1)); u++) {
          const area = (Math.min(u + 1, x1) - Math.max(u, x0)) * (Math.min(v + 1, y1) - Math.max(v, y0));
          const at = (v * source.width + u) * 4;
          const a = (source.data[at + 3] / 255) * area;
          for (let c = 0; c < 3; c++) sum[c] += source.data[at + c] * a;
          alpha += a;
        }
      }
      if (alpha <= 0) continue;
      const at = (y * SIZE + x) * 4;
      for (let c = 0; c < 3; c++) out.data[at + c] = Math.round(sum[c] / alpha);
      out.data[at + 3] = Math.min(255, Math.round(alpha * scale * scale * 255));
    }
  }
  return out;
}

/** Flaches Licht liefert Farbe / PI, die lineare Belichtung mit PI stellt die Texturfarben genau wieder her */
function render(key) {
  const large = path.join(os.tmpdir(), `deu-pack-icon-${key}.png`);
  execFileSync(process.execPath, [
    RENDERER, path.join(OUT, `${key}.bbmodel`), '-o', large,
    '--width', '512', '--height', '512', '--transparent', '--ortho', '--view', ISO.includes(key) ? 'iso' : 'front', '--padding', '1.06',
    '--lighting', 'flat', '--tone-mapping', 'linear', '--exposure', String(Math.PI),
    '--texture-filter', 'nearest', '--no-shadows', '--ground', 'none', '--quiet',
  ], { stdio: 'inherit' });
  fs.writeFileSync(path.join(PNG_OUT, `${key}.png`), PNG.sync.write(centre(PNG.sync.read(fs.readFileSync(large)), FILL[key])));
  fs.rmSync(large);
}

const ICONS = { deu, grass, diamond, sword, pickaxe, tnt, creeper, ender, package: parcel };
fs.mkdirSync(OUT, { recursive: true });
fs.mkdirSync(PNG_OUT, { recursive: true });
if (!process.argv.includes('--render')) for (const build of Object.values(ICONS)) build();
if (!fs.existsSync(RENDERER)) {
  console.error(`Renderer fehlt: ${RENDERER}`);
  process.exit(1);
}
for (const key of Object.keys(ICONS)) render(key);
console.log(`${Object.keys(ICONS).length} Bilder in ${PNG_OUT}`);
