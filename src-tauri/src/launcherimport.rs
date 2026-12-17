//! Modpacks aus anderen Launchern uebernehmen: CurseForge App, Modrinth App, Prism Launcher (und PolyMC).
//! Die Ordner werden nur gelesen und in neue DeuClient-Modpacks kopiert; im anderen Launcher bleibt alles wie es ist.
//! Unterstuetzt werden Vanilla, Fabric, Quilt, Forge und NeoForge.

use crate::errors::{err, R};
use crate::events::emit;
use crate::instances::{create_instance, instance_dir, s, save_instance};
use serde_json::{json, Value};
use std::path::{Path, PathBuf};

struct Found {
    source: &'static str,
    name: String,
    mc: String,
    loader: String,
    loader_version: String,
    /// Ordner mit den Spieldateien (mods, config, saves ...)
    dir: PathBuf,
}

impl Found {
    fn supported(&self) -> bool {
        !self.mc.is_empty() && crate::loaders::is_supported(&self.loader)
    }
    fn to_value(&self) -> Value {
        let mods = std::fs::read_dir(self.dir.join("mods"))
            .map(|rd| rd.flatten().filter(|e| e.path().extension().map(|x| x.eq_ignore_ascii_case("jar")).unwrap_or(false)).count())
            .unwrap_or(0);
        json!({
            "source": self.source,
            "name": self.name,
            "mcVersion": self.mc,
            "loader": self.loader,
            "mods": mods,
            "path": self.dir.to_string_lossy(),
            "supported": self.supported(),
        })
    }
}

fn read_json_file(p: &Path) -> Option<Value> {
    serde_json::from_str(&std::fs::read_to_string(p).ok()?).ok()
}

fn subdirs(p: &Path) -> Vec<PathBuf> {
    std::fs::read_dir(p).map(|rd| rd.flatten().map(|e| e.path()).filter(|p| p.is_dir()).collect()).unwrap_or_default()
}

fn dir_name(p: &Path) -> String {
    p.file_name().map(|n| n.to_string_lossy().to_string()).unwrap_or_default()
}

/* ---------------- CurseForge App ---------------- */

fn scan_curseforge(out: &mut Vec<Found>) {
    let mut bases: Vec<PathBuf> = Vec::new();
    if let Some(h) = dirs::home_dir() {
        bases.push(h.join("curseforge").join("minecraft").join("Instances"));
    }
    if let Some(d) = dirs::document_dir() {
        bases.push(d.join("curseforge").join("minecraft").join("Instances"));
    }
    bases.dedup();
    for base in bases {
        for dir in subdirs(&base) {
            let Some(meta) = read_json_file(&dir.join("minecraftinstance.json")) else { continue };
            let name = meta["name"].as_str().map(|s| s.to_string()).unwrap_or_else(|| dir_name(&dir));
            let mc = meta["gameVersion"].as_str().or(meta["baseModLoader"]["minecraftVersion"].as_str()).unwrap_or("").to_string();
            // baseModLoader.name: "fabric-0.16.10-1.21.1", "forge-47.2.0", "neoforge-21.1.1" ...
            let ml = meta["baseModLoader"]["name"].as_str().unwrap_or("");
            let mut parts = ml.split('-');
            let kind = parts.next().unwrap_or("").to_lowercase();
            let version = parts.next().unwrap_or("").to_string();
            let (loader, loader_version) = match kind.as_str() {
                "" => ("vanilla".to_string(), String::new()),
                other => (other.to_string(), version),
            };
            out.push(Found { source: "CurseForge", name, mc, loader, loader_version, dir });
        }
    }
}

/* ---------------- Modrinth App ---------------- */

fn scan_modrinth(out: &mut Vec<Found>) {
    let Some(data) = dirs::data_dir() else { return };
    for app in ["ModrinthApp", "com.modrinth.theseus"] {
        let base = data.join(app);
        let db = base.join("app.db");
        if !db.exists() {
            continue;
        }
        // Nur lesend und direkt am Ort oeffnen (die Datenbank ist gross und die Modrinth App darf dabei laufen)
        let Ok(conn) = rusqlite::Connection::open_with_flags(&db, rusqlite::OpenFlags::SQLITE_OPEN_READ_ONLY) else { continue };
        // Aktuelles Schema (instances + instance_content_sets), danach das aeltere (profiles)
        let queries = [
            "SELECT i.path, i.name, cs.game_version, cs.loader, cs.loader_version FROM instances i JOIN instance_content_sets cs ON cs.id = i.applied_content_set_id",
            "SELECT path, name, game_version, mod_loader, mod_loader_version FROM profiles",
        ];
        let mut list: Vec<(String, String, String, String, String)> = Vec::new();
        for q in queries {
            let Ok(mut st) = conn.prepare(q) else { continue };
            let rows = st
                .query_map([], |r| {
                    Ok((
                        r.get::<_, String>(0)?,
                        r.get::<_, Option<String>>(1).unwrap_or(None).unwrap_or_default(),
                        r.get::<_, Option<String>>(2).unwrap_or(None).unwrap_or_default(),
                        r.get::<_, Option<String>>(3).unwrap_or(None).unwrap_or_default(),
                        r.get::<_, Option<String>>(4).unwrap_or(None).unwrap_or_default(),
                    ))
                })
                .map(|rows| rows.flatten().collect::<Vec<_>>())
                .unwrap_or_default();
            if !rows.is_empty() {
                list = rows;
                break;
            }
        }
        for (path, name, mc, loader, lv) in list {
            let dir = base.join("profiles").join(&path);
            if dir.is_dir() {
                out.push(Found { source: "Modrinth App", name: if name.is_empty() { path } else { name }, mc, loader: loader.to_lowercase(), loader_version: lv, dir });
            }
        }
    }
}

