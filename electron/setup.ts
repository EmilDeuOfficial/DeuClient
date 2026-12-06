/**
 * Erst-Einrichtung: die im Assistenten gewaehlten DeuCore-Funktionen werden in die config/deucore.json der Modpacks
 * geschrieben. Beim Anlegen neuer Modpacks gelten sie als Voreinstellung (es werden nur fehlende Eintraege ergaenzt).
 */
import fs from 'node:fs';
import path from 'node:path';
import type { Instance } from '../shared/types';
import { managedModsFor } from './game/deucore';
import { instanceDir, listInstances } from './game/instances';
import { getSettings } from './settings';
import { readJson, writeJson } from './util/store';

/** Nur diese Schluessel darf der Assistent setzen (Namen wie in DeuConfig.java) */
const KEYS = new Set([
  'minimap', 'worldMap', 'waypointMarkers', 'darkMode', 'betterGrass', 'oreOutlines', 'skyOn', 'skinLayers',
  'foodHud', 'shulkerPreview', 'chatHeads', 'durability', 'itemPhysics', 'particles', 'lightOverlay',
]);

function write(inst: Instance, features: Record<string, boolean>, overwrite: boolean): void {
  if (!managedModsFor(inst).some((m) => m.core)) return;
  const file = path.join(instanceDir(inst.id), 'config', 'deucore.json');
  const cfg = readJson<Record<string, unknown>>(file, {});
  let changed = false;
  for (const [key, value] of Object.entries(features)) {
    if (!KEYS.has(key) || typeof value !== 'boolean') continue;
    if (!overwrite && key in cfg) continue;
    cfg[key] = value;
    changed = true;
  }
  if (!changed) return;
  fs.mkdirSync(path.dirname(file), { recursive: true });
  writeJson(file, cfg);
}

/** Auswahl in alle Modpacks mit DeuCore schreiben. Gibt die Anzahl der Modpacks zurueck. */
export function applyFeatures(features: Record<string, boolean>): number {
  let count = 0;
  for (const inst of listInstances()) {
    if (!managedModsFor(inst).some((m) => m.core)) continue;
    write(inst, features, true);
    count++;
  }
  return count;
}

/** Vor dem Start: neue Modpacks bekommen die gewaehlte Auswahl, ohne etwas Vorhandenes zu ueberschreiben */
export function applyDefaults(inst: Instance): void {
  const features = getSettings().setupFeatures;
  if (!features || !Object.keys(features).length) return;
  try {
    write(inst, features, false);
  } catch {
    /* Config nicht schreibbar: das Spiel startet mit seinen Standardwerten */
  }
}
