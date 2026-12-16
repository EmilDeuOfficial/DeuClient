/**
 * Eigene Projekte des Entwicklers (Emil_Deu), live von Modrinth geladen:
 * Spotify Control als große Karte (Empfohlen) und die Paper-Plugins als Kartenreihe (Server).
 */
import { useCallback, useEffect, useMemo, useState } from 'react';
import type { Instance, ModrinthProject } from '../../shared/types';
import { api } from '../api';
import { formatNumber, ModIcon } from './Common';
import { useApp } from '../store';
import { Icon } from './Icons';

const LOADER_LABEL: Record<string, string> = { fabric: 'Fabric', paper: 'Paper', purpur: 'Purpur', spigot: 'Spigot', bukkit: 'Bukkit', neoforge: 'NeoForge' };

/** Projekte einmalig von Modrinth holen; fehlt die Verbindung, bleibt die Liste leer (die Karten zeigen dann feste Texte). */
function useProjects(slugs: string[]) {
  const [map, setMap] = useState<Record<string, ModrinthProject>>({});
  useEffect(() => {
    let alive = true;
    void api.modrinth.projects(slugs).then((list) => {
      if (!alive) return;
      const next: Record<string, ModrinthProject> = {};
      for (const p of list) next[p.slug] = p;
      setMap(next);
    }).catch(() => undefined);
    return () => { alive = false; };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [slugs.join(',')]);
  return map;
}

const open = (url: string) => void api.app.openExternal(url);

/** Eigene Texte: die Oberflaeche uebersetzt sie je nach Sprache, die Modrinth-Beschreibung ist immer Englisch */
const SPOTIFY_TEXT =
  'Spotify-Overlay für Minecraft: Bibliothek durchsuchen und verwalten, Wiedergabe steuern und Hörpartys veranstalten, bei denen der ganze Server dieselbe Musik über Simple Voice Chat hört.';

/** So lange bleibt ein Galeriebild stehen */
const SLIDE_MS = 4500;

/** Große Werbekarte für Spotify Control: die Galeriebilder von Modrinth laufen über die ganze Karte, Installieren ins Ziel-Modpack */
export function SpotifyPromo({ target }: { target?: Instance }) {
  const { t, toast } = useApp();
  const map = useProjects(['spotifycontrol']);
  const p = map['spotifycontrol'];

  const images = useMemo(() => (p?.gallery ?? []).map((g) => g.raw_url || g.url || '').filter(Boolean), [p]);
  const [slide, setSlide] = useState(0);
  useEffect(() => {
    if (images.length < 2) return;
    const id = window.setInterval(() => setSlide((i) => (i + 1) % images.length), SLIDE_MS);
    return () => window.clearInterval(id);
  }, [images.length]);

  const [installed, setInstalled] = useState(false);
  const [available, setAvailable] = useState<boolean | undefined>();
  const [busy, setBusy] = useState(false);
  const refresh = useCallback(async () => {
    if (!target || !p) return;
    const items = await api.modrinth.installed(target.id, 'mod').catch(() => []);
    setInstalled(items.some((i) => i.projectId === p.id));
  }, [target, p]);
  useEffect(() => {
    void refresh();
    setAvailable(undefined);
    if (!target) return;
    void api.modrinth.versions('spotifycontrol', ['fabric'], [target.mcVersion]).then((v) => setAvailable(v.length > 0)).catch(() => setAvailable(false));
  }, [target, refresh]);

  const install = async () => {
    if (!target || !p || busy) return;
    setBusy(true);
    try {
      await api.modrinth.install(target.id, p.id, 'mod');
      toast(`${p.title} → ${target.name}`, 'success');
      await refresh();
    } catch (e) {
      toast(`${p.title}: ${(e as Error).message}`, 'error');
    } finally {
      setBusy(false);
    }
  };

  return (
    <section className="rise sheen relative min-h-[330px] overflow-hidden rounded-2xl border border-white/[0.06] bg-ink-850" style={{ ['--i' as string]: 0 }}>
      {/* Galerie nur auf der rechten Seite, überblendet alle paar Sekunden; links läuft sie weich in den Kartenhintergrund aus */}
      {images.length > 0 ? (
        <div className="pointer-events-none absolute inset-y-0 right-0 hidden w-[56%] overflow-hidden min-[820px]:block">
          {images.map((src, i) => (
            <img
              key={src}
              src={src}
              alt=""
              draggable={false}
              className="absolute inset-0 h-full w-full object-cover"
              style={{ opacity: i === slide ? 1 : 0, transform: i === slide ? 'scale(1.05)' : 'scale(1)', transition: `opacity 1100ms var(--ease-out), transform ${SLIDE_MS + 1500}ms linear` }}
            />
          ))}
          <div className="absolute inset-0 bg-gradient-to-r from-ink-850 via-ink-850/50 via-35% to-transparent" />
        </div>
      ) : (
        <div className="drift-a pointer-events-none absolute -right-16 -top-24 h-72 w-72 rounded-full" style={{ background: 'radial-gradient(closest-side, rgb(var(--c-accent-400) / 0.22), transparent)' }} />
      )}

      <div className="relative z-10 flex min-h-[330px] flex-col justify-center gap-4 p-8">
        <div className="flex items-center gap-3">
          {p?.icon_url ? (
            <ModIcon url={p.icon_url} className="h-14 w-14 rounded-2xl" />
          ) : (
            <span className="flex h-14 w-14 items-center justify-center rounded-2xl bg-accent-400/[0.18] text-accent-400"><Icon name="music" size={26} /></span>
          )}
          <div className="min-w-0">
            <div className="flex items-center gap-2">
              <h3 className="font-display text-2xl font-bold tracking-tight text-white">Spotify Control</h3>
              <span className="badge bg-accent-400/[0.16] text-accent-300">Von Emil_Deu</span>
            </div>
            <div className="mt-0.5 text-xs text-ink-200/75">Fabric-Mod · Spotify direkt im Spiel</div>
          </div>
        </div>

        <p className="max-w-md text-sm leading-relaxed text-ink-100/85">{SPOTIFY_TEXT}</p>

        <div className="flex flex-wrap gap-2">
          {['Bibliothek durchsuchen', 'Wiedergabe steuern', 'Hörpartys mit Simple Voice Chat'].map((f) => (
            <span key={f} className="inline-flex items-center gap-1.5 rounded-full bg-black/40 px-3 py-1 text-xs text-ink-100/90 backdrop-blur-sm">
              <Icon name="check" size={11} className="text-accent-400" /> {f}
            </span>
          ))}
        </div>

        <div className="mt-1 flex flex-wrap items-center gap-3">
          {installed ? (
            <span className="inline-flex h-10 items-center gap-2 rounded-lg bg-white/[0.08] px-5 text-sm font-semibold text-accent-300">
              <Icon name="check" size={15} /> {t('mods.isInstalled')}
            </span>
          ) : !target ? (
            <span className="text-sm text-ink-200/80">{t('extras.needsFabric')}</span>
          ) : available === false ? (
            <span className="badge bg-black/40 text-ink-200/80">{`nicht für ${target.mcVersion}`}</span>
          ) : (
            <button className="btn-accent btn-shine !px-6 !py-2.5" onClick={install} disabled={busy || !p}>
              <Icon name="download" size={15} className={busy ? 'animate-bounce' : ''} /> {busy ? t('mods.installing') : t('mods.install')}
            </button>
          )}
          <button className="btn-icon !h-10 !w-10 bg-black/40" onClick={() => open('https://modrinth.com/mod/spotifycontrol')} title="Modrinth">
            <Icon name="external" size={15} />
          </button>
          {p && (
            <span className="flex items-center gap-4 text-xs text-ink-200/80">
              <span className="flex items-center gap-1"><Icon name="download" size={12} /> {formatNumber(p.downloads)}</span>
              <span className="flex items-center gap-1"><Icon name="heart" size={12} /> {formatNumber(p.followers)}</span>
            </span>
          )}
        </div>
      </div>

      {/* Punkte unten rechts: zeigen das aktuelle Bild und springen beim Klick */}
      {images.length > 1 && (
        <div className="absolute bottom-4 right-5 z-10 flex gap-1.5">
          {images.map((src, i) => (
            <button
              key={src}
              aria-label={`${i + 1}`}
              onClick={() => setSlide(i)}
              className={`h-1.5 rounded-full transition-all duration-300 ${i === slide ? 'w-5 bg-white' : 'w-1.5 bg-white/40 hover:bg-white/70'}`}
            />
          ))}
        </div>
      )}
    </section>
  );
}

const PLUGIN_SLUGS = ['instant-nether-portals', 'tab-player-hider', 'chunk-ticker'];
const PLUGIN_TEXT: Record<string, { title: string; text: string }> = {
  'instant-nether-portals': { title: 'Instant Nether Portals', text: 'Entfernt die 4 Sekunden Wartezeit in Nether-Portalen, in beide Richtungen. Einstellbare Verzögerung, Ziel-Chunks werden vorab geladen, damit es bei der Ankunft nicht ruckelt. Für Paper 26.x und 1.21.x, ohne Abhängigkeiten.' },
  'tab-player-hider': { title: 'Tab Player Hider', text: 'Blendet ausgewählte Spieler in der Tab-Liste aus, ohne sie aus der Welt zu entfernen. Gedacht für Bots. Nur Paper-API, für Paper 1.21 und 26.x, ohne Abhängigkeiten.' },
  'chunk-ticker': { title: 'Chunk Ticker', text: 'Hält ausgewählte Chunks dauerhaft geladen und aktiv, damit Mobs spawnen, Redstone läuft und Dorfbewohner arbeiten, auch wenn niemand online ist. Leichtgewichtig, ohne Abhängigkeiten.' },
};

/** Reihe mit den eigenen Paper-Plugins; mit Paper-Server gibt es einen Knopf zum Plugins-Ordner */
export function PluginShowcase({ paperServerId }: { paperServerId?: string }) {
  const map = useProjects(PLUGIN_SLUGS);
  return (
    <section className="mt-8">
      <div className="mb-3 flex items-end justify-between gap-4">
        <div>
          <h3 className="font-display text-xl font-bold tracking-tight">Plugins von Emil_Deu</h3>
          <p className="mt-0.5 text-xs text-ink-200/70">Leichte Paper-Plugins ohne Abhängigkeiten. Datei von Modrinth laden und in den Plugins-Ordner legen.</p>
        </div>
        <div className="flex shrink-0 gap-2">
          {paperServerId && (
            <button className="btn-ghost !py-2 text-xs" onClick={() => void api.servers.openFolder(paperServerId, 'plugins')}>
              <Icon name="folder" size={14} /> Plugins-Ordner
            </button>
          )}
          <button className="btn-ghost !py-2 text-xs" onClick={() => open('https://modrinth.com/user/Emil_Deu')}>
            <Icon name="external" size={13} /> Alle auf Modrinth
          </button>
        </div>
      </div>

      <div className="stagger grid gap-3 min-[900px]:grid-cols-3">
        {PLUGIN_SLUGS.map((slug, i) => {
          const p = map[slug];
          const fb = PLUGIN_TEXT[slug];
          return (
            <button
              key={slug}
              onClick={() => open(`https://modrinth.com/mod/${slug}`)}
              className="card card-hover group flex flex-col gap-3 p-4 text-left"
              style={{ ['--i' as string]: i }}
            >
              <div className="flex items-center gap-3">
                {p ? <ModIcon url={p.icon_url} className="h-11 w-11 rounded-xl" /> : <div className="h-11 w-11 animate-pulse rounded-xl bg-ink-700" />}
                <div className="min-w-0 flex-1">
                  <div className="truncate text-sm font-bold">{p?.title ?? fb.title}</div>
                  <div className="mt-0.5 flex flex-wrap gap-1">
                    {(p?.loaders ?? ['paper']).filter((l) => LOADER_LABEL[l]).slice(0, 3).map((l) => (
                      <span key={l} className="badge bg-white/[0.06] text-ink-200/80">{LOADER_LABEL[l]}</span>
                    ))}
                  </div>
                </div>
                <Icon name="external" size={14} className="shrink-0 text-ink-200/40 transition-all duration-300 group-hover:translate-x-0.5 group-hover:-translate-y-0.5 group-hover:text-accent-300" />
              </div>
              <p className="line-clamp-3 text-xs leading-relaxed text-ink-200/75">{fb.text}</p>
              {p && <div className="mt-auto flex items-center gap-1 text-[11px] text-ink-200/60"><Icon name="download" size={11} /> {formatNumber(p.downloads)}</div>}
            </button>
          );
        })}
      </div>
    </section>
  );
}
