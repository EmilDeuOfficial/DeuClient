/**
 * Startseite: ein Raum mit Rasterwaenden, in der Mitte der eigene Spieler (3D, dreht sich langsam) mit Namensschild
 * und Start-Knopf direkt darunter. Rechts eine Spalte mit Karten zu den Funktionen.
 */
import { useEffect, useState } from 'react';
import { api } from '../api';
import { Icon, type IconName } from '../components/Icons';
import { Select } from '../components/Controls';
import { InstanceIcon } from '../components/InstanceIcon';
import { Player3D } from '../components/Player3D';
import { useApp, type Page } from '../store';
import { formatPlayTime } from './Modpacks';

const NEW_PACK = '__new__';

/**
 * Endloser Tunnel: Boden, Decke und beide Waende laufen auf einen winzigen Fluchtpunkt zu, es gibt keine Rueckwand.
 * Die Ringe fliegen ohne Ende vom Rand zum Fluchtpunkt: als flogst du rueckwaerts durch den Tunnel (echte Perspektive).
 */
function RoomGrid() {
  const OUT = { x0: -30, x1: 1030, y0: -30, y1: 730 }; // Rand der Buehne
  const cx = (OUT.x0 + OUT.x1) / 2, cy = (OUT.y0 + OUT.y1) / 2;
  const R = 0.02; // der Fluchtpunkt ist 2 % so gross wie der Rand der Buehne
  const IN = { x0: cx + (OUT.x0 - cx) * R, x1: cx + (OUT.x1 - cx) * R, y0: cy + (OUT.y0 - cy) * R, y1: cy + (OUT.y1 - cy) * R };
  const lerp = (a: number, b: number, t: number) => a + (b - a) * t;
  const lines: string[] = [];
  const N = 9;
  // Strahlen vom Fluchtpunkt nach aussen
  for (let i = 0; i <= N; i++) {
    const t = i / N;
    lines.push(`M${lerp(IN.x0, IN.x1, t)} ${IN.y0} L${lerp(OUT.x0, OUT.x1, t)} ${OUT.y0}`); // Decke
    lines.push(`M${lerp(IN.x0, IN.x1, t)} ${IN.y1} L${lerp(OUT.x0, OUT.x1, t)} ${OUT.y1}`); // Boden
  }
  for (let i = 1; i < 6; i++) {
    const t = i / 6;
    lines.push(`M${IN.x0} ${lerp(IN.y0, IN.y1, t)} L${OUT.x0} ${lerp(OUT.y0, OUT.y1, t)}`); // links
    lines.push(`M${IN.x1} ${lerp(IN.y0, IN.y1, t)} L${OUT.x1} ${lerp(OUT.y0, OUT.y1, t)}`); // rechts
  }
  // Ringe: jeder startet gross am Rand und schrumpft zum Fluchtpunkt, zeitlich versetzt, so dass immer neue nachkommen
  const RINGS = 14;
  const ringPath = `M${IN.x0} ${IN.y0} H${IN.x1} V${IN.y1} H${IN.x0} Z`;
  return (
    <svg className="stage-room" viewBox="0 0 1000 700" preserveAspectRatio="none" aria-hidden style={{ ['--vx' as string]: `${cx}px`, ['--vy' as string]: `${cy}px` }}>
      <path d={lines.join(' ')} className="stage-room-lines" />
      {Array.from({ length: RINGS }, (_, i) => {
        const t = i / RINGS;
        return (
          <path
            key={i}
            d={ringPath}
            className="stage-room-lines stage-room-rings stage-ring"
            style={{ animationDelay: `${-t * 32}s`, ['--k' as string]: String(1 / (1 - t * (1 - R))) }}
          />
        );
      })}
    </svg>
  );
}

function useWindowHeight() {
  const [h, setH] = useState(window.innerHeight);
  useEffect(() => {
    const on = () => setH(window.innerHeight);
    window.addEventListener('resize', on);
    return () => window.removeEventListener('resize', on);
  }, []);
  return h;
}

