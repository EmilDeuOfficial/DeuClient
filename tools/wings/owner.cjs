/**
 * DeuClient wing style "owner" (nur fuer den Besitzer): schwarze Knochenschwingen mit Klingenfedern, Ketten und
 * roter Glut, dazu die Aura (Kettenring am Boden) und das passende Cape. Regeln fuer die Modelle: tools/wings/SPEC.md.
 *
 *   node tools/wings/owner.cjs      schreibt Modelle, Texturen, Cape und Vorschaubilder nach mod/mc26
 *
 * Danach: node tools/wings/animations.cjs, node tools/shop-assets.cjs
 */
const fs = require('node:fs');
const path = require('node:path');
const crypto = require('node:crypto');
const { PNG } = require('pngjs');

const RES = path.resolve(__dirname, '..', '..', 'mod', 'mc26', 'src', 'main', 'resources', 'assets', 'deucore');
const OUT = (...p) => path.join(RES, ...p);

/* ---------------- Bild-Helfer ---------------- */

const canvas = (w, h) => new PNG({ width: w, height: h });
const clamp = (v) => Math.max(0, Math.min(255, Math.round(v)));
const mix = (a, b, t) => [0, 1, 2].map((i) => a[i] + (b[i] - a[i]) * Math.max(0, Math.min(1, t)));
function put(img, px, py, c, a = 255) {
  const x = Math.round(px);
  const y = Math.round(py);
  if (x < 0 || y < 0 || x >= img.width || y >= img.height) return;
  const i = (img.width * y + x) << 2;
  img.data[i] = clamp(c[0]);
  img.data[i + 1] = clamp(c[1]);
  img.data[i + 2] = clamp(c[2]);
  img.data[i + 3] = clamp(a);
}
function fill(img, x0, y0, w, h, fn) {
  for (let y = 0; y < h; y++)
    for (let x = 0; x < w; x++) {
      const r = fn(x / Math.max(1, w - 1), y / Math.max(1, h - 1), x, y);
      if (r) put(img, x0 + x, y0 + y, r[0], r[1] === undefined ? 255 : r[1]);
    }
}
const noise = (x, y) => (Math.sin(x * 12.9898 + y * 78.233) * 43758.5453) % 1;

const BLACK = [8, 7, 10];
const IRON = [44, 42, 50];
const STEEL = [112, 108, 120];
const BLOOD = [120, 6, 18];
const EMBER = [235, 30, 40];
const HOT = [255, 140, 90];

/** Ein Kettenglied: Ring mit Loch, Licht von oben links */
function link(u, v) {
  const dx = (u - 0.5) / 0.5;
  const dy = (v - 0.5) / 0.5;
  const outer = Math.abs(dx) ** 4 + Math.abs(dy) ** 2.6;
  const inner = Math.abs(dx / 0.62) ** 4 + Math.abs(dy / 0.42) ** 2.6;
  if (outer > 1 || inner < 1) return null;
  const light = 1 - (u * 0.45 + v * 0.75);
  let c = mix(IRON, STEEL, light * 1.6);
  if (outer > 0.72 || inner < 1.35) c = mix(c, BLACK, 0.6);
  return [c];
}

/* ---------------- Atlas 256x256 ---------------- */

const ATLAS = { bone: [0, 0, 64, 24], blade: [0, 32, 128, 32], link: [64, 0, 32, 20], ember: [96, 0, 32, 8], spike: [128, 0, 48, 16], rune: [176, 0, 32, 32], shard: [208, 0, 16, 48] };

