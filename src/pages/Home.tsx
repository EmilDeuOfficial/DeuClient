/**
 * Startseite im Bento-Aufbau: oben eine große Karte mit Modpack, Kennzahlen und Start-Knopf neben dem eigenen
 * Spieler (3D, dreht sich langsam), darunter drei Funktionskarten und die Verweise des Entwicklers.
 */
import { useEffect, useState } from 'react';
import { api } from '../api';
import { confirmDialog } from '../components/Confirm';
import { Icon, type IconName } from '../components/Icons';
import { Select } from '../components/Controls';
import { InstanceIcon } from '../components/InstanceIcon';
import { Player3D } from '../components/Player3D';
import { useApp, type Page } from '../store';
import { formatPlayTime } from './Modpacks';

const NEW_PACK = '__new__';

/** Zahl, die beim Erscheinen von 0 hochzaehlt (nur ganze Zahlen) */
function CountUp({ value, ms = 900 }: { value: number; ms?: number }) {
  const [shown, setShown] = useState(0);
  useEffect(() => {
    const from = 0;
    const start = performance.now();
    let raf = 0;
    const tick = (now: number) => {
      const t = Math.min(1, (now - start) / ms);
      setShown(Math.round(from + (value - from) * (1 - Math.pow(1 - t, 4))));
      if (t < 1) raf = requestAnimationFrame(tick);
    };
    raf = requestAnimationFrame(tick);
    return () => cancelAnimationFrame(raf);
  }, [value, ms]);
  return <>{shown}</>;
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
  const heroH = Math.min(410, Math.max(340, winH - 380));
  const playerH = heroH - 56;
  const playerScale = (playerH / 400) * 1.55;

  /** laufendes Minecraft beenden (nach Rueckfrage, nicht gespeicherter Fortschritt geht verloren) */
  const stopGame = async () => {
    if (await confirmDialog(t('home.stopConfirm'), { danger: true })) await api.game.kill();
  };

  const play = () => {
    if (!active) return toast(t('home.loginFirst'), 'error');
    if (!selectedInstance) return;
    void launch(selectedInstance.id);
  };

  const hour = new Date().getHours();
  const greeting = t(hour < 5 ? 'home.greet.night' : hour < 11 ? 'home.greet.morning' : hour < 18 ? 'home.greet.day' : 'home.greet.evening');
  const recent = [...instances].sort((a, b) => (b.lastPlayed ?? 0) - (a.lastPlayed ?? 0)).slice(0, 6);

  const loader = selectedInstance ? (selectedInstance.loader === 'fabric' ? 'Fabric' : 'Vanilla') : '';

  return (
    <div className="mx-auto flex max-w-[1180px] flex-col gap-4">
      {/* ---------- Hauptkarte: Modpack, Kennzahlen, Start - daneben der Spieler ---------- */}
      <section className="relative overflow-hidden rounded-2xl border border-white/[0.06] bg-ink-850" style={{ height: heroH }}>
        {/* weiche, langsam wandernde Lichtflecken hinter allem */}
        <div className="drift-a pointer-events-none absolute -left-24 -top-32 h-[340px] w-[340px] rounded-full" style={{ background: 'radial-gradient(closest-side, rgb(var(--c-accent-400) / 0.10), transparent)' }} />
        <div className="drift-b pointer-events-none absolute -bottom-40 left-[28%] h-[320px] w-[320px] rounded-full" style={{ background: 'radial-gradient(closest-side, rgb(var(--c-accent-400) / 0.07), transparent)' }} />

        {/* Spieler rechts, mit ganz zartem Lichtkegel */}
        <div className="player-in absolute inset-y-0 right-0 hidden w-[44%] min-[900px]:block" style={{ ['--base' as string]: '350ms' }}>
          <div
            className="pointer-events-none absolute inset-0"
            style={{ background: 'radial-gradient(52% 58% at 50% 44%, rgb(var(--c-accent-400) / 0.14), transparent 72%)' }}
          />
          <div className="absolute inset-x-0 top-6 flex justify-center" style={{ height: playerH }}>
            <div className="relative h-full w-full">
              <Player3D skinUrl={active?.skinUrl} cape={look.cape} wings={look.wings} height={playerH} scale={playerScale} bare shadow spin startAngle={0} reserve={{ top: 16, bottom: 34 }} />
            </div>
          </div>
          <div className="absolute inset-x-0 bottom-5 text-center text-sm font-medium text-ink-100">{active?.name ?? t('home.welcomeGuest')}</div>
        </div>

        {selectedInstance && (
        <div className="relative flex h-full max-w-[56%] flex-col justify-center gap-0 px-10 max-[900px]:max-w-full">
          <div className="rise mb-3 text-sm font-medium text-accent-300" style={{ ['--i' as string]: 0, ['--base' as string]: '200ms' }}>
            {greeting}{active ? `, ${active.name}` : ''}
          </div>
          <div className="rise flex items-center gap-2 text-xs font-medium text-ink-200/80" style={{ ['--i' as string]: 0, ['--base' as string]: '250ms' }}>
            <span className={`h-1.5 w-1.5 rounded-full ${game.running ? 'pulse-ring bg-accent-400' : 'bg-ink-400'}`} />
            {game.running ? t('home.playing') : launching ? t('home.launching') : selectedInstance ? `Minecraft ${selectedInstance.mcVersion} · ${loader}` : '-'}
          </div>
          <h1 className="rise mt-3 truncate font-display text-[44px] font-bold leading-[1.05] tracking-tight text-white" style={{ ['--i' as string]: 1, ['--base' as string]: '250ms' }}>{selectedInstance?.name ?? t('home.play')}</h1>
          <p className="rise mt-3 line-clamp-2 max-w-[420px] text-sm leading-relaxed text-ink-200/75" style={{ ['--i' as string]: 2, ['--base' as string]: '250ms' }}>
            {selectedInstance?.description ?? (selectedInstance ? `${loader}-Modpack für Minecraft ${selectedInstance.mcVersion}` : '')}
          </p>

          <div className="rise mt-7 flex items-stretch gap-2" style={{ ['--i' as string]: 3, ['--base' as string]: '250ms' }}>
            {game.running ? (
              <button
                onClick={stopGame}
                className="group flex h-12 min-w-[190px] items-center justify-center gap-2.5 rounded-xl bg-red-500/90 px-7 text-white transition duration-200 hover:bg-red-500"
              >
                <Icon name="stop" size={15} />
                <span className="font-display text-base font-bold">{t('home.stop')}</span>
              </button>
            ) : (
              <button
                onClick={play}
                disabled={busy || !selectedInstance}
                className="btn-shine group flex h-12 min-w-[190px] items-center justify-center gap-2.5 rounded-xl bg-accent-400 px-7 text-ink-950 transition duration-200 hover:bg-accent-300 active:scale-[0.98] disabled:cursor-not-allowed disabled:opacity-60"
              >
                <Icon name="play" size={16} />
                <span className="font-display text-base font-bold">{launching ? t('home.launching') : t('home.play')}</span>
              </button>
            )}
            <Select
              value={selectedInstance?.id ?? ''}
              listMinWidth={300}
              className="h-12 w-12 shrink-0 rounded-xl"
              onChange={(id) => {
                if (id === NEW_PACK) openPack(null);
                else void updateSettings({ selectedInstance: id });
              }}
              options={[
                ...instances.map((i) => ({ value: i.id, label: i.name, sub: `${i.mcVersion} · ${i.loader}`, icon: <InstanceIcon icon={i.icon} size={30} /> })),
                { value: NEW_PACK, label: t('inst.new'), icon: <Icon name="plus" size={16} className="mx-1.5 text-accent-300" /> },
              ]}
              renderTrigger={() => (
                <span className="flex h-full w-full items-center justify-center rounded-xl border border-white/[0.08] bg-white/[0.04] text-ink-100 transition-colors duration-200 hover:bg-white/[0.09] hover:text-white">
                  <Icon name="chevronDown" size={17} strokeWidth={2.5} />
                </span>
              )}
            />
          </div>

          <div className="rise mt-8 flex items-center gap-7 border-t border-white/[0.06] pt-5" style={{ ['--i' as string]: 4, ['--base' as string]: '250ms' }}>
            <Stat value={formatPlayTime(totalPlay)} label={t('home.stats.playtime')} />
            <Stat value={<CountUp value={instances.length} />} label={t('home.stats.packs')} onClick={() => openPack(null)} />
            <Stat value={packMods === null ? '-' : <CountUp value={packMods} />} label={t('home.stats.mods')} onClick={() => selectedInstance && openPack(selectedInstance.id)} />
          </div>
        </div>
        )}
      </section>

      {/* ---------- Was der Client mitbringt ---------- */}
      <section className="grid gap-4 min-[860px]:grid-cols-3">
        <FeatureCard i={0} icon="sparkle" title="DeuCore" text={t('home.feature1')} hint="R-Shift" onClick={() => setPage('shop' as Page)} />
        <FeatureCard i={1} icon="bolt" title="HUD & Module" text={t('home.feature2')} />
        <FeatureCard i={2} icon="puzzle" title="Mods & Packs" text={t('home.feature3')} onClick={selectedInstance ? () => openPack(selectedInstance.id) : undefined} />
      </section>

      {/* ---------- Deine Modpacks: ein Klick waehlt, ein zweiter oeffnet ---------- */}
      {instances.length > 0 && (
        <section className="rise" style={{ ['--i' as string]: 0, ['--base' as string]: '800ms' }}>
          <div className="mb-3 flex items-center justify-between">
            <h3 className="font-display text-base font-bold tracking-tight text-ink-100">{t('home.yourPacks')}</h3>
            <button onClick={() => openPack(null)} className="group flex items-center gap-1 text-xs font-medium text-ink-200/70 transition-colors hover:text-accent-300">
              {t('home.openAll')} <Icon name="chevronRight" size={13} className="transition-transform duration-300 group-hover:translate-x-1" />
            </button>
          </div>
          <div className="stagger grid gap-3 min-[760px]:grid-cols-2 min-[1060px]:grid-cols-3">
            {recent.map((i, idx) => {
              const sel = i.id === selectedInstance?.id;
              return (
                <button
                  key={i.id}
                  onClick={() => (sel ? openPack(i.id) : void updateSettings({ selectedInstance: i.id }))}
                  className={`card card-hover group flex items-center gap-3 p-3 text-left ${sel ? '!border-accent-400/50 bg-accent-400/[0.06]' : ''}`}
                  style={{ ['--i' as string]: idx + 6 }}
                >
                  <span className="transition-transform duration-300 ease-out group-hover:scale-105"><InstanceIcon icon={i.icon} size={44} /></span>
                  <span className="min-w-0 flex-1">
                    <span className="block truncate text-sm font-bold">{i.name}</span>
                    <span className="block text-[11px] text-ink-200/70">{i.mcVersion} · {i.loader === 'fabric' ? 'Fabric' : 'Vanilla'}</span>
                    <span className="block text-[11px] text-ink-200/55">{i.playTimeMs ? formatPlayTime(i.playTimeMs) : t('home.neverPlayed')}</span>
                  </span>
                </button>
              );
            })}
            <button
              onClick={() => openPack(null)}
              className="card card-hover stagger group flex items-center justify-center gap-2 border-dashed p-3 text-sm font-medium text-ink-200/70 hover:text-accent-300"
              style={{ ['--i' as string]: recent.length + 6 }}
            >
              <Icon name="plus" size={16} className="transition-transform duration-300 group-hover:rotate-90" /> {t('home.newPack')}
            </button>
          </div>
        </section>
      )}

      {/* ---------- Verweise des Entwicklers ---------- */}
      <section className="rise flex flex-wrap items-center gap-2 pt-1" style={{ ['--i' as string]: 0, ['--base' as string]: '1100ms' }}>
        <span className="mr-1 text-xs font-medium text-ink-200/65">{t('home.more')}</span>
        <ProfileLink icon="coffee" title="Ko-fi" url="https://ko-fi.com/emildeu" />
        <ProfileLink icon="code" title="GitHub" url="https://github.com/EmilDeuOfficial" />
        <ProfileLink icon="package" title="Modrinth" url="https://modrinth.com/user/Emil_Deu" />
      </section>
    </div>
  );
}

