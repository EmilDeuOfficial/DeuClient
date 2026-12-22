/**
 * Startseite: links die grosse Buehne mit dem eigenen Spieler, darauf unten links Modpack-Auswahl und Start;
 * rechts Glaskarten mit den eigenen Modpacks, Servern und den Verweisen des Entwicklers.
 */
import { useEffect, useState } from 'react';
import type { ServerConfig, ServerRuntime } from '../../shared/types';
import { api, onEvent } from '../api';
import stageUrl from '../assets/stage.svg';
import { confirmDialog } from '../components/Confirm';
import { Icon, type IconName } from '../components/Icons';
import { Select } from '../components/Controls';
import { InstanceIcon } from '../components/InstanceIcon';
import { loaderName } from '../loaders';
import { Player3D } from '../components/Player3D';
import { useApp } from '../store';
import { formatPlayTime } from './Modpacks';

const NEW_PACK = '__new__';

export function Home() {
  const { t, accounts, instances, selectedInstance, updateSettings, launch, launching, game, toast, openPack, setPage } = useApp();
  const [look, setLook] = useState({ cape: '', wings: '' });
  const [servers, setServers] = useState<ServerConfig[]>([]);
  const [runtimes, setRuntimes] = useState<Record<string, ServerRuntime>>({});
  const [stage, setStage] = useState<HTMLElement | null>(null);
  const [stageH, setStageH] = useState(520);
  // getragene Kosmetik (eigene Capes aus dem Shop werden hier nicht gezeigt)
  useEffect(() => {
    void api.capes.equipped().then((e) => setLook({ cape: e.cape.startsWith('custom:') ? '' : e.cape, wings: e.wings })).catch(() => undefined);
  }, []);
  useEffect(() => {
    void api.servers.list().then(setServers).catch(() => undefined);
    void api.servers.runtimes().then((r) => setRuntimes(Object.fromEntries(r.map((x) => [x.id, x])))).catch(() => undefined);
    return onEvent('server:state', (r) => setRuntimes((m) => ({ ...m, [r.id]: r })));
  }, []);
  useEffect(() => {
    if (!stage) return;
    const ro = new ResizeObserver(() => setStageH(stage.clientHeight));
    ro.observe(stage);
    return () => ro.disconnect();
  }, [stage]);

  const active = accounts.accounts.find((a) => a.uuid === accounts.activeUuid);
  const busy = launching || game.running;
  const playerH = Math.max(260, Math.round(stageH * 0.74));

  /** laufendes Minecraft beenden (nach Rueckfrage, nicht gespeicherter Fortschritt geht verloren) */
  const stopGame = async () => {
    if (await confirmDialog(t('home.stopConfirm'), { danger: true })) await api.game.kill();
  };

  const play = (id = selectedInstance?.id) => {
    if (!active) return toast(t('home.loginFirst'), 'error');
    if (id) void launch(id);
  };

  const recent = [...instances].sort((a, b) => (b.lastPlayed ?? 0) - (a.lastPlayed ?? 0)).slice(0, 4);
  const loader = selectedInstance ? loaderName(selectedInstance.loader) : '';

  return (
    <div className="flex h-full min-h-[420px] gap-2.5">
      {/* ---------- Buehne: Spieler, Modpack, Start ---------- */}
      <section ref={setStage} className="relative min-w-0 flex-1 overflow-hidden rounded-xl border border-white/[0.07]">
        <img src={stageUrl} alt="" className="pointer-events-none absolute inset-0 h-full w-full object-cover object-bottom" />
        <div className="pointer-events-none absolute inset-x-0 bottom-0 h-1/2 bg-gradient-to-t from-black/70 to-transparent" />

        <div className="player-in absolute inset-x-0 top-[9%] flex flex-col items-center" style={{ ['--base' as string]: '250ms' }}>
          {active && <div className="relative z-10 -mb-7 mt-6 rounded-md bg-black/45 px-2.5 py-1 text-sm font-semibold text-white">{active.name}</div>}
          <div className="relative w-[360px] max-w-full" style={{ height: playerH }}>
            <Player3D skinUrl={active?.skinUrl} cape={look.cape} wings="" height={playerH} scale={(playerH / 400) * 2.05} bare shadow spin startAngle={0} reserve={{ top: 6, bottom: 12 }} />
          </div>
        </div>

        <button
          onClick={() => setPage('shop')}
          title={t('nav.shop')}
          className="glass absolute right-3 top-3 flex h-9 w-9 items-center justify-center rounded-lg text-ink-100 transition duration-200 hover:bg-white/10 active:scale-95"
        >
          <Icon name="edit" size={16} />
        </button>

        {selectedInstance && (
          <div className="absolute bottom-0 left-0 max-w-full p-6">
            <Select
              value={selectedInstance.id}
              listMinWidth={300}
              className="max-w-full"
              onChange={(id) => {
                if (id === NEW_PACK) openPack(null);
                else void updateSettings({ selectedInstance: id });
              }}
              options={[
                ...instances.map((i) => ({ value: i.id, label: i.name, sub: `${i.mcVersion} · ${i.loader}`, icon: <InstanceIcon icon={i.icon} color={i.iconColor} size={30} /> })),
                { value: NEW_PACK, label: t('inst.new'), icon: <Icon name="plus" size={16} className="mx-1.5 text-accent-300" /> },
              ]}
              renderTrigger={() => (
                <span className="flex items-center gap-2 text-white transition-opacity hover:opacity-80">
                  <span className="max-w-[460px] truncate font-display text-[34px] font-bold leading-[1.25] tracking-tight">{selectedInstance.name}</span>
                  <Icon name="chevronDown" size={20} strokeWidth={2.5} />
                </span>
              )}
            />
            <div className="flex items-center gap-2 text-sm text-ink-200/85">
              {game.running && <span className="pulse-ring h-1.5 w-1.5 rounded-full bg-accent-400" />}
              {game.running
                ? t('home.playing')
                : `${selectedInstance.mcVersion} · ${loader}${selectedInstance.playTimeMs ? ` · ${formatPlayTime(selectedInstance.playTimeMs)}` : ''}`}
            </div>
            {game.running ? (
              <button onClick={stopGame} className="mt-4 flex h-14 min-w-[220px] items-center justify-center gap-3 rounded-xl bg-red-500/90 px-9 text-white transition duration-200 hover:bg-red-500">
                <Icon name="stop" size={17} />
                <span className="font-display text-lg font-bold">{t('home.stop')}</span>
              </button>
            ) : (
              <button
                onClick={() => play()}
                disabled={busy}
                className="btn-shine mt-4 flex h-14 min-w-[220px] items-center justify-center gap-3 rounded-xl bg-gradient-to-b from-accent-300 to-accent-500 px-9 text-ink-950 transition duration-200 hover:brightness-110 active:scale-[0.98] disabled:cursor-not-allowed disabled:opacity-60"
              >
                <Icon name="play" size={18} />
                <span className="font-display text-lg font-bold">{launching ? t('home.launching') : t('home.play')}</span>
              </button>
            )}
          </div>
        )}
      </section>

      {/* ---------- Rechte Spalte ---------- */}
      <aside className="hidden w-[288px] shrink-0 flex-col gap-2.5 overflow-y-auto min-[940px]:flex">
        <Panel title={t('home.yourPacks')} action={t('home.openAll')} onAction={() => openPack(null)}>
          {recent.map((i) => (
            <Row
              key={i.id}
              selected={i.id === selectedInstance?.id}
              onClick={() => void updateSettings({ selectedInstance: i.id })}
              lead={<InstanceIcon icon={i.icon} color={i.iconColor} size={38} />}
              title={i.name}
              sub={`${i.mcVersion} · ${loaderName(i.loader)}`}
              icon="play"
              iconLabel={t('home.play')}
              onIcon={() => play(i.id)}
            />
          ))}
        </Panel>

        <Panel title={t('nav.servers')} action={t('home.openAll')} onAction={() => setPage('servers')}>
          {servers.length === 0 && (
            <button onClick={() => setPage('servers')} className="flex w-full items-center gap-2 rounded-lg border border-dashed border-white/[0.12] px-3 py-3 text-sm text-ink-200/70 transition-colors hover:text-accent-300">
              <Icon name="plus" size={15} /> Server erstellen
            </button>
          )}
          {servers.slice(0, 3).map((s) => {
            const rt = runtimes[s.id];
            return (
              <Row
                key={s.id}
                onClick={() => setPage('servers')}
                lead={<span className="flex h-[38px] w-[38px] items-center justify-center rounded-lg bg-white/[0.06] text-accent-400"><Icon name="globe" size={18} /></span>}
                title={s.name}
                sub={<><span className={`mr-1.5 inline-block h-1.5 w-1.5 rounded-full ${rt?.online ? 'bg-accent-400' : rt?.running ? 'bg-amber-400' : 'bg-ink-400'}`} />{rt?.online ? `${rt.players.length} online` : `${s.type} ${s.mcVersion}`}</>}
                icon={rt?.running ? 'stop' : 'play'}
                iconLabel={s.name}
                onIcon={() => void (rt?.running ? api.servers.stop(s.id) : api.servers.start(s.id)).catch((e) => toast((e as Error).message, 'error'))}
              />
            );
          })}
        </Panel>

        <div className="card mt-auto flex items-center justify-center gap-1.5 p-2">
          <ProfileLink icon="coffee" title="Ko-fi" url="https://ko-fi.com/emildeu" />
          <ProfileLink icon="code" title="GitHub" url="https://github.com/EmilDeuOfficial" />
          <ProfileLink icon="package" title="Modrinth" url="https://modrinth.com/user/Emil_Deu" />
        </div>
      </aside>
    </div>
  );
}

