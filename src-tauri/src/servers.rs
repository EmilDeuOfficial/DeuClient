//! Eigene Minecraft-Server, die auf diesem PC laufen.
//!   servers/<id>/server.json, server.jar (Paper oder Vanilla), server.properties, eula.txt, world/, plugins/
//! Start/Stopp, Live-Konsole mit Befehlseingabe, Spielerliste, Adressen (lokal/LAN/oeffentlich), optionale UPnP-Freigabe.

use crate::errors::{err, AppError, R};
use crate::events::emit;
use crate::net::{download_file, fetch_json, DownloadTask};
use crate::paths::PATHS;
use crate::store::{read_json, write_json};
use crate::util::hide_tokio;
use crate::{java, upnp, versions};
use once_cell::sync::Lazy;
use parking_lot::Mutex;
use regex::Regex;
use serde_json::{json, Value};
use std::collections::{BTreeMap, HashMap, HashSet};
use std::path::PathBuf;
use std::process::Stdio;
use std::sync::Arc;
use tokio::io::{AsyncBufReadExt, AsyncWriteExt, BufReader};

pub fn servers_dir() -> PathBuf {
    PATHS.data.join("servers")
}
fn dir_of(id: &str) -> PathBuf {
    servers_dir().join(id)
}

struct Running {
    log: Vec<String>,
    players: HashSet<String>,
    online: bool,
    started_at: f64,
    cmd_tx: tokio::sync::mpsc::UnboundedSender<String>,
    kill_tx: tokio::sync::mpsc::UnboundedSender<()>,
    exited: Arc<tokio::sync::Notify>,
}

static RUNNING: Lazy<Mutex<HashMap<String, Arc<Mutex<Running>>>>> = Lazy::new(Default::default);

fn text(v: &Value, k: &str) -> String {
    v[k].as_str().unwrap_or("").to_string()
}

/* ---------------- Verwaltung ---------------- */

pub fn list_servers() -> Vec<Value> {
    let Ok(rd) = std::fs::read_dir(servers_dir()) else { return vec![] };
    let mut list: Vec<Value> = rd.flatten().filter_map(|e| read_json(&e.path().join("server.json"))).collect();
    list.sort_by(|a, b| b["created"].as_f64().partial_cmp(&a["created"].as_f64()).unwrap_or(std::cmp::Ordering::Equal));
    list
}

pub fn get_server(id: &str) -> R<Value> {
    if id.contains(['/', '\\']) || id.contains("..") {
        return err(format!("Server \"{id}\" nicht gefunden"));
    }
    match read_json(&dir_of(id).join("server.json")) {
        Some(v) => Ok(v),
        None => err(format!("Server \"{id}\" nicht gefunden")),
    }
}

fn save(cfg: &Value) -> R<()> {
    write_json(&dir_of(cfg["id"].as_str().unwrap_or("")).join("server.json"), cfg)?;
    Ok(())
}

pub fn runtime(id: &str) -> Value {
    match RUNNING.lock().get(id) {
        Some(r) => {
            let r = r.lock();
            json!({ "id": id, "running": true, "online": r.online, "players": r.players.iter().collect::<Vec<_>>(), "startedAt": r.started_at })
        }
        None => json!({ "id": id, "running": false, "online": false, "players": [] }),
    }
}

pub fn all_runtimes() -> Vec<Value> {
    list_servers().iter().map(|s| runtime(s["id"].as_str().unwrap_or(""))).collect()
}

pub fn any_running() -> bool {
    !RUNNING.lock().is_empty()
}

pub fn server_log(id: &str) -> Vec<String> {
    if let Some(r) = RUNNING.lock().get(id) {
        return r.lock().log.clone();
    }
    read_json(&dir_of(id).join("last-log.json")).and_then(|v| v.as_array().cloned()).unwrap_or_default().into_iter().filter_map(|x| x.as_str().map(|s| s.to_string())).collect()
}