export function Home() {
  const { t, accounts, instances, selectedInstance, updateSettings, launch, launching, game, toast, openPack, setPage } = useApp();
  const [packMods, setPackMods] = useState<number | null>(null);
  const [look, setLook] = useState({ cape: '', wings: '' });
  useEffect(() => {
    if (selectedInstance) void api.instances.stats(selectedInstance.id).then((s) => setPackMods(s.mods));
  }, [selectedInstance]);
  // getragene Kosmetik (eigene Capes aus dem Shop werden hier nicht gezeigt)
  useEffect(() => {
    void api.capes.equipped().then((e) => setLook({ cape: e.cape.startsWith('custom:') ? '' : e.cape, wings: e.wings })).catch(() => undefined);
  }, []);
  const totalPlay = instances.reduce((sum, i) => sum + (i.playTimeMs ?? 0), 0);
  const active = accounts.accounts.find((a) => a.uuid === accounts.activeUuid);
  const busy = launching || game.running;

  const winH = useWindowHeight();
  const stageH = Math.max(560, winH - 156);
  const playerH = stageH - 150;
  const playerScale = (playerH / 400) * 1.55;

  const play = () => {
    if (!active) return toast(t('home.loginFirst'), 'error');
    if (!selectedInstance) return;
    void launch(selectedInstance.id);
  };

  return (
    <div className="mx-auto grid max-w-[1240px] gap-5 min-[1040px]:grid-cols-[minmax(0,1fr)_292px]">
      {/* ---------- Buehne ---------- */}
      <section className="stage relative overflow-hidden rounded-2xl border border-white/[0.08]" style={{ height: stageH }}>
        <div className="stage-glow pointer-events-none absolute inset-0" />
        <RoomGrid />
        <div className="stage-floor-glow pointer-events-none absolute inset-x-0 bottom-0 h-[46%]" />

        {/* Kennzahlen oben links */}
        <div className="absolute left-4 top-4 z-10 flex flex-wrap gap-2">
          <Chip icon="clock" value={formatPlayTime(totalPlay)} label={t('home.stats.playtime')} />
          <Chip icon="package" value={String(instances.length)} label={t('home.stats.packs')} onClick={() => openPack(null)} />
          <Chip icon="puzzle" value={packMods === null ? '-' : String(packMods)} label={t('home.stats.mods')} onClick={() => selectedInstance && openPack(selectedInstance.id)} />
        </div>

        {/* Spieler mit Namensschild */}
        <div className="absolute inset-x-0 top-6 flex justify-center" style={{ height: playerH }}>
          <div className="relative h-full w-full">
            {/* mit Fluegeln bleiben oben die Kennzahlen und unten das Namensschild frei */}
            <Player3D skinUrl={active?.skinUrl} cape={look.cape} wings={look.wings} height={playerH} scale={playerScale} bare shadow spin startAngle={0} reserve={{ top: 66, bottom: 30 }} />
          </div>
        </div>
        {/* Namensschild ueber dem Start-Knopf */}
        <div className="absolute left-1/2 z-10 -translate-x-1/2" style={{ bottom: 104 }}>
          <div className="flex items-center gap-2 rounded-full border border-white/10 bg-ink-950/70 px-4 py-1.5 backdrop-blur">
            <Icon name="bolt" size={14} className="text-accent-300" />
            <span className="font-display text-sm font-black tracking-wide text-white">{active?.name ?? t('home.welcomeGuest')}</span>
          </div>
        </div>

        {/* Start-Knopf mit Modpack-Auswahl */}
        <div className="absolute inset-x-0 bottom-6 z-10 flex justify-center px-6">
          <div className="flex w-full max-w-[420px] items-stretch overflow-hidden rounded-2xl border border-accent-400/30 bg-ink-950/70 backdrop-blur" style={{ boxShadow: '0 14px 36px -14px rgb(var(--c-accent-500) / 0.55)' }}>
            <button
              onClick={play}
              disabled={busy || !selectedInstance}
              className="group flex h-[62px] min-w-0 flex-1 items-center justify-center gap-3 bg-gradient-to-b from-accent-400 to-accent-500 px-4 text-ink-950 transition hover:brightness-110 active:brightness-95 disabled:cursor-not-allowed disabled:opacity-70"
            >
              <Icon name="play" size={20} />
              <span className="min-w-0 text-left leading-tight">
                <span className="block font-display text-lg font-black tracking-[0.26em]">{game.running ? t('home.playing') : launching ? t('home.launching') : t('home.play')}</span>
                <span className="block truncate text-[11px] font-semibold opacity-70">{selectedInstance?.name ?? '-'} · {selectedInstance?.mcVersion}</span>
              </span>
            </button>
            <Select
              value={selectedInstance?.id ?? ''}
              listMinWidth={300}
              className="h-[62px] w-14"
              onChange={(id) => {
                if (id === NEW_PACK) openPack(null);
                else void updateSettings({ selectedInstance: id });
              }}
              options={[
                ...instances.map((i) => ({ value: i.id, label: i.name, sub: `${i.mcVersion} · ${i.loader}`, icon: <InstanceIcon icon={i.icon} size={30} /> })),
                { value: NEW_PACK, label: t('inst.new'), icon: <Icon name="plus" size={16} className="mx-1.5 text-accent-300" /> },
              ]}
              renderTrigger={() => (
                <span className="flex h-full w-full items-center justify-center border-l border-white/10 text-accent-300 transition hover:bg-white/[0.06]">
                  <Icon name="chevronDown" size={18} strokeWidth={2.5} />
                </span>
              )}
            />
          </div>
        </div>
      </section>

      {/* ---------- Rechts: Neuigkeiten ---------- */}
      <aside className="flex flex-col gap-4" style={{ minHeight: 0 }}>
        <div className="eyebrow flex items-center gap-2 px-1">
          <Icon name="sparkle" size={12} className="text-accent-400" />
          {t('home.news')}
        </div>
        <FeatureCard icon="sparkle" title="DeuCore" text={t('home.feature1')} badge="⇧ R-Shift" onClick={() => setPage('shop' as Page)} />
        {/* HUD und Module gibt es nur im Spiel: die Karte erklaert sie nur und fuehrt nirgendwohin */}
        <FeatureCard icon="bolt" title="HUD & Module" text={t('home.feature2')} />
        <FeatureCard icon="puzzle" title="Mods & Packs" text={t('home.feature3')} onClick={selectedInstance ? () => openPack(selectedInstance.id) : undefined} />
      </aside>
    </div>
  );
}

