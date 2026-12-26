/**
 * Grafiken im DeuClient-Stil, die beim Laden an die Stelle fremder Grafiken treten (GuiArt), damit auch Menues anderer
 * Mods und Listen, die Minecrafts Grafiken benutzen, zum Client passen. Ordner: override/<Namensraum>/<Pfad unter
 * textures/>. Gruen wird im Spiel auf die Themefarbe gedreht.
 */
const fs = require('node:fs');
const path = require('node:path');
const { Resvg } = require('@resvg/resvg-js');

const root = path.resolve(__dirname, '..', 'mod', 'mc26', 'src', 'main', 'resources', 'assets', 'deucore', 'textures', 'override');

const GREEN = '#2EFF7A';
const PLAY_GREEN = '#1FD35F';
const WHITE = '#E8ECEF';
const DARK = '#0C0D10';
const ICONS = {
  // 24er-Raster, nur Linien; das Zahnrad ist dasselbe wie im uebrigen Client
  gear: '<circle cx="12" cy="12" r="3"/><path d="M19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 0 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 0 1 0-4h.1a1.7 1.7 0 0 0 1.5-1.1 1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3H9a1.7 1.7 0 0 0 1-1.5V3a2 2 0 0 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8V9a1.7 1.7 0 0 0 1.5 1H21a2 2 0 0 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1z"/>',
  down: '<path d="M6 9l6 6 6-6"/>',
  up: '<path d="M6 15l6-6 6 6"/>',
  filter: '<path d="M4 5h16l-6 7v6l-4 2v-8z"/>',
};

const icon = (name, cx, cy, size, color, width = 2) =>
  `<g transform="translate(${cx - size / 2} ${cy - size / 2}) scale(${size / 24})" fill="none" stroke="${color}" stroke-width="${width}" stroke-linecap="round" stroke-linejoin="round">${ICONS[name]}</g>`;

/** gefuelltes Dreieck "Start", Mitte bei cx/cy */
const play = (cx, cy, size) =>
  `<path d="M${cx - size * 0.3} ${cy - size * 0.42}L${cx + size * 0.46} ${cy}L${cx - size * 0.3} ${cy + size * 0.42}z" fill="#0A0D0F" stroke="#0A0D0F" stroke-width="${size * 0.12}" stroke-linejoin="round"/>`;

const save = (file, width, height, scale, body) => {
  const svg = `<svg xmlns="http://www.w3.org/2000/svg" width="${width}" height="${height}" viewBox="0 0 ${width} ${height}">${body}</svg>`;
  const target = path.join(root, file);
  fs.mkdirSync(path.dirname(target), { recursive: true });
  fs.writeFileSync(target, new Resvg(svg, { fitTo: { mode: 'width', value: width * scale } }).render().asPng());
};

/* ---------- Mod Menu: ueber dem Bild einer Mod, gleiche Rundung wie das Bild (20 %) ---------- */
const badge = (name, x, y, hover) => {
  const edge = hover ? `<rect x="${x + 0.5}" y="${y + 0.5}" width="31" height="31" rx="5.9" fill="none" stroke="${GREEN}"/>` : '';
  const mark = name === 'gear' ? icon(name, x + 16, y + 16, 17, hover ? GREEN : WHITE, 2) : icon(name, x + 16, y + 16, 22, hover ? GREEN : WHITE, 2.6);
  return `<rect x="${x}" y="${y}" width="32" height="32" rx="6.4" fill="${DARK}" fill-opacity="0.9"/>` + edge + mark;
};

save('modmenu/gui/mod_configuration.png', 256, 256, 4, badge('gear', 0, 0, false) + badge('gear', 0, 32, true));
save('modmenu/gui/parent_mod.png', 256, 256, 4,
  badge('down', 0, 0, false) + badge('up', 32, 0, false) + badge('down', 0, 32, true) + badge('up', 32, 32, true));

