//! Zentraler Verteiler: die Oberflaeche ruft `ipc(channel, args)` auf, genau wie frueher die Electron-IPC-Kanaele.

use crate::errors::{err, friendly, AppError, R};
use crate::events::{emit, APP};
use crate::paths::PATHS;
use crate::{datapacks, deucore, instances, java, settings, setup, versions, worlds};
use serde_json::{json, Value};
use tauri::{Manager, WebviewWindow};

pub struct A(pub Vec<Value>);

impl A {
    pub fn v(&self, i: usize) -> Value {
        self.0.get(i).cloned().unwrap_or(Value::Null)
    }
    pub fn s(&self, i: usize) -> String {
        self.0.get(i).and_then(|v| v.as_str()).unwrap_or("").to_string()
    }
    pub fn os(&self, i: usize) -> Option<String> {
        self.0.get(i).and_then(|v| v.as_str()).map(|s| s.to_string())
    }
    pub fn b(&self, i: usize) -> bool {
        self.0.get(i).and_then(|v| v.as_bool()).unwrap_or(false)
    }
    pub fn i(&self, i: usize) -> i64 {
        self.0.get(i).and_then(|v| v.as_i64()).unwrap_or(0)
    }
    pub fn strs(&self, i: usize) -> Vec<String> {
        self.0.get(i).and_then(|v| v.as_array()).map(|a| a.iter().filter_map(|x| x.as_str().map(|s| s.to_string())).collect()).unwrap_or_default()
    }
}

#[tauri::command]
pub async fn ipc(window: WebviewWindow, channel: String, args: Vec<Value>) -> Result<Value, String> {
    match dispatch(&window, &channel, A(args)).await {
        Ok(v) => Ok(v),
        Err(e) => {
            eprintln!("[IPC {channel}] {}", e.msg);
            Err(friendly(&e.msg))
        }
    }
}

fn to_v<T: serde::Serialize>(t: T) -> R<Value> {
    Ok(serde_json::to_value(t)?)
}

fn changed_instances() {
    emit("instances:changed", Value::Array(instances::list_instances()));
}

