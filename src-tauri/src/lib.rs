//! DeuClient - Launcher mit Rust-Backend (Tauri).

mod accounts;
mod capes;
mod console;
mod crypt;
mod datapacks;
mod deucore;
mod errors;
mod events;
mod features;
mod instances;
mod ipc;
mod java;
mod launch;
mod loaders;
mod launcherimport;
mod migrate;
mod misc;
mod modrinth;
mod msauth;
mod nbt;
mod net;
mod paths;
mod presence;
mod report;
mod settings;
mod setup;
mod store;
mod util;
mod servers;
mod updater;
mod upnp;
mod versions;
mod worlds;

use tauri::Manager;

/// Panics landen in <Datenordner>/logs/panic.log (in der Release-Version gibt es kein Konsolenfenster)
fn install_panic_log() {
    std::panic::set_hook(Box::new(|info| {
        let msg = format!("[{}] {info}\n", chrono::Utc::now().to_rfc3339());
        eprintln!("{msg}");
        let _ = std::fs::create_dir_all(&paths::PATHS.logs);
        use std::io::Write;
        if let Ok(mut f) = std::fs::OpenOptions::new().create(true).append(true).open(paths::PATHS.logs.join("panic.log")) {
            let _ = f.write_all(msg.as_bytes());
        }
    }));
}

/// Grosses Fenster-Icon aus der exe setzen. Tauri setzt nur das kleine; fuer die Taskleiste nimmt Windows sonst
/// eines aus seinem Icon-Speicher, und der zeigt nach einem Update noch das alte.
#[cfg(windows)]
fn set_taskbar_icon(window: &tauri::WebviewWindow) {
    use windows::core::PCWSTR;
    use windows::Win32::Foundation::{HINSTANCE, HWND, LPARAM, WPARAM};
    use windows::Win32::System::LibraryLoader::GetModuleHandleW;
    use windows::Win32::UI::WindowsAndMessaging::{LoadImageW, SendMessageW, ICON_BIG, IMAGE_ICON, LR_DEFAULTCOLOR, WM_SETICON};

    /// Nummer des Programm-Icons, die tauri-build in die exe schreibt
    const APP_ICON: usize = 32512;
    let Ok(handle) = window.hwnd() else { return };
    // Tauri bringt eine neuere windows-Bibliothek mit: derselbe Zeiger, anderer Typ
    let hwnd = HWND(handle.0);
    // SAFETY: nur Abfragen auf das eigene Programm und das eigene Fenster
    unsafe {
        let Ok(module) = GetModuleHandleW(None) else { return };
        if let Ok(icon) = LoadImageW(Some(HINSTANCE(module.0)), PCWSTR(APP_ICON as *const u16), IMAGE_ICON, 48, 48, LR_DEFAULTCOLOR) {
            SendMessageW(hwnd, WM_SETICON, Some(WPARAM(ICON_BIG as usize)), Some(LPARAM(icon.0 as isize)));
        }
    }
}

#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    install_panic_log();
    paths::ensure_base_dirs();
    migrate::migrate_legacy_data();
    let app = tauri::Builder::default()
        .plugin(tauri_plugin_dialog::init())
        .setup(|app| {
            let _ = events::APP.set(app.handle().clone());
            // Fenster nie groesser als der nutzbare Bildschirm
            if let Some(w) = app.get_webview_window("main") {
                #[cfg(windows)]
                set_taskbar_icon(&w);
                if let Ok(Some(m)) = w.current_monitor() {
                    let size = m.size();
                    if let Ok(cur) = w.inner_size() {
                        if cur.width > size.width || cur.height > size.height {
                            let _ = w.set_size(tauri::PhysicalSize::new(cur.width.min(size.width), cur.height.min(size.height)));
                        }
                    }
                }
                let handle = app.handle().clone();
                w.on_window_event(move |e| {
                    if matches!(e, tauri::WindowEvent::Destroyed) {
                        console::close_window(&handle);
                    }
                });
            }
            updater::init();
            Ok(())
        })
        .invoke_handler(tauri::generate_handler![ipc::ipc])
        .build(tauri::generate_context!())
        .expect("DeuClient konnte nicht gestartet werden");
    app.run(|handle, event| match event {
        // Laufende eigene Server beim Beenden sauber stoppen (Welt wird gespeichert)
        tauri::RunEvent::ExitRequested { api, .. } => {
            if servers::any_running() {
                api.prevent_exit();
                let h = handle.clone();
                tauri::async_runtime::spawn(async move {
                    servers::stop_all().await;
                    h.exit(0);
                });
            }
        }
        tauri::RunEvent::Exit => updater::on_exit(),
        _ => {}
    });
}
