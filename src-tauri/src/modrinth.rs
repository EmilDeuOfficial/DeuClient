//! Modrinth-Integration (offizielle API v2): Suche, Projekte, Installation mit Dependencies,
//! installierte Inhalte verwalten, Updates pruefen, eigene Dateien hinzufuegen, .mrpack importieren.

use crate::deucore::{managed_mods_for, remove_managed, DEUCORE_FILE};
use crate::errors::{err, AppError, R};
use crate::events::progress;
use crate::instances::{create_instance, get_instance, instance_dir, s, save_instance, Inst};
use crate::net::{download_all, download_file, fetch_json, fetch_json_with, hash_file, DownloadTask, CLIENT};
use crate::store::{read_json, write_json};
use once_cell::sync::Lazy;
use regex::Regex;
use serde_json::{json, Map, Value};
use std::collections::{HashMap, HashSet};
use std::future::Future;
use std::io::Read;
use std::path::{Path, PathBuf};
use std::pin::Pin;
use std::sync::Arc;

const API: &str = "https://api.modrinth.com/v2";
pub const FABRIC_API_ID: &str = "P7dR8mSH";

pub type Prog<'a> = &'a (dyn Fn(Value) + Send + Sync);

fn folder_of(t: &str) -> &'static str {
    match t {
        "resourcepack" => "resourcepacks",
        "shader" => "shaderpacks",
        "datapack" => "datapacks",
        _ => "mods",
    }
}

fn q(v: &Value) -> String {
    urlencoding::encode(&v.to_string()).into_owned()
}

/* ---------------- Metadaten-Index pro Instanz ---------------- */

fn index_file(id: &str) -> PathBuf {
    instance_dir(id).join("deu-content.json")
}
fn load_index(id: &str) -> Map<String, Value> {
    match read_json(&index_file(id)) {
        Some(Value::Object(m)) => m,
        _ => Map::new(),
    }
}
fn save_index(id: &str, idx: &Map<String, Value>) {
    let _ = write_json(&index_file(id), &Value::Object(idx.clone()));
}

/* ---------------- API ---------------- */

pub async fn search(p: &Value) -> R<Value> {
    let mut facets: Vec<Value> = vec![json!([format!("project_type:{}", p["projectType"].as_str().unwrap_or("mod"))])];
    if let Some(v) = p["gameVersion"].as_str().filter(|v| !v.is_empty()) {
        facets.push(json!([format!("versions:{v}")]));
    }
    if let Some(l) = p["loader"].as_str().filter(|l| !l.is_empty()) {
        if p["projectType"] == "mod" {
            facets.push(json!([format!("categories:{l}")]));
        }
    }
    for c in p["categories"].as_array().cloned().unwrap_or_default() {
        facets.push(json!([format!("categories:{}", c.as_str().unwrap_or(""))]));
    }
    let url = format!(
        "{API}/search?query={}&facets={}&index={}&offset={}&limit={}",
        urlencoding::encode(p["query"].as_str().unwrap_or("")),
        q(&Value::Array(facets)),
        p["index"].as_str().unwrap_or("relevance"),
        p["offset"].as_i64().unwrap_or(0),
        p["limit"].as_i64().unwrap_or(20)
    );
    fetch_json(&url).await
}

static CATEGORIES: Lazy<tokio::sync::Mutex<Option<Value>>> = Lazy::new(|| tokio::sync::Mutex::new(None));
pub async fn categories() -> R<Value> {
    let mut c = CATEGORIES.lock().await;
    if c.is_none() {
        *c = Some(fetch_json::<Value>(&format!("{API}/tag/category")).await?);
    }
    Ok(c.clone().unwrap())
}

pub async fn projects(ids: &[String]) -> R<Value> {
    fetch_json(&format!("{API}/projects?ids={}", q(&json!(ids)))).await
}

pub async fn project(id: &str) -> R<Value> {
    fetch_json(&format!("{API}/project/{}", urlencoding::encode(id))).await
}

