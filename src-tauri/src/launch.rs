//! Eigene Start-Implementierung fuer Minecraft (Vanilla & Fabric):
//! Account pruefen, Version aufloesen, Java finden, Client/Libraries/Assets laden, Natives entpacken,
//! Instanz vorbereiten (DeuCore), Argumente bauen, Spiel starten.

use crate::errors::{err, friendly, AppError, R};
use crate::events::{emit, progress};
use crate::instances::{self, instance_dir, now_ms, s};
use crate::net::{download_all, download_file, DownloadTask};
use crate::paths::PATHS;
use crate::store::read_json;
use crate::{accounts, capes, console, datapacks, deucore, java, modrinth, settings, setup, versions};
use once_cell::sync::Lazy;
use parking_lot::Mutex;
use regex::Regex;
use serde_json::{json, Value};
use std::path::{Path, PathBuf};
use std::process::Stdio;
use tauri::{AppHandle, Manager};
use tokio::io::{AsyncBufReadExt, BufReader};

const LAUNCHER_VERSION: &str = "1.4.0";
const SEP: &str = ";";

struct Running {
    instance: String,
    kill: tokio::sync::mpsc::UnboundedSender<()>,
}

static RUNNING: Lazy<Mutex<Option<Running>>> = Lazy::new(|| Mutex::new(None));

pub fn game_state() -> Value {
    match RUNNING.lock().as_ref() {
        Some(r) => json!({ "running": true, "instanceId": r.instance }),
        None => json!({ "running": false }),
    }
}

pub fn game_running_for(id: &str) -> bool {
    RUNNING.lock().as_ref().map(|r| r.instance == id).unwrap_or(false)
}

pub fn game_running() -> bool {
    RUNNING.lock().is_some()
}

pub fn running_instance() -> Option<String> {
    RUNNING.lock().as_ref().map(|r| r.instance.clone())
}

pub fn kill_game() {
    if let Some(r) = RUNNING.lock().as_ref() {
        let _ = r.kill.send(());
    }
}

/* ---------------- Regeln (OS / Features) ---------------- */

fn os_release() -> String {
    format!("10.0.{}", sysinfo::System::kernel_version().unwrap_or_default())
}

fn rule_matches(rule: &Value, features: &serde_json::Map<String, Value>) -> bool {
    if let Some(os) = rule.get("os") {
        if let Some(n) = os["name"].as_str() {
            if n != "windows" {
                return false;
            }
        }
        if let Some(a) = os["arch"].as_str() {
            if a != "x86_64" {
                return false;
            }
        }
        if let Some(v) = os["version"].as_str() {
            if !Regex::new(v).map(|r| r.is_match(&os_release())).unwrap_or(false) {
                return false;
            }
        }
    }
    if let Some(f) = rule.get("features").and_then(|f| f.as_object()) {
        for (k, v) in f {
            let have = features.get(k).and_then(|x| x.as_bool()).unwrap_or(false);
            if have != v.as_bool().unwrap_or(false) {
                return false;
            }
        }
    }
    true
}

/// Mojang-Regelwerk: ohne Regeln erlaubt; sonst entscheidet die letzte passende Regel
fn rules_allow(rules: &Value, features: &serde_json::Map<String, Value>) -> bool {
    let Some(list) = rules.as_array().filter(|l| !l.is_empty()) else { return true };
    let mut allowed = false;
    for r in list {
        if rule_matches(r, features) {
            allowed = r["action"] == "allow";
        }
    }
    allowed
}

/* ---------------- Libraries ---------------- */

fn maven_path(name: &str) -> String {
    let (coords, ext) = name.split_once('@').unwrap_or((name, "jar"));
    let p: Vec<&str> = coords.split(':').collect();
    let (group, artifact, version) = (p[0], p.get(1).copied().unwrap_or(""), p.get(2).copied().unwrap_or(""));
    let cls = p.get(3).map(|c| format!("-{c}")).unwrap_or_default();
    format!("{}/{artifact}/{version}/{artifact}-{version}{cls}.{ext}", group.replace('.', "/"))
}

