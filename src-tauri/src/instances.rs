//! Instanz-Verwaltung. Jede Instanz hat einen eigenen Ordner:
//!   instances/<id>/instance.json, mods/, saves/, resourcepacks/, shaderpacks/, datapacks/, config/

use crate::errors::{err, R};
use crate::migrate::normalize_legacy_instance;
use crate::paths::{default_profile_dir, PATHS};
use crate::store::{read_json, write_json};
use crate::worlds::read_world_summary;
use base64::Engine;
use regex::Regex;
use serde_json::{json, Map, Value};
use std::path::{Path, PathBuf};
use std::time::UNIX_EPOCH;

pub const DEFAULT_INSTANCE_ID: &str = "deusmp";
pub const DEFAULT_MC_VERSION: &str = "26.4";
/// Version des Standard-Modpacks; erhoehen, wenn es migriert werden soll
const DEFAULT_PACK_VERSION: i64 = 2;
const DEFAULT_DESCRIPTION: &str = "Das DeuClient-Modpack mit DeuCore (HUD, Mod-Menü, Capes) sowie den Modulen Discord und Scout.";
const SUBFOLDERS: [&str; 7] = ["mods", "saves", "resourcepacks", "shaderpacks", "datapacks", "config", "screenshots"];

pub type Inst = Map<String, Value>;

pub fn instance_dir(id: &str) -> PathBuf {
    PATHS.instances.join(id)
}

pub fn s(inst: &Inst, key: &str) -> String {
    inst.get(key).and_then(|v| v.as_str()).unwrap_or("").to_string()
}
pub fn flag(inst: &Inst, key: &str) -> bool {
    inst.get(key).and_then(|v| v.as_bool()).unwrap_or(false)
}
pub fn n(inst: &Inst, key: &str) -> f64 {
    inst.get(key).and_then(|v| v.as_f64()).unwrap_or(0.0)
}

fn slugify(name: &str) -> String {
    let lower = name.to_lowercase();
    let mut base = String::new();
    let mut dash = true;
    for c in lower.chars() {
        let c = match c {
            'ä' => "ae".to_string(),
            'ö' => "oe".to_string(),
            'ü' => "ue".to_string(),
            'ß' => "ss".to_string(),
            c => c.to_string(),
        };
        for ch in c.chars() {
            if ch.is_ascii_alphanumeric() {
                base.push(ch);
                dash = false;
            } else if !dash {
                base.push('-');
                dash = true;
            }
        }
    }
    let base = base.trim_matches('-').to_string();
    let base = if base.is_empty() { "instanz".to_string() } else { base };
    let mut id = base.clone();
    let mut i = 2;
    while instance_dir(&id).exists() {
        id = format!("{base}-{i}");
        i += 1;
    }
    id
}

fn read_instance(dir: &Path) -> Option<Inst> {
    match read_json(&dir.join("instance.json"))? {
        Value::Object(mut m) => {
            normalize_legacy_instance(&mut m);
            Some(m)
        }
        _ => None,
    }
}

pub fn list_instances() -> Vec<Value> {
    let Ok(rd) = std::fs::read_dir(&PATHS.instances) else { return vec![] };
    let mut list: Vec<Inst> = rd.flatten().filter_map(|e| read_instance(&e.path())).collect();
    list.sort_by(|a, b| {
        let key = |i: &Inst| if n(i, "lastPlayed") > 0.0 { n(i, "lastPlayed") } else { n(i, "created") };
        flag(b, "isDefault").cmp(&flag(a, "isDefault")).then(key(b).partial_cmp(&key(a)).unwrap_or(std::cmp::Ordering::Equal))
    });
    list.into_iter().map(Value::Object).collect()
}

pub fn get_instance(id: &str) -> R<Inst> {
    if id.contains(['/', '\\']) || id.contains("..") {
        return err(format!("Instanz \"{id}\" nicht gefunden"));
    }
    match read_instance(&instance_dir(id)) {
        Some(i) => Ok(i),
        None => err(format!("Instanz \"{id}\" nicht gefunden")),
    }
}

pub fn save_instance(inst: &Inst) -> R<()> {
    let dir = instance_dir(&s(inst, "id"));
    for sub in SUBFOLDERS {
        std::fs::create_dir_all(dir.join(sub))?;
    }
    write_json(&dir.join("instance.json"), &Value::Object(inst.clone()))?;
    Ok(())
}

