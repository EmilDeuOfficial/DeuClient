//! Automatische Updates ueber GitHub Releases. Am Release haengt nur der Installer: Version, Download-Adresse und
//! SHA-256-Pruefsumme kommen aus der GitHub-API. Beim Start wird sofort gesucht (der Ladebildschirm laedt ein Update,
//! installiert es still und startet neu). Spaeter alle paar Stunden im Hintergrund, installiert wird beim Beenden
//! (oder sofort per Knopf). Nur in der installierten Version aktiv, nicht in der Entwicklung.

use crate::errors::{friendly, R};
use crate::events::{emit, APP};
use crate::net::{download_file, fetch_json_with, DownloadTask, CLIENT};
use crate::paths::PATHS;
use crate::store::{read_json, write_json};
use once_cell::sync::Lazy;
use parking_lot::Mutex;
use regex::Regex;
use serde_json::{json, Value};
use std::path::PathBuf;

const RETRY_MS: f64 = 60.0 * 60.0 * 1000.0;
const REPO: &str = "EmilDeuOfficial/DeuClient";
const INSTALLER: &str = "DeuClient-Setup.exe";
const MSG_NO_INSTALLER: &str = "Das neue Release hat keinen prüfbaren Installer.";

static STATUS: Lazy<Mutex<Value>> = Lazy::new(|| Mutex::new(json!({ "state": "idle" })));
static INSTALLER_PATH: Lazy<Mutex<Option<PathBuf>>> = Lazy::new(Default::default);
static RESTART: Lazy<Mutex<bool>> = Lazy::new(Default::default);
static STARTED: Lazy<Mutex<bool>> = Lazy::new(Default::default);

fn packaged() -> bool {
    !cfg!(debug_assertions)
}

fn set(next: Value) {
    *STATUS.lock() = next.clone();
    emit("update:status", next);
}

pub fn status() -> Value {
    STATUS.lock().clone()
}

fn update_dir() -> PathBuf {
    PATHS.cache.join("update")
}

fn parse_version(text: &str) -> Option<[u32; 3]> {
    let c = Regex::new(r"^v?(\d+)\.(\d+)(?:\.(\d+))?$").unwrap().captures(text.trim())?;
    Some([c[1].parse().ok()?, c[2].parse().ok()?, c.get(3).and_then(|m| m.as_str().parse().ok()).unwrap_or(0)])
}

fn is_newer(a: [u32; 3], b: [u32; 3]) -> bool {
    a > b
}

fn app_version() -> String {
    APP.get().map(|a| a.package_info().version.to_string()).unwrap_or_default()
}

async fn latest_release() -> R<Option<Value>> {
    let url = format!("https://api.github.com/repos/{REPO}/releases/latest");
    match fetch_json_with::<Value>(&url, CLIENT.get(&url).header("Accept", "application/vnd.github+json").timeout(std::time::Duration::from_secs(20))).await {
        Ok(v) => Ok(Some(v)),
        Err(e) if e.status == Some(404) => Ok(None),
        Err(e) => Err(e),
    }
}

async fn download(release: &Value, version: &str) -> R<PathBuf> {
    let asset = release["assets"].as_array().and_then(|a| a.iter().find(|x| x["name"] == INSTALLER)).cloned();
    let Some(asset) = asset else { return crate::errors::err(MSG_NO_INSTALLER) };
    let sha256 = Regex::new(r"(?i)^sha256:([0-9a-f]{64})$").unwrap().captures(asset["digest"].as_str().unwrap_or("")).map(|c| c[1].to_string());
    let url = asset["browser_download_url"].as_str().unwrap_or("").to_string();
    // ohne Pruefsumme oder von einer fremden Adresse wird nichts ausgefuehrt
    let Some(sha256) = sha256.filter(|_| url.starts_with(&format!("https://github.com/{REPO}/releases/download/"))) else {
        return crate::errors::err(MSG_NO_INSTALLER);
    };
    let dest = update_dir().join(format!("DeuClient-Setup-{version}.exe"));
    let size = asset["size"].as_f64().unwrap_or(1.0).max(1.0);
    let part = PathBuf::from(format!("{}.part", dest.display()));
    let ver = version.to_string();
    let poll = tokio::spawn(async move {
        let mut last = -1i64;
        loop {
            tokio::time::sleep(std::time::Duration::from_millis(500)).await;
            if let Ok(m) = std::fs::metadata(&part) {
                let pct = ((m.len() as f64 / size) * 100.0).round().min(99.0) as i64;
                if pct != last {
                    last = pct;
                    set(json!({ "state": "downloading", "version": ver, "percent": pct }));
                }
            }
        }
    });
    let mut task = DownloadTask::new(url, dest.clone());
    task.sha256 = Some(sha256);
    let r = download_file(&task).await;
    poll.abort();
    r?;
    Ok(dest)
}

