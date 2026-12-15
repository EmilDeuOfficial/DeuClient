//! Minimale UPnP-IGD-Implementierung, um einen Port im Router freizugeben (nur auf ausdruecklichen Wunsch des Nutzers).
//!   1. SSDP-Suche (Multicast 239.255.255.250:1900) nach dem Internet-Gateway
//!   2. Geraetebeschreibung laden, Control-URL von WANIPConnection / WANPPPConnection lesen
//!   3. SOAP: AddPortMapping / DeletePortMapping / GetExternalIPAddress

use crate::errors::{err, R};
use crate::net::CLIENT;
use once_cell::sync::Lazy;
use regex::Regex;
use std::time::Duration;
use tokio::net::UdpSocket;
use tokio::sync::Mutex;

#[derive(Clone)]
struct Gateway {
    control_url: String,
    service_type: String,
}

static CACHED: Lazy<Mutex<Option<Gateway>>> = Lazy::new(|| Mutex::new(None));

/// Lokale IPv4-Adresse der Netzwerkkarte, ueber die dieser PC ins Internet geht (UDP-"connect" sendet nichts)
pub async fn lan_address() -> Option<String> {
    let socket = UdpSocket::bind("0.0.0.0:0").await.ok()?;
    socket.connect("1.1.1.1:53").await.ok()?;
    let addr = socket.local_addr().ok()?.ip().to_string();
    if addr == "0.0.0.0" {
        None
    } else {
        Some(addr)
    }
}

async fn ssdp_search() -> R<String> {
    let socket = UdpSocket::bind("0.0.0.0:0").await?;
    let msg = "M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 2\r\nST: urn:schemas-upnp-org:device:InternetGatewayDevice:1\r\n\r\n";
    socket.send_to(msg.as_bytes(), "239.255.255.250:1900").await?;
    let re = Regex::new(r"(?i)LOCATION:\s*(\S+)").unwrap();
    let wait = async {
        let mut buf = vec![0u8; 4096];
        loop {
            let (n, _) = socket.recv_from(&mut buf).await.ok()?;
            if let Some(c) = re.captures(&String::from_utf8_lossy(&buf[..n])) {
                return Some(c[1].to_string());
            }
        }
    };
    match tokio::time::timeout(Duration::from_secs(3), wait).await {
        Ok(Some(loc)) => Ok(loc),
        _ => err("Kein UPnP-Router gefunden (UPnP im Router evtl. deaktiviert)."),
    }
}

async fn find_gateway() -> R<Gateway> {
    let mut cache = CACHED.lock().await;
    if let Some(g) = cache.as_ref() {
        return Ok(g.clone());
    }
    let location = ssdp_search().await?;
    let xml = CLIENT.get(&location).send().await?.text().await?;
    let services: Vec<String> = Regex::new(r"(?s)<service>(.*?)</service>").unwrap().captures_iter(&xml).map(|c| c[1].to_string()).collect();
    for ty in ["WANIPConnection:2", "WANIPConnection:1", "WANPPPConnection:1"] {
        let Some(svc) = services.iter().find(|s| s.contains(&format!("urn:schemas-upnp-org:service:{ty}"))) else { continue };
        let Some(c) = Regex::new(r"<controlURL>([^<]+)</controlURL>").unwrap().captures(svc) else { continue };
        let base = reqwest::Url::parse(&location).map_err(|e| crate::errors::AppError::new(e.to_string()))?;
        let control = base.join(&c[1]).map_err(|e| crate::errors::AppError::new(e.to_string()))?;
        let g = Gateway { control_url: control.to_string(), service_type: format!("urn:schemas-upnp-org:service:{ty}") };
        *cache = Some(g.clone());
        return Ok(g);
    }
    err("Router unterstützt keine Portfreigabe per UPnP.")
}

async fn soap(action: &str, args: &[(&str, String)]) -> R<String> {
    let gw = find_gateway().await?;
    let inner: String = args.iter().map(|(k, v)| format!("<{k}>{v}</{k}>")).collect();
    let body = format!(
        "<?xml version=\"1.0\"?><s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\"><s:Body><u:{action} xmlns:u=\"{}\">{inner}</u:{action}></s:Body></s:Envelope>",
        gw.service_type
    );
    let res = CLIENT
        .post(&gw.control_url)
        .header("Content-Type", "text/xml; charset=\"utf-8\"")
        .header("SOAPAction", format!("\"{}#{action}\"", gw.service_type))
        .body(body)
        .send()
        .await?;
    let ok = res.status().is_success();
    let text = res.text().await?;
    if !ok {
        let detail = Regex::new(r"<errorDescription>([^<]+)</errorDescription>").unwrap().captures(&text).map(|c| format!(": {}", &c[1])).unwrap_or_default();
        return err(format!("Router lehnt {action} ab{detail}"));
    }
    Ok(text)
}

/// Oeffnet den TCP-Port im Router und liefert die oeffentliche IP
pub async fn open_port(port: u16, description: &str) -> R<String> {
    let Some(lan) = lan_address().await else { return err("Keine lokale Netzwerkadresse gefunden.") };
    soap(
        "AddPortMapping",
        &[
            ("NewRemoteHost", String::new()),
            ("NewExternalPort", port.to_string()),
            ("NewProtocol", "TCP".into()),
            ("NewInternalPort", port.to_string()),
            ("NewInternalClient", lan),
            ("NewEnabled", "1".into()),
            ("NewPortMappingDescription", description.to_string()),
            ("NewLeaseDuration", "0".into()),
        ],
    )
    .await?;
    external_ip().await
}

pub async fn close_port(port: u16) -> R<()> {
    soap("DeletePortMapping", &[("NewRemoteHost", String::new()), ("NewExternalPort", port.to_string()), ("NewProtocol", "TCP".into())]).await?;
    Ok(())
}

pub async fn external_ip() -> R<String> {
    let xml = soap("GetExternalIPAddress", &[]).await?;
    match Regex::new(r"<NewExternalIPAddress>([^<]+)</NewExternalIPAddress>").unwrap().captures(&xml) {
        Some(c) => Ok(c[1].to_string()),
        None => err("Öffentliche IP nicht ermittelbar."),
    }
}
