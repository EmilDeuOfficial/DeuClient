/**
 * Inhalte eines Modpacks (Mods / Resourcepacks / Shader) über Modrinth:
 *  - Installiert: aktivieren/deaktivieren, löschen, Updates prüfen und einspielen
 *  - Hinzufügen: Suche, Kategorien, Loader, MC-Version, Sortierung, Detailansicht mit Versionen
 * Mods werden ausschließlich innerhalb eines Modpacks verwaltet.
 */
import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import type { ContentType, InstalledContent, Instance, ModrinthCategory, ModrinthHit, ModrinthProject, ModrinthSearchParams, ModrinthVersion } from '../../shared/types';
import { api } from '../api';
import { formatNumber, ModIcon, Modal, Toggle } from './Common';
import { confirmDialog } from './Confirm';
import { Select } from './Controls';
import { Icon } from './Icons';
import { InstanceIcon } from './InstanceIcon';
import { modLoaders, searchLoader } from '../loaders';
import { useApp } from '../store';

/** Kombinierte Ansicht im Modpack: installierte Inhalte + "Hinzufügen" (Modrinth-Suche) */
export function ContentManager({ inst, type }: { inst: Instance; type: ContentType }) {
  const { t } = useApp();
  const [adding, setAdding] = useState(false);
  const [installedIds, setInstalledIds] = useState<Set<string>>(new Set());
  const [version, setVersion] = useState(0);

  const refreshInstalled = useCallback(async () => {
    const items = await api.modrinth.installed(inst.id, type);
    setInstalledIds(new Set(items.map((i) => i.projectId).filter(Boolean) as string[]));
    setVersion((v) => v + 1);
  }, [inst.id, type]);
  useEffect(() => {
    setAdding(false);
    void refreshInstalled();
  }, [refreshInstalled]);

  // Shader-Hinweis nur, solange Iris nicht (aktiviert) im Modpack liegt; null = noch nicht geprüft
  const [hasIris, setHasIris] = useState<boolean | null>(null);
  useEffect(() => {
    if (type === 'shader') void api.modrinth.installed(inst.id, 'mod').then((mods) => setHasIris(mods.some(isIris)));
  }, [inst.id, type]);

  const label = t(TYPES.find((x) => x.type === type)!.key);
  return (
    <div className="flex flex-col gap-4">
      {type === 'mod' && inst.loader === 'vanilla' && (
        <div className="rounded-xl border border-amber-300/30 bg-amber-400/10 px-4 py-2.5 text-sm text-amber-100">{t('mods.vanillaHint')}</div>
      )}
      {type === 'shader' && hasIris === false && <div className="rounded-xl border border-white/[0.08] bg-white/[0.04] px-4 py-2.5 text-sm text-ink-100">{t('mods.shaderHint')}</div>}
      {type === 'datapack' && <div className="rounded-xl border border-white/[0.08] bg-white/[0.04] px-4 py-2.5 text-sm text-ink-100">{t('mods.datapackHint')}</div>}

      <div className="flex items-center justify-between">
        <div className="text-sm text-ink-200/90">
          {adding ? `${label} ${t('mods.for')} ${inst.name} (${inst.mcVersion}) ${t('pack.addHint')}` : ''}
        </div>
        <button className={adding ? 'btn-ghost' : 'btn-accent'} onClick={() => setAdding((a) => !a)}>
          <Icon name={adding ? 'check' : 'plus'} size={15} /> {adding ? t('pack.doneAdding') : `${label} ${t('pack.add')}`}
        </button>
      </div>

      {adding ? (
        <Discover key={`${inst.id}-${type}`} inst={inst} type={type} installedIds={installedIds} onInstalled={refreshInstalled} />
      ) : (
        <Installed key={`${inst.id}-${type}`} version={version} inst={inst} type={type} onChanged={refreshInstalled} />
      )}
    </div>
  );
}

export const TYPES: { type: ContentType; key: 'mods.mods' | 'mods.resourcepacks' | 'mods.shaders' | 'mods.datapacks' }[] = [
  { type: 'mod', key: 'mods.mods' },
  { type: 'resourcepack', key: 'mods.resourcepacks' },
  { type: 'shader', key: 'mods.shaders' },
  { type: 'datapack', key: 'mods.datapacks' },
];

