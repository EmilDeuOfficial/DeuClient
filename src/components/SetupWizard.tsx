/**
 * Erst-Einrichtung: der Spieler waehlt, was ihm wichtig ist (Leistung, Ausgewogen, Optik), der Assistent stellt
 * daraufhin RAM, Java-Argumente und die DeuCore-Funktionen passend zu seinem PC ein.
 */
import { useEffect, useMemo, useState } from 'react';
import type { SystemInfo } from '../../shared/types';
import { api } from '../api';
import { useApp } from '../store';
import { Toggle } from './Common';
import { Icon, type IconName } from './Icons';

type Goal = 'performance' | 'balanced' | 'visuals';

const JVM = {
  default: '-XX:+UseG1GC -XX:+ParallelRefProcEnabled -XX:MaxGCPauseMillis=200',
  performance:
    '-XX:+UseG1GC -XX:+ParallelRefProcEnabled -XX:MaxGCPauseMillis=200 -XX:+UnlockExperimentalVMOptions -XX:+DisableExplicitGC -XX:+AlwaysPreTouch -XX:G1NewSizePercent=30 -XX:G1MaxNewSizePercent=40 -XX:G1HeapRegionSize=8M -XX:G1ReservePercent=20 -XX:G1HeapWastePercent=5 -XX:G1MixedGCCountTarget=4 -XX:InitiatingHeapOccupancyPercent=15 -XX:G1MixedGCLiveThresholdPercent=90 -XX:G1RSetUpdatingPauseTimePercent=5 -XX:SurvivorRatio=32 -XX:+PerfDisableSharedMem -XX:MaxTenuringThreshold=1',
  lowmem: '-XX:+UseSerialGC -XX:TieredStopAtLevel=1',
};

const GOALS: { id: Goal; icon: IconName; title: string; text: string }[] = [
  { id: 'performance', icon: 'bolt', title: 'Maximale FPS', text: 'Flüssig spielen, auch auf schwächeren PCs. Aufwendige Optik wird abgeschaltet.' },
  { id: 'balanced', icon: 'monitor', title: 'Ausgewogen', text: 'Gute Optik bei stabilen FPS. Die Voreinstellung für die meisten Spieler.' },
  { id: 'visuals', icon: 'sparkle', title: 'Beste Optik', text: 'Alles an, was das Spiel schöner macht. Braucht einen kräftigen PC.' },
];

interface FeatureRow {
  id: string;
  /** Schluessel in der deucore.json */
  keys: string[];
  title: string;
  text: string;
  on: Record<Goal, boolean>;
}

const FEATURES: FeatureRow[] = [
  { id: 'map', keys: ['minimap', 'worldMap', 'waypointMarkers'], title: 'Minimap, Weltkarte und Wegpunkte', text: 'Karte der Umgebung, die ganze erkundete Welt auf M und Wegpunkte im Bild.', on: { performance: true, balanced: true, visuals: true } },
  { id: 'dark', keys: ['darkMode'], title: 'Dunkles Inventar', text: 'Inventar, Kisten und Schnellleiste im dunklen DeuClient-Design.', on: { performance: true, balanced: true, visuals: true } },
  { id: 'comfort', keys: ['foodHud', 'shulkerPreview', 'chatHeads', 'durability'], title: 'Komfort', text: 'Food HUD, Shulker-Vorschau, Chat-Köpfe und Haltbarkeit im Tooltip.', on: { performance: true, balanced: true, visuals: true } },
  { id: 'blocks', keys: ['betterGrass', 'oreOutlines'], title: 'Schönere Blöcke', text: 'Besseres Gras und Erze mit farbigem Rand.', on: { performance: false, balanced: true, visuals: true } },
  { id: 'sky', keys: ['skyOn'], title: 'Eigener Himmel', text: 'Himmelsfarbe, Abendrot, Sterne und Himmel aus Resourcepacks.', on: { performance: false, balanced: true, visuals: true } },
  { id: 'skins', keys: ['skinLayers'], title: '3D-Skins', text: 'Die zweite Skin-Schicht bekommt Dicke. Kostet etwas Leistung bei vielen Spielern.', on: { performance: false, balanced: true, visuals: true } },
  { id: 'physics', keys: ['itemPhysics'], title: 'Item-Physik', text: 'Fallengelassene Items liegen flach am Boden.', on: { performance: false, balanced: false, visuals: true } },
];

const STEPS = ['Willkommen', 'Dein PC', 'Funktionen', 'Fertig'];

/** Empfohlener RAM in MB: die Haelfte des Systems, begrenzt je nach Ziel */
function recommendedRam(totalMb: number, goal: Goal): number {
  const cap = goal === 'visuals' ? 8192 : goal === 'balanced' ? 6144 : 4096;
  const half = Math.floor(totalMb / 2 / 512) * 512;
  return Math.max(2048, Math.min(cap, half));
}

