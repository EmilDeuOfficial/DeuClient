//! Fehler melden: schickt die Meldung an den Dienst in server/cosmetics (gleiche Adresse wie in assets/deucore/online.json).
//! Der Betreiber sieht die Meldungen unter <Dienst>/admin.

use crate::errors::{err, R};
use serde_json::{json, Value};
use std::time::Duration;

const DEFAULT_SERVICE: &str = "https://xarosmp.de/deuclient";

fn service_url() -> String {
    std::env::var("DEUCLIENT_SERVICE")
        .ok()
        .filter(|s| !s.trim().is_empty())
        .unwrap_or_else(|| DEFAULT_SERVICE.to_string())
        .trim_end_matches('/')
        .to_string()
}

fn text(v: &Value, key: &str, max: usize) -> String {
    v.get(key).and_then(|x| x.as_str()).unwrap_or("").chars().take(max).collect()
}

/// Meldung senden. Eingabe: { title, text, version, mc, player, includeLog }
pub async fn send(input: &Value) -> R<Value> {
    let title = text(input, "title", 120);
    let body = text(input, "text", 4000);
    if title.trim().chars().count() < 3 || body.trim().chars().count() < 5 {
        return err("Bitte Titel und Beschreibung ausfüllen.");
    }
    let info = if input.get("includeLog").and_then(|x| x.as_bool()).unwrap_or(false) {
        let lines = crate::console::logs();
        let tail = lines.iter().rev().take(80).rev().cloned().collect::<Vec<_>>().join("\n");
        tail.chars().rev().take(5500).collect::<Vec<_>>().into_iter().rev().collect::<String>()
    } else {
        String::new()
    };
    let os = sysinfo::System::long_os_version().unwrap_or_else(|| "Windows".into());
    let payload = json!({
        "kind": "launcher",
        "title": title,
        "text": body,
        "version": text(input, "version", 40),
        "mc": text(input, "mc", 40),
        "os": os.chars().take(80).collect::<String>(),
        "player": text(input, "player", 32),
        "info": info,
    });
    let res = crate::net::CLIENT
        .post(format!("{}/report", service_url()))
        .timeout(Duration::from_secs(20))
        .json(&payload)
        .send()
        .await?;
    if res.status().is_success() {
        return Ok(json!({ "ok": true }));
    }
    let status = res.status().as_u16();
    let message = res.json::<Value>().await.ok().and_then(|v| v.get("error").and_then(|e| e.as_str()).map(String::from));
    match status {
        429 => err("Du hast gerade zu viele Meldungen geschickt. Versuche es später noch einmal."),
        404 | 405 => err("Der Meldedienst kennt diese Funktion noch nicht. Bitte melde den Fehler über GitHub."),
        _ => err(format!("Der Meldedienst hat die Meldung abgelehnt ({}).", message.unwrap_or_else(|| status.to_string()))),
    }
}
