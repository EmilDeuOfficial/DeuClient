//! Offizieller Microsoft-Login fuer Minecraft (Java Edition):
//!   Microsoft OAuth2 (Login-Fenster) -> Xbox Live -> XSTS -> Minecraft Services -> Profil.
//! Es gibt bewusst KEINEN Offline-/Cracked-Login.

use crate::errors::{err, AppError, R};
use crate::net::{fetch_json_with, CLIENT};
use serde::Deserialize;
use serde_json::{json, Value};
use std::sync::{Arc, Mutex};
use tauri::{AppHandle, Manager, WebviewUrl, WebviewWindowBuilder};

#[derive(Clone, Debug)]
pub struct Session {
    pub uuid: String,
    pub name: String,
    pub skin_url: Option<String>,
    pub access_token: String,
    pub expires_at: f64,
    pub refresh_token: String,
    pub xuid: String,
}

pub struct OAuth {
    pub client_id: String,
    pub redirect_uri: String,
    pub scope: String,
    pub authorize_url: String,
    pub token_url: String,
    pub rps_prefix: String,
}

pub fn oauth_config() -> OAuth {
    let id = std::env::var("DEUCLIENT_AZURE_CLIENT_ID").unwrap_or_default();
    if !id.trim().is_empty() {
        return OAuth {
            client_id: id.trim().into(),
            redirect_uri: "https://login.microsoftonline.com/common/oauth2/nativeclient".into(),
            scope: "XboxLive.signin offline_access".into(),
            authorize_url: "https://login.microsoftonline.com/consumers/oauth2/v2.0/authorize".into(),
            token_url: "https://login.microsoftonline.com/consumers/oauth2/v2.0/token".into(),
            rps_prefix: "d=".into(),
        };
    }
    // Oeffentlicher Live-Client (ohne eigene Azure-Registrierung nutzbar)
    OAuth {
        client_id: "00000000402b5328".into(),
        redirect_uri: "https://login.live.com/oauth20_desktop.srf".into(),
        scope: "service::user.auth.xboxlive.com::MBI_SSL".into(),
        authorize_url: "https://login.live.com/oauth20_authorize.srf".into(),
        token_url: "https://login.live.com/oauth20_token.srf".into(),
        rps_prefix: String::new(),
    }
}

type Tx = Arc<Mutex<Option<tokio::sync::oneshot::Sender<R<String>>>>>;

fn finish(tx: &Tx, v: R<String>) {
    if let Some(s) = tx.lock().unwrap().take() {
        let _ = s.send(v);
    }
}

/// Oeffnet das Microsoft-Anmeldefenster und liefert den Authorization-Code
pub async fn request_auth_code(app: &AppHandle) -> R<String> {
    let cfg = oauth_config();
    let url = format!(
        "{}?client_id={}&response_type=code&redirect_uri={}&scope={}&prompt=select_account",
        cfg.authorize_url,
        urlencoding::encode(&cfg.client_id),
        urlencoding::encode(&cfg.redirect_uri),
        urlencoding::encode(&cfg.scope)
    );
    let (tx, rx) = tokio::sync::oneshot::channel::<R<String>>();
    let tx: Tx = Arc::new(Mutex::new(Some(tx)));
    let redirect = cfg.redirect_uri.clone();
    let tx_nav = tx.clone();
    let label = format!("msa-{}", crate::instances::now_ms() as u64);
    let parsed: tauri::Url = url.parse().map_err(|e: <tauri::Url as std::str::FromStr>::Err| AppError::new(e.to_string()))?;
    let win = WebviewWindowBuilder::new(app, &label, WebviewUrl::External(parsed))
        .title(if crate::settings::en() { "DeuClient - Microsoft sign-in" } else { "DeuClient - Microsoft-Anmeldung" })
        .inner_size(520.0, 680.0)
        .center()
        .incognito(true)
        .on_navigation(move |u| {
            if u.as_str().starts_with(&redirect) {
                let code = u.query_pairs().find(|(k, _)| k == "code").map(|(_, v)| v.to_string());
                let error = u
                    .query_pairs()
                    .find(|(k, _)| k == "error_description")
                    .or_else(|| u.query_pairs().find(|(k, _)| k == "error"))
                    .map(|(_, v)| v.to_string());
                finish(
                    &tx_nav,
                    match code {
                        Some(c) => Ok(c),
                        None => err(match error {
                            Some(e) => format!("Microsoft-Login abgebrochen: {e}"),
                            None => "Kein Login-Code erhalten".to_string(),
                        }),
                    },
                );
                return false;
            }
            true
        })
        .build()?;
    let tx_close = tx.clone();
    win.on_window_event(move |e| {
        if matches!(e, tauri::WindowEvent::CloseRequested { .. } | tauri::WindowEvent::Destroyed) {
            finish(&tx_close, err("Login-Fenster wurde geschlossen"));
        }
    });
    let result = rx.await.unwrap_or_else(|_| err("Login abgebrochen"));
    if let Some(w) = app.get_webview_window(&label) {
        let _ = w.destroy();
    }
    result
}

