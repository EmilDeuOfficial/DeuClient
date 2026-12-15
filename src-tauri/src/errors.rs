//! Fehlertyp und verstaendliche Meldungen: uebersetzt technische Fehler in Saetze, die man ohne Vorwissen versteht.

use regex::Regex;
use std::fmt::Display;

pub const MSG_ACCOUNT_UNREADABLE: &str = "Deine gespeicherte Anmeldung kann auf diesem PC nicht gelesen werden (der Launcher-Ordner stammt vermutlich von einem anderen Windows-Benutzer oder PC). Der Account wurde entfernt - bitte melde dich neu mit Microsoft an.";
const MSG_OFFLINE: &str = "Keine Verbindung zum Internet oder zum Server. Prüfe deine Internetverbindung (und ob eine Firewall den DeuClient blockiert) und versuche es erneut.";
const MSG_DISK_FULL: &str = "Der Speicherplatz ist voll. Mach auf dem Laufwerk Platz frei und versuche es erneut.";
const MSG_FILE_LOCKED: &str = "Auf eine Datei konnte nicht zugegriffen werden (gesperrt oder keine Berechtigung). Schließe Minecraft und andere Programme, prüfe deinen Virenscanner und versuche es erneut.";
const MSG_RATE_LIMIT: &str = "Zu viele Anfragen in kurzer Zeit. Warte ein paar Minuten und versuche es dann erneut.";
const MSG_AUTH: &str = "Die Anmeldung wurde abgelehnt. Melde dich neu mit Microsoft an.";
const MSG_SERVER_DOWN: &str = "Der Server hat gerade ein Problem. Versuche es in ein paar Minuten erneut.";
const MSG_CORRUPT: &str = "Eine heruntergeladene Datei ist beschädigt. Versuche es erneut - der Launcher lädt sie dann neu.";
const MSG_NO_JAVA: &str = "Java wurde nicht gefunden oder konnte nicht gestartet werden. Der Launcher lädt Java normalerweise selbst herunter; prüfe sonst in den Einstellungen den Java-Pfad.";
const MSG_NO_MEMORY: &str = "Minecraft bekommt nicht genug Arbeitsspeicher. Verringere den Arbeitsspeicher in den Einstellungen oder schließe andere Programme.";

#[derive(Debug, Clone, Default)]
pub struct AppError {
    pub msg: String,
    pub status: Option<u16>,
    pub body: String,
    /// Die Account-Liste hat sich durch den Fehler geaendert (Oberflaeche soll neu laden)
    pub accounts_changed: bool,
}

pub type R<T> = Result<T, AppError>;

impl AppError {
    pub fn new(msg: impl Into<String>) -> Self {
        AppError { msg: msg.into(), ..Default::default() }
    }
    pub fn http(status: u16, msg: impl Into<String>, body: String) -> Self {
        AppError { msg: msg.into(), status: Some(status), body, accounts_changed: false }
    }
}

impl<E: std::error::Error> From<E> for AppError {
    fn from(e: E) -> Self {
        // reqwest versteckt die Ursache in der Fehlerkette: mit anhaengen
        let mut msg = e.to_string();
        let mut src = e.source();
        while let Some(s) = src {
            msg.push_str(": ");
            msg.push_str(&s.to_string());
            src = s.source();
        }
        AppError::new(msg)
    }
}

pub fn err<T>(msg: impl Into<String>) -> R<T> {
    Err(AppError::new(msg))
}

/// Liefert eine verstaendliche Meldung; unbekannte Fehler behalten ihren Originaltext
pub fn friendly(raw: &str) -> String {
    if let Some(c) = Regex::new(r"(?s)^Download fehlgeschlagen: (.+?) \(.*?\) - (.*)$").unwrap().captures(raw) {
        return format!("Download fehlgeschlagen: {}. {}", &c[1], friendly(&c[2]));
    }
    let lower = raw.to_lowercase();
    let has = |p: &str| Regex::new(p).unwrap().is_match(raw);
    if has(r"(?i)decrypting the ciphertext|DPAPI") {
        return MSG_ACCOUNT_UNREADABLE.into();
    }
    if has(r"os error (112|39)\b") || lower.contains("no space left") {
        return MSG_DISK_FULL.into();
    }
    if has(r"os error (5|32|33)\b") || lower.contains("access is denied") || lower.contains("being used by another process") {
        return MSG_FILE_LOCKED.into();
    }
    if has(r"(?i)HTTP 429|too many requests") {
        return MSG_RATE_LIMIT.into();
    }
    if has(r"(?i)HTTP (401|403)\b|unauthorized|forbidden") {
        return MSG_AUTH.into();
    }
    if has(r"(?i)HTTP 5\d\d|bad gateway|service unavailable") {
        return MSG_SERVER_DOWN.into();
    }
    if has(r"(?i)error sending request|dns error|failed to lookup|connection (refused|reset|closed)|timed? ?out|network is unreachable|os error 10060|os error 10061|os error 11001") {
        return MSG_OFFLINE.into();
    }
    if has(r"(?i)sha1|checksum|hash mismatch|integrity|corrupt") {
        return MSG_CORRUPT.into();
    }
    if has(r"(?i)spawn .*(java|javaw)|program not found|cannot find the file") && has(r"(?i)java") {
        return MSG_NO_JAVA.into();
    }
    if has(r"(?i)OutOfMemory|Could not reserve enough space|Invalid maximum heap size") {
        return MSG_NO_MEMORY.into();
    }
    raw.to_string()
}

pub fn show<E: Display>(e: E) -> String {
    friendly(&e.to_string())
}