/* ---------------- Prism Launcher / PolyMC ---------------- */

fn scan_prism(out: &mut Vec<Found>) {
    let Some(data) = dirs::data_dir() else { return };
    for app in ["PrismLauncher", "PolyMC"] {
        for dir in subdirs(&data.join(app).join("instances")) {
            let Some(pack) = read_json_file(&dir.join("mmc-pack.json")) else { continue };
            let (mut mc, mut loader, mut lv) = (String::new(), "vanilla".to_string(), String::new());
            for c in pack["components"].as_array().cloned().unwrap_or_default() {
                let v = c["version"].as_str().unwrap_or("").to_string();
                match c["uid"].as_str().unwrap_or("") {
                    "net.minecraft" => mc = v,
                    "net.fabricmc.fabric-loader" => {
                        loader = "fabric".into();
                        lv = v;
                    }
                    "net.minecraftforge" => {
                        loader = "forge".into();
                        lv = v;
                    }
                    "net.neoforged" => {
                        loader = "neoforge".into();
                        lv = v;
                    }
                    "org.quiltmc.quilt-loader" => {
                        loader = "quilt".into();
                        lv = v;
                    }
                    _ => {}
                }
            }
            let name = std::fs::read_to_string(dir.join("instance.cfg"))
                .ok()
                .and_then(|t| t.lines().find_map(|l| l.strip_prefix("name=").map(|n| n.trim().to_string())))
                .filter(|n| !n.is_empty())
                .unwrap_or_else(|| dir_name(&dir));
            let game = ["minecraft", ".minecraft"].iter().map(|d| dir.join(d)).find(|d| d.is_dir()).unwrap_or_else(|| dir.join("minecraft"));
            out.push(Found { source: "Prism Launcher", name, mc, loader, loader_version: lv, dir: game });
        }
    }
}

fn scan_all() -> Vec<Found> {
    let mut out = Vec::new();
    scan_curseforge(&mut out);
    scan_modrinth(&mut out);
    scan_prism(&mut out);
    out
}

/// launchers:scan - alle gefundenen Modpacks anderer Launcher
pub fn scan() -> Value {
    Value::Array(scan_all().iter().map(|f| f.to_value()).collect())
}

/* ---------------- Kopieren ---------------- */

/// Dateien und Ordner auf oberster Ebene, die nicht mitkommen (Protokolle, Absturzberichte, Daten des anderen Launchers)
const SKIP_TOP: &[&str] = &["logs", "crash-reports", ".fabric", ".mixin.out", "natives", "minecraftinstance.json", "profile.json", "instance.cfg", "mmc-pack.json", "patches", "libraries", "versions", ".cache", "webcache2", "backups", "cache", "downloads", "debug"];

fn copy_dir(src: &Path, dst: &Path, top: bool) -> std::io::Result<()> {
    std::fs::create_dir_all(dst)?;
    for e in std::fs::read_dir(src)?.flatten() {
        let name = e.file_name();
        let lname = name.to_string_lossy().to_lowercase();
        // Absturzberichte der Java-VM (hs_err_pid*.log) und Datensicherungen bleiben ebenfalls zurueck
        if top && (SKIP_TOP.iter().any(|s| lname == *s) || lname.starts_with("hs_err_pid")) {
            continue;
        }
        let Ok(ft) = e.file_type() else { continue };
        if ft.is_symlink() {
            continue;
        }
        let to = dst.join(&name);
        if ft.is_dir() {
            copy_dir(&e.path(), &to, false)?;
        } else {
            std::fs::copy(e.path(), &to)?;
        }
    }
    Ok(())
}

/// launchers:import - die gewaehlten Modpacks (Ordnerpfade aus dem Scan) als neue DeuClient-Modpacks anlegen
pub async fn import(paths: Vec<String>) -> R<Vec<Value>> {
    let found = tokio::task::spawn_blocking(scan_all).await.map_err(|e| crate::errors::AppError::new(e.to_string()))?;
    // nur Ordner, die der Scan selbst geliefert hat (kein beliebiger Pfad aus der Oberflaeche)
    let picked: Vec<Found> = found.into_iter().filter(|f| paths.iter().any(|p| Path::new(p) == f.dir)).collect();
    if picked.is_empty() {
        return err("Keine Modpacks zum Importieren ausgewählt");
    }
    let total = picked.len();
    let mut done = Vec::new();
    for (i, f) in picked.into_iter().enumerate() {
        if !f.supported() {
            continue;
        }
        emit("launchers:progress", json!({ "done": i, "total": total, "name": f.name }));
        let mut inst = create_instance(&json!({ "name": f.name, "mcVersion": f.mc, "loader": f.loader, "icon": "package" }), None)?;
        if f.loader != "vanilla" && !f.loader_version.is_empty() {
            inst.insert("loaderVersion".into(), json!(f.loader_version));
            save_instance(&inst)?;
        }
        let dest = instance_dir(&s(&inst, "id"));
        let src = f.dir.clone();
        tokio::task::spawn_blocking(move || copy_dir(&src, &dest, true)).await.map_err(|e| crate::errors::AppError::new(e.to_string()))??;
        done.push(Value::Object(inst));
    }
    emit("launchers:progress", json!({ "done": total, "total": total, "name": "" }));
    Ok(done)
}
