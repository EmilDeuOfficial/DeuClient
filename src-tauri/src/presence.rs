//! Discord Rich Presence: zeigt auf Discord "Spielt DeuClient", solange Minecraft laeuft.
//! Spricht direkt mit dem lokalen Discord-Client ueber die Named Pipe discord-ipc-0..9,
//! ohne Anmeldung und ohne Netzwerk. Laeuft Discord nicht, passiert nichts.

use crate::settings;
use once_cell::sync::Lazy;
use parking_lot::Mutex;
use serde_json::{json, Value};
use std::fs::{File, OpenOptions};
use std::io::{Read, Write};
use std::sync::mpsc::{channel, Receiver, RecvTimeoutError, Sender};
use std::time::Duration;

/// Application ID der Discord-App "DeuClient" (discord.com/developers/applications).
/// Leer: die Funktion ist aus. Die ID ist oeffentlich, kein Geheimnis.
const APP_ID: &str = "1583189210548928707";
/// Name des Bildes in der Discord-App unter Rich Presence > Art Assets.
const LARGE_IMAGE: &str = "deuclient";
/// GitHub leitet "latest" immer auf den Installer der zuletzt veroeffentlichten Version um.
const DOWNLOAD_URL: &str = "https://github.com/EmilDeuOfficial/DeuClient/releases/latest/download/DeuClient-Setup.exe";

enum Cmd {
    Set(Value),
    Clear,
}

static TX: Lazy<Mutex<Sender<Cmd>>> = Lazy::new(|| {
    let (tx, rx) = channel();
    std::thread::Builder::new().name("discord-presence".into()).spawn(move || worker(rx)).ok();
    Mutex::new(tx)
});

/// Minecraft wurde gestartet (pid = Prozess des Spiels).
pub fn playing(pid: u32, mc_version: &str, started_ms: f64) {
    if APP_ID.is_empty() || !settings::bool("discordPresence") {
        return;
    }
    let de = !settings::en();
    let details = if de { format!("Spielt Minecraft {mc_version}") } else { format!("Playing Minecraft {mc_version}") };
    let activity = json!({
        "details": details,
        "timestamps": { "start": (started_ms / 1000.0) as i64 },
        "assets": { "large_image": LARGE_IMAGE, "large_text": "DeuClient" },
        "buttons": [{ "label": "Download", "url": DOWNLOAD_URL }],
        "instance": false,
        "pid": pid,
    });
    let _ = TX.lock().send(Cmd::Set(activity));
}

/// Spiel beendet oder Funktion ausgeschaltet.
pub fn clear() {
    if APP_ID.is_empty() {
        return;
    }
    let _ = TX.lock().send(Cmd::Clear);
}

fn worker(rx: Receiver<Cmd>) {
    let mut conn: Option<File> = None;
    let mut current: Option<Value> = None;
    loop {
        match rx.recv_timeout(Duration::from_secs(30)) {
            Ok(Cmd::Set(a)) => {
                current = Some(a);
                push(&mut conn, current.as_ref());
            }
            Ok(Cmd::Clear) => {
                current = None;
                push(&mut conn, None);
                conn = None;
            }
            // Discord wurde erst nach dem Spielstart geoeffnet oder neu gestartet: nachreichen
            Err(RecvTimeoutError::Timeout) => {
                if current.is_some() && conn.is_none() {
                    push(&mut conn, current.as_ref());
                }
            }
            Err(RecvTimeoutError::Disconnected) => break,
        }
    }
}

fn push(conn: &mut Option<File>, activity: Option<&Value>) {
    for _ in 0..2 {
        if conn.is_none() {
            *conn = connect();
        }
        let Some(f) = conn.as_mut() else { return };
        if set_activity(f, activity).is_ok() {
            return;
        }
        *conn = None;
    }
}

fn connect() -> Option<File> {
    for i in 0..10 {
        let Ok(mut f) = OpenOptions::new().read(true).write(true).open(format!(r"\\.\pipe\discord-ipc-{i}")) else { continue };
        let hello = json!({ "v": 1, "client_id": APP_ID });
        if write_frame(&mut f, 0, &hello).is_ok() && matches!(read_frame(&mut f), Ok((1, _))) {
            return Some(f);
        }
    }
    None
}

fn set_activity(f: &mut File, activity: Option<&Value>) -> std::io::Result<()> {
    let req = json!({
        "cmd": "SET_ACTIVITY",
        "args": { "pid": activity.and_then(|a| a["pid"].as_u64()).unwrap_or(std::process::id() as u64), "activity": activity },
        "nonce": uuid::Uuid::new_v4().to_string(),
    });
    write_frame(f, 1, &req)?;
    // Discord antwortet jedes Mal; ein Fehler dort (z. B. ungueltige ID) beendet die Verbindung
    match read_frame(f)? {
        (1, v) if v["evt"] != "ERROR" => Ok(()),
        _ => Err(std::io::Error::other("discord rejected activity")),
    }
}

fn write_frame(f: &mut File, op: u32, payload: &Value) -> std::io::Result<()> {
    let body = serde_json::to_vec(payload).unwrap_or_default();
    let mut buf = Vec::with_capacity(8 + body.len());
    buf.extend_from_slice(&op.to_le_bytes());
    buf.extend_from_slice(&(body.len() as u32).to_le_bytes());
    buf.extend_from_slice(&body);
    f.write_all(&buf)?;
    f.flush()
}

fn read_frame(f: &mut File) -> std::io::Result<(u32, Value)> {
    let mut head = [0u8; 8];
    f.read_exact(&mut head)?;
    let op = u32::from_le_bytes([head[0], head[1], head[2], head[3]]);
    let len = u32::from_le_bytes([head[4], head[5], head[6], head[7]]) as usize;
    if len > 1 << 20 {
        return Err(std::io::Error::other("frame too large"));
    }
    let mut body = vec![0u8; len];
    f.read_exact(&mut body)?;
    Ok((op, serde_json::from_slice(&body).unwrap_or(Value::Null)))
}
