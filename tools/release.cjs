/**
 * Publishes the installer as a GitHub release (the launcher updates itself from it).
 * The release carries only the installer; the updater reads version and checksum from the GitHub API.
 *
 * Usage:  1. raise "version" in package.json, src-tauri/tauri.conf.json and src-tauri/Cargo.toml
 *         2. npm run build                       (Tauri builds the NSIS installer)
 *         3. npm run release [-- notes.md]       (creates the release, e.g. v1.5, text from notes.md)
 *
 * Needs the GitHub CLI (gh) to be logged in.
 */
const fs = require('node:fs');
const path = require('node:path');
const { execFileSync } = require('node:child_process');

const root = path.resolve(__dirname, '..');
const { version } = JSON.parse(fs.readFileSync(path.join(root, 'package.json'), 'utf8'));
// package.json needs the long form (1.5.0), the release is called v1.5 (1.4.2 stays v1.4.2)
const tag = `v${version.replace(/^(\d+\.\d+)\.0$/, '$1')}`;

const built = path.join(root, 'src-tauri', 'target', 'release', 'bundle', 'nsis', `DeuClient_${version}_x64-setup.exe`);
if (!fs.existsSync(built)) {
  console.error(`Missing ${path.relative(root, built)} - run "npm run build" first (version ${version}).`);
  process.exit(1);
}
// the updater looks for the asset called DeuClient-Setup.exe
const installer = path.join(root, 'release', 'DeuClient-Setup.exe');
fs.mkdirSync(path.dirname(installer), { recursive: true });
fs.copyFileSync(built, installer);

const notesFile = process.argv[2] ? path.resolve(process.argv[2]) : null;
if (notesFile && !fs.existsSync(notesFile)) {
  console.error(`Release notes file not found: ${notesFile}`);
  process.exit(1);
}

const gh = (args) => execFileSync('gh', args, { cwd: root, stdio: 'inherit' });
try {
  execFileSync('gh', ['release', 'view', tag], { cwd: root, stdio: 'ignore' });
  console.error(`Release ${tag} already exists. Raise the version first.`);
  process.exit(1);
} catch {
  // release does not exist yet: good
}
gh(['release', 'create', tag, installer, '--title', tag, ...(notesFile ? ['--notes-file', notesFile] : ['--notes', `DeuClient ${tag}`])]);
console.log(`Published ${tag}. Installed launchers update themselves.`);
