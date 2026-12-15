//! HTTP- und Download-Helfer: JSON abrufen, Dateien streamen und per Hash pruefen, parallele Warteschlange.

use crate::errors::{AppError, R};
use futures_util::StreamExt;
use once_cell::sync::Lazy;
use serde::de::DeserializeOwned;
use serde_json::Value;
use sha1::Digest;
use std::path::{Path, PathBuf};
use std::time::Duration;
use tokio::io::AsyncWriteExt;

pub const USER_AGENT: &str = "DeuClient/1.0";

pub static CLIENT: Lazy<reqwest::Client> = Lazy::new(|| {
    reqwest::Client::builder()
        .user_agent(USER_AGENT)
        .connect_timeout(Duration::from_secs(20))
        .build()
        .expect("HTTP-Client")
});

pub async fn fetch_json<T: DeserializeOwned>(url: &str) -> R<T> {
    fetch_json_with(url, CLIENT.get(url)).await
}

pub async fn fetch_json_with<T: DeserializeOwned>(url: &str, req: reqwest::RequestBuilder) -> R<T> {
    let res = req.header("Accept", "application/json").send().await?;
    let status = res.status();
    if !status.is_success() {
        let body = res.text().await.unwrap_or_default();
        let short: String = body.chars().take(300).collect();
        return Err(AppError::http(status.as_u16(), format!("HTTP {} bei {}{}", status.as_u16(), url, if short.is_empty() { String::new() } else { format!(": {short}") }), body));
    }
    Ok(res.json::<T>().await?)
}

pub async fn fetch_value(url: &str) -> R<Value> {
    fetch_json::<Value>(url).await
}

pub async fn fetch_text(url: &str) -> R<String> {
    let res = CLIENT.get(url).send().await?;
    if !res.status().is_success() {
        return Err(AppError::http(res.status().as_u16(), format!("HTTP {} bei {}", res.status().as_u16(), url), String::new()));
    }
    Ok(res.text().await?)
}

pub fn hash_file(file: &Path, algo: &str) -> std::io::Result<String> {
    use std::io::Read;
    let mut f = std::fs::File::open(file)?;
    let mut buf = vec![0u8; 64 * 1024];
    macro_rules! run {
        ($h:expr) => {{
            let mut h = $h;
            loop {
                let n = f.read(&mut buf)?;
                if n == 0 {
                    break;
                }
                h.update(&buf[..n]);
            }
            hex::encode(h.finalize())
        }};
    }
    Ok(match algo {
        "sha256" => run!(sha2::Sha256::new()),
        "sha512" => run!(sha2::Sha512::new()),
        _ => run!(sha1::Sha1::new()),
    })
}

#[derive(Clone, Default)]
pub struct DownloadTask {
    pub url: String,
    pub dest: PathBuf,
    pub sha1: Option<String>,
    pub sha256: Option<String>,
    pub sha512: Option<String>,
    pub size: Option<u64>,
}

impl DownloadTask {
    pub fn new(url: impl Into<String>, dest: impl Into<PathBuf>) -> Self {
        DownloadTask { url: url.into(), dest: dest.into(), ..Default::default() }
    }
    pub fn sha1(mut self, h: Option<String>) -> Self {
        self.sha1 = h;
        self
    }
    pub fn size(mut self, s: Option<u64>) -> Self {
        self.size = s;
        self
    }
}

fn is_valid(t: &DownloadTask) -> bool {
    let Ok(meta) = std::fs::metadata(&t.dest) else { return false };
    if !meta.is_file() || meta.len() == 0 {
        return false;
    }
    if let Some(size) = t.size {
        return meta.len() == size;
    }
    for (h, algo) in [(&t.sha1, "sha1"), (&t.sha256, "sha256"), (&t.sha512, "sha512")] {
        if let Some(h) = h {
            return hash_file(&t.dest, algo).map(|g| g == h.to_lowercase()).unwrap_or(false);
        }
    }
    true
}

/// Laedt eine Datei, prueft den Hash und versucht es bei Fehlern bis zu 3-mal erneut. true = neu geladen.
pub async fn download_file(task: &DownloadTask) -> R<bool> {
    let task = task.clone();
    let check = task.clone();
    if tokio::task::spawn_blocking(move || is_valid(&check)).await.unwrap_or(false) {
        return Ok(false);
    }
    if let Some(dir) = task.dest.parent() {
        tokio::fs::create_dir_all(dir).await?;
    }
    let tmp = PathBuf::from(format!("{}.part", task.dest.display()));
    let mut last = String::new();
    for attempt in 1..=3u64 {
        let result: R<()> = async {
            let res = CLIENT.get(&task.url).send().await?;
            if !res.status().is_success() {
                return Err(AppError::new(format!("HTTP {}", res.status().as_u16())));
            }
            let mut file = tokio::fs::File::create(&tmp).await?;
            let mut stream = res.bytes_stream();
            while let Some(chunk) = stream.next().await {
                file.write_all(&chunk?).await?;
            }
            file.flush().await?;
            drop(file);
            for (h, algo) in [(&task.sha1, "sha1"), (&task.sha256, "sha256"), (&task.sha512, "sha512")] {
                if let Some(want) = h {
                    let p = tmp.clone();
                    let got = tokio::task::spawn_blocking(move || hash_file(&p, algo)).await.map_err(|e| AppError::new(e.to_string()))??;
                    if got != want.to_lowercase() {
                        return Err(AppError::new(format!("{} stimmt nicht ({} != {})", algo.to_uppercase(), got, want)));
                    }
                    break;
                }
            }
            Ok(())
        }
        .await;
        match result {
            Ok(()) => {
                let _ = tokio::fs::remove_file(&task.dest).await;
                tokio::fs::rename(&tmp, &task.dest).await?;
                return Ok(true);
            }
            Err(e) => {
                last = e.msg;
                let _ = tokio::fs::remove_file(&tmp).await;
                tokio::time::sleep(Duration::from_millis(400 * attempt)).await;
            }
        }
    }
    Err(AppError::new(format!(
        "Download fehlgeschlagen: {} ({}) - {}",
        task.dest.file_name().map(|s| s.to_string_lossy().to_string()).unwrap_or_default(),
        task.url,
        last
    )))
}

/// Laedt viele Dateien parallel. on_progress wird nach jeder fertigen Datei aufgerufen. Doppelte Ziele werden entfernt.
pub async fn download_all(tasks: Vec<DownloadTask>, concurrency: usize, on_progress: impl Fn(usize, usize, &str) + Send + Sync) -> R<()> {
    let mut seen = std::collections::HashSet::new();
    let unique: Vec<DownloadTask> = tasks.into_iter().filter(|t| seen.insert(t.dest.to_string_lossy().to_lowercase())).collect();
    let total = unique.len();
    let done = std::sync::atomic::AtomicUsize::new(0);
    let on_progress = &on_progress;
    let done = &done;
    let results: Vec<R<()>> = futures_util::stream::iter(unique)
        .map(|t| async move {
            let r = download_file(&t).await.map(|_| ());
            let n = done.fetch_add(1, std::sync::atomic::Ordering::SeqCst) + 1;
            on_progress(n, total, &t.dest.file_name().map(|s| s.to_string_lossy().to_string()).unwrap_or_default());
            r
        })
        .buffer_unordered(concurrency.clamp(1, 64))
        .collect()
        .await;
    for r in results {
        r?;
    }
    Ok(())
}