/* ---------- Mod Menu bis 1.21.11: Knoepfe 20x20, darunter unter der Maus und gesperrt ---------- */
const button = (name, broken) => [0, 1, 2].map((state) => {
  const y = state * 20;
  const fill = ['#16181D', '#262A31', DARK][state];
  const color = state === 2 ? (broken ? '#FF5C5C' : '#6B7280') : state === 1 ? GREEN : WHITE;
  const edge = state === 1 ? ` stroke="${GREEN}" stroke-opacity="0.7"` : '';
  return `<rect x="0.5" y="${y + 0.5}" width="19" height="19" rx="4" fill="${fill}"${edge}/>` + icon(name, 10, y + 10, 13, color);
}).join('');

save('modmenu/gui/configure_button.png', 32, 64, 4, button('gear', true));
save('modmenu/gui/filters_button.png', 32, 64, 4, button('filter', false));

/* ---------- Minecrafts Grafiken, die andere Mods direkt zeichnen ---------- */
const veil = `<rect width="32" height="32" rx="6.4" fill="${DARK}" fill-opacity="0.69"/>`;
for (const [suffix, color] of [['', PLAY_GREEN], ['_highlighted', GREEN]]) {
  // Welt: runder Start-Knopf in der Mitte
  const world = veil + `<rect x="5" y="5" width="22" height="22" rx="7" fill="${color}"/>` + play(16, 16, 12);
  save(`minecraft/gui/sprites/world_list/join${suffix}.png`, 32, 32, 4, world);
  save(`minecraft/gui/sprites/world_list/marked_join${suffix}.png`, 32, 32, 4, world);
  // Server: Start-Knopf in der rechten Haelfte
  save(`minecraft/gui/sprites/server_list/join${suffix}.png`, 32, 32, 4,
    veil + `<rect x="17" y="6" width="14" height="20" rx="5" fill="${color}"/>` + play(24, 16, 10));
}

// Knopf-Grafik (in Stuecken gedehnt, Rand 3): so sehen auch Knoepfe aus, die andere Mods selbst zeichnen
for (const [name, fill, opacity] of [['button', '#16181D', 0.9], ['button_highlighted', '#262A31', 0.96], ['button_disabled', DARK, 0.67]]) {
  save(`minecraft/gui/sprites/widget/${name}.png`, 200, 20, 4, `<rect width="200" height="20" rx="3" fill="${fill}" fill-opacity="${opacity}"/>`);
}
// Reiter und Trennlinien: Glas mit hellem Rand, keine Themefarbe
const vanilla = path.resolve(root, '..', '..', '..', 'minecraft', 'textures');
const plain = (file, width, height, body) => {
  const svg = `<svg xmlns="http://www.w3.org/2000/svg" width="${width}" height="${height}" viewBox="0 0 ${width} ${height}">${body}</svg>`;
  fs.writeFileSync(path.join(vanilla, file), new Resvg(svg).render().asPng());
};
for (const [name, fill, opacity, edge] of [['tab', '#141720', 0.85, 0.11], ['tab_highlighted', '#272D39', 0.94, 0.22],
  ['tab_selected', '#353C49', 0.92, 0.3], ['tab_selected_highlighted', '#3D4555', 0.94, 0.4]]) {
  // Rand 2 wie in der mcmeta-Datei; unten offen, damit der Reiter auf der Flaeche darunter sitzt
  plain(`gui/sprites/widget/${name}.png`, 130, 24,
    `<path d="M0.5 24V4Q0.5 0.5 4 0.5H126Q129.5 0.5 129.5 4V24" fill="${fill}" fill-opacity="${opacity}" stroke="#FFFFFF" stroke-opacity="${edge}"/>`);
}
for (const name of ['header_separator', 'footer_separator', 'inworld_header_separator', 'inworld_footer_separator']) {
  plain(`gui/${name}.png`, 32, 2, `<rect y="${name.includes('footer') ? 1 : 0}" width="32" height="1" fill="#FFFFFF" fill-opacity="0.14"/>`);
}
console.log('  ✓ Grafiken fuer fremde Menues');
