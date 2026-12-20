//! Eigene Capes aus dem Launcher-Shop (Cape-Editor / Upload) und die gewaehlte Kosmetik.
//!   capes/<id>.png  gespeicherte Capes (64x32 oder ein Vielfaches)
//! "Anlegen" schreibt die Auswahl in jedes Modpack mit DeuCore (config/deucore.json und config/deucore/custom_cape.png).

use crate::deucore::managed_mods_for;
use crate::errors::{err, R};
use crate::instances::{instance_dir, list_instances, s, Inst};
use crate::paths::PATHS;
use crate::store::{read_json, write_json};
use base64::Engine;
use serde_json::{json, Map, Value};
use std::path::PathBuf;

fn capes_dir() -> PathBuf {
    PATHS.data.join("capes")
}
fn state_file() -> PathBuf {
    PATHS.data.join("cosmetics.json")
}
const MAX_BYTES: usize = 8 * 1024 * 1024;

fn png_size(buf: &[u8]) -> R<(u32, u32)> {
    const SIG: [u8; 8] = [0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a];
    if buf.len() < 24 || buf[..8] != SIG {
        return err("Keine gültige PNG-Datei.");
    }
    Ok((u32::from_be_bytes(buf[16..20].try_into().unwrap()), u32::from_be_bytes(buf[20..24].try_into().unwrap())))
}

fn safe_name(id: &str) -> String {
    std::path::Path::new(id).file_name().map(|s| s.to_string_lossy().to_string()).unwrap_or_default()
}

pub fn list_capes() -> Vec<Value> {
    let Ok(rd) = std::fs::read_dir(capes_dir()) else { return vec![] };
    let mut out: Vec<(f64, Value)> = rd
        .flatten()
        .filter(|e| e.file_name().to_string_lossy().ends_with(".png"))
        .filter_map(|e| {
            let file = e.path();
            let id = e.file_name().to_string_lossy().trim_end_matches(".png").to_string();
            let meta = read_json(&file.with_extension("json")).unwrap_or(Value::Null);
            let bytes = std::fs::read(&file).ok()?;
            let created = std::fs::metadata(&file).and_then(|m| m.modified()).ok()?.duration_since(std::time::UNIX_EPOCH).ok()?.as_millis() as f64;
            Some((created, json!({
                "id": id,
                "name": meta["name"].as_str().unwrap_or(&id),
                "dataUrl": format!("data:image/png;base64,{}", base64::engine::general_purpose::STANDARD.encode(bytes)),
                "created": created
            })))
        })
        .collect();
    out.sort_by(|a, b| b.0.partial_cmp(&a.0).unwrap_or(std::cmp::Ordering::Equal));
    out.into_iter().map(|(_, v)| v).collect()
}

/// Speichert ein Cape; mit id wird ein vorhandenes ueberschrieben (Bearbeiten)
pub fn save_cape(name: &str, png_base64: &str, existing: Option<&str>) -> R<Value> {
    let data = png_base64.trim_start_matches("data:image/png;base64,");
    let buf = base64::engine::general_purpose::STANDARD.decode(data)?;
    let (w, h) = png_size(&buf)?;
    if !(w >= 64 && w <= 2048 && w % 64 == 0 && h == w / 2) {
        return err(format!("Cape muss 64×32 Pixel oder ein Vielfaches davon groß sein (ist {w}×{h})."));
    }
    if buf.len() > MAX_BYTES {
        return err("Cape-Datei ist zu groß (max. 8 MB).");
    }
    std::fs::create_dir_all(capes_dir())?;
    let id = match existing.map(safe_name) {
        Some(e) if !e.is_empty() && capes_dir().join(format!("{e}.png")).exists() => e,
        _ => format!("cape-{}", radix36(crate::instances::now_ms() as u64)),
    };
    std::fs::write(capes_dir().join(format!("{id}.png")), &buf)?;
    let clean: String = name.trim().chars().take(32).collect();
    write_json(&capes_dir().join(format!("{id}.json")), &json!({ "name": if clean.is_empty() { "Mein Cape".to_string() } else { clean } }))?;
    if existing.is_some() {
        let eq = get_equipped();
        if eq["cape"] == format!("custom:{id}") {
            equip(&eq)?;
        }
    }
    Ok(list_capes().into_iter().find(|c| c["id"] == id.as_str()).unwrap_or(Value::Null))
}

