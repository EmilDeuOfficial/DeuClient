/**
 * Eigene Projekte des Entwicklers (Emil_Deu), live von Modrinth geladen:
 * Spotify Control als große Karte (Empfohlen) und die Paper-Plugins als Kartenreihe (Server).
 */
import { useEffect, useState } from 'react';
import type { ModrinthProject } from '../../shared/types';
import { api } from '../api';
import { formatNumber, ModIcon } from './Common';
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

/** Kleine animierte Tonleiste: wirkt wie ein laufender Equalizer */
function Equalizer({ bars = 9 }: { bars?: number }) {
  return (
    <div className="flex h-24 items-end gap-1.5" aria-hidden>
      {Array.from({ length: bars }, (_, i) => (
        <span
          key={i}
          className="eq-bar w-2 rounded-full bg-gradient-to-t from-accent-600 to-accent-300"
          style={{ ['--i' as string]: i, height: `${46 + ((i * 37) % 54)}%` }}
        />
      ))}
    </div>
  );
}

/** Eigene Texte: die Oberflaeche uebersetzt sie je nach Sprache, die Modrinth-Beschreibung ist immer Englisch */
const SPOTIFY_TEXT =
  'Spotify-Overlay für Minecraft: Bibliothek durchsuchen und verwalten, Wiedergabe steuern und Hörpartys veranstalten, bei denen der ganze Server dieselbe Musik über Simple Voice Chat hört.';

/** Große Werbekarte für Spotify Control */
export function SpotifyPromo() {
  const map = useProjects(['spotifycontrol']);
  const p = map['spotifycontrol'];
  const url = 'https://modrinth.com/mod/spotifycontrol';
  return (
    <section className="rise sheen relative overflow-hidden rounded-2xl border border-white/[0.06] bg-ink-850" style={{ ['--i' as string]: 0 }}>
      {/* weiche, langsam wandernde Lichtflecken */}
      <div className="drift-a pointer-events-none absolute -right-16 -top-24 h-72 w-72 rounded-full" style={{ background: 'radial-gradient(closest-side, rgb(var(--c-accent-400) / 0.22), transparent)' }} />
      <div className="drift-b pointer-events-none absolute -bottom-28 left-1/3 h-64 w-64 rounded-full" style={{ background: 'radial-gradient(closest-side, rgb(var(--c-accent-400) / 0.10), transparent)' }} />

      <div className="relative flex flex-wrap items-center gap-8 p-7 min-[860px]:flex-nowrap">
        <div className="flex min-w-0 flex-1 flex-col gap-4">
          <div className="flex items-center gap-3">
            {p?.icon_url ? (
              <ModIcon url={p.icon_url} className="float-y h-14 w-14 rounded-2xl" />
            ) : (
              <span className="float-y flex h-14 w-14 items-center justify-center rounded-2xl bg-accent-400/[0.18] text-accent-400"><Icon name="music" size={26} /></span>
            )}
            <div className="min-w-0">
              <div className="flex items-center gap-2">
                <h3 className="font-display text-2xl font-bold tracking-tight text-white">Spotify Control</h3>
                <span className="badge bg-accent-400/[0.16] text-accent-300">Von Emil_Deu</span>
              </div>
              <div className="mt-0.5 text-xs text-ink-200/70">Fabric-Mod · Spotify direkt im Spiel</div>
            </div>
          </div>

          <p className="max-w-xl text-sm leading-relaxed text-ink-200/80">{SPOTIFY_TEXT}</p>

          <div className="flex flex-wrap gap-2">
            {['Bibliothek durchsuchen', 'Wiedergabe steuern', 'Hörpartys mit Simple Voice Chat'].map((f) => (
              <span key={f} className="inline-flex items-center gap-1.5 rounded-full bg-white/[0.05] px-3 py-1 text-xs text-ink-100/90">
                <Icon name="check" size={11} className="text-accent-400" /> {f}
              </span>
            ))}
          </div>

          <div className="mt-1 flex flex-wrap items-center gap-3">
            <button className="btn-accent btn-shine" onClick={() => open(url)}>
              <Icon name="external" size={15} /> Auf Modrinth ansehen
            </button>
            {p && (
              <span className="flex items-center gap-4 text-xs text-ink-200/70">
                <span className="flex items-center gap-1"><Icon name="download" size={12} /> {formatNumber(p.downloads)}</span>
                <span className="flex items-center gap-1"><Icon name="heart" size={12} /> {formatNumber(p.followers)}</span>
              </span>
            )}
          </div>
        </div>

        <div className="hidden shrink-0 items-center justify-center rounded-2xl bg-ink-900/70 px-10 py-8 min-[860px]:flex">
          <Equalizer />
        </div>
      </div>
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
