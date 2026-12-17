//! Launcher-Einstellungen (settings.json im Datenordner).

use crate::paths::PATHS;
use crate::store::{read_json, write_json};
use once_cell::sync::Lazy;
use parking_lot::Mutex;
use serde_json::{json, Map, Value};

fn default_ram() -> u64 {
    let mut sys = sysinfo::System::new();
    sys.refresh_memory();
    let mb = sys.total_memory() / 1024 / 1024;
    (mb / 4 / 512 * 512).clamp(2048, 8192)
}

pub fn defaults() -> Map<String, Value> {
    let v = json!({
        "ramMb": default_ram(),
        "javaPath": "",
        "jvmArgs": "-XX:+UseG1GC -XX:+ParallelRefProcEnabled -XX:MaxGCPauseMillis=200",
        "width": 1280,
        "height": 720,
        "fullscreen": false,
        "afterLaunch": "minimize",
        "language": "de",
        "showConsole": true,
        "discordPresence": true,
        "parallelDownloads": 12,
        "selectedInstance": "deusmp",
        "launchOnStartup": false,
        "animations": true,
        "themeColor": "#2eff7a",
        "gamePriority": "normal",
        "packView": "cards",
        "setupDone": false
    });
    v.as_object().cloned().unwrap_or_default()
}

static CACHE: Lazy<Mutex<Option<Map<String, Value>>>> = Lazy::new(|| Mutex::new(None));

pub fn get() -> Value {
    let mut c = CACHE.lock();
    if c.is_none() {
        let mut m = defaults();
        if let Some(Value::Object(saved)) = read_json(&PATHS.settings) {
            for (k, v) in saved {
                m.insert(k, v);
            }
        }
        *c = Some(m);
    }
    Value::Object(c.clone().unwrap())
}

pub fn save(patch: &Value) -> Value {
    let mut cur = match get() {
        Value::Object(m) => m,
        _ => Map::new(),
    };
    if let Some(p) = patch.as_object() {
        for (k, v) in p {
            cur.insert(k.clone(), v.clone());
        }
    }
    // Schalter ausgeschaltet: laufenden Discord-Status sofort entfernen
    if patch.get("discordPresence").and_then(|v| v.as_bool()) == Some(false) {
        crate::presence::clear();
    }
    let out = Value::Object(cur.clone());
    let _ = write_json(&PATHS.settings, &out);
    *CACHE.lock() = Some(cur);
    out
}

pub fn str(key: &str) -> String {
    get().get(key).and_then(|v| v.as_str()).unwrap_or("").to_string()
}
/// Oberflaeche steht nicht auf Deutsch, also Englisch fuer Texte, die das Betriebssystem anzeigt (Fenstertitel, Dateidialoge)
pub fn en() -> bool {
    str("language") != "de"
}
pub fn bool(key: &str) -> bool {
    get().get(key).and_then(|v| v.as_bool()).unwrap_or(false)
}
pub fn num(key: &str) -> i64 {
    get().get(key).and_then(|v| v.as_i64()).unwrap_or(0)
}