struct NativeJar {
    file: PathBuf,
    exclude: Vec<String>,
}

struct Libs {
    classpath: Vec<String>,
    downloads: Vec<DownloadTask>,
    natives: Vec<NativeJar>,
}

fn resolve_libraries(version: &Value) -> Libs {
    let none = serde_json::Map::new();
    let mut out = Libs { classpath: vec![], downloads: vec![], natives: vec![] };
    for lib in version["libraries"].as_array().cloned().unwrap_or_default() {
        if !rules_allow(&lib["rules"], &none) {
            continue;
        }
        let name = lib["name"].as_str().unwrap_or("");
        let classifier = name.split(':').nth(3);
        if let Some(c) = classifier {
            if c.starts_with("natives-") && c != "natives-windows" {
                continue;
            }
        }
        let is_native = classifier.map(|c| c.starts_with("natives-")).unwrap_or(false);
        let art = &lib["downloads"]["artifact"];
        if let Some(p) = art["path"].as_str().filter(|p| !p.is_empty()) {
            let dest = PATHS.libraries.join(p);
            if let Some(url) = art["url"].as_str().filter(|u| !u.is_empty()) {
                out.downloads.push(DownloadTask::new(url, dest.clone()).sha1(art["sha1"].as_str().map(|s| s.to_string())).size(art["size"].as_u64()));
            }
            out.classpath.push(dest.to_string_lossy().to_string());
            if is_native {
                out.natives.push(NativeJar { file: dest, exclude: vec!["META-INF/".into()] });
            }
        } else if lib["downloads"].is_null() && lib["natives"].is_null() {
            // Fabric-Stil: nur Maven-Name + Repository-URL
            let rel = maven_path(name);
            let dest = PATHS.libraries.join(&rel);
            let base = lib["url"].as_str().unwrap_or("https://libraries.minecraft.net/").trim_end_matches('/').to_string() + "/";
            out.downloads.push(DownloadTask::new(format!("{base}{rel}"), dest.clone()).sha1(lib["sha1"].as_str().map(|s| s.to_string())).size(lib["size"].as_u64()));
            out.classpath.push(dest.to_string_lossy().to_string());
        }
        // Alte Natives (bis 1.18)
        if let Some(key) = lib["natives"]["windows"].as_str().map(|k| k.replace("${arch}", "64")) {
            let nat = &lib["downloads"]["classifiers"][&key];
            if let Some(p) = nat["path"].as_str() {
                let dest = PATHS.libraries.join(p);
                out.downloads.push(DownloadTask::new(nat["url"].as_str().unwrap_or(""), dest.clone()).sha1(nat["sha1"].as_str().map(|s| s.to_string())).size(nat["size"].as_u64()));
                let exclude = lib["extract"]["exclude"].as_array().map(|a| a.iter().filter_map(|x| x.as_str().map(|s| s.to_string())).collect()).unwrap_or_else(|| vec!["META-INF/".into()]);
                out.natives.push(NativeJar { file: dest, exclude });
            }
        }
    }
    let mut seen = std::collections::HashSet::new();
    out.classpath.retain(|c| seen.insert(c.clone()));
    out
}

fn extract_natives(natives: &[NativeJar], dir: &Path) -> R<()> {
    let marker = dir.join(".deu-extracted");
    if marker.exists() {
        return Ok(());
    }
    std::fs::create_dir_all(dir)?;
    let ext = Regex::new(r"(?i)\.(dll|so|dylib|jnilib)$").unwrap();
    for n in natives {
        let mut zip = zip::ZipArchive::new(std::fs::File::open(&n.file)?)?;
        for i in 0..zip.len() {
            let mut entry = zip.by_index(i)?;
            if entry.is_dir() {
                continue;
            }
            let name = entry.name().to_string();
            if n.exclude.iter().any(|ex| name.starts_with(ex)) || !ext.is_match(&name) {
                continue;
            }
            let base = name.rsplit('/').next().unwrap_or(&name).to_string();
            let mut out = std::fs::File::create(dir.join(base))?;
            std::io::copy(&mut entry, &mut out)?;
        }
    }
    std::fs::write(marker, chrono::Utc::now().to_rfc3339())?;
    Ok(())
}

