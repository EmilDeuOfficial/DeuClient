//! Vom Launcher verwaltete ("mitgelieferte") Mods: DeuCore fuer jede unterstuetzte Minecraft-Version.
//! Sie liegen unter resources/mods/<version>/ und werden vor jedem Start in passende Fabric-Modpacks kopiert.

use crate::errors::R;
use crate::instances::{flag, instance_dir, s, Inst};
use crate::net::hash_file;
use crate::paths::bundled_mods_dir;
use crate::store::{read_json, write_json};
use once_cell::sync::Lazy;
use regex::Regex;
use serde_json::{json, Value};
use std::path::Path;

pub const DEUCORE_FILE: &str = "DeuCore.jar";

static MANIFEST: Lazy<Value> = Lazy::new(|| read_json(&bundled_mods_dir().join("manifest.json")).unwrap_or_else(|| json!({ "deucore": {}, "versions": {} })));

fn version_cmp(a: &str, b: &str) -> std::cmp::Ordering {
    let p = |s: &str| s.split('.').map(|x| x.parse::<u64>().unwrap_or(0)).collect::<Vec<_>>();
    p(a).cmp(&p(b))
}

/// Fuer die Oberflaeche: DeuCore-Version + unterstuetzte Minecraft-Versionen
pub fn deucore_info() -> Value {
    let deucore = MANIFEST["deucore"].as_object().cloned().unwrap_or_default();
    if deucore.is_empty() {
        return Value::Null;
    }
    let re = Regex::new(r"^(\d+\.\d+)\.0$").unwrap();
    let mut mods: Vec<String> = Vec::new();
    for v in deucore.values() {
        let short = re.replace(v.as_str().unwrap_or(""), "$1").to_string();
        if !mods.contains(&short) {
            mods.push(short);
        }
    }
    let mut versions: Vec<String> = deucore.keys().cloned().collect();
    versions.sort_by(|a, b| version_cmp(a, b));
    json!({ "version": mods.join(", "), "minecraft": versions })
}

pub fn managed_mods_for(inst: &Inst) -> Vec<Value> {
    if s(inst, "loader") != "fabric" || flag(inst, "noDeu") {
        return vec![];
    }
    MANIFEST["versions"][s(inst, "mcVersion")].as_array().cloned().unwrap_or_default()
}

pub fn supports_deucore(inst: &Inst) -> bool {
    managed_mods_for(inst).iter().any(|m| m["core"] == true)
}

fn track_file(inst: &Inst) -> std::path::PathBuf {
    instance_dir(&s(inst, "id")).join("deu-managed.json")
}
fn removed_file(inst: &Inst) -> std::path::PathBuf {
    instance_dir(&s(inst, "id")).join("managed-removed.json")
}

fn str_list(v: Option<Value>) -> Vec<String> {
    v.and_then(|v| v.as_array().cloned()).unwrap_or_default().into_iter().filter_map(|x| x.as_str().map(|s| s.to_string())).collect()
}

pub fn removed_managed(inst: &Inst) -> Vec<String> {
    str_list(read_json(&removed_file(inst)))
}

pub async fn restore_managed(inst: &Inst, file: Option<&str>) -> R<()> {
    let next: Vec<String> = match file {
        Some(f) => removed_managed(inst).into_iter().filter(|x| x != f).collect(),
        None => vec![],
    };
    write_json(&removed_file(inst), &json!(next))?;
    sync_deucore(inst).await?;
    Ok(())
}

fn hash_or_empty(p: &Path) -> String {
    if p.exists() {
        hash_file(p, "sha1").unwrap_or_default()
    } else {
        String::new()
    }
}

/// Kopiert/aktualisiert die mitgelieferten Mods und entfernt nicht mehr passende. Liefert Statusmeldungen fuers Log.
pub async fn sync_deucore(inst: &Inst) -> R<String> {
    let inst = inst.clone();
    tokio::task::spawn_blocking(move || sync_blocking(&inst)).await.map_err(|e| crate::errors::AppError::new(e.to_string()))?
}

