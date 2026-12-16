/**
 * Splash-/Ladebildschirm beim Start des Launchers:
 * animiertes DeuClient-Logo, Fortschrittsbalken und Statustexte. Führt dabei die echten
 * Initialisierungsschritte aus (Update laden, Online-Prüfung, Accounts auffrischen, Standard-Instanz anlegen).
 */
import { useEffect, useRef, useState } from 'react';
import emblemUrl from '../assets/emblem.png';
import { tintedUrl } from '../tint';
import { Emblem } from './Emblem';
import { api } from '../api';
import { translate, type TKey } from '../i18n';
import { APP_VERSION, shortVersion } from '../version';
import type { Language, UpdateStatus } from '../../shared/types';

const wait = (ms: number) => new Promise((r) => setTimeout(r, ms));

/** so lange darf die Suche nach einem Update den Start aufhalten */
const CHECK_MS = 8000;
/** ohne Fortschritt beim Laden geht es nach dieser Zeit ohne Update weiter */
const STALL_MS = 30_000;

/** Kachel fuers Muster: das Logo in der Mitte mit Luft ringsum, damit die versetzten Reihen sich nicht ueberlappen */
async function patternTile(url: string): Promise<string> {
  const img = await new Promise<HTMLImageElement>((resolve, reject) => {
    const el = new Image();
    el.onload = () => resolve(el);
    el.onerror = reject;
    el.src = url;
  });
  const canvas = document.createElement('canvas');
  canvas.width = canvas.height = 256;
  canvas.getContext('2d')?.drawImage(img, 72, 72, 112, 112);
  return canvas.toDataURL('image/png');
}

