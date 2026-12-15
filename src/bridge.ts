/**
 * Brücke zum Rust-Backend (Tauri). Stellt dieselbe Schnittstelle wie früher das Electron-Preload bereit:
 *   window.deu.invoke(kanal, ...args)  -> Rust-Befehl "ipc"
 *   window.deu.on(kanal, callback)     -> Tauri-Ereignisse
 *   window.deu.pathForFile(file)       -> Pfad einer ins Fenster gezogenen Datei
 */
import { invoke } from '@tauri-apps/api/core';
import { listen } from '@tauri-apps/api/event';
import { getCurrentWebview } from '@tauri-apps/api/webview';

const isTauri = '__TAURI_INTERNALS__' in window;
const filePaths = new WeakMap<File, string>();

/** Tauri liefert beim Ablegen nur Pfade (keine File-Objekte): daraus entstehen Platzhalter-Dateien mit Pfad */
function setupFileDrop() {
  const makeData = (paths: string[]) => {
    const dt = new DataTransfer();
    for (const p of paths) {
      const file = new File([], p.split(/[\\/]/).pop() || 'datei');
      filePaths.set(file, p);
      dt.items.add(file);
    }
    return dt;
  };
  const send = (type: string, target: EventTarget, dt: DataTransfer) =>
    target.dispatchEvent(new DragEvent(type, { bubbles: true, cancelable: true, dataTransfer: dt }));
  const at = (pos: { x: number; y: number }): EventTarget => {
    const r = window.devicePixelRatio || 1;
    return document.elementFromPoint(pos.x / r, pos.y / r) ?? window;
  };
  void getCurrentWebview().onDragDropEvent((e) => {
    const p = e.payload;
    if (p.type === 'enter') send('dragenter', window, makeData(p.paths));
    else if (p.type === 'over') send('dragover', at(p.position), new DataTransfer());
    else if (p.type === 'leave') send('dragleave', window, new DataTransfer());
    else if (p.type === 'drop') send('drop', at(p.position), makeData(p.paths));
  });
}

if (isTauri && !window.deu) {
  window.deu = {
    pathForFile: (file: File) => filePaths.get(file) ?? '',
    invoke: async (channel: string, ...args: unknown[]) => {
      try {
        return await invoke('ipc', { channel, args });
      } catch (e) {
        throw new Error(typeof e === 'string' ? e : (e as Error)?.message ?? String(e));
      }
    },
    on: (channel: string, cb: (payload: any) => void) => {
      const un = listen(channel, (e) => cb(e.payload));
      return () => void un.then((f) => f());
    },
  };
  setupFileDrop();
}