async fn dispatch(win: &WebviewWindow, ch: &str, a: A) -> R<Value> {
    let app = win.app_handle().clone();
    match ch {
        /* ---------- Fenster ---------- */
        "window:minimize" => {
            let _ = win.minimize();
            Ok(Value::Null)
        }
        "window:maximize" => {
            if win.is_maximized().unwrap_or(false) {
                let _ = win.unmaximize();
            } else {
                let _ = win.maximize();
            }
            Ok(Value::Null)
        }
        "window:close" => {
            let _ = win.close();
            Ok(Value::Null)
        }

        /* ---------- System ---------- */
        "app:systemInfo" => {
            let mut sys = sysinfo::System::new();
            sys.refresh_memory();
            sys.refresh_cpu_list(sysinfo::CpuRefreshKind::nothing());
            Ok(json!({
                "totalMemMb": sys.total_memory() / 1024 / 1024,
                "cpuCores": sys.cpus().len().max(std::thread::available_parallelism().map(|n| n.get()).unwrap_or(1)),
                "platform": format!("{} {}", sysinfo::System::name().unwrap_or("Windows".into()), sysinfo::System::os_version().unwrap_or_default()),
                "appVersion": app.package_info().version.to_string(),
                "dataDir": PATHS.data.to_string_lossy()
            }))
        }
        "setup:apply" => Ok(json!(setup::apply_features(&a.v(0)))),
        "app:checkOnline" => Ok(json!(versions::get_manifest().await.is_ok())),
        "app:openDataFolder" => {
            let _ = opener::open(&PATHS.data);
            Ok(Value::Null)
        }
        "shell:openExternal" => {
            let url = a.s(0);
            if url.starts_with("https://") {
                let _ = opener::open(url);
            }
            Ok(Value::Null)
        }
        "deucore:info" => Ok(deucore::deucore_info()),
        "app:imageData" => crate::misc::image_data(&a.s(0)).await,
        "app:clearCache" => Ok(json!(crate::misc::clear_cache())),
        "report:send" => crate::report::send(&a.v(0)).await,

        /* ---------- Einstellungen ---------- */
        "settings:get" => Ok(settings::get()),
        "settings:save" => {
            let saved = settings::save(&a.v(0));
            emit("settings:changed", saved.clone());
            Ok(saved)
        }

        /* ---------- Instanzen ---------- */
        "instances:list" => Ok(Value::Array(instances::list_instances())),
        "instances:ensureDefault" => to_v(instances::ensure_default_instance()?),
        "instances:update" => {
            let inst = instances::update_instance(&a.s(0), &a.v(1))?;
            changed_instances();
            to_v(inst)
        }
        "instances:delete" => {
            instances::delete_instance(&a.s(0))?;
            changed_instances();
            Ok(Value::Null)
        }
        "instances:openFolder" => {
            instances::open_instance_folder(&a.s(0), a.os(1).as_deref())?;
            Ok(Value::Null)
        }
        "instances:worlds" => Ok(Value::Array(instances::list_worlds(&a.s(0)))),
        "instances:screenshots" => Ok(Value::Array(instances::list_screenshots(&a.s(0)))),
        "instances:openScreenshot" => {
            if let Ok(p) = instances::screenshot_path(&a.s(0), &a.s(1)) {
                let _ = opener::open(p);
            }
            Ok(Value::Null)
        }
        "instances:deleteScreenshot" => {
            let p = instances::screenshot_path(&a.s(0), &a.s(1))?;
            trash::delete(p)?;
            Ok(Value::Null)
        }
        "instances:stats" => Ok(instances::instance_stats(&a.s(0))),
        "instances:managedMods" => {
            let inst = instances::get_instance(&a.s(0))?;
            let removed = deucore::removed_managed(&inst);
            let list: Vec<Value> = deucore::managed_mods_for(&inst)
                .into_iter()
                .map(|mut m| {
                    let gone = removed.contains(&m["file"].as_str().unwrap_or("").to_string());
                    m["removed"] = json!(gone);
                    m
                })
                .collect();
            Ok(Value::Array(list))
        }
        "instances:restoreManaged" => {
            let inst = instances::get_instance(&a.s(0))?;
            deucore::restore_managed(&inst, a.os(1).as_deref()).await?;
            Ok(Value::Null)
        }
        "instances:worldSettings" => worlds::read_world_settings(&instances::world_dir(&a.s(0), &a.s(1))?),
        "instances:saveWorld" | "instances:deleteWorld" => {
            let id = a.s(0);
            let dir = instances::world_dir(&id, &a.s(1))?;
            if crate::launch::game_running_for(&id) || worlds::world_in_use(&dir) {
                return err("Die Welt ist gerade in Minecraft geöffnet. Beende zuerst das Spiel.");
            }
            if ch == "instances:saveWorld" {
                worlds::write_world_settings(&dir, &a.v(2))?;
            } else {
                trash::delete(&dir)?;
            }
            Ok(Value::Null)
        }

        /* ---------- Versionen ---------- */
        "versions:list" => versions::list_versions(a.b(0)).await,
        "versions:loader" => Ok(json!(crate::loaders::game_versions(&a.s(0)).await?)),
        "versions:fabric" => versions::list_fabric_game_versions().await,

        /* ---------- Java ---------- */
        "java:list" => Ok(Value::Array(java::find_java_installs().await.iter().map(|j| j.to_json()).collect())),
        "dialog:pickJava" => crate::misc::pick_file(&app, if settings::en() { "Select Java (javaw.exe)" } else { "Java auswählen (javaw.exe)" }, "Java", &["exe"]).await,

        "java:download" => {
            let flow = crate::misc::DownloadFlow::start();
            let r = java::download_temurin(a.i(0), |text, pct| emit("download:progress", crate::events::progress("java", text, pct, None))).await;
            flow.finish();
            Ok(r?.to_json())
        }

        /* ---------- Konto ---------- */
        "accounts:get" => Ok(crate::accounts::state()),
        "accounts:refresh" => Ok(crate::accounts::refresh_all_quietly().await),
        "accounts:add" => {
            let s = crate::accounts::add_account(&app).await?;
            emit("accounts:changed", s.clone());
            Ok(s)
        }
        "accounts:select" => {
            let s = crate::accounts::select_account(&a.s(0));
            emit("accounts:changed", s.clone());
            Ok(s)
        }
        "accounts:remove" => {
            let s = crate::accounts::remove_account(&a.s(0));
            emit("accounts:changed", s.clone());
            Ok(s)
        }

        /* ---------- Spiel ---------- */
        "game:state" => Ok(crate::launch::game_state()),
        "game:kill" => {
            crate::launch::kill_game();
            Ok(Value::Null)
        }
        "game:launch" => {
            crate::launch::launch_command(&app, a.v(0)).await?;
            Ok(Value::Null)
        }

        /* ---------- Capes ---------- */
        "capes:list" => Ok(Value::Array(crate::capes::list_capes())),
        "capes:save" => crate::capes::save_cape(&a.s(0), &a.s(1), a.os(2).as_deref()),
        "capes:delete" => {
            crate::capes::delete_cape(&a.s(0))?;
            Ok(Value::Null)
        }
        "capes:equipped" => Ok(crate::capes::get_equipped()),
        "capes:equip" => Ok(json!(crate::capes::equip(&a.v(0))?)),

        /* ---------- Konsole ---------- */
        "console:open" => {
            crate::console::open_window(&app);
            Ok(Value::Null)
        }
        "console:getLogs" => Ok(json!(crate::console::logs())),
        "console:clear" => {
            crate::console::clear();
            Ok(Value::Null)
        }
        "console:openLogsFolder" => {
            let id = crate::launch::running_instance().unwrap_or_else(|| settings::str("selectedInstance"));
            instances::open_instance_folder(&id, Some("logs"))?;
            Ok(Value::Null)
        }

        /* ---------- Modrinth ---------- */
        "modrinth:search" => crate::modrinth::search(&a.v(0)).await,
        "modrinth:categories" => crate::modrinth::categories().await,
        "modrinth:project" => crate::modrinth::project(&a.s(0)).await,
        "modrinth:projects" => crate::modrinth::projects(&a.strs(0)).await,
        "modrinth:versions" => crate::modrinth::project_versions(&a.s(0), &a.strs(1), &a.strs(2)).await,
        "modrinth:install" => {
            let flow = crate::misc::DownloadFlow::start();
            let r = crate::modrinth::install(&a.s(0), &a.s(1), &a.s(2), a.os(3).as_deref(), Some(&|e| emit("download:progress", e)), &[]).await;
            flow.finish();
            r
        }
        "modrinth:installed" => Ok(Value::Array(crate::modrinth::list_installed(&a.s(0), &a.s(1))?)),
        "modrinth:toggle" => {
            crate::modrinth::toggle(&a.s(0), &a.s(1), &a.s(2))?;
            Ok(Value::Null)
        }
        "modrinth:remove" => {
            crate::modrinth::remove(&a.s(0), &a.s(1), &a.s(2))?;
            Ok(Value::Null)
        }
        "modrinth:checkUpdates" => Ok(Value::Array(crate::modrinth::check_updates(&a.s(0), &a.s(1)).await?)),
        "modrinth:update" => {
            crate::modrinth::update_content(&a.s(0), &a.s(1), &a.s(2), &a.s(3), &a.s(4)).await?;
            Ok(Value::Null)
        }
        "content:addFiles" => crate::modrinth::add_files(&a.s(0), &a.strs(1), a.os(2).as_deref()),
        "modrinth:importMrpack" => {
            let picked = crate::misc::pick_file(&app, "Modrinth-Modpack importieren", "Modrinth-Modpack", &["mrpack"]).await?;
            let Some(path) = picked.as_str() else { return Ok(Value::Null) };
            let flow = crate::misc::DownloadFlow::start();
            let r = crate::modrinth::import_mrpack(std::path::Path::new(path), |e| emit("download:progress", e)).await;
            flow.finish();
            let inst = r?;
            changed_instances();
            to_v(inst)
        }
        "launchers:scan" => Ok(tokio::task::spawn_blocking(crate::launcherimport::scan).await.map_err(|e| crate::errors::AppError::new(e.to_string()))?),
        "launchers:import" => {
            let list = crate::launcherimport::import(a.strs(0)).await?;
            changed_instances();
            Ok(Value::Array(list))
        }
        "instances:create" => {
            let inst = instances::create_instance(&a.v(0), None)?;
            changed_instances();
            if instances::s(&inst, "loader") == "fabric" {
                let id = instances::s(&inst, "id");
                tokio::spawn(async move {
                    let _ = crate::modrinth::ensure_essentials(&id, |_| {}).await;
                });
            }
            to_v(inst)
        }

        /* ---------- Eigene Server ---------- */
        "servers:list" => Ok(Value::Array(crate::servers::list_servers())),
        "servers:runtimes" => Ok(Value::Array(crate::servers::all_runtimes())),
        "servers:create" => {
            let cfg = crate::servers::create_server(&a.v(0), |t| emit("server:progress", json!({ "id": "", "text": t }))).await?;
            Ok(cfg)
        }
        "servers:update" => crate::servers::update_server(&a.s(0), &a.v(1)),
        "servers:delete" => {
            crate::servers::delete_server(&a.s(0))?;
            Ok(Value::Null)
        }
        "servers:start" => {
            let id = a.s(0);
            let id2 = id.clone();
            crate::servers::start_server(&id, move |t| emit("server:progress", json!({ "id": id2, "text": t }))).await?;
            Ok(Value::Null)
        }
        "servers:stop" => {
            crate::servers::stop_server(&a.s(0)).await?;
            Ok(Value::Null)
        }
        "servers:command" => {
            crate::servers::send_command(&a.s(0), &a.s(1))?;
            Ok(Value::Null)
        }
        "servers:log" => Ok(json!(crate::servers::server_log(&a.s(0)))),
        "servers:addresses" => crate::servers::addresses(&a.s(0)).await,
        "servers:openFolder" => {
            crate::servers::open_server_folder(&a.s(0), a.os(1).as_deref())?;
            Ok(Value::Null)
        }
        "servers:upnpOn" => Ok(json!(crate::servers::enable_upnp(&a.s(0)).await?)),
        "servers:upnpOff" => {
            crate::servers::disable_upnp(&a.s(0)).await?;
            Ok(Value::Null)
        }
        "servers:paperVersions" => {
            let data: Value = crate::net::fetch_json("https://fill.papermc.io/v3/projects/paper").await?;
            let re = regex::Regex::new(r"^\d+(\.\d+)+$").unwrap();
            let list: Vec<Value> = data["versions"].as_object().map(|m| m.values().flat_map(|v| v.as_array().cloned().unwrap_or_default()).filter(|v| re.is_match(v.as_str().unwrap_or(""))).collect()).unwrap_or_default();
            Ok(Value::Array(list))
        }

        /* ---------- Updates ---------- */
        "update:status" => Ok(crate::updater::status()),
        "update:check" => Ok(crate::updater::check_for_updates().await),
        "update:install" => {
            crate::updater::install_update();
            Ok(Value::Null)
        }
        "update:installAtStartup" => Ok(json!(crate::updater::install_at_startup())),

        _ => crate::features::dispatch(&app, win, ch, a).await,
    }
}

pub fn unported(ch: &str) -> AppError {
    AppError::new(format!("Dieser Teil ist noch nicht auf Rust umgestellt: {ch}"))
}

#[allow(dead_code)]
pub fn app() -> &'static tauri::AppHandle {
    APP.get().expect("App")
}

#[allow(dead_code)]
fn _unused() {
    let _ = datapacks::sync_datapacks;
}