fn slug(name: &str) -> String {
    let mut base = String::new();
    let mut dash = true;
    for ch in name.to_lowercase().chars() {
        let rep = match ch {
            'ä' => "ae",
            'ö' => "oe",
            'ü' => "ue",
            'ß' => "ss",
            _ => "",
        };
        let piece = if rep.is_empty() { ch.to_string() } else { rep.to_string() };
        for c in piece.chars() {
            if c.is_ascii_alphanumeric() {
                base.push(c);
                dash = false;
            } else if !dash {
                base.push('-');
                dash = true;
            }
        }
    }
    let base = base.trim_matches('-').to_string();
    let base = if base.is_empty() { "server".to_string() } else { base };
    let mut id = base.clone();
    let mut i = 2;
    while dir_of(&id).exists() {
        id = format!("{base}-{i}");
        i += 1;
    }
    id
}

/// Naechster freier Port ab 25565 (unter den eigenen Servern)
fn next_port() -> u64 {
    let used: HashSet<u64> = list_servers().iter().filter_map(|s| s["port"].as_u64()).collect();
    let mut p = 25565;
    while used.contains(&p) {
        p += 1;
    }
    p
}

/* ---------------- Erstellen ---------------- */

async fn download_server_jar(cfg: &mut Value, on: &(dyn Fn(String) + Send + Sync)) -> R<()> {
    let jar = dir_of(cfg["id"].as_str().unwrap_or("")).join("server.jar");
    let ver = text(cfg, "mcVersion");
    if cfg["type"] == "paper" {
        on(format!("Lade Paper {ver} ..."));
        let build: Value = fetch_json(&format!("https://fill.papermc.io/v3/projects/paper/versions/{}/builds/latest", urlencoding::encode(&ver))).await?;
        let dl = &build["downloads"]["server:default"];
        if dl.is_null() {
            return err(format!("Für Minecraft {ver} gibt es keinen Paper-Build."));
        }
        let mut task = DownloadTask::new(dl["url"].as_str().unwrap_or(""), jar).size(dl["size"].as_u64());
        task.sha256 = dl["checksums"]["sha256"].as_str().map(|s| s.to_string());
        download_file(&task).await?;
        cfg["build"] = json!(build["id"].to_string());
    } else {
        on(format!("Lade Vanilla-Server {ver} ..."));
        let v = versions::get_vanilla_version(&ver).await?;
        let srv = &v["downloads"]["server"];
        if srv.is_null() {
            return err(format!("Minecraft {ver} hat keinen offiziellen Server."));
        }
        download_file(&DownloadTask::new(srv["url"].as_str().unwrap_or(""), jar).sha1(srv["sha1"].as_str().map(|s| s.to_string())).size(srv["size"].as_u64())).await?;
    }
    Ok(())
}

/// Schreibt/aktualisiert server.properties (vorhandene, unbekannte Schluessel bleiben erhalten)
fn write_properties(cfg: &Value) -> R<()> {
    let file = dir_of(cfg["id"].as_str().unwrap_or("")).join("server.properties");
    let mut props: BTreeMap<String, String> = BTreeMap::new();
    let mut order: Vec<String> = Vec::new();
    if let Ok(t) = std::fs::read_to_string(&file) {
        for line in t.lines() {
            if let Some(i) = line.find('=') {
                if i > 0 && !line.starts_with('#') {
                    let k = line[..i].to_string();
                    order.push(k.clone());
                    props.insert(k, line[i + 1..].to_string());
                }
            }
        }
    }
    let mut set = |k: &str, v: String| {
        if !props.contains_key(k) {
            order.push(k.to_string());
        }
        props.insert(k.to_string(), v);
    };
    set("server-port", cfg["port"].to_string());
    set("motd", text(cfg, "motd").replace('\n', "\\n"));
    set("max-players", cfg["maxPlayers"].to_string());
    set("gamemode", text(cfg, "gamemode"));
    set("difficulty", text(cfg, "difficulty"));
    set("online-mode", cfg["onlineMode"].as_bool().unwrap_or(true).to_string());
    set("pvp", cfg["pvp"].as_bool().unwrap_or(true).to_string());
    set("white-list", cfg["whitelist"].as_bool().unwrap_or(false).to_string());
    let mut out = String::from("# Erstellt vom DeuClient\n");
    for k in order {
        if let Some(v) = props.remove(&k) {
            out.push_str(&format!("{k}={v}\n"));
        }
    }
    std::fs::write(file, out)?;
    Ok(())
}