fn radix36(mut n: u64) -> String {
    const D: &[u8] = b"0123456789abcdefghijklmnopqrstuvwxyz";
    if n == 0 {
        return "0".into();
    }
    let mut out = Vec::new();
    while n > 0 {
        out.push(D[(n % 36) as usize]);
        n /= 36;
    }
    out.reverse();
    String::from_utf8(out).unwrap()
}

pub fn delete_cape(id: &str) -> R<()> {
    let safe = safe_name(id);
    let _ = std::fs::remove_file(capes_dir().join(format!("{safe}.png")));
    let _ = std::fs::remove_file(capes_dir().join(format!("{safe}.json")));
    let st = get_equipped();
    if st["cape"] == format!("custom:{safe}") {
        equip(&json!({ "cape": "", "wings": st["wings"] }))?;
    }
    Ok(())
}

pub fn get_equipped() -> Value {
    let mut st = read_json(&state_file()).unwrap_or_else(|| json!({ "cape": "", "wings": "" }));
    let cape = st["cape"].as_str().unwrap_or("").to_string();
    let wings = st["wings"].as_str().unwrap_or("").to_string();
    if ["divine", "divinesmp", "deu", "deusmp"].contains(&cape.as_str()) {
        st["cape"] = json!("");
    }
    if ["divine", "deu"].contains(&wings.as_str()) {
        st["wings"] = json!("");
    }
    st
}

/// Auswahl in alle Modpacks mit DeuCore schreiben. Gibt die Anzahl der Modpacks zurueck.
pub fn equip(sel: &Value) -> R<usize> {
    // die im Spiel eingestellte Fluegelgroesse bleibt erhalten, wenn der Shop nur Cape oder Fluegel wechselt
    let mut sel = sel.clone();
    let saved = get_equipped();
    for key in ["wingScale", "elytraChoice", "auraChoice"] {
        if sel.get(key).is_none() {
            if let Some(value) = saved.get(key).cloned() {
                sel[key] = value;
            }
        }
    }
    let sel = &sel;
    write_json(&state_file(), sel)?;
    let mut count = 0;
    for inst in list_instances() {
        let Value::Object(inst) = inst else { continue };
        if !managed_mods_for(&inst).iter().any(|m| m["core"] == true) {
            continue;
        }
        write_to_instance(&inst, sel)?;
        count += 1;
    }
    Ok(count)
}

fn write_to_instance(inst: &Inst, sel: &Value) -> R<()> {
    let config_dir = instance_dir(&s(inst, "id")).join("config");
    let cfg_file = config_dir.join("deucore.json");
    let mut cfg: Map<String, Value> = match read_json(&cfg_file) {
        Some(Value::Object(m)) => m,
        _ => Map::new(),
    };
    let cape = sel["cape"].as_str().unwrap_or("");
    if let Some(id) = cape.strip_prefix("custom:") {
        let src = capes_dir().join(format!("{}.png", safe_name(id)));
        if !src.exists() {
            return err("Cape nicht gefunden.");
        }
        let dst = config_dir.join("deucore").join("custom_cape.png");
        std::fs::create_dir_all(dst.parent().unwrap())?;
        std::fs::copy(src, dst)?;
        cfg.insert("cape".into(), json!("custom"));
    } else {
        cfg.insert("cape".into(), json!(cape));
    }
    cfg.insert("wings".into(), json!(sel["wings"].as_str().unwrap_or("")));
    if let Some(scale) = sel["wingScale"].as_f64() {
        cfg.insert("wingScale".into(), json!(scale.clamp(0.5, 1.5)));
    }
    // nur was man im Spiel wirklich umgeschaltet hat, gilt fuer alle Modpacks
    for (choice, key) in [("elytraChoice", "elytraWings"), ("auraChoice", "auraParticles")] {
        if let Some(on) = sel[choice].as_bool() {
            cfg.insert(key.into(), json!(on));
        }
    }
    write_json(&cfg_file, &Value::Object(cfg))?;
    Ok(())
}

/// Vor dem Start: die gemeinsame Auswahl in dieses Modpack schreiben
pub fn apply_to_instance(inst: &Inst) {
    if !managed_mods_for(inst).iter().any(|m| m["core"] == true) {
        return;
    }
    if state_file().exists() {
        let _ = write_to_instance(inst, &get_equipped());
    }
}