fn copy_tree_missing(from: &Path, to: &Path) {
    if !from.exists() {
        return;
    }
    let _ = std::fs::create_dir_all(to);
    if let Ok(rd) = std::fs::read_dir(from) {
        for e in rd.flatten() {
            let src = e.path();
            let dst = to.join(e.file_name());
            if src.is_dir() {
                copy_tree_missing(&src, &dst);
            } else if !dst.exists() {
                let _ = std::fs::copy(&src, &dst);
            }
        }
    }
}

/// Uebernimmt die Standard-Einstellungen (options.txt, Mod-Configs) in ein neues Modpack; Vorhandenes bleibt unberuehrt.
fn apply_profile_template(inst: &Inst) {
    let root = default_profile_dir();
    let dir = instance_dir(&s(inst, "id"));
    let options = root.join("options.txt");
    let target = dir.join("options.txt");
    if options.exists() && !target.exists() {
        let _ = std::fs::copy(&options, &target);
    }
    if s(inst, "loader") == "fabric" {
        let ver = s(inst, "mcVersion");
        let own = root.join(&ver);
        let older = Regex::new(r"^(26\.[12](\.\d+)?|1\.21(\.\d+)?)$").unwrap().is_match(&ver);
        let src = if !own.exists() && older { root.join("26-glfw") } else { own };
        copy_tree_missing(&src, &dir);
    }
}

/// Vor jedem Start: fehlende Standard-Einstellungen ergaenzen und das Willkommensmenue abschalten
pub fn prepare_options(inst: &Inst) {
    apply_profile_template(inst);
    let file = instance_dir(&s(inst, "id")).join("options.txt");
    if let Ok(text) = std::fs::read_to_string(&file) {
        let re = Regex::new(r"(?m)^onboardAccessibility:true").unwrap();
        if re.is_match(&text) {
            let _ = std::fs::write(&file, re.replace(&text, "onboardAccessibility:false").to_string());
        }
    }
}

fn valid_hex(c: &str) -> bool {
    c.len() == 7 && c.starts_with('#') && c[1..].chars().all(|ch| ch.is_ascii_hexdigit())
}

pub fn now_ms() -> f64 {
    std::time::SystemTime::now().duration_since(UNIX_EPOCH).map(|d| d.as_millis() as f64).unwrap_or(0.0)
}

pub fn create_instance(input: &Value, id: Option<&str>) -> R<Inst> {
    let name = input["name"].as_str().unwrap_or("").trim().to_string();
    let name = if name.is_empty() { "Neue Instanz".to_string() } else { name };
    let loader = input["loader"].as_str().unwrap_or("fabric").to_string();
    let mut inst = Inst::new();
    inst.insert("id".into(), json!(id.map(|s| s.to_string()).unwrap_or_else(|| slugify(&name))));
    inst.insert("name".into(), json!(name));
    inst.insert("mcVersion".into(), input["mcVersion"].clone());
    inst.insert("loader".into(), json!(loader));
    inst.insert("icon".into(), json!(input["icon"].as_str().filter(|s| !s.is_empty()).unwrap_or("grass")));
    if let Some(c) = input["iconColor"].as_str().filter(|c| valid_hex(c)) {
        inst.insert("iconColor".into(), json!(c));
    }
    inst.insert("created".into(), json!(now_ms()));
    if input["noDeu"].as_bool().unwrap_or(false) && loader == "fabric" {
        inst.insert("noDeu".into(), json!(true));
    }
    save_instance(&inst)?;
    apply_profile_template(&inst);
    Ok(inst)
}

pub fn update_instance(id: &str, patch: &Value) -> R<Inst> {
    let mut inst = get_instance(id)?;
    let new_ver = patch.get("mcVersion").and_then(|v| v.as_str());
    let new_loader = patch.get("loader").and_then(|v| v.as_str());
    let mut patch = patch.as_object().cloned().unwrap_or_default();
    if new_ver.map(|v| v != s(&inst, "mcVersion")).unwrap_or(false) || new_loader.map(|v| v != s(&inst, "loader")).unwrap_or(false) {
        backup_content(&inst);
        inst.remove("loaderVersion");
        patch.remove("loaderVersion");
    }
    for (k, v) in patch {
        if k == "id" || k == "isDefault" {
            continue;
        }
        // Icon-Farbe: leer oder ungueltig = Themefarbe (Eintrag entfernen)
        if k == "iconColor" && !v.as_str().map(valid_hex).unwrap_or(false) {
            inst.remove(&k);
        } else if v.is_null() {
            inst.remove(&k);
        } else {
            inst.insert(k, v);
        }
    }
    save_instance(&inst)?;
    Ok(inst)
}