pub async fn project_versions(id: &str, loaders: &[String], game_versions: &[String]) -> R<Value> {
    let mut params = Vec::new();
    if !loaders.is_empty() {
        params.push(format!("loaders={}", q(&json!(loaders))));
    }
    if !game_versions.is_empty() {
        params.push(format!("game_versions={}", q(&json!(game_versions))));
    }
    fetch_json(&format!("{API}/project/{}/version?{}", urlencoding::encode(id), params.join("&"))).await
}

fn loaders_for(inst: &Inst, t: &str) -> Option<Vec<String>> {
    match t {
        "mod" => Some(match s(inst, "loader").as_str() {
            "fabric" => vec!["fabric".to_string()],
            // Quilt laedt auch Fabric-Mods
            "quilt" => vec!["quilt".to_string(), "fabric".to_string()],
            "forge" => vec!["forge".to_string()],
            "neoforge" => vec!["neoforge".to_string()],
            _ => vec!["minecraft".to_string()],
        }),
        "resourcepack" => Some(vec!["minecraft".into()]),
        "datapack" => Some(vec!["datapack".into()]),
        _ => None,
    }
}

async fn best_version(pid: &str, inst: &Inst, t: &str) -> R<Option<Value>> {
    let v = project_versions(pid, &loaders_for(inst, t).unwrap_or_default(), &[s(inst, "mcVersion")]).await?;
    let list = v.as_array().cloned().unwrap_or_default();
    Ok(list.iter().find(|v| v["version_type"] == "release").or_else(|| list.first()).cloned())
}

/* ---------------- Installation ---------------- */

struct Ctx<'a> {
    inst_id: String,
    inst: Inst,
    idx: Map<String, Value>,
    installed_projects: HashSet<String>,
    visited: HashSet<String>,
    installed: Vec<String>,
    skipped: Vec<String>,
    on: Option<Prog<'a>>,
}

fn install_one<'a, 'b>(ctx: &'b mut Ctx<'a>, pid: String, vid: Option<String>, ctype: String, is_dep: bool) -> Pin<Box<dyn Future<Output = R<()>> + Send + 'b>>
where
    'a: 'b,
{
    Box::pin(async move {
        if !ctx.visited.insert(pid.clone()) {
            return Ok(());
        }
        if is_dep && ctx.installed_projects.contains(&pid) {
            ctx.skipped.push(pid);
            return Ok(());
        }
        let version = match &vid {
            Some(v) => Some(fetch_json::<Value>(&format!("{API}/version/{v}")).await?),
            None => best_version(&pid, &ctx.inst, &ctype).await?,
        };
        let Some(version) = version else {
            if is_dep {
                ctx.skipped.push(pid);
                return Ok(());
            }
            return err(format!("Keine passende Version für Minecraft {} ({}) gefunden.", s(&ctx.inst, "mcVersion"), s(&ctx.inst, "loader")));
        };
        let proj = project(&pid).await?;
        let files = version["files"].as_array().cloned().unwrap_or_default();
        let Some(file) = files.iter().find(|f| f["primary"] == true).or_else(|| files.first()).cloned() else {
            return err("Die Version enthält keine Datei");
        };
        let fname = file["filename"].as_str().unwrap_or("").to_string();
        let folder = instance_dir(&ctx.inst_id).join(folder_of(&ctype));
        if let Some(on) = ctx.on {
            on(progress("download", &format!("Lade {}", proj["title"].as_str().unwrap_or("")), -1.0, Some(&fname)));
        }
        // Aeltere Version desselben Projekts entfernen (nur gleicher Typ)
        let old: Vec<String> = ctx
            .idx
            .iter()
            .filter(|(f, e)| e["projectId"] == pid.as_str() && e["type"] == ctype.as_str() && **f != fname)
            .map(|(f, _)| f.clone())
            .collect();
        for f in old {
            let _ = std::fs::remove_file(folder.join(&f));
            let _ = std::fs::remove_file(folder.join(format!("{f}.disabled")));
            ctx.idx.remove(&f);
        }
        let task = DownloadTask::new(file["url"].as_str().unwrap_or(""), folder.join(&fname)).sha1(file["hashes"]["sha1"].as_str().map(|s| s.to_string())).size(file["size"].as_u64());
        download_file(&task).await?;
        let mut entry = json!({
            "projectId": pid, "versionId": version["id"], "versionNumber": version["version_number"],
            "title": proj["title"], "type": ctype
        });
        if let Some(icon) = proj["icon_url"].as_str() {
            entry["iconUrl"] = json!(icon);
        }
        ctx.idx.insert(fname, entry);
        ctx.installed_projects.insert(pid.clone());
        ctx.installed.push(proj["title"].as_str().unwrap_or("").to_string());

        for dep in version["dependencies"].as_array().cloned().unwrap_or_default() {
            if dep["dependency_type"] != "required" {
                continue;
            }
            let mut dp = dep["project_id"].as_str().map(|s| s.to_string());
            if dp.is_none() {
                if let Some(v) = dep["version_id"].as_str() {
                    dp = fetch_json::<Value>(&format!("{API}/version/{v}")).await?["project_id"].as_str().map(|s| s.to_string());
                }
            }
            if let Some(dp) = dp {
                let t = if ctype == "datapack" { "datapack" } else { "mod" };
                install_one(ctx, dp, None, t.into(), true).await?;
            }
        }
        Ok(())
    })
}