function atlas() {
  const img = canvas(256, 256);
  const [bx, by, bw, bh] = ATLAS.bone;
  fill(img, bx, by, bw, bh, (u, v, x, y) => {
    let c = mix(IRON, BLACK, Math.abs(v - 0.3) * 1.7);
    if (v < 0.14) c = mix(c, STEEL, 0.55);
    if (x % 14 === 6 && y > 7 && y < 16) c = mix(c, BLACK, 0.7); // Plattenfugen
    if (x % 14 === 10 && y >= 10 && y <= 12) c = STEEL; // Nieten
    return [mix(c, BLACK, Math.abs(noise(x, y)) * 0.25)];
  });
  // Klingenfeder: Ansatz links, Spitze rechts, gezackte Unterkante, gluehender Grat
  const [fx, fy, fw, fh] = ATLAS.blade;
  fill(img, fx, fy, fw, fh, (u, v, x) => {
    const top = 0.06 + 0.42 * u ** 2.2;
    const tooth = ((x % 18) / 18) * 0.16 * (1 - u);
    const bottom = 0.95 - 0.42 * u ** 1.4 - tooth;
    if (v < top || v > bottom) return null;
    const d = (v - top) / (bottom - top);
    let c = mix(IRON, BLACK, d * 1.5);
    if (d < 0.12) c = mix(STEEL, IRON, u);
    if (Math.abs(d - 0.5) < 0.05 && u > 0.08 && u < 0.86) c = mix(BLOOD, EMBER, Math.sin(u * 9) * 0.5 + 0.5);
    if (d > 0.82 || u > 0.9) c = mix(c, BLOOD, u * 0.95);
    return [c, 255];
  });
  const [lx, ly, lw, lh] = ATLAS.link;
  fill(img, lx, ly, lw, lh, link);
  const [ex, ey, ew, eh] = ATLAS.ember;
  fill(img, ex, ey, ew, eh, (u, v) => [mix(EMBER, HOT, 1 - Math.abs(v - 0.5) * 3), 255 - Math.abs(v - 0.5) * 260]);
  const [sx, sy, sw, sh] = ATLAS.spike;
  fill(img, sx, sy, sw, sh, (u, v) => (Math.abs(v - 0.5) > (1 - u) * 0.48 ? null : [u > 0.75 ? mix(STEEL, EMBER, (u - 0.75) * 4) : mix(IRON, STEEL, (1 - v) * u)]));
  const [rx, ry, rw, rh] = ATLAS.rune;
  fill(img, rx, ry, rw, rh, (u, v) => {
    const d = Math.abs(u - 0.5) + Math.abs(v - 0.5);
    if (d > 0.5) return null;
    if (d > 0.4) return [mix(IRON, STEEL, 1 - v)];
    if (d < 0.14 || (Math.abs(u - 0.5) < 0.04 && d < 0.34)) return [mix(HOT, EMBER, d * 5)];
    return [mix(BLOOD, BLACK, 1 - d * 1.8)];
  });
  const [hx, hy, hw, hh] = ATLAS.shard;
  fill(img, hx, hy, hw, hh, (u, v) => (Math.abs(u - 0.5) > 0.5 - Math.abs(v - 0.5) ? null : [mix(mix(EMBER, HOT, 1 - v), BLACK, Math.abs(u - 0.5) * 2), 235]));
  return img;
}

/* ---------------- Modell-Helfer ---------------- */

const round = (n) => Math.round(n * 10000) / 10000;
let seed = 0;
const uuid = () => {
  const h = crypto.createHash('sha1').update(`owner-${seed++}`).digest('hex');
  return `${h.slice(0, 8)}-${h.slice(8, 12)}-4${h.slice(13, 16)}-a${h.slice(17, 20)}-${h.slice(20, 32)}`;
};