export function Splash({ onDone, onLeaving }: { onDone: () => void; onLeaving?: () => void }) {
  const leavingRef = useRef(onLeaving);
  leavingRef.current = onLeaving;
  const [lang, setLang] = useState<Language>('de');
  const [status, setStatus] = useState<TKey>('splash.start');
  const [progress, setProgress] = useState(0.04);
  const [offline, setOffline] = useState(false);
  const [leaving, setLeaving] = useState(false);
  /** gesetzt, solange ein Update geladen oder installiert wird */
  const [update, setUpdate] = useState<UpdateStatus | null>(null);
  /** "Im Hintergrund laden" gedrückt */
  const skipped = useRef(false);
  /** Kachel des Hintergrundmusters in der Themefarbe */
  const [tile, setTile] = useState(emblemUrl);
  useEffect(() => {
    const paint = () => void tintedUrl(emblemUrl).then(patternTile).then(setTile).catch(() => undefined);
    paint();
    window.addEventListener('deu-theme', paint);
    return () => window.removeEventListener('deu-theme', paint);
  }, []);

  useEffect(() => {
    let cancelled = false;

    /** Wartet auf die Update-Suche des Starts; lädt ein Update, installiert es und startet neu */
    const runUpdate = async () => {
      const checkUntil = Date.now() + CHECK_MS;
      let percent = -1;
      let movedAt = Date.now();
      while (!cancelled && !skipped.current) {
        const next = await api.update.status();
        if (next.state === 'checking') {
          if (Date.now() > checkUntil) break;
        } else if (next.state === 'downloading') {
          if (next.percent !== percent) {
            percent = next.percent ?? 0;
            movedAt = Date.now();
          } else if (Date.now() - movedAt > STALL_MS) break;
          setUpdate(next);
        } else if (next.state === 'ready') {
          setUpdate(next);
          await wait(900); // lesbar lassen, bevor das Fenster verschwindet
          if (!cancelled && (await api.update.installAtStartup())) await new Promise<never>(() => undefined);
          break;
        } else break; // aktuell, nicht erreichbar oder Entwicklungsversion
        await wait(200);
      }
      if (!cancelled) setUpdate(null);
    };

    (async () => {
      const step = async (key: TKey, pct: number, work: () => Promise<unknown>, minMs = 450) => {
        if (cancelled) return;
        setStatus(key);
        await Promise.all([work().catch(() => undefined), wait(minMs)]);
        if (!cancelled) setProgress(pct);
      };
      await step('splash.start', 0.18, async () => setLang((await api.settings.get()).language));
      await step('splash.updates', 0.45, async () => {
        setOffline(!(await api.app.checkOnline()));
        await runUpdate();
      }, 650);
      await step('splash.profiles', 0.72, () => api.accounts.refresh());
      await step('splash.instances', 0.94, () => api.instances.ensureDefault());
      setStatus('splash.ready');
      setProgress(1);
      await wait(450);
      setLeaving(true);
      leavingRef.current?.();
      await wait(650);
      if (!cancelled) onDone();
    })();
    return () => {
      cancelled = true;
    };
  }, [onDone]);

  const installing = update?.state === 'ready';
  const shown = update ? (installing ? 1 : (update.percent ?? 0) / 100) : progress;
  const label = update
    ? `${translate(lang, installing ? 'splash.installing' : 'splash.downloading')} v${shortVersion(update.version ?? '')}`
    : translate(lang, status);

  // Fortschrittsring um das Zeichen
  const R = 58;
  const C = 2 * Math.PI * R;

  return (
    <div className={`drag fixed inset-0 z-[100] flex flex-col items-center justify-center overflow-hidden bg-ink-950 ${leaving ? 'splash-out' : ''}`}>
      {/* Hintergrund: viele kleine Logos im versetzten Muster, dunkel, wandern langsam schräg; zur Mitte hin blenden sie aus */}
      <div
        className="splash-pattern pointer-events-none absolute inset-0 overflow-hidden"
        style={{ maskImage: 'radial-gradient(ellipse 62% 58% at 50% 46%, transparent 0%, rgba(0,0,0,0.5) 55%, #000 100%)', WebkitMaskImage: 'radial-gradient(ellipse 62% 58% at 50% 46%, transparent 0%, rgba(0,0,0,0.5) 55%, #000 100%)' }}
      >
        <div className="absolute -inset-[30%] rotate-[-14deg]">
          <div
            className="splash-pattern-drift absolute inset-0"
            style={{ backgroundImage: `url(${tile}), url(${tile})`, backgroundSize: '112px 112px, 112px 112px', backgroundPosition: '0 0, 56px 56px', opacity: 0.085 }}
          />
        </div>
      </div>

      {/* Zeichen + Name: die einzige Ebene im Fluss, damit sie genau in der Fenstermitte steht; Lichtschein sitzt mittig darauf */}
      <div className="relative flex flex-col items-center">
        <div className="pointer-events-none absolute left-1/2 top-1/2 h-[560px] w-[560px] max-h-[90vh] max-w-[90vw] -translate-x-1/2 -translate-y-1/2">
          <div
            className="h-full w-full"
            style={{ background: 'radial-gradient(closest-side, rgb(var(--c-accent-400) / 0.16), transparent)', animation: 'glowIn 1.6s var(--ease-out) both' }}
          />
        </div>
        <div className="relative h-[132px] w-[132px]">
          <svg viewBox="0 0 132 132" className="absolute inset-0 -rotate-90" style={{ animation: 'popIn 0.8s var(--ease-spring) both' }}>
            <circle cx="66" cy="66" r={R} fill="none" stroke="rgba(255,255,255,0.07)" strokeWidth="3" />
            <circle
              cx="66" cy="66" r={R} fill="none" stroke="rgb(var(--c-accent-400))" strokeWidth="3" strokeLinecap="round"
              strokeDasharray={C} strokeDashoffset={C * (1 - Math.max(0.02, shown))}
              style={{ transition: 'stroke-dashoffset 0.6s var(--ease-out)' }}
            />
          </svg>
          <Emblem
            size={76}
            className="splash-emblem absolute inset-0 m-auto"
            style={{ animation: 'popIn 0.9s var(--ease-spring) 0.15s both' }}
          />
        </div>

        <h1 className="relative mt-9 flex font-display text-[34px] font-bold tracking-tight text-white" aria-label="DeuClient">
          {'DeuClient'.split('').map((ch, i) => (
            <span key={i} className="blur-in inline-block" style={{ ['--i' as string]: i, ['--base' as string]: '450ms' }}>
              {ch}
            </span>
          ))}
        </h1>

        {/* Status unter dem Namen, außerhalb des Flusses */}
        <div className="absolute left-1/2 top-full flex -translate-x-1/2 flex-col items-center pt-5">
          <div className="relative flex h-5 items-center gap-3 whitespace-nowrap text-xs" style={{ animation: 'riseIn 0.7s var(--ease-out) 1s both' }}>
            <span key={update?.state ?? status} className="animate-fade-up text-ink-200/85">{label}</span>
            <span className="font-mono tabular-nums text-ink-200/60">{Math.round(shown * 100)}%</span>
          </div>
          {offline && <div className="relative mt-2 text-[11px] text-amber-300/80">{translate(lang, 'splash.offline')}</div>}
          <div className="relative mt-3 flex h-5 justify-center whitespace-nowrap text-[11px]">
            {installing && <span className="text-ink-100/70">{translate(lang, 'splash.restart')}</span>}
            {update?.state === 'downloading' && (
              <button className="no-drag text-ink-100/70 transition-colors hover:text-ink-100" onClick={() => (skipped.current = true)}>
                {translate(lang, 'splash.background')}
              </button>
            )}
          </div>
        </div>
      </div>

      <div className="absolute bottom-7 text-[11px] text-ink-200/45" style={{ animation: 'riseIn 0.8s var(--ease-out) 1.2s both' }}>v{APP_VERSION}</div>
    </div>
  );
}