const FOLDER: Record<ContentType, string> = { mod: 'mods', resourcepack: 'resourcepacks', shader: 'shaderpacks', datapack: 'datapacks' };

/** Iris an Modrinth-ID oder Name erkennen - nur aktiviert lädt es Shader */
export function isIris(mod: InstalledContent): boolean {
  const name = /^iris($|[-_+.]|\s*shaders)/i;
  return mod.enabled && (mod.projectId === 'YL57xq9U' || name.test(mod.title) || name.test(mod.fileName));
}

/* ====================== Entdecken ====================== */

export function Discover({ inst, type, installedIds, onInstalled }: { inst: Instance; type: ContentType; installedIds: Set<string>; onInstalled: () => void }) {
  const { t, toast } = useApp();
  const [query, setQuery] = useState('');
  const [debounced, setDebounced] = useState('');
  const [index, setIndex] = useState<ModrinthSearchParams['index']>('relevance');
  const [categories, setCategories] = useState<ModrinthCategory[]>([]);
  const [selectedCats, setSelectedCats] = useState<string[]>([]);
  const [onlyCompatible, setOnlyCompatible] = useState(true);
  const [gameVersion, setGameVersion] = useState(inst?.mcVersion ?? '');
  const [loader, setLoader] = useState(searchLoader(inst?.loader));
  const [hits, setHits] = useState<ModrinthHit[]>([]);
  const [total, setTotal] = useState(0);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [installing, setInstalling] = useState<string | null>(null);
  const [detail, setDetail] = useState<string | null>(null);
  const req = useRef(0);

  useEffect(() => {
    const id = setTimeout(() => setDebounced(query), 350);
    return () => clearTimeout(id);
  }, [query]);

  useEffect(() => {
    // Datapacks haben bei Modrinth keine eigenen Kategorien, sie teilen sich die der Mods
    const group = type === 'datapack' ? 'mod' : type;
    void api.modrinth.categories().then((c) => setCategories(c.filter((x) => x.project_type === group && x.header === 'categories'))).catch(() => undefined);
  }, [type]);

  // "Nur kompatibel" übernimmt Version und Loader der Instanz
  useEffect(() => {
    if (onlyCompatible && inst) {
      setGameVersion(inst.mcVersion);
      setLoader(searchLoader(inst.loader));
    }
  }, [onlyCompatible, inst]);

  const load = useCallback(
    async (offset: number) => {
      const my = ++req.current;
      setLoading(true);
      setError('');
      try {
        const res = await api.modrinth.search({
          query: debounced, projectType: type, categories: selectedCats, index, offset, limit: 24,
          gameVersion: gameVersion || undefined, loader: type === 'mod' ? loader || undefined : undefined,
        });
        if (my !== req.current) return;
        setHits((h) => (offset === 0 ? res.hits : [...h, ...res.hits]));
        setTotal(res.total_hits);
      } catch (e) {
        if (my === req.current) setError((e as Error).message);
      } finally {
        if (my === req.current) setLoading(false);
      }
    },
    [debounced, type, selectedCats, index, gameVersion, loader],
  );
  useEffect(() => void load(0), [load]);

  const install = async (projectId: string, title: string, versionId?: string) => {
    if (!inst) return;
    setInstalling(projectId);
    try {
      const r = await api.modrinth.install(inst.id, projectId, type, versionId);
      toast(`${t('mods.installedDeps')}: ${r.installed.join(', ') || title}`, 'success');
      onInstalled();
    } catch (e) {
      toast(`${title}: ${(e as Error).message}`, 'error');
    } finally {
      setInstalling(null);
    }
  };

  return (
    <>
      {/* Filterleiste */}
      <div className="card mb-5 space-y-4 p-4">
        <div className="flex gap-3">
          <div className="relative flex-1">
            <Icon name="search" size={16} className="absolute left-3.5 top-1/2 -translate-y-1/2 text-accent-300/70" />
            <input className="input !pl-10" placeholder={t('mods.search')} value={query} onChange={(e) => setQuery(e.target.value)} />
          </div>
          <Select
            className="!w-48"
            value={index as string}
            onChange={(v) => setIndex(v as ModrinthSearchParams['index'])}
            options={(['relevance', 'downloads', 'follows', 'newest', 'updated'] as const).map((k) => ({ value: k as string, label: t(`mods.sort.${k}`) }))}
          />
          <input className="input !w-32" value={gameVersion} disabled={onlyCompatible} placeholder={t('mods.version')} onChange={(e) => setGameVersion(e.target.value)} />
          {type === 'mod' && (
            <Select
              className="!w-44"
              value={loader}
              disabled={onlyCompatible}
              onChange={setLoader}
              options={[
                { value: '', label: `${t('mods.loader')}: ${t('mods.any')}` },
                { value: 'fabric', label: 'Fabric' },
                { value: 'quilt', label: 'Quilt' },
                { value: 'forge', label: 'Forge' },
                { value: 'neoforge', label: 'NeoForge' },
              ]}
            />
          )}
          <label className="flex shrink-0 items-center gap-2 text-xs font-semibold text-ink-100">
            <Toggle checked={onlyCompatible} onChange={setOnlyCompatible} /> {inst?.mcVersion}
          </label>
        </div>
        {categories.length > 0 && (
          <div className="flex flex-wrap gap-1.5">
            {categories.map((c) => {
              const on = selectedCats.includes(c.name);
              return (
                <button key={c.name} onClick={() => setSelectedCats((s) => (on ? s.filter((x) => x !== c.name) : [...s, c.name]))} className={`chip ${on ? 'chip-active' : ''}`}>
                  <span className="h-3.5 w-3.5 [&>svg]:h-3.5 [&>svg]:w-3.5" dangerouslySetInnerHTML={{ __html: sanitizeSvg(c.icon) }} />
                  {c.name.replace(/-/g, ' ')}
                </button>
              );
            })}
          </div>
        )}
      </div>

      {error && <div className="mb-4 rounded-xl border border-red-400/30 bg-red-500/10 p-4 text-sm text-red-200">{error}</div>}

      <div className="grid grid-cols-[repeat(auto-fill,minmax(330px,1fr))] gap-4">
        {hits.map((h, i) => {
          const installed = installedIds.has(h.project_id);
          return (
            <div
              key={h.project_id}
              style={{ animationDelay: `${(i % 24) * 25}ms` }}
              onClick={() => setDetail(h.project_id)}
              className="animate-fade-up card card-hover flex cursor-pointer gap-4 p-4"
            >
              <ModIcon url={h.icon_url} className="h-16 w-16 rounded-xl" iconSize={26} />
              <div className="min-w-0 flex-1">
                <div className="flex items-baseline gap-2">
                  <div className="truncate font-bold">{h.title}</div>
                  <div className="truncate text-[11px] text-ink-200/70">by {h.author}</div>
                </div>
                <div className="mt-0.5 line-clamp-2 text-xs leading-relaxed text-ink-100/85">{h.description}</div>
                <div className="mt-2 flex items-center gap-3 text-[11px] text-ink-200/80">
                  <span className="flex items-center gap-1"><Icon name="download" size={12} /> {formatNumber(h.downloads)}</span>
                  <span className="flex items-center gap-1"><Icon name="heart" size={12} /> {formatNumber(h.follows)}</span>
                  <button
                    onClick={(e) => {
                      e.stopPropagation();
                      if (!installed) void install(h.project_id, h.title);
                    }}
                    disabled={installing === h.project_id}
                    className={`ml-auto ${installed ? 'btn-ghost !border-emerald-400/30 !text-emerald-200' : 'btn-accent'} !px-3 !py-1.5 text-xs`}
                  >
                    <Icon name={installed ? 'check' : 'download'} size={13} />
                    {installed ? t('mods.isInstalled') : installing === h.project_id ? t('mods.installing') : t('mods.install')}
                  </button>
                </div>
              </div>
            </div>
          );
        })}
      </div>

      {!loading && !hits.length && !error && <div className="py-16 text-center text-ink-200/70">{t('mods.noResults')}</div>}
      {loading && (
        <div className="flex justify-center py-8">
          <div className="h-8 w-8 animate-spin rounded-full border-2 border-accent-400/20 border-t-accent-400" />
        </div>
      )}
      {!loading && hits.length < total && (
        <button className="btn-ghost mx-auto mt-6" onClick={() => load(hits.length)}>
          {t('mods.more')} ({hits.length}/{formatNumber(total)})
        </button>
      )}

      <ProjectDetail inst={inst} id={detail} type={type} onClose={() => setDetail(null)} installed={detail ? installedIds.has(detail) : false} onInstall={install} installing={installing} />
    </>
  );
}

