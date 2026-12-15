//! Einmalige Migration der Launcher-Daten vom frueheren Namen "Divine" auf "Deu" (idempotent, nur Altdaten).

use crate::paths::PATHS;
use crate::store::{copy_dir, read_json, write_json};
use serde_json::{Map, Value};
use std::path::{Path, PathBuf};

const LEGACY_DEFAULT_ID: &str = "divinesmp";
const NEW_DEFAULT_ID: &str = "deusmp";

fn log(msg: &str) {
    println!("[Migration] {msg}");
}

fn name(p: &Path) -> String {
    p.file_name().map(|s| s.to_string_lossy().to_string()).unwrap_or_default()
}

fn remove_original(p: &Path) {
    if p.is_dir() {
        let _ = std::fs::remove_file(p.join("instance.json"));
        let _ = std::fs::remove_dir_all(p);
    } else {
        let _ = std::fs::remove_file(p);
    }
}

/// Verschiebt Datei oder Ordner nur, wenn das Ziel noch nicht existiert
fn move_if_missing(from: &Path, to: &Path) -> bool {
    if !from.exists() || to.exists() {
        return false;
    }
    if let Some(dir) = to.parent() {
        let _ = std::fs::create_dir_all(dir);
    }
    if std::fs::rename(from, to).is_err() {
        let tmp = PathBuf::from(format!("{}.migrating", to.display()));
        let _ = std::fs::remove_dir_all(&tmp);
        let ok = if from.is_dir() { copy_dir(from, &tmp).is_ok() } else { std::fs::copy(from, &tmp).is_ok() };
        if !ok || std::fs::rename(&tmp, to).is_err() {
            let _ = std::fs::remove_dir_all(&tmp);
            log(&format!("{} konnte nicht nach {} verschoben werden", name(from), name(to)));
            return false;
        }
        remove_original(from);
    }
    log(&format!("{} -> {}", name(from), name(to)));
    true
}

/// Hebt alte Schluessel einer instance.json auf die neuen Namen (noDivine, divineVersion, Icon "divine")
pub fn normalize_legacy_instance(inst: &mut Map<String, Value>) {
    if let Some(v) = inst.remove("noDivine") {
        inst.entry("noDeu").or_insert(v);
    }
    if let Some(v) = inst.remove("divineVersion") {
        inst.entry("deuVersion").or_insert(v);
    }
    if inst.get("icon").and_then(|v| v.as_str()) == Some("divine") {
        inst.insert("icon".into(), Value::String("deu".into()));
    }
}

fn migrate_instance_folder(dir: &Path) {
    let file = dir.join("instance.json");
    if let Some(Value::Object(mut raw)) = read_json(&file) {
        let before = Value::Object(raw.clone());
        normalize_legacy_instance(&mut raw);
        if name(dir) == NEW_DEFAULT_ID && raw.get("id").and_then(|v| v.as_str()) == Some(LEGACY_DEFAULT_ID) {
            raw.insert("id".into(), Value::String(NEW_DEFAULT_ID.into()));
        }
        let after = Value::Object(raw);
        if after != before {
            let _ = write_json(&file, &after);
            log(&format!("instance.json von {} aktualisiert", name(dir)));
        }
    }
    move_if_missing(&dir.join("divine-managed.json"), &dir.join("deu-managed.json"));
    move_if_missing(&dir.join("divine-content.json"), &dir.join("deu-content.json"));
    move_if_missing(&dir.join("config").join("divinecore.json"), &dir.join("config").join("deucore.json"));
    move_if_missing(&dir.join("config").join("divinecore"), &dir.join("config").join("deucore"));
}

fn subdirs(dir: &Path) -> Vec<PathBuf> {
    std::fs::read_dir(dir).map(|rd| rd.flatten().filter(|e| e.path().is_dir()).map(|e| e.path()).collect()).unwrap_or_default()
}

pub fn migrate_legacy_data() {
    move_if_missing(&PATHS.instances.join(LEGACY_DEFAULT_ID), &PATHS.instances.join(NEW_DEFAULT_ID));
    for dir in subdirs(&PATHS.instances) {
        migrate_instance_folder(&dir);
    }
    if let Some(Value::Object(mut s)) = read_json(&PATHS.settings) {
        if s.get("selectedInstance").and_then(|v| v.as_str()) == Some(LEGACY_DEFAULT_ID) && !PATHS.instances.join(LEGACY_DEFAULT_ID).join("instance.json").exists() {
            s.insert("selectedInstance".into(), Value::String(NEW_DEFAULT_ID.into()));
            let _ = write_json(&PATHS.settings, &Value::Object(s));
            log("Einstellung selectedInstance angepasst");
        }
    }
    for dir in subdirs(&PATHS.natives) {
        move_if_missing(&dir.join(".divine-extracted"), &dir.join(".deu-extracted"));
    }
}
