/**
 * Renders the in-game logo assets of the DeuCore mods from img/:
 *   - gui/emblem.png      emblem (img/emblem.svg), 256x256
 *   - gui/wordmark.png    mark and lettering (img/wordmark.svg), 1024 px wide, used for loading screen and pause menu
 *   - icon.png, icon/icon_32.png, icon/icon_64.png   window and mod icons
 *   - font/logo.png       16x16 glyph shown next to the player name (26.3 only)
 */
const fs = require('node:fs');
const path = require('node:path');
const { Resvg } = require('@resvg/resvg-js');

const root = path.resolve(__dirname, '..');
const emblemSvg = fs.readFileSync(path.join(root, 'img', 'emblem.svg'), 'utf8');
const wordmarkSvg = fs.readFileSync(path.join(root, 'img', 'wordmark.svg'), 'utf8');

const renderSvg = (svg, width) => new Resvg(svg, { fitTo: { mode: 'width', value: width } }).render().asPng();

const wordmark = { png: renderSvg(wordmarkSvg, 1024), height: 187 };
// name tag glyph: the mark cut to its own height plus one empty row (7 of 8 points, sits on the baseline)
const glyph = renderSvg(emblemSvg.replace(/viewBox="[^"]*" width="512" height="512"/, 'viewBox="72 72 368 421" width="368" height="421"'), 118);

// F3 glyph in white: the line colors it with the theme color
const glyphWhite = renderSvg(emblemSvg.replace(/fill="#[0-9a-fA-F]{3,8}"/g, 'fill="#ffffff"').replace(/viewBox="[^"]*" width="512" height="512"/, 'viewBox="72 72 368 421" width="368" height="421"'), 118);

for (const v of fs.readdirSync(path.join(root, 'mod')).filter((d) => d.startsWith('mc'))) {
  const assets = path.join(root, 'mod', v, 'src', 'main', 'resources', 'assets', 'deucore');
  const write = (rel, buf) => {
    const f = path.join(assets, rel);
    fs.mkdirSync(path.dirname(f), { recursive: true });
    fs.writeFileSync(f, buf);
  };
  write('textures/gui/emblem.png', renderSvg(emblemSvg, 256));
  write('textures/gui/wordmark.png', wordmark.png);
  write('icon.png', renderSvg(emblemSvg, 128));
  write('icon/icon_32.png', renderSvg(emblemSvg, 32));
  write('icon/icon_64.png', renderSvg(emblemSvg, 64));
  write('textures/font/logo.png', glyph);
  write('textures/font/logo_f3.png', glyphWhite);
  console.log(`  ok ${v}: emblem, wordmark ${1024}x${wordmark.height}, icons`);
}
console.log(`WORDMARK_H for the mods: ${wordmark.height}`);