function model() {
  const elements = [];
  const groups = [];
  const outliner = [];
  const group = (parent, name, origin) => {
    const id = uuid();
    groups.push({ name, uuid: id, origin: origin.map(round), rotation: [0, 0, 0], export: true, visibility: true, mirror_uv: false, reset: false, color: 0, autouv: 0, shade: true, locked: false });
    const node = { uuid: id, isOpen: false, children: [] };
    (parent ? parent.children : outliner).push(node);
    return node;
  };
  const cube = (parent, name, from, to, origin, rotation, faces) => {
    const id = uuid();
    elements.push({ name, box_uv: false, rescale: false, locked: false, light_emission: 0, render_order: 'default', allow_mirror_modeling: true, from: from.map(round), to: to.map(round), autouv: 0, color: 0, origin: origin.map(round), rotation: rotation.map(round), faces, type: 'cube', uuid: id });
    parent.children.push(id);
  };
  const uvOf = ([x, y, w, h]) => [x, y, x + w, y + h];
  const flip = ([a, b, c, d]) => [c, b, a, d];
  const face = (uv) => ({ uv, texture: 0 });
  /** Flaeche in der XY-Ebene (von vorn und hinten sichtbar), Ansatz bei p, Richtung angle */
  const plate = (parent, name, p, z, angle, len, width, region) => {
    const uv = uvOf(ATLAS[region]);
    cube(parent, name, [p[0], p[1] - width / 2, z], [p[0] + len, p[1] + width / 2, z], [p[0], p[1], z], [0, 0, angle], { south: face(uv), north: face(flip(uv)) });
  };
  /** dicker Knochen von p nach q */
  const bone = (parent, name, p, q, thick, z, depth) => {
    const len = Math.hypot(q[0] - p[0], q[1] - p[1]);
    const angle = (Math.atan2(q[1] - p[1], q[0] - p[0]) * 180) / Math.PI;
    const uv = uvOf(ATLAS.bone);
    const all = {};
    for (const f of ['north', 'south', 'east', 'west', 'up', 'down']) all[f] = face(uv);
    cube(parent, name, [p[0], p[1] - thick / 2, z], [p[0] + len, p[1] + thick / 2, z + depth], [p[0], p[1], z + depth / 2], [0, 0, angle], all);
    // Glutader auf der Rueckseite
    plate(parent, `${name}_glow`, p, z + depth + 0.05, angle, len * 0.94, thick * 0.34, 'ember');
  };
  /** Kette als durchhaengender Bogen: Glieder abwechselnd flach und hochkant */
  const chain = (parent, name, a, b, sag, z) => {
    const mid = [(a[0] + b[0]) / 2, (a[1] + b[1]) / 2 - sag];
    const at = (t) => [0, 1].map((i) => (1 - t) ** 2 * a[i] + 2 * (1 - t) * t * mid[i] + t ** 2 * b[i]);
    let length = 0;
    for (let i = 1; i <= 20; i++) length += Math.hypot(at(i / 20)[0] - at((i - 1) / 20)[0], at(i / 20)[1] - at((i - 1) / 20)[1]);
    const n = Math.max(2, Math.round(length / 1.9));
    const g = group(parent, name, [a[0], a[1], z]);
    const uv = uvOf(ATLAS.link);
    for (let i = 0; i < n; i++) {
      const p = at(i / n);
      const q = at((i + 1) / n);
      const angle = (Math.atan2(q[1] - p[1], q[0] - p[0]) * 180) / Math.PI;
      const len = Math.hypot(q[0] - p[0], q[1] - p[1]) * 1.3;
      if (i % 2 === 0) plate(g, `${name}_${i}`, p, z, angle, len, 1.7, 'link');
      else cube(g, `${name}_${i}`, [p[0], p[1], z - 0.85], [p[0] + len, p[1], z + 0.85], [p[0], p[1], z], [0, 0, angle], { up: face(uv), down: face(uv) });
    }
    return g;
  };
  return { elements, groups, outliner, group, cube, plate, bone, chain, face, uvOf };
}

function write(name, m, png) {
  const tex = PNG.sync.write(png);
  const json = {
    meta: { format_version: '5.0', model_format: 'free', box_uv: false },
    name,
    model_identifier: '',
    visible_box: [1, 1, 0],
    resolution: { width: 256, height: 256 },
    elements: m.elements,
    groups: m.groups,
    outliner: m.outliner,
    textures: [{ uuid: uuid(), name: `${name}.png`, id: '0', width: 256, height: 256, uv_width: 256, uv_height: 256, source: `data:image/png;base64,${tex.toString('base64')}` }],
    animations: [],
  };
  fs.writeFileSync(OUT('models', 'wings', `${name}.bbmodel`), JSON.stringify(json));
  fs.writeFileSync(OUT('textures', 'cosmetics', 'wings', `${name}.png`), tex);
  console.log(`${name}: ${m.elements.length} Cubes`);
}

/* ---------------- Fluegel ---------------- */

