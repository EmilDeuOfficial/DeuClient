//! Mod-Loader neben Fabric: Quilt, Forge und NeoForge.
//! Quilt liefert wie Fabric fertige Profile. Forge und NeoForge werden einmalig mit ihrem offiziellen Installer
//! in den gemeinsamen Ordner shared/ eingerichtet (Libraries und Version landen dort, danach startet DeuClient wie gewohnt).

use crate::errors::{err, AppError, R};
use crate::events::{emit, progress};
use crate::net::{download_file, fetch_json, DownloadTask};
use crate::paths::PATHS;
use crate::store::{read_json, write_json};
use serde_json::Value;
use tokio::io::{AsyncBufReadExt, BufReader};

const QUILT_META: &str = "https://meta.quiltmc.org/v3";
const NEOFORGE_VERSIONS: &str = "https://maven.neoforged.net/api/maven/versions/releases/net/neoforged/neoforge";
const FORGE_PROMOTIONS: &str = "https://files.minecraftforge.net/net/minecraftforge/forge/promotions_slim.json";

pub fn is_supported(loader: &str) -> bool {
    matches!(loader, "vanilla" | "fabric" | "quilt" | "forge" | "neoforge")
}

/// Loader, die mit einem Installer eingerichtet werden
pub fn needs_installer(loader: &str) -> bool {
    matches!(loader, "forge" | "neoforge")
}

pub fn display_name(loader: &str) -> &'static str {
    match loader {
        "fabric" => "Fabric",
        "quilt" => "Quilt",
        "forge" => "Forge",
        "neoforge" => "NeoForge",
        _ => "Vanilla",
    }
}

/* ---------------- NeoForge: Minecraft-Version aus der NeoForge-Version ---------------- */

/// "21.1.234" -> "1.21.1", "21.0.5" -> "1.21", "26.4.0.34-beta" -> "26.4", "26.1.2.5" -> "26.1.2"
fn neoforge_game(version: &str) -> Option<String> {
    let core = version.split('-').next()?;
    let parts: Vec<&str> = core.split('.').collect();
    let major: u32 = parts.first()?.parse().ok()?;
    let minor: u32 = parts.get(1)?.parse().ok()?;
    if major >= 26 {
        let patch: u32 = parts.get(2).and_then(|p| p.parse().ok()).unwrap_or(0);
        Some(if patch == 0 { format!("{major}.{minor}") } else { format!("{major}.{minor}.{patch}") })
    } else if major >= 20 {
        Some(if minor == 0 { format!("1.{major}") } else { format!("1.{major}.{minor}") })
    } else {
        None
    }
}

fn version_key(v: &str) -> Vec<u64> {
    v.split(|c: char| !c.is_ascii_digit()).filter(|p| !p.is_empty()).map(|p| p.parse().unwrap_or(0)).collect()
}

async fn neoforge_versions() -> R<Vec<String>> {
    let v: Value = fetch_json(NEOFORGE_VERSIONS).await?;
    Ok(v["versions"].as_array().cloned().unwrap_or_default().into_iter().filter_map(|x| x.as_str().map(|s| s.to_string())).collect())
}

async fn forge_promos() -> R<serde_json::Map<String, Value>> {
    let v: Value = fetch_json(FORGE_PROMOTIONS).await?;
    Ok(v["promos"].as_object().cloned().unwrap_or_default())
}

/* ---------------- Versionslisten fuer die Oberflaeche und den Start ---------------- */

/// Minecraft-Versionen, die der Loader unterstuetzt
pub async fn game_versions(loader: &str) -> R<Vec<String>> {
    let mut out: Vec<String> = match loader {
        "quilt" => {
            let list: Vec<Value> = fetch_json(&format!("{QUILT_META}/versions/game")).await?;
            list.into_iter().filter(|v| v["stable"] == true).filter_map(|v| v["version"].as_str().map(|s| s.to_string())).collect()
        }
        "neoforge" => {
            let mut set = std::collections::BTreeSet::new();
            for v in neoforge_versions().await? {
                if let Some(g) = neoforge_game(&v) {
                    set.insert(g);
                }
            }
            set.into_iter().collect()
        }
        "forge" => {
            let mut set = std::collections::BTreeSet::new();
            for k in forge_promos().await?.keys() {
                if let Some(g) = k.strip_suffix("-latest").or_else(|| k.strip_suffix("-recommended")) {
                    set.insert(g.to_string());
                }
            }
            set.into_iter().collect()
        }
        "fabric" => crate::versions::list_fabric_game_versions().await?.as_array().cloned().unwrap_or_default().into_iter().filter_map(|v| v.as_str().map(|s| s.to_string())).collect(),
        _ => return err(format!("Unbekannter Loader: {loader}")),
    };
    out.sort();
    out.dedup();
    Ok(out)
}