/// Installiert ein Projekt (optional eine bestimmte Version) samt aller benoetigten Dependencies
pub async fn install(inst_id: &str, project_id: &str, t: &str, version_id: Option<&str>, on: Option<Prog<'_>>, provided: &[String]) -> R<Value> {
    let inst = get_instance(inst_id)?;
    let idx = load_index(inst_id);
    let mut installed_projects: HashSet<String> = idx.values().filter_map(|e| e["projectId"].as_str().map(|s| s.to_string())).collect();
    installed_projects.extend(provided.iter().cloned());
    let mut ctx = Ctx { inst_id: inst_id.into(), inst, idx, installed_projects, visited: HashSet::new(), installed: vec![], skipped: vec![], on };
    let r = install_one(&mut ctx, project_id.into(), version_id.map(|s| s.to_string()), t.into(), false).await;
    save_index(inst_id, &ctx.idx);
    r?;
    Ok(json!({ "installed": ctx.installed, "skipped": ctx.skipped }))
}

/* ---------------- Installierte Inhalte ---------------- */

fn read_len(p: &Path) -> u64 {
    std::fs::metadata(p).map(|m| m.len()).unwrap_or(0)
}

pub fn list_installed(inst_id: &str, t: &str) -> R<Vec<Value>> {
    let folder = instance_dir(inst_id).join(folder_of(t));
    let Ok(rd) = std::fs::read_dir(&folder) else { return Ok(vec![]) };
    let idx = load_index(inst_id);
    let managed: HashMap<String, Value> = if t == "mod" {
        managed_mods_for(&get_instance(inst_id)?).into_iter().filter_map(|m| m["file"].as_str().map(|f| (f.to_string(), m.clone()))).collect()
    } else {
        HashMap::new()
    };
    let re = if t == "mod" { Regex::new(r"(?i)\.jar(\.disabled)?$").unwrap() } else { Regex::new(r"(?i)\.zip(\.disabled)?$").unwrap() };
    let strip = Regex::new(r"(?i)\.(jar|zip)$").unwrap();
    let mut out: Vec<Value> = rd
        .flatten()
        .map(|e| e.file_name().to_string_lossy().to_string())
        .filter(|f| re.is_match(f))
        .map(|f| {
            let enabled = !f.ends_with(".disabled");
            let base = if enabled { f.clone() } else { f.trim_end_matches(".disabled").to_string() };
            let meta = idx.get(&base);
            let bundled = managed.get(&base);
            let core = bundled.map(|m| m["core"] == true).unwrap_or(false);
            let mut v = json!({
                "fileName": f, "enabled": enabled, "type": t, "size": read_len(&folder.join(&f)),
                "title": bundled.and_then(|m| m["name"].as_str()).map(|s| s.to_string())
                    .or_else(|| meta.and_then(|m| m["title"].as_str()).map(|s| s.to_string()))
                    .unwrap_or_else(|| strip.replace(&base, "").to_string()),
                "managed": base == DEUCORE_FILE || core,
                "bundled": bundled.is_some() && !core,
            });
            if let Some(d) = bundled.and_then(|m| m["description"].as_str()) {
                v["description"] = json!(d);
            }
            for k in ["projectId", "versionId", "iconUrl"] {
                if let Some(x) = meta.and_then(|m| m[k].as_str()) {
                    v[k] = json!(x);
                }
            }
            if let Some(x) = bundled.and_then(|m| m["version"].as_str()).or_else(|| meta.and_then(|m| m["versionNumber"].as_str())) {
                v["versionNumber"] = json!(x);
            }
            v
        })
        .collect();
    out.sort_by(|a, b| {
        let ka = |v: &Value| (v["managed"] == true, v["bundled"] == true);
        ka(b).cmp(&ka(a)).then_with(|| a["title"].as_str().unwrap_or("").to_lowercase().cmp(&b["title"].as_str().unwrap_or("").to_lowercase()))
    });
    Ok(out)
}