function wing() {
  const m = model();
  const S = [0, 0];
  const E = [7.5, 10];
  const W = [15, 18];
  const tips = [[31, 25], [32.5, 12.5], [28, 1.5], [20, -7]];
  const root = m.group(null, 'wing', [0, 0, 0]);
  const seg1 = m.group(root, 'seg1', [0, 0, 1.5]);
  const seg2 = m.group(seg1, 'seg2', [E[0], E[1], 1.5]);
  const seg3 = m.group(seg2, 'seg3', [W[0], W[1], 1.5]);

  m.bone(seg1, 'humerus', S, E, 2.8, 0.4, 2.2);
  m.bone(seg2, 'forearm', E, W, 2.3, 0.6, 1.8);
  tips.forEach((t, i) => m.bone(seg3, `finger_${i}`, W, t, 1.15 - i * 0.08, 0.9 + i * 0.12, 0.9));

  // Klingenfedern: am Arm und entlang jedes Fingers, gefaechert nach unten aussen
  let f = 0;
  const feather = (parent, p, angle, len, width, z) => {
    const g = m.group(parent, `f_${String(++f).padStart(2, '0')}`, [p[0], p[1], z]);
    m.plate(g, `blade_${f}`, p, z, angle, len, width, 'blade');
  };
  const lerp = (a, b, t) => [a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t];
  [0.2, 0.5, 0.8].forEach((t, i) => feather(seg1, lerp(S, E, t), -78 + i * 8, 10 + i * 1.5, 3.6, 0.25 + i * 0.07));
  [0.15, 0.45, 0.75].forEach((t, i) => feather(seg2, lerp(E, W, t), -66 + i * 8, 13 + i * 1.2, 4, 0.5 + i * 0.07));
  // zwischen den Fingern: die "Membran" aus langen Klingen
  [[-52, 16], [-38, 17.5], [-25, 18], [-12, 17], [0, 16], [12, 15], [22, 13.5]].forEach(([a, len], i) => feather(seg3, [W[0] - (i < 3 ? 0.8 : 0), W[1] - 0.6], a, len, 4.2, 0.15 + (i % 3) * 0.22));
  tips.forEach((t, i) => feather(seg3, lerp(W, t, 0.6), -48 - i * 9, 9 - i, 2.8, 1.35 + i * 0.06));

  // Dornen an den Gelenken und Krallen an den Spitzen
  const spike = (parent, name, p, angle, len, width) => m.plate(parent, name, p, 2.95, angle, len, width, 'spike');
  spike(seg1, 'spike_elbow_a', E, 148, 6, 2.2);
  spike(seg1, 'spike_elbow_b', lerp(S, E, 0.55), 138, 4, 1.6);
  spike(seg2, 'spike_wrist_a', W, 105, 8, 2.6);
  spike(seg2, 'spike_wrist_b', lerp(E, W, 0.5), 128, 4.5, 1.7);
  tips.forEach((t, i) => spike(seg3, `claw_${i}`, t, 38 - i * 27, 3.4, 1.3));

  // gluehende Siegel an den Gelenken
  for (const [parent, p, size] of [[seg1, S, 4.2], [seg1, E, 3.4], [seg2, W, 3.8]]) m.plate(parent, 'sigil', [p[0] - size / 2, p[1]], 3.15, 0, size, size, 'rune');

  // Ketten
  m.chain(seg1, 'f_chain_arm', [1, -0.5], [W[0] - 0.5, W[1] - 1.2], 9, 3.5);
  m.chain(seg2, 'f_chain_elbow', [E[0] + 0.5, E[1] - 1], [E[0] + 4, -8], 1.5, 3.3);
  m.chain(seg3, 'f_chain_drape', [tips[1][0] - 0.5, tips[1][1]], [tips[3][0] + 0.5, tips[3][1]], 6, 3.4);
  m.chain(seg3, 'f_chain_tip', [tips[0][0] - 1, tips[0][1] - 0.5], [tips[0][0] - 1.5, tips[0][1] - 11], 0.4, 3.2);
  return m;
}

/* ---------------- Tiefenstaffelung ---------------- */

/** Zwei Flaechen quer zur Blickrichtung, die sich ueberdecken, brauchen mindestens diesen Abstand, sonst flackern sie */
const GAP = 0.22;

