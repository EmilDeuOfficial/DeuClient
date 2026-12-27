/**
 * Splash-/Ladebildschirm beim Start des Launchers:
 * das Zeichen setzt sich aus zwei Teilen zusammen, dahinter die Huetten-Szene weich und dunkel, darunter
 * Name, Fortschritt und Status. Am Ende fliegt das Zeichen in die Titelleiste. Führt dabei die echten
 * Initialisierungsschritte aus (Update laden, Online-Prüfung, Accounts auffrischen, Standard-Instanz anlegen).
 */
import { useEffect, useRef, useState } from 'react';
import deepUrl from '../assets/stage-deep.jpg';
import { Layer } from './Scene';
import { recolor, themeShift } from '../tint';
import { api } from '../api';
import { translate, type TKey } from '../i18n';
import { APP_VERSION, shortVersion } from '../version';
import type { Language, UpdateStatus } from '../../shared/types';

const wait = (ms: number) => new Promise((r) => setTimeout(r, ms));

/** so lange darf die Suche nach einem Update den Start aufhalten */
const CHECK_MS = 8000;
/** ohne Fortschritt beim Laden geht es nach dieser Zeit ohne Update weiter */
const STALL_MS = 30_000;

/** Farbe des Zeichens in der Themefarbe, gleich gerechnet wie beim Bild des Zeichens (Emblem) */
function brandColor() {
  const data = new ImageData(new Uint8ClampedArray([39, 216, 106, 255]), 1, 1);
  const { hue, sat } = themeShift();
  if (Math.abs(hue) >= 0.5 || sat < 0.99) recolor(data, hue, sat);
  const [r, g, b] = data.data;
  return `rgb(${r}, ${g}, ${b})`;
}

/** Kantenlaenge des grossen Zeichens und des Zeichens in der Titelleiste */
const BIG = 128;
const SMALL = 30;

/** so lange bleibt das Intro mindestens stehen, damit es zu Ende laufen kann */
const SHOW_MS = 2700;

let art: Promise<void> | null = null;
/** Bilder und Schrift fertig: erst dann laeuft das Intro los, sonst ruckelt der Anfang beim Dekodieren */
function artReady(): Promise<void> {
  const load = (src: string) => {
    const img = new Image();
    img.src = src;
    return img.decode();
  };
  // zwei Bilder Luft, damit die Flaechen gemalt sind (setTimeout: laeuft auch bei minimiertem Fenster)
  art ??= Promise.race([Promise.all([load(deepUrl), document.fonts.ready]), wait(900)])
    .catch(() => undefined)
    .then(async () => {
      await wait(60);
    });
  return art;
}

/** die Prozentzahl zaehlt mit, statt zu springen */
function useGliding(target: number) {
  const [value, setValue] = useState(target);
  const current = useRef(target);
  useEffect(() => {
    let raf = 0;
    const step = () => {
      current.current += (target - current.current) * 0.09;
      if (Math.abs(target - current.current) < 0.003) current.current = target;
      else raf = requestAnimationFrame(step);
      setValue(current.current);
    };
    raf = requestAnimationFrame(step);
    return () => cancelAnimationFrame(raf);
  }, [target]);
  return value;
}

