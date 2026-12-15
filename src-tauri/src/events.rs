//! Ereignisse an die Oberflaeche (alle Fenster) und gemeinsamer Zugriff auf das App-Handle.

use once_cell::sync::OnceCell;
use serde::Serialize;
use serde_json::{json, Value};
use tauri::{AppHandle, Emitter};

pub static APP: OnceCell<AppHandle> = OnceCell::new();

pub fn emit<S: Serialize + Clone>(channel: &str, payload: S) {
    if let Some(app) = APP.get() {
        let _ = app.emit(channel, payload);
    }
}

/// Fortschritt (Spielstart, Downloads): { stage, text, percent, detail? }
pub fn progress(stage: &str, text: &str, percent: f64, detail: Option<&str>) -> Value {
    let mut v = json!({ "stage": stage, "text": text, "percent": percent });
    if let Some(d) = detail {
        v["detail"] = json!(d);
    }
    v
}
