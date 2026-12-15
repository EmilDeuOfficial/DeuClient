//! Konsolenfenster mit der Spielausgabe (Ringpuffer) und Hilfen zum Oeffnen.

use crate::events::emit;
use once_cell::sync::Lazy;
use parking_lot::Mutex;
use tauri::{AppHandle, Manager, WebviewUrl, WebviewWindowBuilder};

static BUFFER: Lazy<Mutex<Vec<String>>> = Lazy::new(|| Mutex::new(Vec::new()));

pub fn push_log(lines: Vec<String>) {
    {
        let mut b = BUFFER.lock();
        b.extend(lines.iter().cloned());
        let len = b.len();
        if len > 5000 {
            b.drain(0..len - 5000);
        }
    }
    emit("game:log", lines);
}

pub fn logs() -> Vec<String> {
    BUFFER.lock().clone()
}

pub fn clear() {
    BUFFER.lock().clear();
}

pub fn open_window(app: &AppHandle) {
    if let Some(w) = app.get_webview_window("console") {
        let _ = w.show();
        let _ = w.set_focus();
        return;
    }
    let _ = WebviewWindowBuilder::new(app, "console", WebviewUrl::App("index.html#console".into()))
        .title(if crate::settings::en() { "DeuClient - Console" } else { "DeuClient - Konsole" })
        .inner_size(900.0, 560.0)
        .min_inner_size(560.0, 320.0)
        .decorations(false)
        .background_color(tauri::window::Color(11, 11, 12, 255))
        .center()
        .build();
}

pub fn close_window(app: &AppHandle) {
    if let Some(w) = app.get_webview_window("console") {
        let _ = w.close();
    }
}