function Stat({ value, label, onClick }: { value: React.ReactNode; label: string; onClick?: () => void }) {
  return (
    <button onClick={onClick} disabled={!onClick} className="group text-left transition-opacity duration-200 enabled:hover:opacity-75 disabled:cursor-default">
      <span className="block whitespace-nowrap font-display text-xl font-bold leading-tight text-ink-100">{value}</span>
      <span className="mt-0.5 block whitespace-nowrap text-xs text-ink-200/70">{label}</span>
    </button>
  );
}

function ProfileLink({ icon, title, url }: { icon: IconName; title: string; url: string }) {
  return (
    <button onClick={() => void api.app.openExternal(url)} title={url} className="btn-ghost !py-2 !text-[13px]">
      <Icon name={icon} size={16} className="text-ink-200/80" />
      {title}
      <Icon name="external" size={12} className="text-ink-200/50" />
    </button>
  );
}

function FeatureCard({ i, icon, title, text, hint, onClick }: { i: number; icon: IconName; title: string; text: string; hint?: string; onClick?: () => void }) {
  return (
    <button
      onClick={onClick}
      disabled={!onClick}
      className="card card-hover card-lift rise group flex flex-col items-start gap-3 p-5 text-left enabled:cursor-pointer disabled:cursor-default disabled:hover:bg-ink-850"
      style={{ ['--i' as string]: i, ['--base' as string]: '650ms' }}
    >
      <span className="flex h-9 w-9 items-center justify-center rounded-lg bg-accent-400/[0.18] text-accent-400">
        <Icon name={icon} size={17} />
      </span>
      <span className="min-w-0">
        <span className="flex items-center gap-2">
          <span className="text-sm font-semibold text-ink-100">{title}</span>
          {hint && <kbd className="kbd">{hint}</kbd>}
        </span>
        <span className="mt-1 block text-xs leading-relaxed text-ink-200/75">{text}</span>
      </span>
    </button>
  );
}