/** Kategorie-Icons von Modrinth sind SVG-Strings - Script/Handler entfernen, bevor sie eingefügt werden */
function sanitizeSvg(svg: string): string {
  if (!svg.trim().startsWith('<svg')) return '';
  return svg.replace(/<script[\s\S]*?<\/script>/gi, '').replace(/\son\w+="[^"]*"/gi, '').replace(/(href|xlink:href)="(?!#)[^"]*"/gi, '');
}

/* ====================== Detailansicht ====================== */

function ProjectDetail({ inst, id, type, onClose, installed, onInstall, installing }: {
  inst: Instance; id: string | null; type: ContentType; onClose: () => void; installed: boolean;
  onInstall: (projectId: string, title: string, versionId?: string) => Promise<void>; installing: string | null;
}) {
  const { t } = useApp();
  const [project, setProject] = useState<ModrinthProject | null>(null);
  const [versions, setVersions] = useState<ModrinthVersion[]>([]);
  const [tab, setTab] = useState<'desc' | 'gallery' | 'versions'>('desc');
  const [shown, setShown] = useState<number | null>(null);

  useEffect(() => {
    setProject(null);
    setVersions([]);
    setTab('desc');
    setShown(null);
    if (!id || !inst) return;
    void api.modrinth.project(id).then(setProject);
    const loaders = type === 'mod' ? modLoaders(inst.loader) : type === 'resourcepack' ? ['minecraft'] : type === 'datapack' ? ['datapack'] : undefined;
    void api.modrinth.versions(id, loaders, [inst.mcVersion]).then(setVersions).catch(() => undefined);
  }, [id, inst, type]);

  const html = useMemo(() => (project ? renderMarkdown(project.body) : ''), [project]);

  return (
    <Modal open={!!id} onClose={onClose} width={860}>
      {!project ? (
        <div className="flex h-64 items-center justify-center">
          <div className="h-8 w-8 animate-spin rounded-full border-2 border-accent-400/20 border-t-accent-400" />
        </div>
      ) : (
        <div>
          <div className="relative overflow-hidden border-b border-white/[0.07] p-6">
            {project.gallery?.[0] && <img src={project.gallery.find((g) => g.featured)?.url ?? project.gallery[0].url} alt="" className="absolute inset-0 h-full w-full object-cover opacity-20" />}
            <div className="absolute inset-0 bg-ink-850/85" />
            <div className="relative flex items-start gap-5">
              <ModIcon url={project.icon_url} className="h-24 w-24 rounded-2xl" iconSize={34} />
              <div className="min-w-0 flex-1">
                <h3 className="font-display text-2xl font-bold text-white">{project.title}</h3>
                <p className="mt-1 text-sm text-ink-100/95">{project.description}</p>
                <div className="mt-3 flex flex-wrap items-center gap-2 text-xs text-ink-200/90">
                  <span className="badge bg-white/10"><Icon name="download" size={11} className="mr-1" />{formatNumber(project.downloads)}</span>
                  <span className="badge bg-white/10"><Icon name="heart" size={11} className="mr-1" />{formatNumber(project.followers)}</span>
                  {project.categories.map((c) => <span key={c} className="badge bg-white/[0.07] text-ink-100">{c}</span>)}
                </div>
              </div>
              <div className="flex shrink-0 flex-col gap-2">
                <button className={installed ? 'btn-ghost !text-emerald-200' : 'btn-accent'} disabled={installed || installing === project.id || !versions.length} onClick={() => onInstall(project.id, project.title)}>
                  <Icon name={installed ? 'check' : 'download'} size={15} />
                  {installed ? t('mods.isInstalled') : installing === project.id ? t('mods.installing') : t('mods.install')}
                </button>
                <button className="btn-ghost text-xs" onClick={() => api.app.openExternal(`https://modrinth.com/${project.project_type}/${project.slug}`)}>
                  <Icon name="external" size={13} /> {t('mods.website')}
                </button>
                <button className="btn-ghost text-xs" onClick={onClose}>{t('common.close')}</button>
              </div>
            </div>
          </div>
          <div className="flex gap-1 border-b border-white/[0.07] px-6">
            {(['desc', ...(project.gallery?.length ? ['gallery' as const] : []), 'versions'] as const).map((k) => (
              <button key={k} onClick={() => setTab(k)} className={`border-b-2 px-4 py-3 text-sm font-semibold transition ${tab === k ? 'border-accent-400 text-accent-200' : 'border-transparent text-ink-200/80 hover:text-white'}`}>
                {k === 'desc' ? t('mods.description') : k === 'gallery' ? `${t('mods.gallery')} (${project.gallery.length})` : `${t('mods.versions')} (${versions.length})`}
              </button>
            ))}
          </div>
          {tab === 'desc' ? (
            <div className="md select-text p-6 text-sm" dangerouslySetInnerHTML={{ __html: html }} onErrorCapture={retryImage} />
          ) : tab === 'gallery' ? (
            <div className="grid grid-cols-2 gap-4 p-6 sm:grid-cols-3">
              {project.gallery.map((g, i) => (
                <button key={g.url} className="group overflow-hidden rounded-xl border border-white/[0.1] bg-white/[0.04] text-left transition hover:border-white/20" onClick={() => setShown(i)}>
                  <img src={g.url} alt={g.title ?? ''} referrerPolicy="no-referrer" onError={retryImage as never} className="aspect-video w-full object-cover transition group-hover:brightness-110" />
                  {(g.title || g.description) && (
                    <div className="p-3">
                      {g.title && <div className="truncate text-sm font-semibold text-ink-50">{g.title}</div>}
                      {g.description && <div className="mt-0.5 line-clamp-2 text-[11px] text-ink-200/80">{g.description}</div>}
                    </div>
                  )}
                </button>
              ))}
            </div>
          ) : (
            <div className="divide-y divide-white/[0.05] p-3">
              {!versions.length && <div className="p-6 text-center text-sm text-ink-200/70">{t('mods.noResults')}</div>}
              {versions.slice(0, 50).map((v) => (
                <div key={v.id} className="flex items-center gap-3 rounded-lg px-3 py-2.5 hover:bg-white/[0.03]">
                  <span className={`badge ${v.version_type === 'release' ? 'bg-white/[0.07] text-accent-300' : v.version_type === 'beta' ? 'bg-amber-300/15 text-amber-200' : 'bg-red-400/15 text-red-200'}`}>{v.version_type}</span>
                  <div className="min-w-0 flex-1">
                    <div className="truncate text-sm font-semibold">{v.name}</div>
                    <div className="truncate text-[11px] text-ink-200/70">{v.loaders.join(', ')} · {v.game_versions.slice(-4).join(', ')} · {new Date(v.date_published).toLocaleDateString()}</div>
                  </div>
                  <button className="btn-ghost !px-3 !py-1.5 text-xs" disabled={installing === project.id} onClick={() => onInstall(project.id, project.title, v.id)}>
                    <Icon name="download" size={12} /> {t('mods.install')}
                  </button>
                </div>
              ))}
            </div>
          )}
        </div>
      )}
      {project && shown !== null && project.gallery[shown] && (
        <Lightbox
          items={project.gallery}
          index={shown}
          onClose={() => setShown(null)}
          onMove={(by) => setShown((shown + by + project.gallery.length) % project.gallery.length)}
        />
      )}
    </Modal>
  );
}

/** Ein Bild, das der Browser nicht laden konnte, holt der Hauptprozess und gibt es als Datei-Inhalt weiter */
function retryImage(e: { target: EventTarget }) {
  const img = e.target as HTMLImageElement;
  if (!(img instanceof HTMLImageElement) || img.dataset.retry) return;
  img.dataset.retry = '1';
  const url = img.currentSrc || img.src;
  void api.app.imageData(url).then((data) => (img.src = data)).catch(() => {
    // auch so nicht zu laden: statt eines kaputten Symbols ein Link zum Oeffnen im Browser
    const link = document.createElement('a');
    link.textContent = '↗ ' + (img.alt || 'Bild');
    link.href = url;
    link.target = '_blank';
    img.replaceWith(link);
  });
}

/** Bild der Galerie gross, mit Pfeilen und Tastatur */
function Lightbox({ items, index, onClose, onMove }: { items: ModrinthProject['gallery']; index: number; onClose: () => void; onMove: (by: number) => void }) {
  const item = items[index];
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'ArrowLeft') onMove(-1);
      else if (e.key === 'ArrowRight') onMove(1);
      else if (e.key === 'Escape') {
        e.stopPropagation();
        onClose();
      }
    };
    window.addEventListener('keydown', onKey, true);
    return () => window.removeEventListener('keydown', onKey, true);
  }, [onClose, onMove]);
  return (
    <div className="fixed inset-0 z-[70] flex flex-col items-center justify-center bg-black/90 p-6" onMouseDown={(e) => { e.stopPropagation(); onClose(); }}>
      <img src={item.raw_url ?? item.url} alt={item.title ?? ''} referrerPolicy="no-referrer" onError={retryImage as never} className="max-h-[80vh] max-w-full rounded-lg object-contain" onMouseDown={(e) => e.stopPropagation()} />
      <div className="mt-3 text-center" onMouseDown={(e) => e.stopPropagation()}>
        {item.title && <div className="font-semibold text-ink-50">{item.title}</div>}
        {item.description && <div className="mt-0.5 max-w-2xl text-xs text-ink-200/90">{item.description}</div>}
        <div className="mt-2 flex items-center justify-center gap-3 text-xs text-ink-200/80">
          {items.length > 1 && <button className="btn-ghost !px-3 !py-1.5" onClick={() => onMove(-1)}><span className="inline-block rotate-180"><Icon name="chevronRight" size={14} /></span></button>}
          <span>{index + 1} / {items.length}</span>
          {items.length > 1 && <button className="btn-ghost !px-3 !py-1.5" onClick={() => onMove(1)}><Icon name="chevronRight" size={14} /></button>}
          <button className="btn-ghost !px-3 !py-1.5" onClick={onClose}>✕</button>
        </div>
      </div>
    </div>
  );
}

