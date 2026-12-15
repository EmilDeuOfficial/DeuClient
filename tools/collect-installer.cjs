/** Copies the Tauri NSIS installer to release/DeuClient-Setup.exe (the name the updater and the release use). */
const fs = require('node:fs');
const path = require('node:path');

const root = path.resolve(__dirname, '..');
const { version } = JSON.parse(fs.readFileSync(path.join(root, 'package.json'), 'utf8'));
const built = path.join(root, 'src-tauri', 'target', 'release', 'bundle', 'nsis', `DeuClient_${version}_x64-setup.exe`);
if (!fs.existsSync(built)) {
  console.error(`Missing ${path.relative(root, built)} - the Tauri build did not produce an installer for ${version}.`);
  process.exit(1);
}
const out = path.join(root, 'release', 'DeuClient-Setup.exe');
fs.mkdirSync(path.dirname(out), { recursive: true });
fs.copyFileSync(built, out);
console.log(`Installer: ${path.relative(root, out)}`);