function Chip({ icon, value, label, onClick }: { icon: IconName; value: string; label: string; onClick?: () => void }) {
  return (
    <button
      onClick={onClick}
      disabled={!onClick}
      className="flex items-center gap-2.5 rounded-xl border border-white/10 bg-ink-950/60 px-3 py-2 text-left backdrop-blur transition enabled:hover:border-accent-400/40 disabled:cursor-default"
    >
      <Icon name={icon} size={15} className="text-accent-300" />
      <span className="leading-tight">
        <span className="block font-display text-sm font-black">{value}</span>
        <span className="block text-[9px] font-semibold uppercase tracking-wider text-ink-200/55">{label}</span>
      </span>
    </button>
  );
}

function FeatureCard({ icon, title, text, badge, onClick }: { icon: IconName; title: string; text: string; badge?: string; onClick?: () => void }) {
  return (
    <button
      onClick={onClick}
      disabled={!onClick}
      className="card group flex w-full flex-col overflow-hidden text-left transition duration-200 enabled:hover:-translate-y-0.5 enabled:hover:border-accent-400/30 disabled:cursor-default"
    >
      <div className="feature-art relative flex h-[84px] items-center justify-center overflow-hidden">
        <Icon name={icon} size={38} className="relative text-accent-300/90 transition duration-300 group-enabled:group-hover:scale-110" />
        {badge && (
          <kbd className="absolute right-3 top-3 whitespace-nowrap rounded-md border border-white/15 bg-black/40 px-1.5 py-0.5 font-mono text-[10px] text-ink-100/90">{badge}</kbd>
        )}
      </div>
      <div className="p-4">
        <div className="flex items-center justify-between">
          <div className="font-display text-sm font-black tracking-wide">{title}</div>
          {onClick && <Icon name="chevronRight" size={14} className="text-ink-200/40 transition group-hover:translate-x-0.5 group-hover:text-accent-300" />}
        </div>
        <p className="mt-1 text-xs leading-relaxed text-ink-100/65">{text}</p>
      </div>
    </button>
  );
}
