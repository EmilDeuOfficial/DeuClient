//! Erst-Einrichtung: die im Assistenten gewaehlten DeuCore-Funktionen werden in die config/deucore.json der Modpacks geschrieben.

use crate::deucore::managed_mods_for;
use crate::instances::{instance_dir, list_instances, s, Inst};
use crate::settings;
use crate::store::{read_json, write_json};
use serde_json::{Map, Value};

const KEYS: [&str; 15] = [
    "minimap", "worldMap", "waypointMarkers", "darkMode", "betterGrass", "oreOutlines", "skyOn", "skinLayers", "foodHud", "shulkerPreview", "chatHeads",
    "durability", "itemPhysics", "particles", "lightOverlay",
];

fn write(inst: &Inst, features: &Map<String, Value>, overwrite: bool) {
    if !managed_mods_for(inst).iter().any(|m| m["core"] == true) {
        return;
    }
    let file = instance_dir(&s(inst, "id")).join("config").join("deucore.json");
    let mut cfg = match read_json(&file) {
        Some(Value::Object(m)) => m,
        _ => Map::new(),
    };
    let mut changed = false;
    for (k, v) in features {
        if !KEYS.contains(&k.as_str()) || !v.is_boolean() {
            continue;
        }
        if !overwrite && cfg.contains_key(k) {
            continue;
        }
        cfg.insert(k.clone(), v.clone());
        changed = true;
    }
    if changed {
        let _ = write_json(&file, &Value::Object(cfg));
    }
}

/// Auswahl in alle Modpacks mit DeuCore schreiben. Gibt die Anzahl der Modpacks zurueck.
pub fn apply_features(features: &Value) -> usize {
    let Some(f) = features.as_object() else { return 0 };
    let mut count = 0;
    for inst in list_instances() {
        let Value::Object(inst) = inst else { continue };
        if !managed_mods_for(&inst).iter().any(|m| m["core"] == true) {
            continue;
        }
        write(&inst, f, true);
        count += 1;
    }
    count
}

/// Vor dem Start: neue Modpacks bekommen die gewaehlte Auswahl, ohne etwas Vorhandenes zu ueberschreiben
pub fn apply_defaults(inst: &Inst) {
    if let Some(Value::Object(f)) = settings::get().get("setupFeatures").cloned() {
        if !f.is_empty() {
            write(inst, &f, false);
        }
    }
}
