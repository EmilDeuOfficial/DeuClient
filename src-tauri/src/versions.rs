//! Mojang-Versionsdaten und Fabric-Meta: Manifest, Version-JSON, Fabric-Profil (mit der Vanilla-Version zusammengefuehrt).

use crate::errors::{err, R};
use crate::net::{download_file, fetch_json, DownloadTask};
use crate::paths::PATHS;
use crate::store::{read_json, write_json};
use once_cell::sync::Lazy;
use serde_json::{json, Value};
use tokio::sync::Mutex;

const MANIFEST_URL: &str = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json";
const FABRIC_META: &str = "https://meta.fabricmc.net/v2";

static MANIFEST: Lazy<Mutex<Option<Value>>> = Lazy::new(|| Mutex::new(None));

/// Laedt das Mojang-Versionsmanifest (mit Offline-Fallback aus dem Cache)
pub async fn get_manifest() -> R<Value> {
    let mut guard = MANIFEST.lock().await;
    if let Some(m) = guard.as_ref() {
        return Ok(m.clone());
    }
    let cache = PATHS.cache.join("version_manifest_v2.json");
    let m = match fetch_json::<Value>(MANIFEST_URL).await {
        Ok(m) => {
            let _ = write_json(&cache, &m);
            m
        }
        Err(e) => match read_json(&cache) {
            Some(c) => c,
            None => return Err(e),
        },
    };
    *guard = Some(m.clone());
    Ok(m)
}

pub async fn list_versions(include_snapshots: bool) -> R<Value> {
    let m = get_manifest().await?;
    let list: Vec<Value> = m["versions"]
        .as_array()
        .cloned()
        .unwrap_or_default()
        .into_iter()
        .filter(|v| v["type"] == "release" || (include_snapshots && v["type"] == "snapshot"))
        .map(|v| json!({ "id": v["id"], "type": v["type"], "releaseTime": v["releaseTime"] }))
        .collect();
    Ok(Value::Array(list))
}

/// Liefert die Vanilla-Version-JSON (lokal zwischengespeichert und per SHA1 geprueft)
pub async fn get_vanilla_version(id: &str) -> R<Value> {
    let file = PATHS.versions.join(id).join(format!("{id}.json"));
    let online: R<()> = async {
        let m = get_manifest().await?;
        let Some(entry) = m["versions"].as_array().and_then(|a| a.iter().find(|v| v["id"] == id)) else {
            return err(format!("Minecraft-Version {id} nicht gefunden"));
        };
        let task = DownloadTask::new(entry["url"].as_str().unwrap_or(""), file.clone()).sha1(entry["sha1"].as_str().map(|s| s.to_string()));
        download_file(&task).await?;
        Ok(())
    }
    .await;
    if let Err(e) = online {
        if !file.exists() {
            return Err(e);
        }
    }
    read_json(&file).ok_or_else(|| crate::errors::AppError::new("Versionsdatei beschädigt"))
}

/// Fabric: Minecraft-Versionen, die Fabric unterstuetzt
pub async fn list_fabric_game_versions() -> R<Value> {
    let list: Vec<Value> = fetch_json(&format!("{FABRIC_META}/versions/game")).await?;
    Ok(Value::Array(list.into_iter().filter(|v| v["stable"] == true).map(|v| v["version"].clone()).collect()))
}

/// Neueste stabile Fabric-Loader-Version fuer eine Minecraft-Version
pub async fn latest_fabric_loader(game: &str) -> R<String> {
    let list: Vec<Value> = fetch_json(&format!("{FABRIC_META}/versions/loader/{}", urlencoding::encode(game))).await?;
    if list.is_empty() {
        return err(format!("Fabric unterstützt Minecraft {game} nicht"));
    }
    let pick = list.iter().find(|l| l["loader"]["stable"] == true).unwrap_or(&list[0]);
    Ok(pick["loader"]["version"].as_str().unwrap_or("").to_string())
}