function recommendedJvm(totalMb: number, goal: Goal): keyof typeof JVM {
  if (totalMb <= 6144) return 'lowmem';
  return goal === 'performance' ? 'performance' : 'default';
}

const JVM_NAMES: Record<keyof typeof JVM, string> = { default: 'Standard', performance: 'Leistung', lowmem: 'Wenig Speicher' };

export function SetupWizard() {
  const { settings, updateSettings, toast } = useApp();
  const [step, setStep] = useState(0);
  const [goal, setGoal] = useState<Goal>('balanced');
  const [sys, setSys] = useState<SystemInfo | null>(null);
  const [ramMb, setRamMb] = useState(4096);
  const [priority, setPriority] = useState(false);
  const [picked, setPicked] = useState<Record<string, boolean>>({});
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    void api.app.systemInfo().then(setSys);
  }, []);

  const totalMb = sys?.totalMemMb ?? 8192;
  const jvmKey = recommendedJvm(totalMb, goal);

  /** Bei einem anderen Ziel werden RAM und Funktionen neu vorgeschlagen */
  const choose = (g: Goal) => {
    setGoal(g);
    setRamMb(recommendedRam(totalMb, g));
    setPriority(g === 'performance');
    setPicked(Object.fromEntries(FEATURES.map((f) => [f.id, f.on[g]])));
  };
  useEffect(() => {
    choose(goal);
    // einmal, sobald die Hardware bekannt ist
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [sys]);

  const maxRam = Math.max(2048, Math.floor((totalMb * 0.75) / 256) * 256);
  const ramPct = ((ramMb - 1024) / Math.max(1, maxRam - 1024)) * 100;
  const chosen = useMemo(() => FEATURES.filter((f) => picked[f.id]), [picked]);

  const finish = async () => {
    setSaving(true);
    try {
      const features: Record<string, boolean> = {};
      for (const f of FEATURES) for (const k of f.keys) features[k] = !!picked[f.id];
      await api.setup.apply(features);
      await updateSettings({
        ramMb,
        jvmArgs: JVM[jvmKey],
        gamePriority: priority ? 'high' : 'normal',
        animations: goal !== 'performance',
        setupDone: true,
        setupFeatures: features,
      });
      toast('Einrichtung abgeschlossen. Du kannst alles später in den Einstellungen ändern.', 'success');
    } catch (e) {
      toast(String((e as Error).message ?? e), 'error');
      setSaving(false);
    }
  };

  const skip = () => void updateSettings({ setupDone: true });

  if (!settings) return null;
  return (
    <div className="fixed inset-0 top-10 z-[70] flex items-center justify-center bg-ink-950 p-6">
      <div className="animate-fade-up card flex max-h-full w-full max-w-3xl flex-col overflow-hidden border-accent-400/20 bg-ink-900">
        <div className="flex items-center justify-between border-b border-white/[0.07] px-6 py-4">
          <div>
            <div className="font-display text-lg font-bold text-accent-gradient">Willkommen beim DeuClient</div>
            <div className="mt-0.5 text-xs text-ink-200/60">Wir stellen das Spiel passend zu dir und deinem PC ein.</div>
          </div>
          <button className="text-xs font-semibold text-ink-200/60 hover:text-white" onClick={skip}>
            Überspringen
          </button>
        </div>

        <div className="flex items-center gap-2 px-6 pt-4">
          {STEPS.map((s, i) => (
            <div key={s} className="flex flex-1 items-center gap-2">
              <span className={`h-1.5 flex-1 rounded-full transition ${i <= step ? 'bg-accent-400' : 'bg-white/10'}`} />
              <span className={`text-[10px] font-bold uppercase tracking-[0.2em] ${i === step ? 'text-accent-400' : 'text-ink-200/40'}`}>{s}</span>
            </div>
          ))}
        </div>

        <div className="min-h-0 flex-1 overflow-y-auto px-6 py-5">
          {step === 0 && (
            <div className="space-y-3">
              <div className="text-sm font-semibold text-ink-100">Was ist dir am wichtigsten?</div>
              <div className="grid gap-3 sm:grid-cols-3">
                {GOALS.map((g) => (
                  <button
                    key={g.id}
                    onClick={() => choose(g.id)}
                    className={`rounded-xl border px-4 py-4 text-left transition ${goal === g.id ? 'border-accent-400/70 bg-accent-400/10' : 'border-white/10 hover:border-white/25'}`}
                  >
                    <Icon name={g.icon} size={22} className={goal === g.id ? 'text-accent-400' : 'text-ink-200/70'} />
                    <div className="mt-2 font-bold">{g.title}</div>
                    <div className="mt-1 text-xs leading-relaxed text-ink-200/60">{g.text}</div>
                  </button>
                ))}
              </div>
            </div>
          )}

          {step === 1 && (
            <div className="space-y-5">
              <div className="rounded-xl border border-white/10 bg-ink-950/40 px-4 py-3 text-sm">
                <div className="font-semibold text-ink-100">Dein PC</div>
                <div className="mt-1 text-xs text-ink-200/60">
                  {`${(totalMb / 1024).toFixed(0)} GB Arbeitsspeicher${sys ? `, ${sys.cpuCores} Prozessorkerne` : ''}`}
                </div>
              </div>
              <div>
                <div className="mb-1.5 flex items-center justify-between">
                  <label className="label !mb-0">Arbeitsspeicher für Minecraft</label>
                  <span className="text-sm font-bold text-accent-400">{(ramMb / 1024).toFixed(1)} GB</span>
                </div>
                <input
                  type="range"
                  className="deu-range w-full"
                  min={1024}
                  max={maxRam}
                  step={256}
                  value={ramMb}
                  style={{ ['--fill' as string]: `${ramPct}%` }}
                  onChange={(e) => setRamMb(+e.target.value)}
                />
                <div className="mt-1.5 text-[11px] text-ink-200/50">{`Empfohlen für dich: ${(recommendedRam(totalMb, goal) / 1024).toFixed(1)} GB. Mehr ist nicht immer besser.`}</div>
              </div>
              <div className="rounded-xl border border-white/10 bg-ink-950/40 px-4 py-3">
                <div className="text-sm font-semibold text-ink-100">{`Java-Einstellungen: ${JVM_NAMES[jvmKey]}`}</div>
                <div className="mt-1 text-xs text-ink-200/60">
                  {jvmKey === 'lowmem' && 'Dein PC hat wenig Speicher, deshalb nutzen wir ein sparsames Profil.'}
                  {jvmKey === 'performance' && 'Ein Profil, das Ruckler durch Speicherbereinigung klein hält.'}
                  {jvmKey === 'default' && 'Das bewährte Standardprofil.'}
                </div>
              </div>
              <label className="flex items-center justify-between gap-3 rounded-xl border border-white/10 bg-ink-950/40 px-4 py-3">
                <div>
                  <div className="text-sm font-semibold text-ink-100">Spiel mit hoher Priorität starten</div>
                  <div className="text-xs text-ink-200/60">Windows gibt Minecraft mehr Rechenzeit. Hilft bei Hintergrundprogrammen.</div>
                </div>
                <Toggle checked={priority} onChange={setPriority} />
              </label>
            </div>
          )}

          {step === 2 && (
            <div className="space-y-2">
              <div className="mb-1 text-sm font-semibold text-ink-100">Welche Funktionen willst du?</div>
              {FEATURES.map((f) => (
                <label key={f.id} className="flex items-center justify-between gap-3 rounded-xl border border-white/10 bg-ink-950/40 px-4 py-2.5">
                  <div className="min-w-0">
                    <div className="text-sm font-semibold text-ink-100">{f.title}</div>
                    <div className="text-xs text-ink-200/60">{f.text}</div>
                  </div>
                  <Toggle checked={!!picked[f.id]} onChange={(v) => setPicked((p) => ({ ...p, [f.id]: v }))} />
                </label>
              ))}
            </div>
          )}

          {step === 3 && (
            <div className="space-y-3">
              <div className="text-sm font-semibold text-ink-100">Das stellen wir für dich ein:</div>
              <ul className="space-y-1.5 text-sm text-ink-100/90">
                <li>{`Ziel: ${GOALS.find((g) => g.id === goal)?.title}`}</li>
                <li>{`Arbeitsspeicher: ${(ramMb / 1024).toFixed(1)} GB`}</li>
                <li>{`Java-Einstellungen: ${JVM_NAMES[jvmKey]}`}</li>
                <li>{`Hohe Priorität: ${priority ? 'ja' : 'nein'}`}</li>
                <li>{`Funktionen an: ${chosen.length ? chosen.map((f) => f.title).join(' · ') : 'keine'}`}</li>
              </ul>
              <div className="text-xs text-ink-200/60">Alles lässt sich später in den Einstellungen und im Mod-Menü im Spiel (Rechts-Shift) ändern.</div>
            </div>
          )}
        </div>

        <div className="flex items-center justify-between border-t border-white/[0.07] px-6 py-4">
          <button className="btn-ghost" disabled={step === 0 || saving} onClick={() => setStep(step - 1)}>
            Zurück
          </button>
          {step < STEPS.length - 1 ? (
            <button className="btn-accent" onClick={() => setStep(step + 1)}>
              Weiter
            </button>
          ) : (
            <button className="btn-accent" disabled={saving} onClick={finish}>
              Los geht's
            </button>
          )}
        </div>
      </div>
    </div>
  );
}