pub async fn create_server(input: &Value, on: impl Fn(String) + Send + Sync) -> R<Value> {
    if input["acceptEula"] != true {
        return err("Bitte die Minecraft-EULA akzeptieren (https://aka.ms/MinecraftEULA).");
    }
    let name = text(input, "name").trim().to_string();
    let motd = text(input, "motd");
    let mut cfg = json!({
        "id": slug(&name),
        "name": if name.is_empty() { "Mein Server".to_string() } else { name.clone() },
        "type": input["type"], "mcVersion": input["mcVersion"], "ramMb": input["ramMb"],
        "port": input["port"].as_u64().filter(|p| *p > 0).unwrap_or_else(next_port),
        "maxPlayers": input["maxPlayers"], "gamemode": input["gamemode"], "difficulty": input["difficulty"],
        "motd": if motd.is_empty() { format!("{name} - gehostet mit dem DeuClient") } else { motd },
        "onlineMode": input["onlineMode"], "pvp": input["pvp"], "whitelist": false,
        "created": crate::instances::now_ms()
    });
    let dir = dir_of(cfg["id"].as_str().unwrap_or(""));
    std::fs::create_dir_all(dir.join("plugins"))?;
    let result: R<()> = async {
        download_server_jar(&mut cfg, &on).await?;
        std::fs::write(dir.join("eula.txt"), format!("# Zugestimmt im DeuClient am {}\neula=true\n", chrono::Utc::now().to_rfc3339()))?;
        write_properties(&cfg)?;
        save(&cfg)?;
        on("Server erstellt".into());
        Ok(())
    }
    .await;
    if let Err(e) = result {
        let _ = std::fs::remove_dir_all(&dir);
        return Err(e);
    }
    Ok(cfg)
}

pub fn update_server(id: &str, patch: &Value) -> R<Value> {
    if RUNNING.lock().contains_key(id) {
        return err("Bitte den Server zuerst stoppen.");
    }
    let mut cfg = get_server(id)?;
    if let Some(p) = patch.as_object() {
        for (k, v) in p {
            if k != "id" {
                cfg[k] = v.clone();
            }
        }
    }
    write_properties(&cfg)?;
    save(&cfg)?;
    Ok(cfg)
}

pub fn delete_server(id: &str) -> R<()> {
    if RUNNING.lock().contains_key(id) {
        return err("Bitte den Server zuerst stoppen.");
    }
    get_server(id)?;
    std::fs::remove_dir_all(dir_of(id))?;
    Ok(())
}

pub fn open_server_folder(id: &str, sub: Option<&str>) -> R<()> {
    get_server(id)?;
    let dir = match sub {
        Some(s) if !s.is_empty() && !s.contains("..") => dir_of(id).join(s),
        _ => dir_of(id),
    };
    std::fs::create_dir_all(&dir)?;
    let _ = opener::open(dir);
    Ok(())
}

/* ---------------- Start / Stopp ---------------- */

fn push_log(id: &str, r: &Arc<Mutex<Running>>, raw: Vec<String>) {
    let ansi = Regex::new(r"\x1b?\[[0-9;]*[A-Za-z]").unwrap();
    let lines: Vec<String> = raw.iter().map(|l| ansi.replace_all(l, "").to_string()).collect();
    {
        let mut g = r.lock();
        g.log.extend(lines.iter().cloned());
        let len = g.log.len();
        if len > 3000 {
            g.log.drain(0..len - 3000);
        }
    }
    emit("server:log", json!({ "id": id, "lines": lines }));
}