/// Verschiebt Mods + Metadaten nach mods_backup_<alte Version>, damit nichts Inkompatibles geladen wird
fn backup_content(inst: &Inst) {
    let dir = instance_dir(&s(inst, "id"));
    let mods = dir.join("mods");
    if mods.exists() && std::fs::read_dir(&mods).map(|r| r.count() > 0).unwrap_or(false) {
        let _ = std::fs::rename(&mods, dir.join(format!("mods_backup_{}_{}", s(inst, "mcVersion"), now_ms() as u64)));
    }
    for f in ["deu-content.json", "deu-managed.json", "deu-preinstalled.json"] {
        let _ = std::fs::remove_file(dir.join(f));
    }
    let _ = std::fs::create_dir_all(&mods);
}

/// Spielzeit nach Spielende gutschreiben
pub fn add_play_time(id: &str, ms: f64) {
    if let Ok(mut inst) = get_instance(id) {
        let cur = n(&inst, "playTimeMs");
        inst.insert("playTimeMs".into(), json!(cur + ms.max(0.0)));
        let _ = save_instance(&inst);
    }
}

fn dir_size(p: &Path) -> u64 {
    let mut total = 0;
    if let Ok(rd) = std::fs::read_dir(p) {
        for e in rd.flatten() {
            let path = e.path();
            if path.is_dir() {
                total += dir_size(&path);
            } else if let Ok(m) = e.metadata() {
                total += m.len();
            }
        }
    }
    total
}

pub fn dir_size_pub(p: &Path) -> u64 {
    dir_size(p)
}

fn mtime_ms(p: &Path) -> f64 {
    std::fs::metadata(p).and_then(|m| m.modified()).ok().and_then(|t| t.duration_since(UNIX_EPOCH).ok()).map(|d| d.as_millis() as f64).unwrap_or(0.0)
}

fn data_url(file: &Path, mime: &str) -> Option<String> {
    let bytes = std::fs::read(file).ok()?;
    Some(format!("data:{mime};base64,{}", base64::engine::general_purpose::STANDARD.encode(bytes)))
}

pub fn list_worlds(id: &str) -> Vec<Value> {
    let saves = instance_dir(id).join("saves");
    let Ok(rd) = std::fs::read_dir(&saves) else { return vec![] };
    let mut out: Vec<(f64, Value)> = rd
        .flatten()
        .filter(|e| e.path().is_dir() && e.path().join("level.dat").exists())
        .map(|e| {
            let dir = e.path();
            let folder = e.file_name().to_string_lossy().to_string();
            let info = read_world_summary(&dir);
            let last = info.last_played.unwrap_or_else(|| mtime_ms(&dir.join("level.dat")));
            let mut v = json!({
                "folder": folder,
                "name": info.name.filter(|n| !n.is_empty()).unwrap_or_else(|| folder.clone()),
                "lastPlayed": last,
                "sizeMb": (dir_size(&dir) as f64 / 1024.0 / 1024.0 * 10.0).round() / 10.0,
                "hardcore": info.hardcore,
            });
            if let Some(g) = info.game_mode {
                v["gameMode"] = json!(g);
            }
            if let Some(icon) = data_url(&dir.join("icon.png"), "image/png") {
                v["icon"] = json!(icon);
            }
            (last, v)
        })
        .collect();
    out.sort_by(|a, b| b.0.partial_cmp(&a.0).unwrap_or(std::cmp::Ordering::Equal));
    out.into_iter().map(|(_, v)| v).collect()
}

/// Ordner einer Welt; nur direkte Unterordner von saves mit level.dat
pub fn world_dir(id: &str, folder: &str) -> R<PathBuf> {
    if folder.contains(['/', '\\']) || folder == ".." || folder.is_empty() {
        return err("Welt nicht gefunden");
    }
    let dir = instance_dir(id).join("saves").join(folder);
    if !dir.join("level.dat").exists() {
        return err("Welt nicht gefunden");
    }
    Ok(dir)
}