pub fn toggle(inst_id: &str, t: &str, file: &str) -> R<()> {
    let folder = instance_dir(inst_id).join(folder_of(t));
    if file == DEUCORE_FILE {
        return err("DeuCore ist der Kern des Clients und bleibt aktiv. Du kannst es stattdessen löschen.");
    }
    let target = if let Some(b) = file.strip_suffix(".disabled") { b.to_string() } else { format!("{file}.disabled") };
    std::fs::rename(folder.join(file), folder.join(target))?;
    Ok(())
}

pub fn remove(inst_id: &str, t: &str, file: &str) -> R<()> {
    let base = file.trim_end_matches(".disabled").to_string();
    let inst = get_instance(inst_id)?;
    if t == "mod" && (base == DEUCORE_FILE || managed_mods_for(&inst).iter().any(|m| m["file"] == base.as_str())) {
        return remove_managed(&inst, &base);
    }
    let _ = std::fs::remove_file(instance_dir(inst_id).join(folder_of(t)).join(file));
    let mut idx = load_index(inst_id);
    idx.remove(&base);
    save_index(inst_id, &idx);
    Ok(())
}

/// Prueft Updates ueber den Datei-Hash (funktioniert auch fuer manuell hinzugefuegte Modrinth-Mods)
pub async fn check_updates(inst_id: &str, t: &str) -> R<Vec<Value>> {
    let inst = get_instance(inst_id)?;
    let mut items = list_installed(inst_id, t)?;
    let folder = instance_dir(inst_id).join(folder_of(t));
    let mut hashes: Vec<(String, usize)> = Vec::new();
    for (i, it) in items.iter().enumerate() {
        if it["managed"] == true || it["bundled"] == true {
            continue;
        }
        let p = folder.join(it["fileName"].as_str().unwrap_or(""));
        if let Ok(h) = tokio::task::spawn_blocking(move || hash_file(&p, "sha1")).await.map_err(|e| AppError::new(e.to_string()))? {
            hashes.push((h, i));
        }
    }
    if hashes.is_empty() {
        return Ok(items);
    }
    let keys: Vec<&String> = hashes.iter().map(|(h, _)| h).collect();
    let mut body = json!({ "hashes": keys, "algorithm": "sha1", "game_versions": [s(&inst, "mcVersion")] });
    if let Some(l) = loaders_for(&inst, t) {
        body["loaders"] = json!(l);
    }
    let url = format!("{API}/version_files/update");
    let updates: Value = fetch_json_with(&url, CLIENT.post(&url).header("Content-Type", "application/json").body(body.to_string())).await?;
    let url2 = format!("{API}/version_files");
    let current: Value = fetch_json_with(&url2, CLIENT.post(&url2).header("Content-Type", "application/json").body(json!({ "hashes": keys, "algorithm": "sha1" }).to_string()))
        .await
        .unwrap_or(Value::Null);
    for (hash, i) in &hashes {
        let cur = &current[hash];
        let it = &mut items[*i];
        if !cur.is_null() {
            if it["projectId"].is_null() {
                it["projectId"] = cur["project_id"].clone();
            }
            if it["versionId"].is_null() {
                it["versionId"] = cur["id"].clone();
            }
            if it["versionNumber"].is_null() {
                it["versionNumber"] = cur["version_number"].clone();
            }
        }
        let up = &updates[hash];
        if !up.is_null() {
            let cur_id = if cur.is_null() { it["versionId"].clone() } else { cur["id"].clone() };
            if up["id"] != cur_id {
                it["update"] = json!({ "versionId": up["id"], "versionNumber": up["version_number"] });
            }
        }
    }
    Ok(items)
}