fn sync_blocking(inst: &Inst) -> R<String> {
    let mods_dir = instance_dir(&s(inst, "id")).join("mods");
    std::fs::create_dir_all(&mods_dir)?;
    let removed = removed_managed(inst);
    let wanted: Vec<Value> = managed_mods_for(inst).into_iter().filter(|m| !removed.contains(&m["file"].as_str().unwrap_or("").to_string())).collect();
    let wanted_files: Vec<String> = wanted.iter().filter_map(|m| m["file"].as_str().map(|s| s.to_string())).collect();
    let previous = str_list(read_json(&track_file(inst)));

    let stale_core = Regex::new(r"(?i)^(divinecore|deucore).*\.jar$").unwrap();
    let stale_mod = Regex::new(r"(?i)^(DiscordGlass|GlassScout|GlassHUD|SpotifyGlass).*\.jar$").unwrap();
    let spotify = Regex::new(r"(?i)^SpotifyControl.*\.jar$").unwrap();
    let has_core = wanted.iter().any(|m| m["core"] == true);
    for e in std::fs::read_dir(&mods_dir)?.flatten() {
        let f = e.file_name().to_string_lossy().to_string();
        let base = f.trim_end_matches(".disabled").to_string();
        let stale = (stale_core.is_match(&base) && base != DEUCORE_FILE) || stale_mod.is_match(&base);
        let stale_managed = previous.contains(&base) && !wanted_files.contains(&base);
        if stale || stale_managed {
            let _ = std::fs::remove_file(e.path());
        } else if spotify.is_match(&f) && has_core {
            let _ = std::fs::rename(e.path(), mods_dir.join(format!("{f}.disabled")));
        }
    }

    let mut changed: Vec<String> = Vec::new();
    for m in &wanted {
        let file = m["file"].as_str().unwrap_or("");
        let sub = m["dir"].as_str().map(|s| s.to_string()).unwrap_or_else(|| s(inst, "mcVersion"));
        let source = bundled_mods_dir().join(sub).join(file);
        if !source.exists() {
            continue;
        }
        let enabled = mods_dir.join(file);
        let disabled = mods_dir.join(format!("{file}.disabled"));
        let core = m["core"] == true;
        if core {
            let _ = std::fs::remove_file(&disabled);
        }
        let target = if !core && disabled.exists() { disabled } else { enabled };
        if hash_or_empty(&source) != hash_or_empty(&target) {
            std::fs::copy(&source, &target)?;
            changed.push(m["name"].as_str().unwrap_or(file).to_string());
        }
    }
    write_json(&track_file(inst), &json!(wanted_files))?;

    if flag(inst, "noDeu") {
        return Ok("Modpack ohne DeuClient-Mods".into());
    }
    if wanted.is_empty() {
        return Ok(if removed.is_empty() { "DeuCore: für diese Version nicht verfügbar".into() } else { "DeuCore: alle mitgelieferten Mods wurden entfernt".into() });
    }
    Ok(if changed.is_empty() {
        format!("DeuCore aktuell ({})", wanted.iter().filter_map(|m| m["name"].as_str()).collect::<Vec<_>>().join(", "))
    } else {
        format!("DeuCore aktualisiert: {}", changed.join(", "))
    })
}

/// Loescht eine mitgelieferte Mod und merkt sich das, damit sie nicht wieder hineinkopiert wird
pub fn remove_managed(inst: &Inst, file_name: &str) -> R<()> {
    let base = file_name.trim_end_matches(".disabled").to_string();
    let mods_dir = instance_dir(&s(inst, "id")).join("mods");
    let _ = std::fs::remove_file(mods_dir.join(&base));
    let _ = std::fs::remove_file(mods_dir.join(format!("{base}.disabled")));
    let mut list = removed_managed(inst);
    if !list.contains(&base) {
        list.push(base);
    }
    write_json(&removed_file(inst), &json!(list))?;
    Ok(())
}
