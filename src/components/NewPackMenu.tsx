/**
 * Startmenue bei "Neues Modpack": Datei importieren (.mrpack), aus einem anderen Launcher uebernehmen
 * (CurseForge App, Modrinth App, Prism Launcher) oder ein eigenes Modpack erstellen.
 */
import { useEffect, useState } from 'react';
import type { LauncherPack } from '../../shared/types';
import { api, onEvent } from '../api';
import { useApp } from '../store';
import { Modal } from './Common';
import { Icon, type IconName } from './Icons';

type View = 'menu' | 'launchers';

export function NewPackMenu({ open, onClose, onCustom }: { open: boolean; onClose: () => void; onCustom: () => void }) {
  const { t, toast, openPack } = useApp();
  const [view, setView] = useState<View>('menu');
  const [packs, setPacks] = useState<LauncherPack[] | null>(null);
  const [picked, setPicked] = useState<Set<string>>(new Set());
  const [busy, setBusy] = useState(false);
  const [progress, setProgress] = useState<{ done: number; total: number; name: string } | null>(null);

  useEffect(() => {
    if (open) {
      setView('menu');
      setPacks(null);
      setPicked(new Set());
      setBusy(false);
      setProgress(null);
    }
  }, [open]);

  useEffect(() => onEvent('launchers:progress', setProgress), []);

  const importFile = async () => {
    onClose();
    try {
      const inst = await api.modrinth.importMrpack();
      if (inst) {
        toast(`${inst.name} ✓`, 'success');
        openPack(inst.id);
      }
    } catch (e) {
      toast((e as Error).message, 'error');
    }
  };

  const openLaunchers = () => {
    setView('launchers');
    setPacks(null);
    void api.instances
      .scanLaunchers()
      .then((list) => {
        setPacks(list);
        setPicked(new Set(list.filter((p) => p.supported).map((p) => p.path)));
      })
      .catch(() => setPacks([]));
  };

  const toggle = (path: string) =>
    setPicked((cur) => {
      const next = new Set(cur);
      if (!next.delete(path)) next.add(path);
      return next;
    });

  const usable = (packs ?? []).filter((p) => p.supported);
  const allPicked = usable.length > 0 && usable.every((p) => picked.has(p.path));

  const run = async () => {
    setBusy(true);
    try {
      const list = await api.instances.importLaunchers([...picked]);
      toast(`${list.length} ${t('np.imported')}`, 'success');
      onClose();
    } catch (e) {
      toast((e as Error).message, 'error');
      setBusy(false);
    }
  };

  const close = () => (busy ? undefined : onClose());

  return (
    <Modal open={open} onClose={close} title={view === 'menu' ? t('inst.new') : t('np.launcher')} width={view === 'menu' ? 520 : 600}>
      {view === 'menu' ? (
        <div className="space-y-2.5 p-6">
          <Choice icon="upload" title={t('np.file')} text={t('np.fileHint')} onClick={importFile} />
          <Choice icon="download" title={t('np.launcher')} text={t('np.launcherHint')} onClick={openLaunchers} />
          <Choice
            icon="plus"
            title={t('np.custom')}
            text={t('np.customHint')}
            onClick={() => {
              onClose();
              onCustom();
            }}
          />
        </div>
      ) : (
        <div className="flex min-h-0 flex-col p-6">
          {packs === null ? (
            <div className="py-10 text-center text-sm text-ink-200/80">{t('np.scanning')}</div>
          ) : packs.length === 0 ? (
            <div className="py-10 text-center text-sm text-ink-200/80">{t('np.none')}</div>
          ) : (
            <>
              <div className="mb-3 flex items-center justify-between text-xs text-ink-200/80">
                <span>{packs.length} {t('np.found')}</span>
                <button
                  className="font-semibold text-accent-300 transition hover:text-accent-200 disabled:opacity-50"
                  disabled={busy}
                  onClick={() => setPicked(allPicked ? new Set() : new Set(usable.map((p) => p.path)))}
                >
                  {allPicked ? t('np.selectNone') : t('np.selectAll')}
                </button>
              </div>
              <div className="-mr-2 max-h-[46vh] space-y-1.5 overflow-y-auto pr-2">
                {packs.map((p) => {
                  const on = picked.has(p.path);
                  return (
                    <button
                      key={p.path}
                      disabled={!p.supported || busy}
                      onClick={() => toggle(p.path)}
                      className={`flex w-full items-center gap-3 rounded-xl border px-3.5 py-2.5 text-left transition disabled:cursor-not-allowed ${
                        on ? 'border-accent-400/60 bg-white/[0.05]' : 'border-white/10 enabled:hover:border-white/25'
                      } ${p.supported ? '' : 'opacity-50'}`}
                    >
                      <span className={`flex h-5 w-5 shrink-0 items-center justify-center rounded-md border-2 ${on ? 'border-accent-400 bg-accent-400 text-ink-950' : 'border-white/25'}`}>
                        {on && <Icon name="check" size={12} />}
                      </span>
                      <span className="min-w-0 flex-1">
                        <span className="block truncate text-sm font-bold">{p.name}</span>
                        <span className="block truncate text-xs text-ink-200/80">
                          {p.source} · {p.mcVersion || '?'} · <span className="capitalize">{p.loader}</span> · {p.mods} {t('np.mods')}
                        </span>
                      </span>
                      {!p.supported && <span className="shrink-0 text-[11px] font-semibold text-ink-300">{t('np.unsupported')}</span>}
                    </button>
                  );
                })}
              </div>
              <p className="mt-3 text-xs text-ink-200/70">{t('np.copyHint')}</p>
            </>
          )}
          {busy && progress && (
            <div className="mt-3">
              <div className="h-1.5 overflow-hidden rounded-full bg-white/10">
                <div className="h-full rounded-full bg-accent-400 transition-all duration-300" style={{ width: `${(progress.done / Math.max(1, progress.total)) * 100}%` }} />
              </div>
              <div className="mt-1.5 truncate text-xs text-ink-200/80">
                {t('np.importing')} {progress.name} ({Math.min(progress.done + 1, progress.total)}/{progress.total})
              </div>
            </div>
          )}
          <div className="mt-5 flex justify-between gap-2">
            <button className="btn-ghost" disabled={busy} onClick={() => setView('menu')}>{t('np.back')}</button>
            <button className="btn-accent" disabled={busy || picked.size === 0} onClick={run}>
              <Icon name="download" size={15} /> {t('np.import')} ({picked.size})
            </button>
          </div>
        </div>
      )}
    </Modal>
  );
}

function Choice({ icon, title, text, onClick }: { icon: IconName; title: string; text: string; onClick: () => void }) {
  return (
    <button onClick={onClick} className="group flex w-full items-center gap-4 rounded-xl border border-white/10 px-4 py-3.5 text-left transition hover:border-accent-400/50 hover:bg-white/[0.04]">
      <span className="flex h-11 w-11 shrink-0 items-center justify-center rounded-xl bg-white/[0.06] text-accent-300 transition group-hover:bg-accent-400/15">
        <Icon name={icon} size={20} />
      </span>
      <span className="min-w-0">
        <span className="block font-display text-[15px] font-semibold text-white">{title}</span>
        <span className="block text-xs text-ink-200/80">{text}</span>
      </span>
    </button>
  );
}
