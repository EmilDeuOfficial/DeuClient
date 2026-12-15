//! Account-Verwaltung: mehrere Microsoft-Accounts speichern, wechseln, entfernen.
//! Refresh- und Access-Token liegen verschluesselt (DPAPI) in accounts.json und gehen nie an die Oberflaeche.

use crate::crypt::{decrypt, encrypt};
use crate::errors::{err, AppError, R, MSG_ACCOUNT_UNREADABLE};
use crate::instances::now_ms;
use crate::msauth::{login_interactive, login_with_refresh_token, Session};
use crate::paths::PATHS;
use crate::store::{read_json, write_json};
use serde_json::{json, Value};
use tauri::AppHandle;

/// Eigene Kontodatei der Rust-Version: die accounts.json der Electron-Version bleibt unangetastet (nur lesend importiert)
fn file() -> std::path::PathBuf {
    PATHS.data.join("accounts-rust.json")
}

/// Uebernimmt Konten der Electron-Version, deren Tokens sich lesen lassen (neu verschluesselt mit DPAPI)
fn import_legacy() -> Option<Value> {
    let legacy = read_json(&PATHS.accounts)?;
    let mut list = Vec::new();
    for a in legacy["accounts"].as_array()? {
        let (Some(refresh), Some(access)) = (decrypt(a["refresh"].as_str().unwrap_or("")), decrypt(a["access"].as_str().unwrap_or(""))) else { continue };
        let mut v = a.clone();
        v["refresh"] = json!(encrypt(&refresh)?);
        v["access"] = json!(encrypt(&access)?);
        list.push(v);
    }
    if list.is_empty() {
        return None;
    }
    let active = if list.iter().any(|a| a["uuid"] == legacy["activeUuid"]) { legacy["activeUuid"].clone() } else { list[0]["uuid"].clone() };
    Some(json!({ "accounts": list, "activeUuid": active }))
}

fn load() -> Value {
    let mut v = read_json(&file()).or_else(|| {
        let imported = import_legacy();
        if let Some(i) = &imported {
            let _ = write_json(&file(), i);
        }
        imported
    }).unwrap_or_else(|| json!({ "accounts": [], "activeUuid": null }));
    if !v["accounts"].is_array() {
        v["accounts"] = json!([]);
    }
    v
}

fn save(v: &Value) {
    let _ = write_json(&file(), v);
}

pub fn state() -> Value {
    let f = load();
    let list: Vec<Value> = f["accounts"].as_array().unwrap().iter().map(|a| json!({ "uuid": a["uuid"], "name": a["name"], "skinUrl": a["skinUrl"] })).collect();
    json!({ "accounts": list, "activeUuid": f["activeUuid"] })
}

fn to_stored(s: &Session) -> R<Value> {
    let enc = |t: &str| encrypt(t).ok_or_else(|| AppError::new("Sichere Speicherung (DPAPI) ist nicht verfügbar"));
    let mut v = json!({
        "uuid": s.uuid, "name": s.name,
        "refresh": enc(&s.refresh_token)?, "access": enc(&s.access_token)?,
        "expiresAt": s.expires_at, "xuid": s.xuid
    });
    if let Some(u) = &s.skin_url {
        v["skinUrl"] = json!(u);
    }
    Ok(v)
}

fn upsert(session: &Session, make_active: bool) -> R<()> {
    let mut f = load();
    let stored = to_stored(session)?;
    let list = f["accounts"].as_array_mut().unwrap();
    match list.iter().position(|a| a["uuid"] == stored["uuid"]) {
        Some(i) => list[i] = stored.clone(),
        None => list.push(stored.clone()),
    }
    if make_active || f["activeUuid"].is_null() {
        f["activeUuid"] = stored["uuid"].clone();
    }
    save(&f);
    Ok(())
}

pub async fn add_account(app: &AppHandle) -> R<Value> {
    let session = login_interactive(app).await?;
    upsert(&session, true)?;
    Ok(state())
}

pub fn select_account(uuid: &str) -> Value {
    let mut f = load();
    if f["accounts"].as_array().unwrap().iter().any(|a| a["uuid"] == uuid) {
        f["activeUuid"] = json!(uuid);
    }
    save(&f);
    state()
}

pub fn remove_account(uuid: &str) -> Value {
    let mut f = load();
    f["accounts"].as_array_mut().unwrap().retain(|a| a["uuid"] != uuid);
    if f["activeUuid"] == uuid {
        f["activeUuid"] = f["accounts"].as_array().unwrap().first().map(|a| a["uuid"].clone()).unwrap_or(Value::Null);
    }
    save(&f);
    state()
}

fn unreadable() -> AppError {
    AppError { msg: MSG_ACCOUNT_UNREADABLE.into(), accounts_changed: true, ..Default::default() }
}

/// Liefert eine gueltige Spielsitzung fuer den aktiven Account (Token wird still erneuert, wenn er bald ablaeuft)
pub async fn active_session() -> R<Session> {
    let f = load();
    let Some(acc) = f["accounts"].as_array().unwrap().iter().find(|a| a["uuid"] == f["activeUuid"]).cloned() else {
        return err("Bitte zuerst mit einem Microsoft-Account anmelden.");
    };
    let uuid = acc["uuid"].as_str().unwrap_or("").to_string();
    let refresh = decrypt(acc["refresh"].as_str().unwrap_or(""));
    let access = decrypt(acc["access"].as_str().unwrap_or(""));
    let (Some(refresh), Some(access)) = (refresh, access) else {
        remove_account(&uuid);
        return Err(unreadable());
    };
    let expires = acc["expiresAt"].as_f64().unwrap_or(0.0);
    if expires - now_ms() > 10.0 * 60.0 * 1000.0 {
        return Ok(Session {
            uuid,
            name: acc["name"].as_str().unwrap_or("").into(),
            skin_url: acc["skinUrl"].as_str().map(|s| s.to_string()),
            access_token: access,
            expires_at: expires,
            refresh_token: refresh,
            xuid: acc["xuid"].as_str().unwrap_or("0").into(),
        });
    }
    match login_with_refresh_token(&refresh).await {
        Ok(s) => {
            upsert(&s, true)?;
            Ok(s)
        }
        Err(e) => {
            eprintln!("[Login] Refresh fehlgeschlagen: {}", e.msg);
            err(format!("Die Anmeldung für {} ist abgelaufen. Bitte füge den Account im Account-Menü neu hinzu.", acc["name"].as_str().unwrap_or("")))
        }
    }
}

/// Beim Launcher-Start: Tokens im Hintergrund auffrischen, damit Name/Skin aktuell sind
pub async fn refresh_all_quietly() -> Value {
    let f = load();
    for acc in f["accounts"].as_array().unwrap().clone() {
        if acc["expiresAt"].as_f64().unwrap_or(0.0) - now_ms() > 60.0 * 60.0 * 1000.0 {
            continue;
        }
        let uuid = acc["uuid"].as_str().unwrap_or("").to_string();
        match decrypt(acc["refresh"].as_str().unwrap_or("")) {
            None => {
                remove_account(&uuid);
            }
            Some(r) => {
                if let Ok(s) = login_with_refresh_token(&r).await {
                    let _ = upsert(&s, false);
                }
            }
        }
    }
    state()
}