pub async fn check_for_updates() -> Value {
    if !packaged() {
        set(json!({ "state": "none", "error": "Updates gibt es nur in der installierten Version." }));
        return status();
    }
    {
        let st = STATUS.lock().clone();
        if ["checking", "downloading", "ready"].contains(&st["state"].as_str().unwrap_or("")) {
            return st;
        }
    }
    set(json!({ "state": "checking" }));
    let result: R<()> = async {
        let release = latest_release().await?;
        let next = release.as_ref().and_then(|r| parse_version(r["tag_name"].as_str().unwrap_or("")));
        let current = parse_version(&app_version());
        match (release, next, current) {
            (Some(rel), Some(n), Some(c)) if is_newer(n, c) => {
                let version = format!("{}.{}.{}", n[0], n[1], n[2]);
                set(json!({ "state": "downloading", "version": version, "percent": 0 }));
                let file = download(&rel, &version).await?;
                *INSTALLER_PATH.lock() = Some(file);
                set(json!({ "state": "ready", "version": version }));
            }
            _ => {
                let _ = std::fs::remove_dir_all(update_dir());
                set(json!({ "state": "none" }));
            }
        }
        Ok(())
    }
    .await;
    if let Err(e) = result {
        eprintln!("[update] {}", e.msg);
        let limited = e.status == Some(403) || e.status == Some(429);
        set(json!({ "state": "error", "error": friendly(if limited { "HTTP 429" } else { &e.msg }) }));
    }
    status()
}

/// Startet den Installer losgeloest vom Launcher (still) und danach den Launcher neu, wenn gewuenscht
/// Startet den Installer losgeloest vom Launcher, still (wie der alte Updater). Mit `restart` startet der Installer
/// den Launcher danach selbst (--force-run, siehe NSIS_HOOK_POSTINSTALL in nsis/theme.nsh). Der Installer beendet
/// den laufenden Launcher, falls er noch offen ist.
fn run_installer(file: &PathBuf, restart: bool) {
    let mut cmd = std::process::Command::new(file);
    cmd.arg("--updated").arg("/S");
    if restart {
        cmd.arg("--force-run");
    }
    crate::util::hide(&mut cmd);
    #[cfg(windows)]
    {
        use std::os::windows::process::CommandExt;
        cmd.creation_flags(crate::util::CREATE_NO_WINDOW | 0x0000_0008); // DETACHED_PROCESS
    }
    if let Err(e) = cmd.spawn() {
        eprintln!("[update] {e}");
    }
}

/// Wird beim Beenden aufgerufen: ein geladenes Update wird jetzt installiert
pub fn on_exit() {
    let file = INSTALLER_PATH.lock().clone();
    if let Some(f) = file.filter(|f| f.exists()) {
        run_installer(&f, *RESTART.lock());
    }
}

/// Installiert ein bereits geladenes Update sofort (App startet neu)
pub fn install_update() {
    if status()["state"] != "ready" {
        return;
    }
    *RESTART.lock() = true;
    if let Some(app) = APP.get() {
        app.exit(0);
    }
}

/// Installiert das im Ladebildschirm geladene Update und startet neu. false: nichts zu tun, weiter in den Launcher.
pub fn install_at_startup() -> bool {
    let st = status();
    let Some(version) = st["version"].as_str().filter(|_| st["state"] == "ready") else { return false };
    let marker = PATHS.cache.join("update-attempt.json");
    if let Some(last) = read_json(&marker) {
        if last["version"] == version && crate::instances::now_ms() - last["at"].as_f64().unwrap_or(0.0) < RETRY_MS {
            return false;
        }
    }
    let _ = write_json(&marker, &json!({ "version": version, "at": crate::instances::now_ms() }));
    install_update();
    true
}

pub fn init() {
    if !packaged() || std::mem::replace(&mut *STARTED.lock(), true) {
        return;
    }
    // sofort: der Ladebildschirm wartet darauf (Zustand ist ab jetzt "checking")
    tauri::async_runtime::spawn(async {
        check_for_updates().await;
        loop {
            tokio::time::sleep(std::time::Duration::from_secs(4 * 60 * 60)).await;
            check_for_updates().await;
        }
    });
}