pub async fn update_content(inst_id: &str, t: &str, file: &str, project_id: &str, version_id: &str) -> R<()> {
    let was_enabled = !file.ends_with(".disabled");
    remove(inst_id, t, file)?;
    let res = install(inst_id, project_id, t, Some(version_id), None, &[]).await?;
    if !was_enabled && res["installed"].as_array().map(|a| !a.is_empty()).unwrap_or(false) {
        let idx = load_index(inst_id);
        if let Some((fname, _)) = idx.iter().find(|(_, e)| e["versionId"] == version_id) {
            toggle(inst_id, t, fname)?;
        }
    }
    Ok(())
}

/* ---------------- Vorinstallierte Leistungs-Mods ---------------- */

const PERFORMANCE_MODS: [(&str, &str); 5] = [
    ("sodium", "AANobbMI"),
    ("lithium", "gvQqBUqZ"),
    ("ferritecore", "uXXizFIs"),
    ("immediatelyfast", "5ZwdcRci"),
    ("entityculling", "NNAgCjsB"),
];

fn fabric_mod_id(jar: &Path) -> Option<String> {
    let mut zip = zip::ZipArchive::new(std::fs::File::open(jar).ok()?).ok()?;
    let mut entry = zip.by_name("fabric.mod.json").ok()?;
    let mut text = String::new();
    entry.read_to_string(&mut text).ok()?;
    let v: Value = serde_json::from_str(text.trim_start_matches('\u{feff}')).ok()?;
    v["id"].as_str().map(|s| s.to_string())
}

