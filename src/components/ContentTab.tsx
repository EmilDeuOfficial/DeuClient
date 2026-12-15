/**
 * Inhalte eines Modpacks in einer Ansicht (wie die Modrinth-App): Suche, Filter (Alle, Mods, Resourcepacks, Shader, Datapacks),
 * Tabelle mit Projekt, Version und Aktionen, Mehrfachauswahl, Updates. "Inhalte durchsuchen" wechselt zur Modrinth-Suche.
 */
import { useCallback, useEffect, useMemo, useState } from 'react';
import type { ContentType, InstalledContent, Instance } from '../../shared/types';
import { api } from '../api';
import { ModIcon, Toggle } from './Common';
import { confirmDialog } from './Confirm';
import { Checkbox, Select } from './Controls';
import { Discover, TYPES, isIris } from './Content';
import { Icon } from './Icons';
import { InstanceIcon } from './InstanceIcon';
import { useApp } from '../store';

export type ContentFilter = 'all' | ContentType;

const key = (i: InstalledContent) => `${i.type}|${i.fileName}`;
type Sort = 'az' | 'za' | 'size';

export function ContentTab({ inst, filter, onFilter }: { inst: Instance; filter: ContentFilter; onFilter: (f: ContentFilter) => void }) {
  const { t, toast } = useApp();
  const [mode, setMode] = useState<'list' | 'discover'>('list');
  const [items, setItems] = useState<InstalledContent[]>([]);
  const [loaded, setLoaded] = useState(false);
  const [query, setQuery] = useState('');
  const [sort, setSort] = useState<Sort>('az');
  const [sel, setSel] = useState<Set<string>>(new Set());
  const [checking, setChecking] = useState(false);
  const [busy, setBusy] = useState<string | null>(null);

  /** Liest alle vier Ordner; bereits gefundene Updates bleiben stehen, solange sich die Datei nicht geändert hat */
  const reload = useCallback(async () => {
    const all = (await Promise.all(TYPES.map((x) => api.modrinth.installed(inst.id, x.type)))).flat();
    setItems((prev) => {
      const upd = new Map(prev.filter((p) => p.update).map((p) => [key(p), p]));
      return all.map((i) => {
        const old = upd.get(key(i));
        return old && old.versionId === i.versionId ? { ...i, update: old.update } : i;
      });
    });
    setLoaded(true);
  }, [inst.id]);
  useEffect(() => void reload(), [reload]);

  const counts = useMemo(() => {
    const c: Record<string, number> = { all: items.length };
    for (const i of items) c[i.type] = (c[i.type] ?? 0) + 1;
    return c;
  }, [items]);

  const visible = useMemo(() => {
    const q = query.trim().toLowerCase();
    const list = items.filter((i) => (filter === 'all' || i.type === filter) && (!q || i.title.toLowerCase().includes(q) || i.fileName.toLowerCase().includes(q)));
    const byName = (a: InstalledContent, b: InstalledContent) => a.title.localeCompare(b.title);
    list.sort((a, b) => Number(!!b.managed) - Number(!!a.managed) || (sort === 'za' ? byName(b, a) : sort === 'size' ? b.size - a.size : byName(a, b)));
    return list;
  }, [items, filter, query, sort]);

  const chosen = visible.filter((i) => sel.has(key(i)));
  const updates = items.filter((i) => i.update);
  const allChecked = visible.length > 0 && chosen.length === visible.length;

  // Auswahl auf sichtbare Einträge beschränken, wenn Filter oder Suche wechseln
  useEffect(() => setSel(new Set()), [filter, query]);

  const act = async (fn: () => Promise<unknown>) => {
    try {
      await fn();
      await reload();
    } catch (e) {
      toast((e as Error).message, 'error');
    }
  };

  const check = async () => {
    setChecking(true);
    try {
      const res = (await Promise.all(TYPES.map((x) => api.modrinth.checkUpdates(inst.id, x.type)))).flat();
      setItems(res);
      const n = res.filter((r) => r.update).length;
      toast(n ? t('mods.updatesFound').replace('{n}', String(n)) : t('mods.upToDate'), n ? 'info' : 'success');
    } catch (e) {
      toast((e as Error).message, 'error');
    } finally {
      setChecking(false);
    }
  };

  const doUpdate = async (it: InstalledContent) => {
    if (!it.update || !it.projectId) return;
    setBusy(key(it));
    try {
      await api.modrinth.update(inst.id, it.type, it.fileName, it.projectId, it.update.versionId);
      toast(`${it.title} → ${it.update.versionNumber}`, 'success');
      await reload();
    } catch (e) {
      toast((e as Error).message, 'error');
    } finally {
      setBusy(null);
    }
  };

  const remove = async (it: InstalledContent) => {
    if ((it.managed || it.bundled) && !(await confirmDialog(t('mods.confirmManaged'), { danger: true, confirmLabel: t('inst.delete') }))) return;
    void act(() => api.modrinth.remove(inst.id, it.type, it.fileName));
  };

  const bulkToggle = (enable: boolean) =>
    act(async () => {
      for (const i of chosen) if (!i.managed && i.enabled !== enable) await api.modrinth.toggle(inst.id, i.type, i.fileName);
      setSel(new Set());
    });

  const bulkDelete = async () => {
    if (!(await confirmDialog(t('mods.confirmDeleteSel').replace('{n}', String(chosen.length)), { danger: true, confirmLabel: t('inst.delete') }))) return;
    void act(async () => {
      for (const i of chosen) await api.modrinth.remove(inst.id, i.type, i.fileName);
      setSel(new Set());
    });
  };

  const typeLabel = (ty: ContentType) => t(TYPES.find((x) => x.type === ty)!.key);
  const chips: { id: ContentFilter; label: string }[] = [{ id: 'all', label: t('mods.all') }, ...TYPES.map((x) => ({ id: x.type as ContentFilter, label: t(x.key) }))];

  /* ---------- Modrinth-Suche ---------- */
  if (mode === 'discover') {
    const type: ContentType = filter === 'all' ? 'mod' : filter;
    const ids = new Set(items.filter((i) => i.type === type).map((i) => i.projectId).filter(Boolean) as string[]);
    return (
      <div className="flex flex-col gap-4">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-2">
            <button className="btn-ghost !py-2" onClick={() => { setMode('list'); void reload(); }}>
              <Icon name="chevronRight" size={14} className="rotate-180" /> {t('mods.backToList')}
            </button>
            <div className="flex items-center gap-1 rounded-xl bg-white/[0.05] p-1">
              {TYPES.map((x) => (
                <button
                  key={x.type}
                  onClick={() => onFilter(x.type)}
                  className={`rounded-lg px-3 py-1.5 text-xs font-semibold transition-colors ${type === x.type ? 'bg-accent-400 text-ink-950' : 'text-ink-100/80 hover:text-white'}`}
                >
                  {t(x.key)}
                </button>
              ))}
            </div>
          </div>
          <div className="text-xs text-ink-200/70">{`${typeLabel(type)} ${t('mods.for')} ${inst.name} (${inst.mcVersion}) ${t('pack.addHint')}`}</div>
        </div>
        <Discover key={`${inst.id}-${type}`} inst={inst} type={type} installedIds={ids} onInstalled={reload} />
      </div>
    );
  }

  /* ---------- Installierte Inhalte ---------- */
  const hasIris = items.some((i) => i.type === 'mod' && isIris(i));
  return (
    <div className="flex flex-col gap-4">
      {inst.loader === 'vanilla' && (filter === 'all' || filter === 'mod') && (
        <div className="rounded-xl border border-amber-300/30 bg-amber-400/10 px-4 py-2.5 text-sm text-amber-100">{t('mods.vanillaHint')}</div>
      )}
      {filter === 'shader' && !hasIris && loaded && <div className="rounded-xl border border-white/[0.08] bg-white/[0.04] px-4 py-2.5 text-sm text-ink-100">{t('mods.shaderHint')}</div>}
      {filter === 'datapack' && <div className="rounded-xl border border-white/[0.08] bg-white/[0.04] px-4 py-2.5 text-sm text-ink-100">{t('mods.datapackHint')}</div>}

      {/* Suche und Hauptaktionen */}
      <div className="flex flex-wrap items-center gap-3">
        <div className="relative min-w-[220px] flex-1">
          <Icon name="search" size={16} className="pointer-events-none absolute left-3.5 top-1/2 -translate-y-1/2 text-ink-200/60" />
          <input className="input !pl-10" value={query} onChange={(e) => setQuery(e.target.value)} placeholder={t('mods.searchProjects').replace('{n}', String(items.length))} />
        </div>
        <button className="btn-ghost !py-2.5" onClick={() => api.instances.openFolder(inst.id, filter === 'all' ? 'mods' : TYPES.find((x) => x.type === filter) ? ({ mod: 'mods', resourcepack: 'resourcepacks', shader: 'shaderpacks', datapack: 'datapacks' } as const)[filter] : 'mods')}>
          <Icon name="folder" size={15} /> {t('mods.openFolder')}
        </button>
        <button className="btn-accent !py-2.5" onClick={() => { if (filter === 'all') onFilter('mod'); setMode('discover'); }}>
          <Icon name="search" size={15} /> {t('mods.browse')}
        </button>
      </div>

      {/* Filter und Updates */}
      <div className="flex flex-wrap items-center gap-2">
        {chips.map((c) => (
          <button key={c.id} onClick={() => onFilter(c.id)} className={`chip ${filter === c.id ? 'chip-active' : ''}`}>
            {c.label}
            <span className={`text-[10px] ${filter === c.id ? 'opacity-70' : 'text-ink-200/50'}`}>{counts[c.id] ?? 0}</span>
          </button>
        ))}
        <div className="ml-auto flex items-center gap-1">
          <div className="w-[170px]">
            <Select
              value={sort}
              onChange={(v) => setSort(v as Sort)}
              className="!py-1.5 text-xs"
              options={[
                { value: 'az', label: t('mods.sortAZ') },
                { value: 'za', label: t('mods.sortZA') },
                { value: 'size', label: t('mods.sortSize') },
              ]}
            />
          </div>
          {updates.length > 0 && (
            <button className="btn-ghost !py-1.5 text-xs !text-accent-300" onClick={async () => { for (const u of updates) await doUpdate(u); }}>
              <Icon name="download" size={13} /> {t('mods.updateAll')} ({updates.length})
            </button>
          )}
          <button className="btn-ghost !py-1.5 text-xs" onClick={check} disabled={checking}>
            <Icon name="refresh" size={13} className={checking ? 'animate-spin' : ''} /> {t('mods.checkUpdates')}
          </button>
        </div>
      </div>

      {/* Tabelle */}
      <div className="card overflow-hidden">
        <div className="grid grid-cols-[28px_minmax(0,1.5fr)_minmax(0,1fr)_auto] items-center gap-4 border-b border-white/[0.06] bg-white/[0.02] px-5 py-3 text-xs font-semibold text-ink-200/70">
          <Checkbox checked={allChecked} disabled={!visible.length} onChange={(v) => setSel(v ? new Set(visible.map(key)) : new Set())} />
          {chosen.length ? (
            <div className="col-span-3 flex items-center gap-2">
              <span className="mr-2 text-ink-100">{t('mods.selected').replace('{n}', String(chosen.length))}</span>
              <button className="btn-ghost !px-3 !py-1 text-xs" onClick={() => void bulkToggle(true)}><Icon name="check" size={13} /> {t('mods.enable')}</button>
              <button className="btn-ghost !px-3 !py-1 text-xs" onClick={() => void bulkToggle(false)}><Icon name="x" size={13} /> {t('mods.disable')}</button>
              <button className="btn-danger !px-3 !py-1 text-xs" onClick={() => void bulkDelete()}><Icon name="trash" size={13} /> {t('inst.delete')}</button>
            </div>
          ) : (
            <>
              <span>{t('mods.colProject')}</span>
              <span>{t('mods.colVersion')}</span>
              <span className="pr-1 text-right">{t('mods.colActions')}</span>
            </>
          )}
        </div>

        {loaded && !visible.length && (
          <div className="py-14 text-center text-sm text-ink-200/70">{items.length ? t('mods.noMatch') : t('mods.empty')}</div>
        )}

        <div className="divide-y divide-white/[0.05]">
          {visible.map((it) => (
            <div
              key={key(it)}
              className={`grid grid-cols-[28px_minmax(0,1.5fr)_minmax(0,1fr)_auto] items-center gap-4 px-5 py-3 transition-colors duration-150 hover:bg-white/[0.03] ${sel.has(key(it)) ? 'bg-accent-400/[0.06]' : ''}`}
            >
              <Checkbox checked={sel.has(key(it))} onChange={(v) => setSel((s) => { const n = new Set(s); if (v) n.add(key(it)); else n.delete(key(it)); return n; })} />

              <div className={`flex min-w-0 items-center gap-3 ${!it.enabled ? 'opacity-50' : ''}`}>
                {it.managed ? <InstanceIcon icon="deu" size={40} /> : <ModIcon url={it.iconUrl} className="h-10 w-10 rounded-lg" iconSize={18} />}
                <div className="min-w-0">
                  <div className="flex items-center gap-2">
                    <span className="truncate text-sm font-semibold text-ink-100">{it.title}</span>
                    {it.managed && <span className="badge bg-white/[0.08] text-ink-100">{t('mods.managed')}</span>}
                    {it.bundled && <span className="badge bg-white/[0.07] text-ink-100">{t('mods.module')}</span>}
                  </div>
                  <div className="mt-0.5 truncate text-xs text-ink-200/60">{filter === 'all' ? `${typeLabel(it.type)} · ` : ''}{(it.size / 1024 / 1024).toFixed(2)} MB</div>
                </div>
              </div>

              <div className={`min-w-0 ${!it.enabled ? 'opacity-50' : ''}`}>
                <div className="flex items-center gap-2">
                  <span className="truncate text-sm font-medium text-ink-100">{it.versionNumber ?? '-'}</span>
                  {it.update && <span className="badge shrink-0 bg-accent-400/[0.16] text-accent-300">→ {it.update.versionNumber}</span>}
                </div>
                <div className="mt-0.5 truncate text-xs text-ink-200/60">{it.description ? it.description.slice(0, 70) : it.fileName}</div>
              </div>

              <div className="flex items-center justify-end gap-2">
                {it.update && (
                  <button className="btn-alt !px-3 !py-1.5 text-xs" disabled={busy === key(it)} onClick={() => void doUpdate(it)}>
                    <Icon name="download" size={12} /> {t('mods.update')}
                  </button>
                )}
                <Toggle checked={it.enabled} disabled={it.managed} onChange={() => void act(() => api.modrinth.toggle(inst.id, it.type, it.fileName))} />
                <button className="btn-icon hover:!bg-red-500/15 hover:!text-red-300" title={t('inst.delete')} onClick={() => void remove(it)}>
                  <Icon name="trash" size={15} />
                </button>
              </div>
            </div>
          ))}
        </div>
      </div>
    </div>
  );
}
