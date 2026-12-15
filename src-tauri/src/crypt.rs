//! Verschluesselung der Account-Tokens mit Windows DPAPI (an den Windows-Benutzer gebunden).
//! Liest ausserdem die Tokens der frueheren Electron-Version (safeStorage: AES-256-GCM, Schluessel per DPAPI geschuetzt).

use aes_gcm::aead::{Aead, KeyInit};
use aes_gcm::{Aes256Gcm, Nonce};
use base64::Engine;
use windows::Win32::Foundation::{HLOCAL, LocalFree};
use windows::Win32::Security::Cryptography::{CryptProtectData, CryptUnprotectData, CRYPT_INTEGER_BLOB};

const B64: base64::engine::GeneralPurpose = base64::engine::general_purpose::STANDARD;
const PREFIX: &str = "dpapi:";

fn dpapi(data: &[u8], protect: bool) -> Option<Vec<u8>> {
    unsafe {
        let input = CRYPT_INTEGER_BLOB { cbData: data.len() as u32, pbData: data.as_ptr() as *mut u8 };
        let mut out = CRYPT_INTEGER_BLOB::default();
        let ok = if protect {
            CryptProtectData(&input, None, None, None, None, 0, &mut out).is_ok()
        } else {
            CryptUnprotectData(&input, None, None, None, None, 0, &mut out).is_ok()
        };
        if !ok || out.pbData.is_null() {
            return None;
        }
        let v = std::slice::from_raw_parts(out.pbData, out.cbData as usize).to_vec();
        let _ = LocalFree(Some(HLOCAL(out.pbData as *mut _)));
        Some(v)
    }
}

pub fn encrypt(text: &str) -> Option<String> {
    dpapi(text.as_bytes(), true).map(|b| format!("{PREFIX}{}", B64.encode(b)))
}

/// Schluessel der Electron-Version aus "Local State" (os_crypt.encrypted_key)
fn electron_key() -> Option<Vec<u8>> {
    let roaming = dirs::data_dir()?;
    for name in ["DeuClient", "deuclient", "DivineLauncher", "Divine Launcher"] {
        let file = roaming.join(name).join("Local State");
        let Ok(text) = std::fs::read_to_string(&file) else { continue };
        let Ok(v) = serde_json::from_str::<serde_json::Value>(&text) else { continue };
        let Some(b64) = v["os_crypt"]["encrypted_key"].as_str() else { continue };
        let Ok(raw) = B64.decode(b64) else { continue };
        if raw.len() > 5 && &raw[..5] == b"DPAPI" {
            if let Some(k) = dpapi(&raw[5..], false) {
                return Some(k);
            }
        }
    }
    None
}

pub fn decrypt(stored: &str) -> Option<String> {
    if let Some(rest) = stored.strip_prefix(PREFIX) {
        return dpapi(&B64.decode(rest).ok()?, false).and_then(|b| String::from_utf8(b).ok());
    }
    // Electron safeStorage: "v10" + 12 Byte Nonce + Chiffre + 16 Byte Tag
    let raw = B64.decode(stored).ok()?;
    if raw.len() < 3 + 12 + 16 || &raw[..3] != b"v10" {
        return None;
    }
    let key = electron_key()?;
    let cipher = Aes256Gcm::new_from_slice(&key).ok()?;
    let plain = cipher.decrypt(Nonce::from_slice(&raw[3..15]), &raw[15..]).ok()?;
    String::from_utf8(plain).ok()
}

#[cfg(test)]
mod tests {
    #[test]
    fn dpapi_roundtrip() {
        let enc = super::encrypt("probe").unwrap();
        assert_eq!(super::decrypt(&enc).as_deref(), Some("probe"));
    }
}