/**
 * Sehr einfacher, sicherer Markdown-Renderer für Modrinth-Beschreibungen.
 * HTML wird komplett escaped; nur Überschriften, Fett/Kursiv, Links, Bilder (https), Listen und Code werden umgesetzt.
 */
function renderMarkdown(md: string): string {
  // <img src="…"> aus HTML-Beschreibungen in Markdown-Bilder umwandeln, restliches HTML entfernen
  let src = md
    .replace(/<img[^>]*src="(https:[^"]+)"[^>]*>/gi, '![]($1)')
    .replace(/<br\s*\/?>/gi, '\n')
    .replace(/<\/?[a-z][^>]*>/gi, '');
  src = src.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');
  const inline = (s: string) =>
    s
      .replace(/!\[[^\]]*\]\((https:[^)\s]+)[^)]*\)/g, '<img src="$1" referrerpolicy="no-referrer" />')
      .replace(/\[([^\]]+)\]\((https:[^)\s]+)[^)]*\)/g, '<a href="$2" target="_blank">$1</a>')
      .replace(/`([^`]+)`/g, '<code>$1</code>')
      .replace(/\*\*([^*]+)\*\*/g, '<strong>$1</strong>')
      .replace(/__([^_]+)__/g, '<strong>$1</strong>')
      .replace(/\*([^*]+)\*/g, '<em>$1</em>');
  const out: string[] = [];
  let inList = false;
  for (const raw of src.split('\n')) {
    const line = raw.trimEnd();
    const li = /^\s*[-*+]\s+(.*)/.exec(line);
    if (li) {
      if (!inList) out.push('<ul>');
      inList = true;
      out.push(`<li>${inline(li[1])}</li>`);
      continue;
    }
    if (inList) {
      out.push('</ul>');
      inList = false;
    }
    const h = /^(#{1,6})\s+(.*)/.exec(line);
    if (h) out.push(`<h${Math.min(3, h[1].length)}>${inline(h[2])}</h${Math.min(3, h[1].length)}>`);
    else if (line.trim() && !/^[-=_*]{3,}$/.test(line.trim())) out.push(`<p>${inline(line)}</p>`);
  }
  if (inList) out.push('</ul>');
  return out.join('\n');
}

/* ====================== Installiert ====================== */

function Installed({ inst, type, version, onChanged }: { inst: Instance; type: ContentType; version: number; onChanged: () => void }) {
  const { t, toast } = useApp();
  const [items, setItems] = useState<InstalledContent[]>([]);
  const [checking, setChecking] = useState(false);
  const [busy, setBusy] = useState<string | null>(null);

  const reload = useCallback(async () => {
    if (inst) setItems(await api.modrinth.installed(inst.id, type));
  }, [inst, type]);
  // neu lesen, ohne die Liste neu aufzubauen: die Stelle, an der man gescrollt hat, bleibt
  useEffect(() => void reload(), [reload, version]);

  const check = async () => {
    if (!inst) return;
    setChecking(true);
    try {
      const res = await api.modrinth.checkUpdates(inst.id, type);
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
    if (!inst || !it.update || !it.projectId) return;
    setBusy(it.fileName);
    try {
      await api.modrinth.update(inst.id, type, it.fileName, it.projectId, it.update.versionId);
      toast(`${it.title} → ${it.update.versionNumber}`, 'success');
      await reload();
      onChanged();
    } catch (e) {
      toast((e as Error).message, 'error');
    } finally {
      setBusy(null);
    }
  };

  const act = async (fn: () => Promise<void>) => {
    try {
      await fn();
      await reload();
      onChanged();
    } catch (e) {
      toast((e as Error).message, 'error');
    }
  };

  const updates = items.filter((i) => i.update);

  return (
    <div className="card overflow-hidden">
      <div className="flex items-center justify-between border-b border-white/[0.07] px-5 py-3.5">
        <div className="text-sm font-semibold text-ink-100">{items.length} {t(TYPES.find((x) => x.type === type)!.key)}</div>
        <div className="flex gap-2">
          <button className="btn-ghost !py-1.5 text-xs" onClick={() => inst && api.instances.openFolder(inst.id, FOLDER[type])}>
            <Icon name="folder" size={13} /> {t('mods.openFolder')}
          </button>
          {updates.length > 1 && (
            <button className="btn-alt !py-1.5 text-xs" onClick={async () => { for (const u of updates) await doUpdate(u); }}>
              <Icon name="refresh" size={13} /> {t('mods.updateAll')}
            </button>
          )}
          <button className="btn-accent !py-1.5 text-xs" onClick={check} disabled={checking}>
            <Icon name="refresh" size={13} className={checking ? 'animate-spin' : ''} /> {t('mods.checkUpdates')}
          </button>
        </div>
      </div>
      {!items.length && <div className="py-14 text-center text-sm text-ink-200/70">{t('mods.empty')}</div>}
      <div className="divide-y divide-white/[0.05]">
        {items.map((it) => (
          <div key={it.fileName} className={`flex items-center gap-4 px-5 py-3 transition hover:bg-white/[0.02] ${!it.enabled ? 'opacity-50' : ''}`}>
            {it.managed ? (
              <InstanceIcon icon="deu" size={40} />
            ) : (
              <ModIcon url={it.iconUrl} className="h-10 w-10 rounded-lg" iconSize={18} />
            )}
            <div className="min-w-0 flex-1">
              <div className="flex items-center gap-2">
                <span className="truncate font-semibold">{it.title}</span>
                {it.managed && <span className="badge bg-white/[0.08] text-ink-100">{t('mods.managed')}</span>}
                {it.bundled && <span className="badge bg-white/[0.07] text-ink-100">{t('mods.module')}</span>}
                {it.update && <span className="badge bg-white/[0.07] text-accent-300">→ {it.update.versionNumber}</span>}
              </div>
              <div className="truncate font-mono text-[11px] text-ink-200/65">
                {it.description ? `${it.description.slice(0, 90)} · ` : ''}{it.versionNumber ? `${it.versionNumber} · ` : ''}{it.fileName} · {(it.size / 1024 / 1024).toFixed(2)} MB
              </div>
            </div>
            {it.update && (
              <button className="btn-alt !px-3 !py-1.5 text-xs" disabled={busy === it.fileName} onClick={() => doUpdate(it)}>
                <Icon name="download" size={12} /> {t('mods.update')}
              </button>
            )}
            <Toggle checked={it.enabled} disabled={it.managed} onChange={() => act(() => api.modrinth.toggle(inst!.id, type, it.fileName))} />
            <button className="btn-icon hover:!border-red-400/50 hover:!text-red-300" onClick={async () => { if ((it.managed || it.bundled) && !(await confirmDialog(t('mods.confirmManaged'), { danger: true, confirmLabel: t('inst.delete') }))) return; void act(() => api.modrinth.remove(inst!.id, type, it.fileName)); }}>
              <Icon name="trash" size={15} />
            </button>
          </div>
        ))}
      </div>
    </div>
  );
}
