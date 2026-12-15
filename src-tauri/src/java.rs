//! Java-Verwaltung: sucht installierte Versionen und laedt bei Bedarf die passende Temurin-JRE (Adoptium).

use crate::errors::{err, R};
use crate::net::{download_file, fetch_json, DownloadTask};
use crate::paths::PATHS;
use crate::util::hide;
use regex::Regex;
use serde_json::{json, Value};
use std::path::{Path, PathBuf};
use std::process::Command;

const EXE: &str = "javaw.exe";

#[derive(Clone)]
pub struct JavaInstall {
    pub path: String,
    pub major: i64,
    pub version: String,
    pub source: String,
}

impl JavaInstall {
    pub fn to_json(&self) -> Value {
        json!({ "path": self.path, "major": self.major, "version": self.version, "source": self.source })
    }
}

fn parse_major(v: &str) -> i64 {
    let parts: Vec<i64> = v.split(['.', '_', '+', '-']).map(|x| x.parse().unwrap_or(0)).collect();
    if parts.first() == Some(&1) {
        *parts.get(1).unwrap_or(&0)
    } else {
        *parts.first().unwrap_or(&0)
    }
}

fn read_release(home: &Path) -> Option<(String, i64)> {
    let txt = std::fs::read_to_string(home.join("release")).ok()?;
    let v = Regex::new(r#"JAVA_VERSION="([^"]+)""#).unwrap().captures(&txt)?.get(1)?.as_str().to_string();
    let major = parse_major(&v);
    Some((v, major))
}

fn probe_binary(bin: &Path) -> Option<(String, i64)> {
    let java = PathBuf::from(bin.to_string_lossy().replace("javaw.exe", "java.exe"));
    let mut cmd = Command::new(java);
    cmd.arg("-version");
    hide(&mut cmd);
    let out = cmd.output().ok()?;
    let text = String::from_utf8_lossy(&out.stderr).to_string();
    let v = Regex::new(r#"version "([^"]+)""#).unwrap().captures(&text)?.get(1)?.as_str().to_string();
    let major = parse_major(&v);
    Some((v, major))
}

fn inspect(bin: &Path, source: &str) -> Option<JavaInstall> {
    if !bin.exists() {
        return None;
    }
    let home = bin.parent()?.parent()?.to_path_buf();
    let (version, major) = read_release(&home).or_else(|| probe_binary(bin))?;
    Some(JavaInstall { path: bin.to_string_lossy().to_string(), major, version, source: source.into() })
}

pub async fn find_java_installs() -> Vec<JavaInstall> {
    tokio::task::spawn_blocking(find_blocking).await.unwrap_or_default()
}

fn find_blocking() -> Vec<JavaInstall> {
    let mut candidates: Vec<(String, PathBuf, String)> = Vec::new();
    let mut add = |bin: PathBuf, source: &str| {
        let key = bin.to_string_lossy().to_lowercase();
        if !candidates.iter().any(|c| c.0 == key) {
            candidates.push((key, bin, source.to_string()));
        }
    };
    if let Ok(rd) = std::fs::read_dir(&PATHS.runtime) {
        for e in rd.flatten() {
            add(e.path().join("bin").join(EXE), "DeuClient");
        }
    }
    if let Ok(h) = std::env::var("JAVA_HOME") {
        add(PathBuf::from(h).join("bin").join(EXE), "JAVA_HOME");
    }
    let mut roots: Vec<PathBuf> = ["ProgramFiles", "ProgramFiles(x86)"].iter().filter_map(|k| std::env::var(k).ok()).map(PathBuf::from).collect();
    if let Ok(l) = std::env::var("LOCALAPPDATA") {
        roots.push(PathBuf::from(&l).join("Programs"));
    }
    let vendors = ["Java", "Eclipse Adoptium", "Eclipse Foundation", "AdoptOpenJDK", "Microsoft", "Zulu", "BellSoft", "Amazon Corretto", "Semeru", "GraalVM"];
    for root in &roots {
        for vendor in vendors {
            if let Ok(rd) = std::fs::read_dir(root.join(vendor)) {
                for e in rd.flatten() {
                    add(e.path().join("bin").join(EXE), vendor);
                }
            }
        }
    }
    if let Ok(l) = std::env::var("LOCALAPPDATA") {
        let rt = PathBuf::from(l).join("Packages").join("Microsoft.4297127D64EC6_8wekyb3d8bbwe").join("LocalCache").join("Local").join("runtime");
        if let Ok(rd) = std::fs::read_dir(&rt) {
            for e in rd.flatten() {
                let comp = e.file_name().to_string_lossy().to_string();
                add(rt.join(&comp).join("windows-x64").join(&comp).join("bin").join(EXE), "Minecraft Launcher");
            }
        }
    }
    if let Ok(path) = std::env::var("PATH") {
        for dir in std::env::split_paths(&path) {
            add(dir.join(EXE), "PATH");
        }
    }
    let mut seen = std::collections::HashSet::new();
    candidates
        .into_iter()
        .filter_map(|(_, bin, source)| inspect(&bin, &source))
        .filter(|j| seen.insert(format!("{}|{}", j.version, j.source)))
        .collect()
}

/// Waehlt eine passende Java-Version: bevorzugt exakt die verlangte Hauptversion, sonst die kleinste neuere
pub async fn find_java_for(major: i64) -> Option<JavaInstall> {
    let installs = find_java_installs().await;
    if let Some(j) = installs.iter().find(|j| j.major == major) {
        return Some(j.clone());
    }
    if major <= 8 {
        return None;
    }
    let mut newer: Vec<&JavaInstall> = installs.iter().filter(|j| j.major > major).collect();
    newer.sort_by_key(|j| j.major);
    newer.first().map(|j| (*j).clone())
}

/// Laedt Eclipse Temurin (JRE) fuer die gewuenschte Hauptversion und entpackt sie
pub async fn download_temurin(major: i64, on_progress: impl Fn(&str, f64) + Send + Sync) -> R<JavaInstall> {
    on_progress(&format!("Suche Temurin {major} ..."), -1.0);
    let api = format!("https://api.adoptium.net/v3/assets/latest/{major}/hotspot?architecture=x64&image_type=jre&os=windows&vendor=eclipse");
    let mut assets: Vec<Value> = fetch_json(&api).await?;
    if assets.is_empty() {
        assets = fetch_json(&api.replace("image_type=jre", "image_type=jdk")).await?;
    }
    if assets.is_empty() {
        return err(format!("Keine Temurin-Version {major} für Windows gefunden"));
    }
    let pkg = &assets[0]["binary"]["package"];
    let name = pkg["name"].as_str().unwrap_or("java.zip").to_string();
    let size = pkg["size"].as_u64().unwrap_or(0);
    let zip_file = PATHS.cache.join(&name);
    on_progress(&format!("Lade Java {major} herunter ({} MB) ...", size / 1024 / 1024), 0.3);
    let mut task = DownloadTask::new(pkg["link"].as_str().unwrap_or(""), zip_file.clone());
    task.sha256 = pkg["checksum"].as_str().map(|s| s.to_string());
    download_file(&task).await?;

    on_progress(&format!("Entpacke Java {major} ..."), 0.8);
    let target = PATHS.runtime.join(format!("java-{major}"));
    let tmp = PATHS.runtime.join(format!("java-{major}-tmp"));
    let (zf, t, tg) = (zip_file.clone(), tmp.clone(), target.clone());
    tokio::task::spawn_blocking(move || -> R<()> {
        let _ = std::fs::remove_dir_all(&tg);
        let _ = std::fs::remove_dir_all(&t);
        let mut zip = zip::ZipArchive::new(std::fs::File::open(&zf)?)?;
        zip.extract(&t)?;
        let inner = std::fs::read_dir(&t)?.flatten().find(|d| d.path().join("bin").exists()).map(|d| d.path());
        std::fs::rename(inner.unwrap_or_else(|| t.clone()), &tg)?;
        let _ = std::fs::remove_dir_all(&t);
        let _ = std::fs::remove_file(&zf);
        Ok(())
    })
    .await
    .map_err(|e| crate::errors::AppError::new(e.to_string()))??;

    let bin = target.join("bin").join(EXE);
    match inspect(&bin, "DeuClient") {
        Some(j) => {
            on_progress(&format!("Java {major} bereit"), 1.0);
            Ok(j)
        }
        None => err("Java wurde heruntergeladen, konnte aber nicht gestartet werden"),
    }
}
