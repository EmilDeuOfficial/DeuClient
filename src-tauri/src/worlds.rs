//! Einstellungen einer Einzelspieler-Welt lesen und aendern (Name, Spielmodus, Schwierigkeit, Cheats, Spielregeln).
//! Unterstuetzt den Aufbau ab Minecraft 26.1 (difficulty_settings, players/data, data/minecraft/game_rules.dat) und den aelteren.

use crate::errors::{err, R};
use crate::nbt::{read_file, string_tag, write_file, NbtFile, Tag};
use serde_json::{json, Map, Value};
use std::path::{Path, PathBuf};

const DIFFICULTIES: [&str; 4] = ["peaceful", "easy", "normal", "hard"];

const RULES: [(&str, [&str; 2]); 8] = [
    ("keepInventory", ["minecraft:keep_inventory", "keepInventory"]),
    ("mobGriefing", ["minecraft:mob_griefing", "mobGriefing"]),
    ("daylightCycle", ["minecraft:advance_time", "doDaylightCycle"]),
    ("weatherCycle", ["minecraft:advance_weather", "doWeatherCycle"]),
    ("mobSpawning", ["minecraft:spawn_mobs", "doMobSpawning"]),
    ("immediateRespawn", ["minecraft:immediate_respawn", "doImmediateRespawn"]),
    ("fallDamage", ["minecraft:fall_damage", "fallDamage"]),
    ("pvp", ["minecraft:pvp", "pvp"]),
];

struct World {
    level: NbtFile,
    player_file: Option<(PathBuf, NbtFile)>,
    rules_file: Option<(PathBuf, NbtFile)>,
}

impl World {
    fn data(&self) -> &Tag {
        self.level.root.get("Data").unwrap()
    }
    fn data_mut(&mut self) -> &mut Tag {
        self.level.root.get_mut("Data").unwrap()
    }
    fn player(&self) -> Option<&Tag> {
        match &self.player_file {
            Some((_, f)) => Some(&f.root),
            None => self.data().compound("Player"),
        }
    }
    fn rules(&self) -> Option<&Tag> {
        match &self.rules_file {
            Some((_, f)) => f.root.compound("data"),
            None => self.data().compound("game_rules").or_else(|| self.data().compound("GameRules")),
        }
    }
}

fn uuid_of(tag: Option<&Tag>) -> Option<String> {
    let Some(Tag::IntArray(raw)) = tag else { return None };
    if raw.len() != 20 {
        return None;
    }
    let h = hex::encode(&raw[4..]);
    Some(format!("{}-{}-{}-{}-{}", &h[0..8], &h[8..12], &h[12..16], &h[16..20], &h[20..]))
}

fn open(dir: &Path) -> R<World> {
    let level = read_file(&dir.join("level.dat"))?;
    if level.root.compound("Data").is_none() {
        return err("level.dat ist unvollständig");
    }
    let mut w = World { level, player_file: None, rules_file: None };
    if let Some(uuid) = uuid_of(w.data().get("singleplayer_uuid")) {
        let p = dir.join("players").join("data").join(format!("{uuid}.dat"));
        if p.exists() {
            w.player_file = Some((p.clone(), read_file(&p)?));
        }
    }
    let rp = dir.join("data").join("minecraft").join("game_rules.dat");
    if rp.exists() {
        w.rules_file = Some((rp.clone(), read_file(&rp)?));
    }
    Ok(w)
}

fn rule_value(tag: &Tag) -> bool {
    match tag.string() {
        Some(s) => s == "true",
        None => tag.number().unwrap_or(0) != 0,
    }
}

fn settings_of(w: &World, folder: &str) -> Value {
    let d = w.data();
    let modern = d.compound("difficulty_settings");
    let named = modern.and_then(|m| m.get("difficulty")).and_then(|t| t.string());
    let legacy = d.get("Difficulty").and_then(|t| t.number()).unwrap_or(2) as usize;
    let difficulty = named.unwrap_or_else(|| DIFFICULTIES.get(legacy).unwrap_or(&"normal").to_string());
    let flag = |key_modern: &str, key_old: &str| -> bool {
        let t = match modern {
            Some(m) => m.get(key_modern),
            None => d.get(key_old),
        };
        t.and_then(|t| t.number()).unwrap_or(0) != 0
    };
    let mut rules = Map::new();
    for (rule, keys) in RULES {
        if let Some(tag) = keys.iter().find_map(|k| w.rules().and_then(|r| r.get(k))) {
            rules.insert(rule.to_string(), json!(rule_value(tag)));
        }
    }
    json!({
        "name": d.get("LevelName").and_then(|t| t.string()).unwrap_or_else(|| folder.to_string()),
        "gameMode": w.player().and_then(|p| p.get("playerGameType")).and_then(|t| t.number())
            .or_else(|| d.get("GameType").and_then(|t| t.number())).unwrap_or(0),
        "difficulty": difficulty,
        "difficultyLocked": flag("locked", "DifficultyLocked"),
        "hardcore": flag("hardcore", "hardcore"),
        "allowCommands": d.get("allowCommands").and_then(|t| t.number()).unwrap_or(0) != 0,
        "rules": Value::Object(rules)
    })
}

pub fn read_world_settings(dir: &Path) -> R<Value> {
    let w = open(dir)?;
    Ok(settings_of(&w, &dir.file_name().map(|s| s.to_string_lossy().to_string()).unwrap_or_default()))
}

/// Kurzangaben fuer die Weltenliste (liest nur level.dat)
pub struct Summary {
    pub name: Option<String>,
    pub last_played: Option<f64>,
    pub game_mode: Option<i64>,
    pub hardcore: bool,
}