function outline(e) {
  const a = (e.rotation[2] * Math.PI) / 180;
  return [[e.from[0], e.from[1]], [e.to[0], e.from[1]], [e.to[0], e.to[1]], [e.from[0], e.to[1]]].map(([x, y]) => [
    (x - e.origin[0]) * Math.cos(a) - (y - e.origin[1]) * Math.sin(a) + e.origin[0],
    (x - e.origin[0]) * Math.sin(a) + (y - e.origin[1]) * Math.cos(a) + e.origin[1],
  ]);
}

const overlaps = (p, q) => [p, q].every((s) => s.every((_, i) => {
  const [ax, ay] = s[i];
  const [bx, by] = s[(i + 1) % 4];
  const n = [ay - by, bx - ax];
  const l = Math.hypot(...n) || 1;
  const project = (poly) => poly.map(([x, y]) => (x * n[0] + y * n[1]) / l);
  const A = project(p);
  const B = project(q);
  return Math.min(Math.max(...A), Math.max(...B)) - Math.max(Math.min(...A), Math.min(...B)) > 0.3;
}));

/** Tiefen der sichtbaren Flaechen eines Teils (liegende Kettenglieder haben keine) */
const depths = (e) => (e.to[1] - e.from[1] < 0.01 ? [] : e.to[2] - e.from[2] > 0.01 ? [e.from[2], e.to[2]] : [e.from[2]]);

const shift = (e, dz) => {
  e.from[2] = round(e.from[2] + dz);
  e.to[2] = round(e.to[2] + dz);
  e.origin[2] = round(e.origin[2] + dz);
};

/** Von hinten nach vorn ablegen: Klingen, Knochen mit Glutader, Dornen, Siegel, Ketten. Eine Kette bleibt in einer Tiefe. */
function layer(elements) {
  const rank = (e) => (e.name.startsWith('blade') ? 0 : /humerus|forearm|finger/.test(e.name) ? 1 : /spike|claw/.test(e.name) ? 2 : e.name.startsWith('sigil') ? 3 : 4);
  const parts = new Map();
  for (const e of elements) {
    const key = e.name.startsWith('f_chain') ? e.name.replace(/_[0-9]+$/, '') : e;
    if (!parts.has(key)) parts.set(key, []);
    parts.get(key).push(e);
  }
  const placed = [];
  const clash = (e) => depths(e).some((z) => placed.some((o) => depths(o).some((oz) => Math.abs(z - oz) < GAP - 0.01) && overlaps(outline(e), outline(o))));
  for (const group of [...parts.values()].sort((a, b) => rank(a[0]) - rank(b[0]))) {
    // eine Glutader liegt immer hinter ihrem Knochen
    const own = placed.find((o) => group[0].name === `${o.name}_glow`);
    if (own && group[0].from[2] < own.to[2] + GAP) shift(group[0], own.to[2] + GAP - group[0].from[2]);
    for (let n = 0; n < 60 && group.some(clash); n++) for (const e of group) shift(e, GAP);
    placed.push(...group);
  }
}

/* ---------------- Aura: Splitter, Kettenstuecke, Siegel und Glutkugeln, die um den Spieler schweben ---------------- */
/* Nur die rechte Haelfte; der Renderer spiegelt sie und zeichnet zwei gegenlaeufige Schichten. */

