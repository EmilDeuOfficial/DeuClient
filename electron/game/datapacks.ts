/**
 * Datapacks eines Modpacks liegen in <instanz>/datapacks.
 * Mit DeuCore lädt das Spiel diesen Ordner selbst (jede Welt, auch neue). Ohne DeuCore
 * (Vanilla, fremde Versionen) kopiert der Launcher sie vor dem Start in die vorhandenen Welten.
 */
import fs from 'node:fs';
import path from 'node:path';
import { readJson, writeJson } from '../util/store';
import { DEUCORE_FILE } from './deucore';
import { instanceDir } from './instances';

export function syncDatapacks(instanceId: string): void {
  const dir = instanceDir(instanceId);
  const source = path.join(dir, 'datapacks');
  const saves = path.join(dir, 'saves');
  const manifestFile = path.join(dir, 'deu-datapacks.json');
  // welche Datei der Launcher in welche Welt gelegt hat - nur die darf er wieder entfernen
  const manifest = readJson<Record<string, string[]>>(manifestFile, {});

  const coreLoadsThem = fs.existsSync(path.join(dir, 'mods', DEUCORE_FILE));
  const wanted = !coreLoadsThem && fs.existsSync(source) ? fs.readdirSync(source).filter((f) => /\.zip$/i.test(f)) : [];
  if (!wanted.length && !Object.keys(manifest).length) return;

  const next: Record<string, string[]> = {};
  for (const world of fs.existsSync(saves) ? fs.readdirSync(saves) : []) {
    if (!fs.existsSync(path.join(saves, world, 'level.dat'))) continue;
    const target = path.join(saves, world, 'datapacks');
    const copied = new Set(manifest[world] ?? []);
    for (const file of copied) {
      if (!wanted.includes(file)) fs.rmSync(path.join(target, file), { force: true });
    }
    const kept: string[] = [];
    for (const file of wanted) {
      const dest = path.join(target, file);
      // eine gleichnamige Datei, die der Spieler selbst hineingelegt hat, bleibt unangetastet
      if (fs.existsSync(dest) && !copied.has(file)) continue;
      fs.mkdirSync(target, { recursive: true });
      fs.copyFileSync(path.join(source, file), dest);
      kept.push(file);
    }
    if (kept.length) next[world] = kept;
  }
  writeJson(manifestFile, next);
}