/// Mod-ID einer Mod fuer ein Modpack mit diesem Loader: Fabric/Quilt (fabric.mod.json, quilt.mod.json), Forge/NeoForge (mods.toml)
fn mod_id_for(loader: &str, jar: &Path) -> Option<String> {
    if loader == "fabric" || loader == "vanilla" {
        return fabric_mod_id(jar);
    }
    let mut zip = zip::ZipArchive::new(std::fs::File::open(jar).ok()?).ok()?;
    if loader == "quilt" {
        if let Ok(mut e) = zip.by_name("quilt.mod.json") {
            let mut text = String::new();
            e.read_to_string(&mut text).ok()?;
            let v: Value = serde_json::from_str(text.trim_start_matches('\u{feff}')).ok()?;
            return v["quilt_loader"]["id"].as_str().map(|s| s.to_string());
        }
        return fabric_mod_id(jar);
    }
    for file in ["META-INF/neoforge.mods.toml", "META-INF/mods.toml"] {
        if let Ok(mut e) = zip.by_name(file) {
            let mut text = String::new();
            e.read_to_string(&mut text).ok()?;
            let re = Regex::new(r#"modId\s*=\s*"([^"]+)""#).unwrap();
            return re.captures(&text).map(|c| c[1].to_string());
        }
    }
    None
}

fn present_mod_ids(mods_dir: &Path) -> HashSet<String> {
    let mut ids = HashSet::new();
    let re = Regex::new(r"(?i)\.jar(\.disabled)?$").unwrap();
    let Ok(rd) = std::fs::read_dir(mods_dir) else { return ids };
    for e in rd.flatten() {
        let file = e.file_name().to_string_lossy().to_string();
        if !re.is_match(&file) {
            continue;
        }
        match fabric_mod_id(&e.path()) {
            Some(id) => {
                ids.insert(id);
            }
            None => {
                for (mod_id, _) in PERFORMANCE_MODS {
                    if Regex::new(&format!(r"(?i)^{mod_id}(-fabric)?[-_]\d|^{mod_id}-fabric")).unwrap().is_match(&file) {
                        ids.insert(mod_id.to_string());
                    }
                }
            }
        }
    }
    ids
}

pub async fn ensure_fabric_api(inst_id: &str) -> R<()> {
    let inst = get_instance(inst_id)?;
    if s(&inst, "loader") != "fabric" {
        return Ok(());
    }
    if load_index(inst_id).values().any(|e| e["projectId"] == FABRIC_API_ID) {
        return Ok(());
    }
    let mods = instance_dir(inst_id).join("mods");
    if std::fs::read_dir(&mods).map(|rd| rd.flatten().any(|e| e.file_name().to_string_lossy().to_lowercase().starts_with("fabric-api"))).unwrap_or(false) {
        return Ok(());
    }
    let _ = install(inst_id, FABRIC_API_ID, "mod", None, None, &[]).await;
    Ok(())
}

async fn install_essentials(inst_id: &str, on: Option<Prog<'_>>) -> R<Vec<String>> {
    ensure_fabric_api(inst_id).await?;
    let inst = get_instance(inst_id)?;
    if s(&inst, "loader") != "fabric" || crate::instances::flag(&inst, "noDeu") {
        return Ok(vec![]);
    }
    let handled_file = instance_dir(inst_id).join("deu-preinstalled.json");
    let mut handled: Vec<String> = read_json(&handled_file).and_then(|v| v.as_array().cloned()).unwrap_or_default().into_iter().filter_map(|x| x.as_str().map(|s| s.to_string())).collect();
    let missing: Vec<(&str, &str)> = PERFORMANCE_MODS.iter().filter(|(_, p)| !handled.iter().any(|h| h == p)).copied().collect();
    if missing.is_empty() {
        return Ok(vec![]);
    }
    let present = present_mod_ids(&instance_dir(inst_id).join("mods"));
    let indexed: HashSet<String> = load_index(inst_id).values().filter_map(|e| e["projectId"].as_str().map(|s| s.to_string())).collect();
    let provided: Vec<String> = if present.contains("fabric-api") { vec![FABRIC_API_ID.into()] } else { vec![] };
    let mut added = Vec::new();
    for (mod_id, pid) in missing {
        if !present.contains(mod_id) && !indexed.contains(pid) {
            match install(inst_id, pid, "mod", None, on, &provided).await {
                Ok(r) => added.extend(r["installed"].as_array().cloned().unwrap_or_default().into_iter().filter_map(|x| x.as_str().map(|s| s.to_string()))),
                Err(_) => continue, // offline oder noch keine passende Version: beim naechsten Start erneut versuchen
            }
        }
        handled.push(pid.to_string());
    }
    write_json(&handled_file, &json!(handled))?;
    Ok(added)
}

static QUEUES: Lazy<parking_lot::Mutex<HashMap<String, Arc<tokio::sync::Mutex<()>>>>> = Lazy::new(Default::default);

/// Fabric API und Leistungs-Mods sicherstellen (je Modpack nacheinander)
pub async fn ensure_essentials(inst_id: &str, on: impl Fn(Value) + Send + Sync) -> R<Vec<String>> {
    let lock = QUEUES.lock().entry(inst_id.to_string()).or_default().clone();
    let _g = lock.lock().await;
    install_essentials(inst_id, Some(&on)).await
}

/* ---------------- Eigene Dateien (Drag and Drop) ---------------- */

/// Art einer zip-Datei an ihrem Inhalt erkennen; `prefer` entscheidet bei kombinierten Packs
fn pack_type(zip_file: &Path, prefer: Option<&str>) -> Option<&'static str> {
    let zip = zip::ZipArchive::new(std::fs::File::open(zip_file).ok()?).ok()?;
    let names: Vec<String> = zip.file_names().map(|s| s.to_string()).collect();
    let has = |re: &str| {
        let r = Regex::new(re).unwrap();
        names.iter().any(|n| r.is_match(n))
    };
    if has(r"^pack\.mcmeta$") {
        let data = has(r"^data/");
        if data && has(r"^assets/") {
            return Some(if prefer == Some("datapack") { "datapack" } else { "resourcepack" });
        }
        return Some(if data { "datapack" } else { "resourcepack" });
    }
    if has(r"^([^/]+/)?shaders/") {
        Some("shader")
    } else {
        None
    }
}