function aura() {
  const m = model();
  const root = m.group(null, 'wing', [0, 0, 0]);
  const g = m.group(root, 'float', [0, 0, 0]);
  /** Punkt auf der Umlaufbahn: Winkel um den Spieler, Abstand, Hoehe ueber den Fuessen */
  const orbit = (deg, r, y) => [Math.cos((deg * Math.PI) / 180) * r, y, Math.sin((deg * Math.PI) / 180) * r];
  /** aufrechte Flaeche, die zum Spieler zeigt und um tilt gekippt ist */
  const sprite = (name, deg, r, y, width, height, region, tilt = 0) => {
    const [x, , z] = orbit(deg, r, y);
    const uv = m.uvOf(ATLAS[region]);
    m.cube(g, name, [x - width / 2, y - height / 2, z], [x + width / 2, y + height / 2, z], [x, y, z], [0, -(deg + 90), tilt], { south: m.face(uv), north: m.face(uv) });
  };
  // Kristallsplitter in verschiedenen Hoehen
  [[-75, 20, 24, 18], [-35, 10, 7, -25], [5, 25, 31, 12], [45, 13, 17, -14], [78, 17, 4, 22]].forEach(([d, r, y, tilt], i) => sprite(`shard_${i}`, d, r, y, 2.2, 7, 'shard', tilt));
  // Siegel
  [[-55, 23, 14], [25, 12, 9], [64, 18, 28]].forEach(([d, r, y], i) => sprite(`sigil_${i}`, d, r, y, 4, 4, 'rune'));
  // lose Kettenstuecke (vier Glieder, leicht schraeg)
  [[-65, 11, 3, 14], [-10, 19, 21, -18], [55, 26, 11, 20]].forEach(([d, r, y, slope], c) => {
    for (let k = 0; k < 4; k++) sprite(`chain_${c}_${k}`, d + k * 6, r, y + k * slope * 0.08, 2.4, k % 2 ? 0.8 : 1.8, 'link', slope);
  });
  // kleine gluehende Wuerfel
  [[-82, 10, 11], [-45, 24, 29], [-22, 15, 19], [15, 9, 2], [35, 27, 24], [70, 19, 20], [85, 13, 13]].forEach(([d, r, y], i) => {
    const [x, , z] = orbit(d, r, y);
    const s = i % 3 === 0 ? 1.4 : 0.9;
    const uv = m.uvOf(ATLAS.ember);
    const faces = {};
    for (const f of ['north', 'south', 'east', 'west', 'up', 'down']) faces[f] = m.face(uv);
    m.cube(g, `orb_${i}`, [x - s / 2, y - s / 2, z - s / 2], [x + s / 2, y + s / 2, z + s / 2], [x, y, z], [45, -d, 45], faces);
  });
  return m;
}

/* ---------------- Vorschaubild (Blick von hinten, nur Drehungen um Z) ---------------- */

function preview(m, tex) {
  const out = canvas(256, 256);
  const scale = 6.2;
  const origin = [31, 177];
  const list = m.elements.filter((e) => e.faces.south).sort((a, b) => a.from[2] - b.from[2]);
  for (const e of list) {
    const uv = e.faces.south.uv;
    const a = (-e.rotation[2] * Math.PI) / 180;
    for (let py = 0; py < 256; py++) {
      for (let px = 0; px < 256; px++) {
        const wx = (px + 0.5 - origin[0]) / scale - e.origin[0];
        const wy = (origin[1] - py - 0.5) / scale - e.origin[1];
        const x = wx * Math.cos(a) - wy * Math.sin(a) + e.origin[0];
        const y = wx * Math.sin(a) + wy * Math.cos(a) + e.origin[1];
        if (x < e.from[0] || x > e.to[0] || y < e.from[1] || y > e.to[1]) continue;
        const u = (x - e.from[0]) / (e.to[0] - e.from[0] || 1);
        const v = (e.to[1] - y) / (e.to[1] - e.from[1] || 1);
        const tx = Math.min(255, Math.max(0, Math.floor(uv[0] + (uv[2] - uv[0]) * u)));
        const ty = Math.min(255, Math.max(0, Math.floor(uv[1] + (uv[3] - uv[1]) * v)));
        const i = (ty * 256 + tx) << 2;
        const alpha = tex.data[i + 3] / 255;
        if (alpha < 0.05) continue;
        const o = (py * 256 + px) << 2;
        const under = out.data[o + 3] / 255;
        const c = [0, 1, 2].map((k) => tex.data[i + k] * alpha + out.data[o + k] * (1 - alpha));
        put(out, px, py, c, (alpha + under * (1 - alpha)) * 255);
      }
    }
  }
  fs.writeFileSync(OUT('textures', 'cosmetics', 'ui', 'wings_owner.png'), PNG.sync.write(out));
}

/* ---------------- Cape (512x256 = 8fach, Vanilla-Aufteilung 64x32) ---------------- */