function Panel({ title, action, onAction, children }: { title: string; action: string; onAction: () => void; children: React.ReactNode }) {
  return (
    <div className="card p-3">
      <div className="mb-2.5 flex items-center justify-between gap-2">
        <h3 className="truncate font-display text-[13px] font-bold uppercase tracking-wide text-ink-100">{title}</h3>
        <button onClick={onAction} className="shrink-0 text-[11px] font-medium text-ink-200/60 transition-colors hover:text-accent-300">{action}</button>
      </div>
      <div className="flex flex-col gap-1.5">{children}</div>
    </div>
  );
}

function Row({ lead, title, sub, selected, onClick, icon, iconLabel, onIcon }: { lead: React.ReactNode; title: string; sub: React.ReactNode; selected?: boolean; onClick: () => void; icon: IconName; iconLabel: string; onIcon: () => void }) {
  return (
    <div className={`group flex items-center gap-1 rounded-lg border pr-1.5 transition duration-200 ${selected ? 'border-accent-400/45 bg-accent-400/[0.08]' : 'border-white/[0.06] bg-black/20 hover:border-white/[0.14] hover:bg-white/[0.04]'}`}>
      <button onClick={onClick} className="flex min-w-0 flex-1 items-center gap-2.5 p-2 text-left">
        {lead}
        <span className="min-w-0 flex-1">
          <span className="block truncate text-sm font-semibold text-ink-100">{title}</span>
          <span className="block truncate text-[11px] text-ink-200/65">{sub}</span>
        </span>
      </button>
      <button onClick={onIcon} title={iconLabel} className="flex h-8 w-8 shrink-0 items-center justify-center rounded-md text-ink-200/70 transition hover:bg-white/10 hover:text-white active:scale-90">
        <Icon name={icon} size={13} />
      </button>
    </div>
  );
}

function ProfileLink({ icon, title, url }: { icon: IconName; title: string; url: string }) {
  return (
    <button onClick={() => void api.app.openExternal(url)} title={url} className="flex flex-1 items-center justify-center gap-1.5 rounded-lg py-2 text-[12px] font-medium text-ink-200/80 transition-colors hover:bg-white/[0.06] hover:text-white">
      <Icon name={icon} size={14} />
      {title}
    </button>
  );
}