/// Selbst gewaehlte .jar- und .zip-Dateien in das Modpack kopieren
pub fn add_files(inst_id: &str, files: &[String], prefer: Option<&str>) -> R<Value> {
    let dir = instance_dir(inst_id);
    let inst = get_instance(inst_id)?;
    let mut managed: HashSet<String> = managed_mods_for(&inst).iter().filter_map(|m| m["file"].as_str().map(|s| s.to_string())).collect();
    managed.insert(DEUCORE_FILE.into());
    let mut idx = load_index(inst_id);
    let (mut added, mut replaced, mut failed): (Vec<Value>, Vec<String>, Vec<Value>) = (vec![], vec![], vec![]);
    let jar = Regex::new(r"(?i)\.jar$").unwrap();
    let zipre = Regex::new(r"(?i)\.zip$").unwrap();
    for source in files {
        let src = PathBuf::from(source);
        if !src.is_absolute() {
            continue;
        }
        let name = crate::util::file_name(&src);
        let mut fail = |reason: &str| failed.push(json!({ "name": name, "reason": reason }));
        let (ty, mod_id): (&str, Option<String>) = if jar.is_match(&name) {
            if managed.contains(&name) {
                fail("managed");
                continue;
            }
            match mod_id_for(&s(&inst, "loader"), &src) {
                Some(id) => ("mod", Some(id)),
                None => {
                    fail("fabric");
                    continue;
                }
            }
        } else if zipre.is_match(&name) {
            match pack_type(&src, prefer) {
                Some(t) => (t, None),
                None => {
                    fail("pack");
                    continue;
                }
            }
        } else {
            fail("type");
            continue;
        };
        let folder = dir.join(folder_of(ty));
        if std::fs::create_dir_all(&folder).is_err() {
            fail("error");
            continue;
        }
        let dest = folder.join(&name);
        let twins: Vec<String> = match &mod_id {
            Some(id) => std::fs::read_dir(&folder)
                .map(|rd| {
                    rd.flatten()
                        .map(|e| e.file_name().to_string_lossy().to_string())
                        .filter(|f| jar.is_match(f) && *f != name && fabric_mod_id(&folder.join(f)).as_deref() == Some(id.as_str()))
                        .collect()
                })
                .unwrap_or_default(),
            None => vec![],
        };
        if mod_id.as_deref() == Some("deucore") || twins.iter().any(|f| managed.contains(f)) {
            fail("managed");
            continue;
        }
        if src != dest {
            if std::fs::copy(&src, &dest).is_err() {
                fail("error");
                continue;
            }
            let _ = std::fs::remove_file(format!("{}.disabled", dest.display()));
            idx.remove(&name);
        }
        for twin in twins {
            let _ = std::fs::rename(folder.join(&twin), folder.join(format!("{twin}.disabled")));
            replaced.push(twin);
        }
        added.push(json!({ "name": name, "type": ty }));
    }
    save_index(inst_id, &idx);
    Ok(json!({ "added": added, "replaced": replaced, "failed": failed }))
}

