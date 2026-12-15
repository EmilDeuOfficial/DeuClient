//! Kleine Helfer zum sicheren Lesen/Schreiben von JSON-Dateien.

use serde_json::Value;
use std::path::Path;

pub fn read_json(file: &Path) -> Option<Value> {
    let text = std::fs::read_to_string(file).ok()?;
    let text = text.trim_start_matches('\u{feff}');
    serde_json::from_str(text).ok()
}

/// Schreibt atomar (erst temporaere Datei, dann umbenennen), damit bei Absturz nichts kaputtgeht.
pub fn write_json(file: &Path, data: &Value) -> std::io::Result<()> {
    if let Some(dir) = file.parent() {
        std::fs::create_dir_all(dir)?;
    }
    let tmp = file.with_extension(format!("{}.tmp", std::process::id()));
    std::fs::write(&tmp, serde_json::to_string_pretty(data).unwrap_or_default())?;
    if file.exists() {
        let _ = std::fs::remove_file(file);
    }
    std::fs::rename(&tmp, file)
}

pub fn copy_dir(from: &Path, to: &Path) -> std::io::Result<()> {
    std::fs::create_dir_all(to)?;
    for e in std::fs::read_dir(from)? {
        let e = e?;
        let target = to.join(e.file_name());
        if e.file_type()?.is_dir() {
            copy_dir(&e.path(), &target)?;
        } else {
            std::fs::copy(e.path(), target)?;
        }
    }
    Ok(())
}