/* ---------------- Assets ---------------- */

async fn prepare_assets(version: &Value, game_dir: &Path, concurrency: usize) -> R<PathBuf> {
    let idx = &version["assetIndex"];
    let id = idx["id"].as_str().unwrap_or("");
    let index_file = PATHS.assets.join("indexes").join(format!("{id}.json"));
    download_file(&DownloadTask::new(idx["url"].as_str().unwrap_or(""), index_file.clone()).sha1(idx["sha1"].as_str().map(|s| s.to_string()))).await?;
    let index = read_json(&index_file).unwrap_or_else(|| json!({ "objects": {} }));
    let objects = index["objects"].as_object().cloned().unwrap_or_default();
    let tasks: Vec<DownloadTask> = objects
        .values()
        .map(|o| {
            let hash = o["hash"].as_str().unwrap_or("");
            DownloadTask::new(
                format!("https://resources.download.minecraft.net/{}/{}", &hash[..2], hash),
                PATHS.assets.join("objects").join(&hash[..2]).join(hash),
            )
            .sha1(Some(hash.to_string()))
            .size(o["size"].as_u64())
        })
        .collect();
    download_all(tasks, concurrency, |done, total, _| {
        emit("launch:progress", progress("assets", "Lade Assets", 0.4 + 0.5 * (done as f64 / total.max(1) as f64), Some(&format!("{done} / {total}"))));
    })
    .await?;

    // Sehr alte Versionen erwarten Assets unter ihrem echten Dateinamen
    let virtual_ = index["virtual"] == true;
    let to_res = index["map_to_resources"] == true;
    if virtual_ || to_res {
        let target = if to_res { game_dir.join("resources") } else { PATHS.assets.join("virtual").join(id) };
        for (name, o) in &objects {
            let hash = o["hash"].as_str().unwrap_or("");
            let dest = target.join(name);
            if dest.exists() {
                continue;
            }
            if let Some(d) = dest.parent() {
                std::fs::create_dir_all(d)?;
            }
            std::fs::copy(PATHS.assets.join("objects").join(&hash[..2]).join(hash), &dest)?;
        }
        return Ok(target);
    }
    Ok(PATHS.assets.clone())
}

/* ---------------- Argumente ---------------- */

fn expand_args(args: &Value, vars: &std::collections::HashMap<String, String>, features: &serde_json::Map<String, Value>) -> Vec<String> {
    let re = Regex::new(r"\$\{([^}]+)\}").unwrap();
    let mut out: Vec<String> = Vec::new();
    for a in args.as_array().cloned().unwrap_or_default() {
        if let Some(s) = a.as_str() {
            out.push(s.to_string());
        } else if rules_allow(&a["rules"], features) {
            match &a["value"] {
                Value::Array(v) => out.extend(v.iter().filter_map(|x| x.as_str().map(|s| s.to_string()))),
                Value::String(s) => out.push(s.clone()),
                _ => {}
            }
        }
    }
    out.into_iter().map(|s| re.replace_all(&s, |c: &regex::Captures| vars.get(&c[1]).cloned().unwrap_or_else(|| c[0].to_string())).to_string()).collect()
}