pub async fn start_server(id: &str, on: impl Fn(String) + Send + Sync) -> R<()> {
    if RUNNING.lock().contains_key(id) {
        return Ok(());
    }
    let mut cfg = get_server(id)?;
    let dir = dir_of(id);
    if !dir.join("server.jar").exists() {
        download_server_jar(&mut cfg, &on).await?;
    }
    let v = versions::get_vanilla_version(&text(&cfg, "mcVersion")).await?;
    let major = v["javaVersion"]["majorVersion"].as_i64().unwrap_or(21);
    on(format!("Suche Java {major} ..."));
    let j = match java::find_java_for(major).await {
        Some(j) => j,
        None => java::download_temurin(major, |t, _| on(t.to_string())).await?,
    };
    let java_bin = j.path.replace("javaw.exe", "java.exe");
    let ram = cfg["ramMb"].as_i64().unwrap_or(2048);
    let args = vec![format!("-Xms{}M", ram.min(1024)), format!("-Xmx{ram}M"), "-Dfile.encoding=UTF-8".into(), "-Dstdout.encoding=UTF-8".into(), "-Dstderr.encoding=UTF-8".into(), "-jar".into(), "server.jar".into(), "nogui".into()];
    let mut cmd = tokio::process::Command::new(&java_bin);
    cmd.args(&args).current_dir(&dir).stdin(Stdio::piped()).stdout(Stdio::piped()).stderr(Stdio::piped());
    hide_tokio(&mut cmd);
    let mut child = cmd.spawn()?;
    let (cmd_tx, mut cmd_rx) = tokio::sync::mpsc::unbounded_channel::<String>();
    let (kill_tx, mut kill_rx) = tokio::sync::mpsc::unbounded_channel::<()>();
    let exited = Arc::new(tokio::sync::Notify::new());
    let r = Arc::new(Mutex::new(Running { log: vec![], players: HashSet::new(), online: false, started_at: crate::instances::now_ms(), cmd_tx, kill_tx, exited: exited.clone() }));
    RUNNING.lock().insert(id.to_string(), r.clone());
    push_log(id, &r, vec![format!("[DeuClient] Starte {} ({} {}, {ram} MB RAM, Port {})", text(&cfg, "name"), text(&cfg, "type"), text(&cfg, "mcVersion"), cfg["port"])]);
    emit("server:state", runtime(id));

    let mut stdin = child.stdin.take();
    let sid = id.to_string();
    let done_re = Regex::new(r"Done \([\d.,]+s\)!").unwrap();
    let join_re = Regex::new(r": (\w{2,16}) joined the game").unwrap();
    let left_re = Regex::new(r": (\w{2,16}) left the game").unwrap();
    let mut readers = Vec::new();
    for stream in [child.stdout.take().map(|s| Box::pin(s) as std::pin::Pin<Box<dyn tokio::io::AsyncRead + Send>>), child.stderr.take().map(|s| Box::pin(s) as std::pin::Pin<Box<dyn tokio::io::AsyncRead + Send>>)].into_iter().flatten() {
        let (r2, sid2) = (r.clone(), sid.clone());
        let (done_re, join_re, left_re) = (done_re.clone(), join_re.clone(), left_re.clone());
        readers.push(tokio::spawn(async move {
            let mut lines = BufReader::new(stream).split(b'\n');
            while let Ok(Some(raw)) = lines.next_segment().await {
                let line = String::from_utf8_lossy(&raw).trim_end_matches('\r').to_string();
                let mut changed = false;
                if done_re.is_match(&line) {
                    r2.lock().online = true;
                    changed = true;
                }
                if let Some(c) = join_re.captures(&line) {
                    r2.lock().players.insert(c[1].to_string());
                    changed = true;
                }
                if let Some(c) = left_re.captures(&line) {
                    r2.lock().players.remove(&c[1].to_string());
                    changed = true;
                }
                if changed {
                    emit("server:state", runtime(&sid2));
                }
                push_log(&sid2, &r2, vec![line]);
            }
        }));
    }
    let dir2 = dir.clone();
    tokio::spawn(async move {
        let status = loop {
            tokio::select! {
                s = child.wait() => break s.ok(),
                Some(c) = cmd_rx.recv() => {
                    if let Some(si) = stdin.as_mut() {
                        let _ = si.write_all(format!("{c}\n").as_bytes()).await;
                        let _ = si.flush().await;
                    }
                }
                _ = kill_rx.recv() => { let _ = child.kill().await; }
            }
        };
        for h in readers {
            let _ = tokio::time::timeout(std::time::Duration::from_secs(2), h).await;
        }
        let code = status.and_then(|s| s.code());
        push_log(&sid, &r, vec![format!("[DeuClient] Server beendet (Code {})", code.map(|c| c.to_string()).unwrap_or("?".into()))]);
        let tail: Vec<String> = { let g = r.lock(); g.log.iter().rev().take(500).rev().cloned().collect() };
        let _ = write_json(&dir2.join("last-log.json"), &json!(tail));
        let exited = r.lock().exited.clone();
        RUNNING.lock().remove(&sid);
        emit("server:state", runtime(&sid));
        exited.notify_waiters();
    });
    cfg["lastStarted"] = json!(crate::instances::now_ms());
    save(&cfg)?;
    Ok(())
}