pub fn list_screenshots(id: &str) -> Vec<Value> {
    let dir = instance_dir(id).join("screenshots");
    let Ok(rd) = std::fs::read_dir(&dir) else { return vec![] };
    let mut files: Vec<(f64, String)> = rd
        .flatten()
        .filter(|e| e.file_name().to_string_lossy().to_lowercase().ends_with(".png"))
        .map(|e| (mtime_ms(&e.path()), e.file_name().to_string_lossy().to_string()))
        .collect();
    files.sort_by(|a, b| b.0.partial_cmp(&a.0).unwrap_or(std::cmp::Ordering::Equal));
    files
        .into_iter()
        .take(24)
        .filter_map(|(time, f)| Some(json!({ "file": f, "time": time, "dataUrl": data_url(&dir.join(&f), "image/png")? })))
        .collect()
}

pub fn screenshot_path(id: &str, file: &str) -> R<PathBuf> {
    let name = Path::new(file).file_name().map(|s| s.to_string_lossy().to_string()).unwrap_or_default();
    let p = instance_dir(id).join("screenshots").join(name);
    if !p.to_string_lossy().to_lowercase().ends_with(".png") || !p.exists() {
        return err("Screenshot nicht gefunden");
    }
    Ok(p)
}

pub fn instance_stats(id: &str) -> Value {
    let dir = instance_dir(id);
    let count = |sub: &str, ext: &str| -> usize {
        std::fs::read_dir(dir.join(sub)).map(|rd| rd.flatten().filter(|e| e.file_name().to_string_lossy().to_lowercase().ends_with(ext)).count()).unwrap_or(0)
    };
    json!({
        "mods": count("mods", ".jar"),
        "resourcepacks": count("resourcepacks", ".zip"),
        "shaders": count("shaderpacks", ".zip"),
        "datapacks": count("datapacks", ".zip"),
        "worlds": list_worlds(id).len(),
        "screenshots": count("screenshots", ".png"),
        "sizeMb": (dir_size(&dir) as f64 / 1024.0 / 1024.0).round(),
    })
}

pub fn delete_instance(id: &str) -> R<()> {
    let inst = get_instance(id)?;
    if flag(&inst, "isDefault") {
        return err("Die DeuClient-Instanz kann nicht gelöscht werden.");
    }
    std::fs::remove_dir_all(instance_dir(id))?;
    Ok(())
}

pub fn open_instance_folder(id: &str, sub: Option<&str>) -> R<()> {
    let dir = match sub {
        Some(sub) if !sub.is_empty() && !sub.contains("..") => instance_dir(id).join(sub),
        _ => instance_dir(id),
    };
    std::fs::create_dir_all(&dir)?;
    let _ = opener::open(dir);
    Ok(())
}

/// Legt beim ersten Start das Standard-Modpack "DeuClient" (Fabric) an bzw. hebt es auf die aktuelle Version.
pub fn ensure_default_instance() -> R<Inst> {
    let file = instance_dir(DEFAULT_INSTANCE_ID).join("instance.json");
    if file.exists() {
        let inst = get_instance(DEFAULT_INSTANCE_ID)?;
        if inst.get("deuVersion").and_then(|v| v.as_i64()).unwrap_or(0) < DEFAULT_PACK_VERSION {
            let mut migrated = update_instance(&s(&inst, "id"), &json!({ "mcVersion": DEFAULT_MC_VERSION, "loader": "fabric" }))?;
            migrated.insert("deuVersion".into(), json!(DEFAULT_PACK_VERSION));
            migrated.insert("description".into(), json!(DEFAULT_DESCRIPTION));
            save_instance(&migrated)?;
            return Ok(migrated);
        }
        if s(&inst, "name") == "DivineSMP" || s(&inst, "description") != DEFAULT_DESCRIPTION {
            let mut m = inst.clone();
            if s(&inst, "name") == "DivineSMP" {
                m.insert("name".into(), json!("DeuClient"));
            }
            m.insert("description".into(), json!(DEFAULT_DESCRIPTION));
            save_instance(&m)?;
            return Ok(m);
        }
        save_instance(&inst)?;
        return Ok(inst);
    }
    let mut created = Inst::new();
    for (k, v) in [
        ("deuVersion", json!(DEFAULT_PACK_VERSION)),
        ("description", json!(DEFAULT_DESCRIPTION)),
        ("id", json!(DEFAULT_INSTANCE_ID)),
        ("name", json!("DeuClient")),
        ("mcVersion", json!(DEFAULT_MC_VERSION)),
        ("loader", json!("fabric")),
        ("icon", json!("deu")),
        ("created", json!(now_ms())),
        ("isDefault", json!(true)),
    ] {
        created.insert(k.into(), v);
    }
    save_instance(&created)?;
    apply_profile_template(&created);
    Ok(created)
}
