//! Zentrale Pfade des Launchers. Alle Daten liegen unter %APPDATA%\.deuclient (gleiches Format wie die Electron-Version).

use once_cell::sync::Lazy;
use std::path::{Path, PathBuf};

pub struct Paths {
    pub data: PathBuf,
    pub instances: PathBuf,
    pub versions: PathBuf,
    pub libraries: PathBuf,
    pub assets: PathBuf,
    pub natives: PathBuf,
    pub runtime: PathBuf,
    pub cache: PathBuf,
    pub logs: PathBuf,
    pub settings: PathBuf,
    pub accounts: PathBuf,
}

/// Entfernt das \\?\-Praefix, das canonicalize unter Windows liefert (Java und Mixin brauchen den normalen Pfad)
pub fn clean(p: PathBuf) -> PathBuf {
    let s = p.to_string_lossy().to_string();
    match s.strip_prefix(r"\\?\") {
        Some(rest) if !rest.starts_with("UNC") => PathBuf::from(rest),
        _ => p,
    }
}

fn resolve_data_dir() -> PathBuf {
    let custom = std::env::var("DEUCLIENT_DATA_DIR").ok().filter(|s| !s.is_empty());
    let appdata = dirs::data_dir().unwrap_or_else(|| PathBuf::from("."));
    let dir = custom.clone().map(PathBuf::from).unwrap_or_else(|| appdata.join(".deuclient"));
    if custom.is_none() && !dir.exists() {
        let legacy = appdata.join(".divinelauncher");
        if legacy.exists() {
            let _ = std::fs::rename(&legacy, &dir);
        }
    }
    let _ = std::fs::create_dir_all(&dir);
    std::fs::canonicalize(&dir).map(clean).unwrap_or(dir)
}

pub static PATHS: Lazy<Paths> = Lazy::new(|| {
    let data = resolve_data_dir();
    Paths {
        instances: data.join("instances"),
        versions: data.join("shared").join("versions"),
        libraries: data.join("shared").join("libraries"),
        assets: data.join("shared").join("assets"),
        natives: data.join("shared").join("natives"),
        runtime: data.join("runtime"),
        cache: data.join("cache"),
        logs: data.join("logs"),
        settings: data.join("settings.json"),
        accounts: data.join("accounts.json"),
        data,
    }
});

pub fn ensure_base_dirs() {
    let p = &*PATHS;
    for d in [&p.instances, &p.versions, &p.libraries, &p.assets, &p.natives, &p.runtime, &p.cache, &p.logs] {
        let _ = std::fs::create_dir_all(d);
    }
}

fn exe_dir() -> PathBuf {
    std::env::current_exe().ok().and_then(|p| p.parent().map(|p| p.to_path_buf())).unwrap_or_default()
}

/// Ordner einer mitgelieferten Ressource: neben der .exe (installiert) oder im Projekt (Entwicklung)
fn resource(name: &str) -> PathBuf {
    let installed = exe_dir().join(name);
    if installed.exists() {
        return installed;
    }
    let dev = Path::new(env!("CARGO_MANIFEST_DIR")).join("..").join("resources").join(name);
    clean(std::fs::canonicalize(&dev).unwrap_or(dev))
}

/// Eingebettete DeuCore-Mod (nur fuer Tests ueberschreibbar)
pub fn bundled_mods_dir() -> PathBuf {
    if let Ok(p) = std::env::var("DEUCLIENT_BUNDLED_MODS") {
        return PathBuf::from(p);
    }
    resource("mods")
}

/// Standard-Einstellungen fuer neue Modpacks (options.txt, Mod-Configs)
pub fn default_profile_dir() -> PathBuf {
    resource("default-profile")
}