pub fn read_world_summary(dir: &Path) -> Summary {
    let empty = Summary { name: None, last_played: None, game_mode: None, hardcore: false };
    let Ok(level) = read_file(&dir.join("level.dat")) else { return empty };
    let Some(data) = level.root.compound("Data") else { return empty };
    let modern = data.compound("difficulty_settings");
    let hc = match modern {
        Some(m) => m.get("hardcore"),
        None => data.get("hardcore"),
    };
    Summary {
        name: data.get("LevelName").and_then(|t| t.string()),
        last_played: data.get("LastPlayed").and_then(|t| t.number()).map(|n| n as f64),
        game_mode: data.get("GameType").and_then(|t| t.number()),
        hardcore: hc.and_then(|t| t.number()).unwrap_or(0) != 0,
    }
}

/// Schreibt nur, was sich geaendert hat
pub fn write_world_settings(dir: &Path, next: &Value) -> R<()> {
    let mut w = open(dir)?;
    let folder = dir.file_name().map(|s| s.to_string_lossy().to_string()).unwrap_or_default();
    let cur = settings_of(&w, &folder);
    let mut level_changed = false;
    let mut player_changed = false;
    let mut rules_changed = false;

    let name: String = next["name"].as_str().unwrap_or("").trim().chars().take(64).collect();
    if !name.is_empty() && Some(name.as_str()) != cur["name"].as_str() {
        w.data_mut().set("LevelName", string_tag(&name));
        level_changed = true;
    }
    let mode = next["gameMode"].as_i64().unwrap_or(0);
    if Some(mode) != cur["gameMode"].as_i64() && (0..=3).contains(&mode) {
        w.data_mut().set_number("GameType", mode, false);
        level_changed = true;
        if let Some((_, f)) = w.player_file.as_mut() {
            f.root.set_number("playerGameType", mode, false);
            player_changed = true;
        } else if let Some(p) = w.data_mut().get_mut("Player") {
            p.set_number("playerGameType", mode, false);
            player_changed = true;
        }
    }
    let diff = next["difficulty"].as_str().unwrap_or("normal").to_string();
    let locked = next["difficultyLocked"].as_bool().unwrap_or(false);
    let hardcore = next["hardcore"].as_bool().unwrap_or(false);
    if (Some(diff.as_str()) != cur["difficulty"].as_str() || Some(locked) != cur["difficultyLocked"].as_bool() || Some(hardcore) != cur["hardcore"].as_bool())
        && DIFFICULTIES.contains(&diff.as_str())
    {
        let has_modern = w.data().compound("difficulty_settings").is_some();
        if has_modern {
            let m = w.data_mut().get_mut("difficulty_settings").unwrap();
            m.set("difficulty", string_tag(&diff));
            m.set_number("locked", locked as i64, true);
            m.set_number("hardcore", hardcore as i64, true);
        } else {
            let d = w.data_mut();
            d.set_number("Difficulty", DIFFICULTIES.iter().position(|x| *x == diff).unwrap_or(2) as i64, true);
            d.set_number("DifficultyLocked", locked as i64, true);
            d.set_number("hardcore", hardcore as i64, true);
        }
        level_changed = true;
    }
    let allow = next["allowCommands"].as_bool().unwrap_or(false);
    if Some(allow) != cur["allowCommands"].as_bool() {
        w.data_mut().set("allowCommands", Tag::Byte(allow as i8));
        level_changed = true;
    }
    if let Some(rules) = next["rules"].as_object() {
        for (rule, value) in rules {
            let Some(value) = value.as_bool() else { continue };
            let Some(cur_val) = cur["rules"].get(rule).and_then(|v| v.as_bool()) else { continue };
            if cur_val == value {
                continue;
            }
            let Some((_, keys)) = RULES.iter().find(|(r, _)| r == rule) else { continue };
            let in_file = w.rules_file.is_some();
            let rules_tag: Option<&mut Tag> = if let Some((_, f)) = w.rules_file.as_mut() {
                f.root.get_mut("data")
            } else {
                let d = w.level.root.get_mut("Data").unwrap();
                if d.compound("game_rules").is_some() { d.get_mut("game_rules") } else { d.get_mut("GameRules") }
            };
            let Some(rt) = rules_tag else { continue };
            let Some(key) = keys.iter().find(|k| rt.has(k)) else { continue };
            let is_str = rt.get(key).map(|t| t.string().is_some()).unwrap_or(false);
            rt.set(key, if is_str { string_tag(&value.to_string()) } else { Tag::Byte(value as i8) });
            if in_file { rules_changed = true } else { level_changed = true }
        }
    }

    // Spielerdaten, die in level.dat liegen, werden mit level.dat gespeichert
    if player_changed && w.player_file.is_none() {
        level_changed = true;
    }
    if level_changed {
        write_file(&dir.join("level.dat"), &w.level, Some(&dir.join("level.dat_old")))?;
    }
    if player_changed {
        if let Some((p, f)) = &w.player_file {
            let backup = PathBuf::from(format!("{}_old", p.display()));
            write_file(p, f, Some(&backup))?;
        }
    }
    if rules_changed {
        if let Some((p, f)) = &w.rules_file {
            write_file(p, f, None)?;
        }
    }
    Ok(())
}

/// true, solange Minecraft die Welt geoeffnet haelt (gesperrte session.lock)
pub fn world_in_use(dir: &Path) -> bool {
    let lock = dir.join("session.lock");
    match std::fs::OpenOptions::new().read(true).write(true).open(&lock) {
        Ok(_) => false,
        Err(e) => e.kind() != std::io::ErrorKind::NotFound,
    }
}