pub fn send_command(id: &str, command: &str) -> R<()> {
    let Some(r) = RUNNING.lock().get(id).cloned() else { return err("Server läuft nicht.") };
    let cmd = command.trim_start_matches('/').trim().to_string();
    if cmd.is_empty() {
        return Ok(());
    }
    push_log(id, &r, vec![format!("> {cmd}")]);
    let _ = r.lock().cmd_tx.send(cmd);
    Ok(())
}

/// Sauber stoppen ("stop"), nach 30 s hart beenden
pub async fn stop_server(id: &str) -> R<()> {
    let Some(r) = RUNNING.lock().get(id).cloned() else { return Ok(()) };
    let exited = r.lock().exited.clone();
    let waiter = exited.notified();
    tokio::pin!(waiter);
    waiter.as_mut().enable();
    let _ = r.lock().cmd_tx.send("stop".into());
    if tokio::time::timeout(std::time::Duration::from_secs(30), waiter).await.is_err() {
        let _ = r.lock().kill_tx.send(());
    }
    Ok(())
}

pub async fn stop_all() {
    let ids: Vec<String> = RUNNING.lock().keys().cloned().collect();
    for id in ids {
        let _ = stop_server(&id).await;
    }
}

/* ---------------- Adressen ---------------- */

pub async fn addresses(id: &str) -> R<Value> {
    let cfg = get_server(id)?;
    let port = cfg["port"].as_u64().unwrap_or(25565);
    let suffix = if port == 25565 { String::new() } else { format!(":{port}") };
    let lan = upnp::lan_address().await;
    Ok(json!({
        "local": format!("localhost{suffix}"),
        "lan": lan.map(|l| format!("{l}{suffix}")),
        "publicIp": cfg["publicIp"].as_str().map(|ip| format!("{ip}{suffix}")),
        "upnp": cfg["upnp"] == true
    }))
}

/// Port im Router freigeben (UPnP) - nur auf ausdruecklichen Wunsch des Nutzers
pub async fn enable_upnp(id: &str) -> R<String> {
    let mut cfg = get_server(id)?;
    let ip = upnp::open_port(cfg["port"].as_u64().unwrap_or(25565) as u16, &format!("DeuClient Server {}", text(&cfg, "name"))).await?;
    cfg["upnp"] = json!(true);
    cfg["publicIp"] = json!(ip);
    save(&cfg)?;
    Ok(ip)
}

pub async fn disable_upnp(id: &str) -> R<()> {
    let mut cfg = get_server(id)?;
    let res = upnp::close_port(cfg["port"].as_u64().unwrap_or(25565) as u16).await;
    cfg["upnp"] = json!(false);
    if let Some(o) = cfg.as_object_mut() {
        o.remove("publicIp");
    }
    save(&cfg)?;
    res
}

#[allow(dead_code)]
fn _unused(_: AppError) {}