/// Neueste (bei Forge: empfohlene) Loader-Version fuer eine Minecraft-Version
pub async fn latest_version(loader: &str, mc: &str) -> R<String> {
    match loader {
        "quilt" => {
            let list: Vec<Value> = fetch_json(&format!("{QUILT_META}/versions/loader/{}", urlencoding::encode(mc))).await?;
            let stable = |v: &&Value| {
                let s = v["loader"]["version"].as_str().unwrap_or("");
                !s.contains("beta") && !s.contains("pre") && !s.contains("alpha")
            };
            match list.iter().find(stable).or(list.first()) {
                Some(v) => Ok(v["loader"]["version"].as_str().unwrap_or("").to_string()),
                None => err(format!("Quilt unterstützt Minecraft {mc} nicht")),
            }
        }
        "neoforge" => {
            let mut all: Vec<String> = neoforge_versions().await?.into_iter().filter(|v| neoforge_game(v).as_deref() == Some(mc)).collect();
            // Release-Versionen vor Beta-Versionen, jeweils die hoechste Nummer
            all.sort_by_key(|v| (!v.contains("beta"), version_key(v)));
            match all.pop() {
                Some(v) => Ok(v),
                None => err(format!("NeoForge unterstützt Minecraft {mc} nicht")),
            }
        }
        "forge" => {
            let promos = forge_promos().await?;
            let pick = promos.get(&format!("{mc}-recommended")).or_else(|| promos.get(&format!("{mc}-latest")));
            match pick.and_then(|v| v.as_str()) {
                Some(v) => Ok(v.to_string()),
                None => err(format!("Forge unterstützt Minecraft {mc} nicht")),
            }
        }
        _ => err(format!("Unbekannter Loader: {loader}")),
    }
}

/* ---------------- Quilt ---------------- */

pub async fn quilt_profile(mc: &str, loader_version: &str) -> R<Value> {
    let id = format!("quilt-loader-{loader_version}-{mc}");
    let file = PATHS.versions.join(&id).join(format!("{id}.json"));
    if !file.exists() {
        let profile: Value = fetch_json(&format!("{QUILT_META}/versions/loader/{}/{}/profile/json", urlencoding::encode(mc), urlencoding::encode(loader_version))).await?;
        write_json(&file, &profile)?;
    }
    read_json(&file).ok_or_else(|| AppError::new("Quilt-Profil beschädigt"))
}

/* ---------------- Forge und NeoForge ---------------- */

fn expected_ids(loader: &str, mc: &str, lv: &str) -> Vec<String> {
    match loader {
        "neoforge" => vec![format!("neoforge-{lv}")],
        _ => vec![format!("{mc}-forge-{lv}"), format!("{mc}-Forge{lv}"), format!("forge-{mc}-{lv}")],
    }
}

/// Nach der Installation die Version-JSON finden: erwartete Namen zuerst, sonst jede Version, die auf diese Minecraft-Version aufbaut
fn find_installed(loader: &str, mc: &str, lv: &str) -> Option<String> {
    for id in expected_ids(loader, mc, lv) {
        if PATHS.versions.join(&id).join(format!("{id}.json")).exists() {
            return Some(id);
        }
    }
    let marker = if loader == "neoforge" { "neoforge" } else { "forge" };
    for e in std::fs::read_dir(&PATHS.versions).ok()?.flatten() {
        let id = e.file_name().to_string_lossy().to_string();
        if !id.to_lowercase().contains(marker) || !id.contains(lv) {
            continue;
        }
        if let Some(j) = read_json(&e.path().join(format!("{id}.json"))) {
            if j["inheritsFrom"].as_str().map(|p| p == mc).unwrap_or(true) {
                return Some(id);
            }
        }
    }
    None
}

