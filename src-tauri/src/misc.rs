//! Kleinkram: Bilder nachladen, Zwischenspeicher leeren, Dateidialoge.

use crate::errors::{err, R};
use crate::instances::dir_size_pub;
use crate::net::CLIENT;
use crate::paths::PATHS;
use base64::Engine;
use serde_json::{json, Value};
use tauri::AppHandle;
use tauri_plugin_dialog::DialogExt;

/// Bild einer Mod-Beschreibung, das die Oberflaeche selbst nicht laden konnte
pub async fn image_data(url: &str) -> R<Value> {
    if !url.starts_with("https://") || url[8..].find('/').is_none() {
        return err("Nur https-Bilder");
    }
    let res = CLIENT.get(url).header("Accept", "image/*").timeout(std::time::Duration::from_secs(20)).send().await?;
    if !res.status().is_success() {
        return err(format!("HTTP {}", res.status().as_u16()));
    }
    let ty = res.headers().get("content-type").and_then(|v| v.to_str().ok()).unwrap_or("").split(';').next().unwrap_or("").trim().to_string();
    if !regex::Regex::new(r"^image/(png|jpeg|gif|webp|svg\+xml|avif|bmp)$").unwrap().is_match(&ty) {
        return err("Kein Bild");
    }
    let bytes = res.bytes().await?;
    if bytes.len() > 20 * 1024 * 1024 {
        return err("Bild zu gross");
    }
    Ok(json!(format!("data:{ty};base64,{}", base64::engine::general_purpose::STANDARD.encode(bytes))))
}

/// Zwischenspeicher und Logs leeren (Spielstaende, Modpacks und Accounts bleiben unberuehrt)
pub fn clear_cache() -> f64 {
    let mut bytes = 0u64;
    for dir in [&PATHS.cache, &PATHS.logs] {
        if let Ok(rd) = std::fs::read_dir(dir) {
            for e in rd.flatten() {
                let p = e.path();
                let size = if p.is_dir() { dir_size_pub(&p) } else { e.metadata().map(|m| m.len()).unwrap_or(0) };
                let ok = if p.is_dir() { std::fs::remove_dir_all(&p).is_ok() } else { std::fs::remove_file(&p).is_ok() };
                if ok {
                    bytes += size;
                }
            }
        }
    }
    (bytes as f64 / 1024.0 / 1024.0 * 10.0).round() / 10.0
}

pub async fn pick_file(app: &AppHandle, title: &str, filter_name: &str, exts: &[&str]) -> R<Value> {
    let (app, title, name, exts) = (app.clone(), title.to_string(), filter_name.to_string(), exts.iter().map(|s| s.to_string()).collect::<Vec<_>>());
    let picked = tokio::task::spawn_blocking(move || {
        let refs: Vec<&str> = exts.iter().map(|s| s.as_str()).collect();
        app.dialog().file().set_title(title).add_filter(name, &refs).blocking_pick_file()
    })
    .await
    .map_err(|e| crate::errors::AppError::new(e.to_string()))?;
    Ok(match picked.and_then(|p| p.into_path().ok()) {
        Some(p) => json!(p.to_string_lossy()),
        None => Value::Null,
    })
}

/// Meldet das Ende eines Downloads erst nach kurzer Pause als "idle", damit die Leiste nicht flackert
pub struct DownloadFlow;

static FLOW_GEN: std::sync::atomic::AtomicU64 = std::sync::atomic::AtomicU64::new(0);

impl DownloadFlow {
    pub fn start() -> Self {
        FLOW_GEN.fetch_add(1, std::sync::atomic::Ordering::SeqCst);
        DownloadFlow
    }
    pub fn finish(self) {
        let gen = FLOW_GEN.fetch_add(1, std::sync::atomic::Ordering::SeqCst) + 1;
        tokio::spawn(async move {
            tokio::time::sleep(std::time::Duration::from_millis(1500)).await;
            if FLOW_GEN.load(std::sync::atomic::Ordering::SeqCst) == gen {
                crate::events::emit("download:progress", crate::events::progress("idle", "", 1.0, None));
            }
        });
    }
}