const BLOCK = 'M72 72h112v112H72z';
const BODY = 'M208 72h40c112 0 192 76 192 184s-80 184-192 184H72V208h112v128h64c50 0 80-34 80-80s-30-80-80-80h-40z';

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
  const [color, setColor] = useState(brandColor);
  useEffect(() => {
    const paint = () => setColor(brandColor());
    paint();
    window.addEventListener('deu-theme', paint);
    return () => window.removeEventListener('deu-theme', paint);
  }, []);

  const [go, setGo] = useState(false);
  useEffect(() => {
    let alive = true;
    void artReady().then(() => alive && setGo(true));
    return () => {
      alive = false;
    };
  }, []);

  /** Ziel des Fluges: die Stelle des kleinen Zeichens in der Titelleiste */
  const mark = useRef<HTMLDivElement>(null);
  const [flight, setFlight] = useState('');
  useEffect(() => {
    if (!leaving) return;
    const from = mark.current?.getBoundingClientRect();
    const to = document.getElementById('brand-emblem')?.getBoundingClientRect();
    if (!from || !to) return;
    const dx = to.left + to.width / 2 - (from.left + from.width / 2);
    const dy = to.top + to.height / 2 - (from.top + from.height / 2);
    setFlight(`translate(${dx}px, ${dy}px) scale(${SMALL / BIG})`);
  }, [leaving]);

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
      await artReady();
      const shownAt = Date.now();
      await step('splash.start', 0.18, async () => setLang((await api.settings.get()).language));
      await step('splash.updates', 0.45, async () => {
        setOffline(!(await api.app.checkOnline()));
        await runUpdate();
      }, 650);
      await step('splash.profiles', 0.72, () => api.accounts.refresh());
      await step('splash.instances', 0.94, () => api.instances.ensureDefault());
      if (cancelled) return; // abgebrochener Lauf (Entwicklungsmodus startet doppelt) beendet das Intro nicht
      setStatus('splash.ready');
      setProgress(1);
      await wait(Math.max(500, SHOW_MS - (Date.now() - shownAt)));
      setLeaving(true);
      leavingRef.current?.();
      await wait(980);
      if (!cancelled) onDone();
    })();
    return () => {
      cancelled = true;
    };
  }, [onDone]);

  const installing = update?.state === 'ready';
  const shown = update ? (installing ? 1 : (update.percent ?? 0) / 100) : progress;
  const glide = useGliding(shown);
  const label = update
    ? `${translate(lang, installing ? 'splash.installing' : 'splash.downloading')} v${shortVersion(update.version ?? '')}`
    : translate(lang, status);

  return (
    <div data-tauri-drag-region className={`intro fixed inset-0 z-[100] overflow-hidden ${go ? 'intro-go' : ''} ${leaving ? 'intro-out' : ''}`}>
      {/* sehr weich und dunkel, damit Zeichen und Balken allein im Vordergrund stehen; langsame Fahrt hinein */}
      <div className="intro-bg pointer-events-none absolute inset-0 bg-ink-950">
        <div className="intro-zoom absolute inset-0">
          <div className="intro-far absolute inset-0"><Layer image={deepUrl} /></div>
        </div>
        <div className="absolute inset-0 bg-[radial-gradient(ellipse_at_50%_48%,rgba(0,0,0,0.8)_0%,rgba(0,0,0,0.7)_45%,rgba(0,0,0,0.62)_100%)]" />
      </div>

      <div className="pointer-events-none absolute inset-0 flex flex-col items-center justify-center">
        <div ref={mark} className="intro-fly relative" style={{ width: BIG, height: BIG, transform: flight || undefined }}>
          <div className="intro-punch relative">
            <svg viewBox="32 32 448 448" width={BIG} height={BIG} fill={color} className="overflow-visible" role="img" aria-label="DeuClient">
              <defs>
                <clipPath id="intro-mark">
                  <path d={BLOCK} />
                  <path d={BODY} />
                </clipPath>
                <linearGradient id="intro-light">
                  <stop offset="0" stopColor="#fff" stopOpacity="0" />
                  <stop offset="0.5" stopColor="#fff" stopOpacity="0.75" />
                  <stop offset="1" stopColor="#fff" stopOpacity="0" />
                </linearGradient>
              </defs>
              {/* Nachzieh-Spur: dieselben Teile, etwas spaeter und blasser */}
              {[0.09, 0.045].map((late, i) => (
                <g key={late} opacity={i === 0 ? 0.16 : 0.32}>
                  <path className="intro-piece intro-block" style={{ animationDelay: `${0.2 + late}s` }} d={BLOCK} />
                  <path className="intro-piece intro-body" style={{ animationDelay: `${0.2 + late}s` }} d={BODY} />
                </g>
              ))}
              <path className="intro-piece intro-block" d={BLOCK} />
              <path className="intro-piece intro-body" d={BODY} />
              <g clipPath="url(#intro-mark)">
                <rect className="intro-shine" x="0" y="0" width="170" height="512" fill="url(#intro-light)" />
              </g>
            </svg>
          </div>
        </div>

        <div className="intro-fade mt-8 flex flex-col items-center">
          <h1 className="flex overflow-hidden font-display text-[44px] font-bold leading-[1.2] tracking-tight text-white" aria-label="DeuClient">
            {'DeuClient'.split('').map((ch, i) => (
              <span key={i} className="intro-letter inline-block" style={{ ['--i' as string]: i }}>
                {ch}
              </span>
            ))}
          </h1>

          <div className="intro-status intro-text mt-7 flex w-[320px] flex-col items-center">
            <div className="intro-bar relative h-1.5 w-full overflow-hidden rounded-full bg-white/[0.09]">
              {/* verschoben statt gestaucht, damit das runde Ende rund bleibt */}
              <div
                className="intro-fill absolute inset-0 overflow-hidden rounded-full"
                style={{ background: color, transform: `translateX(${(Math.max(0.03, glide) - 1) * 100}%)` }}
              />
            </div>
            <div className="mt-3.5 flex h-5 w-full items-center justify-between gap-3 text-[13px]">
              <span key={update?.state ?? status} className="animate-fade-up truncate text-ink-100/85">{label}</span>
              <span className="tabular-nums text-ink-100">{Math.round(glide * 100)}%</span>
            </div>
            {offline && <div className="mt-2 text-[11px] text-amber-300/80">{translate(lang, 'splash.offline')}</div>}
            {installing && <div className="mt-2 text-[11px] text-ink-100/70">{translate(lang, 'splash.restart')}</div>}
            {update?.state === 'downloading' && (
              <button className="pointer-events-auto mt-3 rounded-lg border border-white/10 bg-white/5 px-3 py-1.5 text-[11px] text-ink-100/80 transition-colors hover:bg-white/10 hover:text-white" onClick={() => (skipped.current = true)}>
                {translate(lang, 'splash.background')}
              </button>
            )}
          </div>
        </div>
      </div>

      <div className="intro-fade pointer-events-none absolute inset-x-0 bottom-7 text-center text-[11px] text-ink-200/50">v{APP_VERSION}</div>
    </div>
  );
}