fn installer_url(loader: &str, mc: &str, lv: &str) -> String {
    if loader == "neoforge" {
        format!("https://maven.neoforged.net/releases/net/neoforged/neoforge/{lv}/neoforge-{lv}-installer.jar")
    } else {
        format!("https://maven.minecraftforge.net/net/minecraftforge/forge/{mc}-{lv}/forge-{mc}-{lv}-installer.jar")
    }
}

/// Liefert die Version-JSON von Forge/NeoForge; beim ersten Mal wird der Installer ausgefuehrt (dauert eine Weile)
pub async fn installed_version(loader: &str, mc: &str, lv: &str, java: &str) -> R<Value> {
    let id = match find_installed(loader, mc, lv) {
        Some(id) => id,
        None => {
            install(loader, mc, lv, java).await?;
            match find_installed(loader, mc, lv) {
                Some(id) => id,
                None => return err(format!("{} {lv} wurde installiert, aber die Versionsdatei wurde nicht gefunden", display_name(loader))),
            }
        }
    };
    read_json(&PATHS.versions.join(&id).join(format!("{id}.json"))).ok_or_else(|| AppError::new("Loader-Version beschädigt"))
}

async fn install(loader: &str, mc: &str, lv: &str, java: &str) -> R<()> {
    let name = display_name(loader);
    let note = |text: &str, pct: f64| emit("launch:progress", progress("loader", text, pct, None));
    note(&format!("Lade {name}-Installer"), 0.07);
    let jar = PATHS.cache.join("installers").join(format!("{loader}-{mc}-{lv}-installer.jar"));
    download_file(&DownloadTask::new(installer_url(loader, mc, lv), jar.clone())).await?;

    // Ziel ist der gemeinsame Ordner (versions/ und libraries/ liegen direkt darin); der Installer verlangt ein Launcher-Profil
    let target = PATHS.versions.parent().map(|p| p.to_path_buf()).unwrap_or_else(|| PATHS.data.clone());
    std::fs::create_dir_all(&target)?;
    let profiles = target.join("launcher_profiles.json");
    if !profiles.exists() {
        std::fs::write(&profiles, r#"{"profiles":{},"version":3}"#)?;
    }

    note(&format!("Installiere {name} {lv} (nur beim ersten Start, das dauert etwas)"), 0.1);
    let mut cmd = tokio::process::Command::new(java);
    cmd.arg("-jar").arg(&jar).arg("--installClient").arg(&target).current_dir(&target).stdout(std::process::Stdio::piped()).stderr(std::process::Stdio::piped()).stdin(std::process::Stdio::null());
    #[cfg(windows)]
    cmd.creation_flags(crate::util::CREATE_NO_WINDOW);
    let mut child = cmd.spawn()?;
    let lines: std::sync::Arc<parking_lot::Mutex<Vec<String>>> = Default::default();
    for stream in [child.stdout.take().map(|s| Box::pin(s) as std::pin::Pin<Box<dyn tokio::io::AsyncRead + Send>>), child.stderr.take().map(|s| Box::pin(s) as std::pin::Pin<Box<dyn tokio::io::AsyncRead + Send>>)].into_iter().flatten() {
        let lines = lines.clone();
        tokio::spawn(async move {
            let mut rd = BufReader::new(stream).lines();
            while let Ok(Some(l)) = rd.next_line().await {
                let l = l.trim().to_string();
                if l.is_empty() {
                    continue;
                }
                if l.len() < 160 {
                    emit("launch:progress", progress("loader", &format!("Installiere {name}"), 0.12, Some(&l)));
                }
                let mut v = lines.lock();
                v.push(l);
                if v.len() > 60 {
                    v.remove(0);
                }
            }
        });
    }
    let status = match tokio::time::timeout(std::time::Duration::from_secs(900), child.wait()).await {
        Ok(s) => s?,
        Err(_) => {
            let _ = child.kill().await;
            return err(format!("Die {name}-Installation hat zu lange gedauert"));
        }
    };
    if !status.success() {
        let tail = lines.lock().iter().rev().take(6).rev().cloned().collect::<Vec<_>>().join(" | ");
        return err(format!("Die {name}-Installation ist fehlgeschlagen: {tail}"));
    }
    Ok(())
}