async fn get_fabric_profile(game: &str, loader: &str) -> R<Value> {
    let id = format!("fabric-loader-{loader}-{game}");
    let file = PATHS.versions.join(&id).join(format!("{id}.json"));
    if !file.exists() {
        let profile: Value = fetch_json(&format!(
            "{FABRIC_META}/versions/loader/{}/{}/profile/json",
            urlencoding::encode(game),
            urlencoding::encode(loader)
        ))
        .await?;
        write_json(&file, &profile)?;
    }
    read_json(&file).ok_or_else(|| crate::errors::AppError::new("Fabric-Profil beschädigt"))
}

/// "group:artifact[:classifier]" - Schluessel zum Entfernen doppelter Libraries
fn lib_key(name: &str) -> String {
    let p: Vec<&str> = name.split(':').collect();
    let group = p.first().copied().unwrap_or("");
    let artifact = p.get(1).copied().unwrap_or("");
    match p.get(3) {
        Some(c) => format!("{group}:{artifact}:{c}"),
        None => format!("{group}:{artifact}"),
    }
}

fn arr(v: &Value) -> Vec<Value> {
    v.as_array().cloned().unwrap_or_default()
}

/// Fabric-Profil und Vanilla-Version zu einer startbaren Version zusammenfuehren
fn merge_versions(child: &Value, parent: &Value) -> Value {
    let child_libs = arr(&child["libraries"]);
    let keys: std::collections::HashSet<String> = child_libs.iter().map(|l| lib_key(l["name"].as_str().unwrap_or(""))).collect();
    let mut libs = child_libs.clone();
    libs.extend(arr(&parent["libraries"]).into_iter().filter(|l| !keys.contains(&lib_key(l["name"].as_str().unwrap_or("")))));
    let mut out = parent.clone();
    out["id"] = child["id"].clone();
    out["mainClass"] = child["mainClass"].clone();
    out["libraries"] = Value::Array(libs);
    // Alte Versionen (bis 1.12) kennen nur minecraftArguments: dann kein arguments-Block anlegen, sonst fehlt der Klassenpfad
    if !(parent["arguments"].is_null() && child["arguments"].is_null()) {
        let mut game = arr(&parent["arguments"]["game"]);
        game.extend(arr(&child["arguments"]["game"]));
        let mut jvm = arr(&parent["arguments"]["jvm"]);
        jvm.extend(arr(&child["arguments"]["jvm"]));
        out["arguments"] = json!({ "game": game, "jvm": jvm });
    }
    if !child["minecraftArguments"].is_null() {
        out["minecraftArguments"] = child["minecraftArguments"].clone();
    }
    out["clientVersion"] = parent["id"].clone();
    out
}

/// Startbare Version fuer eine Instanz (Vanilla, Fabric, Quilt, Forge oder NeoForge).
/// java: fuer Forge/NeoForge noetig, falls der Installer noch laufen muss.
pub async fn resolve_version(mc: &str, loader: &str, loader_version: Option<&str>, java: &str) -> R<Value> {
    let vanilla = get_vanilla_version(mc).await?;
    if loader == "vanilla" {
        let mut v = vanilla.clone();
        v["clientVersion"] = vanilla["id"].clone();
        return Ok(v);
    }
    let given = loader_version.filter(|s| !s.is_empty()).map(|s| s.to_string());
    let child = match loader {
        "fabric" => {
            let lv = match given {
                Some(v) => v,
                None => latest_fabric_loader(mc).await?,
            };
            get_fabric_profile(mc, &lv).await?
        }
        "quilt" => {
            let lv = match given {
                Some(v) => v,
                None => crate::loaders::latest_version(loader, mc).await?,
            };
            crate::loaders::quilt_profile(mc, &lv).await?
        }
        "forge" | "neoforge" => {
            let lv = match given {
                Some(v) => v,
                None => crate::loaders::latest_version(loader, mc).await?,
            };
            crate::loaders::installed_version(loader, mc, &lv, java).await?
        }
        other => return err(format!("Unbekannter Loader: {other}")),
    };
    Ok(merge_versions(&child, &vanilla))
}
