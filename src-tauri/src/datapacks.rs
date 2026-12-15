//! Datapacks eines Modpacks liegen in <instanz>/datapacks. Mit DeuCore laedt das Spiel den Ordner selbst,
//! sonst kopiert der Launcher sie vor dem Start in die vorhandenen Welten.

use crate::deucore::DEUCORE_FILE;
use crate::instances::instance_dir;
use crate::store::{read_json, write_json};
use serde_json::{json, Map, Value};

pub fn sync_datapacks(instance_id: &str) {
    let dir = instance_dir(instance_id);
    let source = dir.join("datapacks");
    let saves = dir.join("saves");
    let manifest_file = dir.join("deu-datapacks.json");
    let manifest: Map<String, Value> = match read_json(&manifest_file) {
        Some(Value::Object(m)) => m,
        _ => Map::new(),
    };
    let core_loads = dir.join("mods").join(DEUCORE_FILE).exists();
    let wanted: Vec<String> = if !core_loads && source.exists() {
        std::fs::read_dir(&source)
            .map(|rd| rd.flatten().map(|e| e.file_name().to_string_lossy().to_string()).filter(|f| f.to_lowercase().ends_with(".zip")).collect())
            .unwrap_or_default()
    } else {
        vec![]
    };
    if wanted.is_empty() && manifest.is_empty() {
        return;
    }
    let mut next = Map::new();
    if let Ok(rd) = std::fs::read_dir(&saves) {
        for e in rd.flatten() {
            let world = e.file_name().to_string_lossy().to_string();
            if !e.path().join("level.dat").exists() {
                continue;
            }
            let target = e.path().join("datapacks");
            let copied: Vec<String> = manifest.get(&world).and_then(|v| v.as_array()).map(|a| a.iter().filter_map(|x| x.as_str().map(|s| s.to_string())).collect()).unwrap_or_default();
            for file in &copied {
                if !wanted.contains(file) {
                    let _ = std::fs::remove_file(target.join(file));
                }
            }
            let mut kept = Vec::new();
            for file in &wanted {
                let dest = target.join(file);
                if dest.exists() && !copied.contains(file) {
                    continue;
                }
                let _ = std::fs::create_dir_all(&target);
                if std::fs::copy(source.join(file), &dest).is_ok() {
                    kept.push(file.clone());
                }
            }
            if !kept.is_empty() {
                next.insert(world, json!(kept));
            }
        }
    }
    let _ = write_json(&manifest_file, &Value::Object(next));
}
