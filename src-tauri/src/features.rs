//! Kanaele, die noch nicht auf Rust umgestellt sind (werden schrittweise ersetzt).

use crate::errors::R;
use crate::ipc::{unported, A};
use serde_json::Value;
use tauri::{AppHandle, WebviewWindow};

pub async fn dispatch(_app: &AppHandle, _win: &WebviewWindow, ch: &str, _a: A) -> R<Value> {
    Err(unported(ch))
}