/* ---------------- .mrpack-Import ---------------- */

pub async fn import_mrpack(file: &Path, on: impl Fn(Value) + Send + Sync) -> R<Inst> {
    let f = file.to_path_buf();
    let index: Value = tokio::task::spawn_blocking(move || -> R<Value> {
        let mut zip = zip::ZipArchive::new(std::fs::File::open(&f)?)?;
        let mut entry = zip.by_name("modrinth.index.json").map_err(|_| AppError::new("Keine gültige .mrpack-Datei (modrinth.index.json fehlt)"))?;
        let mut text = String::new();
        entry.read_to_string(&mut text)?;
        Ok(serde_json::from_str(&text)?)
    })
    .await
    .map_err(|e| AppError::new(e.to_string()))??;

    let deps = &index["dependencies"];
    let Some(mc) = deps["minecraft"].as_str() else { return err("Modpack gibt keine Minecraft-Version an") };
    // Loader und Version aus den Abhaengigkeiten (fabric-loader, quilt-loader, forge, neoforge)
    let (loader_kind, loader_ver) = [("fabric", "fabric-loader"), ("quilt", "quilt-loader"), ("neoforge", "neoforge"), ("forge", "forge")]
        .iter()
        .find_map(|(kind, key)| deps[*key].as_str().map(|v| (*kind, v.to_string())))
        .unwrap_or(("vanilla", String::new()));
    let name = index["name"].as_str().unwrap_or("Modpack").to_string();
    let mut inst = create_instance(&json!({ "name": name, "mcVersion": mc, "loader": loader_kind, "icon": "package" }), None)?;
    if !loader_ver.is_empty() {
        inst.insert("loaderVersion".into(), json!(loader_ver));
        save_instance(&inst)?;
    }
    let id = s(&inst, "id");
    let dir = instance_dir(&id);
    let base = std::fs::canonicalize(&dir).map(crate::paths::clean).unwrap_or(dir.clone());

    let mut tasks = Vec::new();
    for f in index["files"].as_array().cloned().unwrap_or_default() {
        if f["env"]["client"] == "unsupported" {
            continue;
        }
        let rel = f["path"].as_str().unwrap_or("");
        if rel.contains("..") || Path::new(rel).is_absolute() {
            return err(format!("Ungültiger Pfad im Modpack: {rel}"));
        }
        tasks.push(DownloadTask::new(f["downloads"][0].as_str().unwrap_or(""), base.join(rel)).sha1(f["hashes"]["sha1"].as_str().map(|s| s.to_string())).size(f["fileSize"].as_u64()));
    }
    let pack_name = name.clone();
    download_all(tasks, 8, |done, total, n| on(progress("download", &format!("Modpack: {pack_name}"), done as f64 / total.max(1) as f64, Some(&format!("{done}/{total} · {n}"))))).await?;

    // overrides/ und client-overrides/ in den Instanzordner entpacken
    let (f, b) = (file.to_path_buf(), base.clone());
    tokio::task::spawn_blocking(move || -> R<()> {
        let mut zip = zip::ZipArchive::new(std::fs::File::open(&f)?)?;
        for i in 0..zip.len() {
            let mut e = zip.by_index(i)?;
            if e.is_dir() {
                continue;
            }
            let n = e.name().to_string();
            for prefix in ["overrides/", "client-overrides/"] {
                if let Some(rel) = n.strip_prefix(prefix) {
                    if rel.contains("..") {
                        continue;
                    }
                    let dest = b.join(rel);
                    if let Some(d) = dest.parent() {
                        std::fs::create_dir_all(d)?;
                    }
                    let mut out = std::fs::File::create(dest)?;
                    std::io::copy(&mut e, &mut out)?;
                }
            }
        }
        Ok(())
    })
    .await
    .map_err(|e| AppError::new(e.to_string()))??;
    on(progress("done", &format!("{name} importiert"), 1.0, None));
    get_instance(&id)
}