/// Teilt "a b 'c d'" in Argumente auf (Anfuehrungszeichen werden respektiert)
pub fn split_args(s: &str) -> Vec<String> {
    Regex::new(r#""[^"]*"|'[^']*'|\S+"#)
        .unwrap()
        .find_iter(s)
        .map(|m| {
            let t = m.as_str();
            let t = t.strip_prefix(['"', '\'']).unwrap_or(t);
            t.strip_suffix(['"', '\'']).unwrap_or(t).to_string()
        })
        .collect()
}

/* ---------------- Start ---------------- */

fn p(stage: &str, text: &str, percent: f64, detail: Option<&str>) {
    emit("launch:progress", progress(stage, text, percent, detail));
}

async fn launch_game(opts: &Value) -> R<()> {
    if game_running() {
        return err("Minecraft läuft bereits.");
    }
    let st = settings::get();
    let sget = |k: &str| st[k].as_str().unwrap_or("").to_string();
    let inst_id = opts["instanceId"].as_str().unwrap_or("").to_string();
    let inst = instances::get_instance(&inst_id)?;
    let game_dir = instance_dir(&inst_id);

    p("auth", "Prüfe Microsoft-Account", 0.01, None);
    let session = accounts::active_session().await?;

    let mc = s(&inst, "mcVersion");
    let loader = s(&inst, "loader");
    p("version", &format!("Lade Minecraft {mc}{}", if loader == "vanilla" { String::new() } else { format!(" + {}", crate::loaders::display_name(&loader)) }), 0.03, None);
    // Die noetige Java-Version steht in der Vanilla-Version (Fabric, Quilt, Forge und NeoForge erben sie)
    let vanilla = versions::get_vanilla_version(&mc).await?;
    let needed = vanilla["javaVersion"]["majorVersion"].as_i64().unwrap_or(8);
    let custom = sget("javaPath");
    let mut java_path = if !custom.is_empty() && Path::new(&custom).exists() { custom } else { String::new() };
    if java_path.is_empty() {
        p("java", &format!("Suche Java {needed}"), 0.06, None);
        java_path = match java::find_java_for(needed).await {
            Some(j) => j.path,
            None => java::download_temurin(needed, |text, pct| p("java", text, 0.06 + 0.09 * pct.max(0.0), None)).await?.path,
        };
    }
    let version = versions::resolve_version(&mc, &loader, inst.get("loaderVersion").and_then(|v| v.as_str()), &java_path).await?;

    let client_id = version["clientVersion"].as_str().map(|s| s.to_string()).unwrap_or_else(|| mc.clone());
    let client_jar = PATHS.versions.join(&client_id).join(format!("{client_id}.jar"));
    let libs = resolve_libraries(&version);
    let dl = &version["downloads"]["client"];
    let mut lib_tasks = vec![DownloadTask::new(dl["url"].as_str().unwrap_or(""), client_jar.clone()).sha1(dl["sha1"].as_str().map(|s| s.to_string())).size(dl["size"].as_u64())];
    lib_tasks.extend(libs.downloads.iter().cloned());
    let conc = st["parallelDownloads"].as_u64().unwrap_or(12) as usize;
    download_all(lib_tasks, conc, |done, total, file| {
        p("libraries", "Lade Libraries", 0.15 + 0.25 * (done as f64 / total.max(1) as f64), Some(&format!("{done} / {total} · {file}")));
    })
    .await?;

    let assets_root = prepare_assets(&version, &game_dir, conc).await?;

    p("natives", "Entpacke Natives", 0.92, None);
    let version_id = version["id"].as_str().unwrap_or("").to_string();
    let natives_dir = PATHS.natives.join(&version_id);
    {
        let (n, d) = (libs.natives, natives_dir.clone());
        tokio::task::spawn_blocking(move || extract_natives(&n, &d)).await.map_err(|e| AppError::new(e.to_string()))??;
    }

    p("prepare", "Bereite Instanz vor", 0.95, None);
    instances::prepare_options(&inst);
    console::push_log(vec![format!("[DeuClient] {}", deucore::sync_deucore(&inst).await?)]);
    let id2 = inst_id.clone();
    if tokio::task::spawn_blocking(move || datapacks::sync_datapacks(&id2)).await.is_err() {
        console::push_log(vec!["[DeuClient] Datapacks: Fehler".into()]);
    }
    capes::apply_to_instance(&inst);
    setup::apply_defaults(&inst);

    let join = opts["joinServer"].as_str().map(|s| s.trim().to_string()).filter(|s| !s.is_empty());
    let fullscreen = st["fullscreen"].as_bool().unwrap_or(false);
    let mut features = serde_json::Map::new();
    features.insert("has_custom_resolution".into(), json!(!fullscreen));
    features.insert("is_quick_play_multiplayer".into(), json!(join.is_some()));
    let path_s = |p: &Path| p.to_string_lossy().to_string();
    let classpath: Vec<String> = libs.classpath.iter().cloned().chain(std::iter::once(path_s(&client_jar))).collect();
    let width = st["width"].as_i64().unwrap_or(1280).to_string();
    let height = st["height"].as_i64().unwrap_or(720).to_string();
    let vars: std::collections::HashMap<String, String> = [
        ("auth_player_name", session.name.clone()),
        ("version_name", version_id.clone()),
        ("game_directory", path_s(&game_dir)),
        ("assets_root", path_s(&assets_root)),
        ("game_assets", path_s(&assets_root)),
        ("assets_index_name", version["assetIndex"]["id"].as_str().unwrap_or("").to_string()),
        ("auth_uuid", session.uuid.clone()),
        ("auth_access_token", session.access_token.clone()),
        ("auth_session", format!("token:{}:{}", session.access_token, session.uuid)),
        ("auth_xuid", session.xuid.clone()),
        ("clientid", String::new()),
        ("user_type", "msa".into()),
        ("user_properties", "{}".into()),
        ("version_type", "DeuClient".into()),
        ("resolution_width", width.clone()),
        ("resolution_height", height.clone()),
        ("natives_directory", path_s(&natives_dir)),
        ("launcher_name", "DeuClient".into()),
        ("launcher_version", LAUNCHER_VERSION.into()),
        ("classpath", classpath.join(SEP)),
        ("classpath_separator", SEP.into()),
        ("library_directory", path_s(&PATHS.libraries)),
        ("quickPlayMultiplayer", join.clone().unwrap_or_default()),
    ]
    .into_iter()
    .map(|(k, v)| (k.to_string(), v))
    .collect();

    let ram = inst.get("ramMb").and_then(|v| v.as_i64()).filter(|r| *r > 0).unwrap_or_else(|| st["ramMb"].as_i64().unwrap_or(4096));
    let mut jvm: Vec<String> = vec![format!("-Xmx{ram}M"), format!("-Xms{}M", ram.min(1024))];
    jvm.extend(split_args(&sget("jvmArgs")));
    if let Some(skin) = &session.skin_url {
        jvm.push(format!("-Ddeuclient.skin={skin}"));
    }
    jvm.push(format!("-Ddeuclient.data={}", path_s(&PATHS.data)));
    let theme = sget("themeColor");
    if Regex::new(r"(?i)^#[0-9a-f]{6}$").unwrap().is_match(&theme) {
        jvm.push(format!("-Ddeuclient.theme={theme}"));
    }
    if version["arguments"]["jvm"].is_array() {
        jvm.extend(expand_args(&version["arguments"]["jvm"], &vars, &features));
    } else {
        jvm.extend(expand_args(&json!(["-Djava.library.path=${natives_directory}", "-cp", "${classpath}"]), &vars, &features));
    }

    let mut game: Vec<String> = if version["arguments"]["game"].is_array() {
        expand_args(&version["arguments"]["game"], &vars, &features)
    } else {
        let legacy = split_args(version["minecraftArguments"].as_str().unwrap_or(""));
        expand_args(&json!(legacy), &vars, &features)
    };
    if fullscreen {
        game.push("--fullscreen".into());
    } else if !version["arguments"]["game"].is_array() {
        game.extend(["--width".into(), width, "--height".into(), height]);
    }
    if let Some(j) = &join {
        if !game.iter().any(|g| g == "--quickPlayMultiplayer") {
            let (host, port) = j.split_once(':').unwrap_or((j.as_str(), "25565"));
            game.extend(["--server".into(), host.to_string(), "--port".into(), port.to_string()]);
        }
    }
    if let Ok(t) = std::env::var("DEUCLIENT_TEST_JVM") {
        jvm.extend(split_args(&t));
    }
    if let Ok(t) = std::env::var("DEUCLIENT_TEST_GAME") {
        game.extend(split_args(&t));
    }
    let main_class = version["mainClass"].as_str().unwrap_or("").to_string();
    let mut args: Vec<String> = jvm.clone();
    args.push(main_class.clone());
    args.extend(game);

    let safe: Vec<String> = args.iter().map(|a| if *a == session.access_token { "********".to_string() } else { a.clone() }).filter(|a| !a.contains(SEP) || a.len() < 200).collect();
    console::push_log(vec![
        format!("[DeuClient] Starte {} (Minecraft {mc}, {loader})", s(&inst, "name")),
        format!("[DeuClient] Java: {java_path}"),
        format!("[DeuClient] Spieler: {}{}", session.name, join.as_ref().map(|j| format!(" · verbinde mit {j}")).unwrap_or_default()),
        format!("[DeuClient] Argumente: {}", safe.join(" ")),
    ]);

    if std::env::var("DEUCLIENT_DRY_RUN").is_ok() {
        console::push_log(vec!["[DeuClient] Testlauf: Spiel wird nicht gestartet".into(), format!("[DeuClient] Main-Klasse: {main_class}")]);
        p("done", "Testlauf abgeschlossen", 1.0, None);
        return Ok(());
    }

    p("launch", "Starte Minecraft", 0.99, None);
    let started = now_ms();
    let mut cmd = tokio::process::Command::new(&java_path);
    cmd.args(&args).current_dir(&game_dir).env_remove("JAVA_TOOL_OPTIONS").stdout(Stdio::piped()).stderr(Stdio::piped()).stdin(Stdio::null());
    #[cfg(windows)]
    {
        const HIGH_PRIORITY_CLASS: u32 = 0x0000_0080;
        let mut flags = crate::util::CREATE_NO_WINDOW;
        if sget("gamePriority") == "high" {
            flags |= HIGH_PRIORITY_CLASS;
        }
        cmd.creation_flags(flags);
    }
    let mut child = cmd.spawn()?;
    let (kill_tx, mut kill_rx) = tokio::sync::mpsc::unbounded_channel::<()>();
    *RUNNING.lock() = Some(Running { instance: inst_id.clone(), kill: kill_tx });
    let _ = instances::update_instance(&inst_id, &json!({ "lastPlayed": now_ms() }));
    crate::presence::playing(child.id().unwrap_or(0), &mc, started);
    emit("game:state", game_state());

    // Ausgaben zeilenweise sammeln und gebuendelt ans Konsolenfenster schicken
    let pending: std::sync::Arc<Mutex<Vec<String>>> = Default::default();
    for stream in [child.stdout.take().map(|s| Box::pin(s) as std::pin::Pin<Box<dyn tokio::io::AsyncRead + Send>>), child.stderr.take().map(|s| Box::pin(s) as std::pin::Pin<Box<dyn tokio::io::AsyncRead + Send>>)].into_iter().flatten() {
        let pend = pending.clone();
        tokio::spawn(async move {
            let mut lines = BufReader::new(stream).split(b'\n');
            while let Ok(Some(raw)) = lines.next_segment().await {
                let line = String::from_utf8_lossy(&raw).trim_end_matches('\r').to_string();
                pend.lock().push(line);
            }
        });
    }
    let pend = pending.clone();
    let flusher = tokio::spawn(async move {
        loop {
            tokio::time::sleep(std::time::Duration::from_millis(120)).await;
            let batch: Vec<String> = std::mem::take(&mut *pend.lock());
            if !batch.is_empty() {
                console::push_log(batch);
            }
        }
    });
    let after_close = sget("afterLaunch") == "close";
    let name = s(&inst, "name");
    tokio::spawn(async move {
        let status = tokio::select! {
            s = child.wait() => s.ok(),
            _ = kill_rx.recv() => { let _ = child.kill().await; child.wait().await.ok() }
        };
        flusher.abort();
        tokio::time::sleep(std::time::Duration::from_millis(150)).await;
        let mut rest: Vec<String> = std::mem::take(&mut *pending.lock());
        let code = status.and_then(|s| s.code());
        rest.push(format!("[DeuClient] Minecraft wurde beendet (Code {})", code.map(|c| c.to_string()).unwrap_or("?".into())));
        console::push_log(rest);
        *RUNNING.lock() = None;
        crate::presence::clear();
        instances::add_play_time(&inst_id, now_ms() - started);
        emit("game:state", json!({ "running": false }));
        let failed = matches!(code, Some(c) if c != 0);
        let _ = (&name, after_close);
        emit(
            "launch:progress",
            progress(if failed { "error" } else { "done" }, &if failed { format!("Minecraft abgestürzt (Code {})", code.unwrap_or(-1)) } else { "Spiel beendet".to_string() }, 1.0, None),
        );
    });
    p("running", "Minecraft läuft", 1.0, None);
    Ok(())
}

/// game:launch - Spielstart samt Fenster-Verhalten (Konsole, Minimieren, Beenden nach dem Start)
pub async fn launch_command(app: &AppHandle, opts: Value) -> R<()> {
    let st = settings::get();
    console::clear();
    if st["showConsole"].as_bool().unwrap_or(true) {
        console::open_window(app);
    }
    // Fenster-Verhalten nach dem Start: auf die Fortschrittsmeldungen reagieren
    let app2 = app.clone();
    let after = st["afterLaunch"].as_str().unwrap_or("minimize").to_string();
    let cell: std::sync::Arc<Mutex<Option<tauri::EventId>>> = Default::default();
    let cell2 = cell.clone();
    let id = tauri::Listener::listen(app, "launch:progress", move |e| {
        let v: Value = serde_json::from_str(e.payload()).unwrap_or(Value::Null);
        let stage = v["stage"].as_str().unwrap_or("");
        if stage == "running" {
            if after == "minimize" {
                if let Some(w) = app2.get_webview_window("main") {
                    let _ = w.minimize();
                }
            } else if after == "close" {
                let a = app2.clone();
                tokio::spawn(async move {
                    tokio::time::sleep(std::time::Duration::from_millis(1500)).await;
                    a.exit(0);
                });
            }
        }
        if stage == "done" || stage == "error" {
            if let Some(id) = cell2.lock().take() {
                tauri::Listener::unlisten(&app2, id);
            }
            if let Some(w) = app2.get_webview_window("main") {
                let _ = w.unminimize();
            }
            if stage == "error" {
                console::open_window(&app2);
            } else {
                console::close_window(&app2);
            }
        }
    });
    let result: R<()> = async {
        let id = opts["instanceId"].as_str().unwrap_or("").to_string();
        if !game_running() {
            let _ = modrinth::ensure_essentials(&id, |mut e| {
                e["percent"] = json!(0.01);
                emit("launch:progress", e)
            })
            .await;
        }
        launch_game(&opts).await?;
        emit("instances:changed", Value::Array(instances::list_instances()));
        Ok(())
    }
    .await;
    *cell.lock() = Some(id);
    // Scheitert der Start, endet die Beobachtung sofort; sonst erst mit dem Spielende (Ereignis done/error)
    if result.is_err() {
        if let Some(id) = cell.lock().take() {
            tauri::Listener::unlisten(app, id);
        }
    }
    if let Err(e) = &result {
        let f = friendly(&e.msg);
        console::push_log(vec![format!("[DeuClient] FEHLER: {f}")]);
        if f != e.msg {
            console::push_log(vec![format!("[DeuClient] Technische Details: {}", e.msg)]);
        }
        if e.accounts_changed {
            emit("accounts:changed", accounts::state());
        }
        emit("launch:progress", progress("error", &f, 1.0, None));
    }
    result
}