#[derive(Deserialize)]
struct MsToken {
    access_token: String,
    refresh_token: String,
}

async fn ms_token(extra: &[(&str, &str)]) -> R<MsToken> {
    let cfg = oauth_config();
    let mut form: Vec<(&str, &str)> = vec![("client_id", &cfg.client_id), ("redirect_uri", &cfg.redirect_uri), ("scope", &cfg.scope)];
    form.extend_from_slice(extra);
    fetch_json_with(&cfg.token_url, CLIENT.post(&cfg.token_url).form(&form)).await
}

fn xsts_error(e: AppError) -> AppError {
    if e.status == Some(401) {
        let code = regex::Regex::new(r#""XErr"\s*:\s*(\d+)"#).unwrap().captures(&e.body).map(|c| c[1].to_string());
        let msg = match code.as_deref() {
            Some("2148916233") => Some("Dieser Microsoft-Account hat kein Xbox-Profil. Bitte einmal auf minecraft.net anmelden."),
            Some("2148916235") => Some("Xbox Live ist in deinem Land nicht verfügbar."),
            Some("2148916236") | Some("2148916237") => Some("Für diesen Account ist eine Altersverifizierung (Südkorea) nötig."),
            Some("2148916238") => Some("Kinder-Account: Der Account muss von einem Erwachsenen zu einer Familie hinzugefügt werden."),
            _ => None,
        };
        if let Some(m) = msg {
            return AppError::new(m);
        }
    }
    e
}

async fn post_json(url: &str, body: Value) -> R<Value> {
    fetch_json_with(url, CLIENT.post(url).header("Content-Type", "application/json").body(body.to_string())).await
}

async fn complete_login(ms: MsToken) -> R<Session> {
    let cfg = oauth_config();
    // Xbox Live
    let xbl = post_json(
        "https://user.auth.xboxlive.com/user/authenticate",
        json!({
            "Properties": { "AuthMethod": "RPS", "SiteName": "user.auth.xboxlive.com", "RpsTicket": format!("{}{}", cfg.rps_prefix, ms.access_token) },
            "RelyingParty": "http://auth.xboxlive.com",
            "TokenType": "JWT"
        }),
    )
    .await?;
    let uhs = xbl["DisplayClaims"]["xui"][0]["uhs"].as_str().unwrap_or("").to_string();
    // XSTS
    let xsts = post_json(
        "https://xsts.auth.xboxlive.com/xsts/authorize",
        json!({
            "Properties": { "SandboxId": "RETAIL", "UserTokens": [xbl["Token"]] },
            "RelyingParty": "rp://api.minecraftservices.com/",
            "TokenType": "JWT"
        }),
    )
    .await
    .map_err(xsts_error)?;
    // Minecraft
    let mc = post_json(
        "https://api.minecraftservices.com/authentication/login_with_xbox",
        json!({ "identityToken": format!("XBL3.0 x={};{}", uhs, xsts["Token"].as_str().unwrap_or("")) }),
    )
    .await
    .map_err(|e| if e.status == Some(403) { AppError::new("Diese Azure-App ist (noch) nicht für die Minecraft-API freigeschaltet. Siehe README.") } else { e })?;
    let access = mc["access_token"].as_str().unwrap_or("").to_string();
    // Profil (404 = Minecraft nicht gekauft)
    let profile: Value = fetch_json_with(
        "https://api.minecraftservices.com/minecraft/profile",
        CLIENT.get("https://api.minecraftservices.com/minecraft/profile").bearer_auth(&access),
    )
    .await
    .map_err(|e| if e.status == Some(404) { AppError::new("Dieser Microsoft-Account besitzt kein Minecraft: Java Edition.") } else { e })?;
    let skins = profile["skins"].as_array().cloned().unwrap_or_default();
    let skin = skins.iter().find(|s| s["state"] == "ACTIVE").or_else(|| skins.first());
    Ok(Session {
        uuid: profile["id"].as_str().unwrap_or("").into(),
        name: profile["name"].as_str().unwrap_or("").into(),
        skin_url: skin.and_then(|s| s["url"].as_str()).map(|u| u.replacen("http:", "https:", 1)),
        access_token: access,
        expires_at: crate::instances::now_ms() + mc["expires_in"].as_f64().unwrap_or(86400.0) * 1000.0,
        refresh_token: ms.refresh_token,
        xuid: xsts["DisplayClaims"]["xui"][0]["xid"].as_str().unwrap_or("0").into(),
    })
}

pub async fn login_interactive(app: &AppHandle) -> R<Session> {
    let code = request_auth_code(app).await?;
    let ms = ms_token(&[("code", &code), ("grant_type", "authorization_code")]).await?;
    complete_login(ms).await
}

pub async fn login_with_refresh_token(refresh: &str) -> R<Session> {
    let ms = ms_token(&[("refresh_token", refresh), ("grant_type", "refresh_token")]).await?;
    complete_login(ms).await
}
