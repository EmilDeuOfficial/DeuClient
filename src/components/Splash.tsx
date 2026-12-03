/**
 * Splash-/Ladebildschirm beim Start des Launchers:
 * animiertes DeuClient-Logo, Fortschrittsbalken und Statustexte. Führt dabei die echten
 * Initialisierungsschritte aus (Update laden, Online-Prüfung, Accounts auffrischen, Standard-Instanz anlegen).
 */
import { useEffect, useRef, useState } from 'react';
import wordmark from '../assets/mc-deuclient.png';
import { api } from '../api';
import { translate, type TKey } from '../i18n';
import { shortVersion } from '../version';
import type { Language, UpdateStatus } from '../../shared/types';

const wait = (ms: number) => new Promise((r) => setTimeout(r, ms));

/** so lange darf die Suche nach einem Update den Start aufhalten */
const CHECK_MS = 8000;
/** ohne Fortschritt beim Laden geht es nach dieser Zeit ohne Update weiter */
const STALL_MS = 30_000;

export function Splash({ onDone }: { onDone: () => void }) {
  const [lang, setLang] = useState<Language>('de');
  const [status, setStatus] = useState<TKey>('splash.start');
  const [progress, setProgress] = useState(0.04);
  const [offline, setOffline] = useState(false);
  const [leaving, setLeaving] = useState(false);
  /** gesetzt, solange ein Update geladen oder installiert wird */
  const [update, setUpdate] = useState<UpdateStatus | null>(null);
  /** "Im Hintergrund laden" gedrückt */
  const skipped = useRef(false);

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
      await wait(550);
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

  return (
    <div
      className={`drag fixed inset-0 z-[100] flex flex-col items-center justify-center bg-ink-950 transition-opacity duration-300 ${
        leaving ? 'pointer-events-none opacity-0' : 'opacity-100'
      }`}
    >
      {/* DeuClient in der Minecraft-Schrift (Pixel-Text, 51x8, 8-fach vergroessert) mit Schlagschatten wie im Spiel */}
      <div className="relative h-16 w-[408px]" role="img" aria-label="DeuClient">
        <div className="mc-text absolute left-2 top-2 bg-accent-700/70" style={{ maskImage: `url(${wordmark})`, WebkitMaskImage: `url(${wordmark})` }} />
        <div className="mc-text absolute inset-0 bg-gradient-to-b from-white to-accent-300" style={{ maskImage: `url(${wordmark})`, WebkitMaskImage: `url(${wordmark})` }} />
      </div>

      {/* Fortschritt */}
      <div className="relative mt-12 w-[380px]">
        <div className="h-1.5 overflow-hidden rounded-full bg-white/[0.08]">
          <div
            className="h-full rounded-full bg-accent-500 transition-[width] duration-300"
            style={{ width: `${shown * 100}%` }}
          />
        </div>
        <div className="mt-3 flex items-center justify-between text-xs">
          <span key={update?.state ?? status} className="animate-fade-up font-semibold text-ink-100/80">
            {label}
          </span>
          <span className="font-mono text-accent-300/80">{Math.round(shown * 100)}%</span>
        </div>
        {offline && <div className="mt-2 text-center text-[11px] text-amber-300/80">{translate(lang, 'splash.offline')}</div>}
        {/* fester Platz, damit nichts springt, wenn der Knopf erscheint */}
        <div className="mt-4 flex h-5 justify-center text-[11px]">
          {installing && <span className="text-ink-100/50">{translate(lang, 'splash.restart')}</span>}
          {update?.state === 'downloading' && (
            <button className="no-drag text-ink-100/50 transition-colors hover:text-accent-300" onClick={() => (skipped.current = true)}>
              {translate(lang, 'splash.background')}
            </button>
          )}
        </div>
      </div>
    </div>
  );
}