function cape() {
  const K = 8;
  const img = canvas(64 * K, 32 * K);
  const cloth = (x, y, depth) => mix(mix([20, 16, 24], BLACK, depth), BLOOD, Math.max(0, depth - 0.72) * 1.8 + Math.abs(noise(x, y)) * 0.04);
  // alle Flaechen dunkel grundieren (Cape und Elytra)
  fill(img, 0, 0, 22 * K, 17 * K, (u, v, x, y) => [cloth(x, y, v)]);
  fill(img, 22 * K, 0, 24 * K, 22 * K, (u, v, x, y) => [cloth(x, y, v)]);

  const stamp = (x0, y0, w, h, cx, cy, angle, lw, lh, clip) => {
    const c = Math.cos(angle);
    const s = Math.sin(angle);
    for (let y = -lw; y <= lw; y++)
      for (let x = -lw; x <= lw; x++) {
        const u = (x * c + y * s) / lw + 0.5;
        const v = (-x * s + y * c) / lh + 0.5;
        if (u < 0 || u > 1 || v < 0 || v > 1) continue;
        const r = link(u, v);
        const px = Math.round(cx + x);
        const py = Math.round(cy + y);
        if (r && (!clip || (px >= x0 && px < x0 + w && py >= y0 && py < y0 + h))) put(img, px, py, r[0]);
      }
  };
  const chainOn = (x0, y0, w, h, a, b) => {
    const len = Math.hypot(b[0] - a[0], b[1] - a[1]);
    const angle = Math.atan2(b[1] - a[1], b[0] - a[0]);
    const n = Math.round(len / 8);
    for (let i = 0; i <= n; i++) {
      const p = [x0 + a[0] + ((b[0] - a[0]) * i) / n, y0 + a[1] + ((b[1] - a[1]) * i) / n];
      stamp(x0, y0, w, h, p[0], p[1], angle, 12, i % 2 ? 4 : 9, true);
    }
  };
  // Aussenseite (10x16): zwei gekreuzte Ketten, Siegel in der Mitte, gezackter Glutsaum
  const [ox, oy, ow, oh] = [1 * K, 1 * K, 10 * K, 16 * K];
  chainOn(ox, oy, ow, oh, [-4, 8], [ow + 4, oh * 0.72]);
  chainOn(ox, oy, ow, oh, [ow + 4, 8], [-4, oh * 0.72]);
  const centre = [ox + ow / 2, oy + oh * 0.39];
  fill(img, centre[0] - 20, centre[1] - 24, 40, 48, (u, v) => {
    const d = Math.abs(u - 0.5) + Math.abs(v - 0.5);
    if (d > 0.5) return null;
    if (d > 0.42) return [STEEL];
    if (d > 0.36) return [BLACK];
    if (d < 0.13 || (Math.abs(u - 0.5) < 0.05 && d < 0.32)) return [mix(HOT, EMBER, d * 5)];
    return [mix(BLOOD, BLACK, 1 - d * 2)];
  });
  for (let x = 0; x < ow; x++) {
    const tooth = Math.abs((x % 16) - 8);
    for (let y = oh - 14 - tooth; y < oh; y++) put(img, ox + x, oy + y, mix(EMBER, BLOOD, (oh - y) / 22));
  }
  // Innenseite und Elytra: dieselben Ketten
  chainOn(12 * K, K, 10 * K, 16 * K, [0, 10], [10 * K, 16 * K - 20]);
  chainOn(22 * K, 0, 24 * K, 22 * K, [2 * K, 3 * K], [20 * K, 18 * K]);
  fs.writeFileSync(OUT('textures', 'cosmetics', 'cape', 'owner.png'), PNG.sync.write(img));

  // Menuevorschau: Aussenseite, doppelt vergroessert (160x256)
  const ui = canvas(160, 256);
  for (let y = 0; y < 256; y++)
    for (let x = 0; x < 160; x++) {
      const i = ((oy + (y >> 1)) * img.width + ox + (x >> 1)) << 2;
      put(ui, x, y, [img.data[i], img.data[i + 1], img.data[i + 2]], img.data[i + 3]);
    }
  fs.writeFileSync(OUT('textures', 'cosmetics', 'ui', 'cape_owner.png'), PNG.sync.write(ui));
}

const tex = atlas();
const w = wing();
layer(w.elements);
write('owner', w, tex);
write('owner_aura', aura(), tex);
preview(w, tex);
cape();
