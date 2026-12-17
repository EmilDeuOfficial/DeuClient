/** Einstellungen: RAM, Java, JVM-Argumente, Auflösung, Verhalten nach dem Start, Sprache, Accounts. */
import { useEffect, useState, type ReactNode } from 'react';
import type { JavaInstall, SystemInfo } from '../../shared/types';
import { api } from '../api';
import { Toggle } from '../components/Common';
import { ColorInput, NumberInput } from '../components/Controls';
import { Icon, type IconName } from '../components/Icons';
import { SkinHead } from '../components/SkinHead';
import { LANGUAGES } from '../i18n';
import { useApp } from '../store';
import { THEME_PRESETS } from '../theme';
import { shortVersion } from '../version';

function Section({ icon, title, children }: { icon: IconName; title: string; children: ReactNode }) {
  return (
    <section className="card animate-fade-up p-6">
      <h3 className="mb-5 flex items-center gap-2.5 font-display text-lg font-semibold">
        <span className="flex h-8 w-8 items-center justify-center rounded-lg bg-white/[0.06] text-accent-400">
          <Icon name={icon} size={17} />
        </span>
        {title}
      </h3>
      <div className="space-y-5">{children}</div>
    </section>
  );
}

const JVM_PRESETS = {
  default: '-XX:+UseG1GC -XX:+ParallelRefProcEnabled -XX:MaxGCPauseMillis=200',
  performance:
    '-XX:+UseG1GC -XX:+ParallelRefProcEnabled -XX:MaxGCPauseMillis=200 -XX:+UnlockExperimentalVMOptions -XX:+DisableExplicitGC -XX:+AlwaysPreTouch -XX:G1NewSizePercent=30 -XX:G1MaxNewSizePercent=40 -XX:G1HeapRegionSize=8M -XX:G1ReservePercent=20 -XX:G1HeapWastePercent=5 -XX:G1MixedGCCountTarget=4 -XX:InitiatingHeapOccupancyPercent=15 -XX:G1MixedGCLiveThresholdPercent=90 -XX:G1RSetUpdatingPauseTimePercent=5 -XX:SurvivorRatio=32 -XX:+PerfDisableSharedMem -XX:MaxTenuringThreshold=1',
  lowmem: '-XX:+UseSerialGC -XX:TieredStopAtLevel=1',
} as const;

/** Minecraft-Versionen zusammenfassen: "1.21, 1.21.1, ... 1.21.11, 26.1, ... 26.3" wird "1.21 - 1.21.11, 26.1 - 26.3" */
function summarizeVersions(list: string[]): string {
  const parse = (v: string): number[] => v.split('.').map((n) => parseInt(n, 10) || 0);
  const sorted = [...list].sort((a, b) => {
    const x = parse(a);
    const y = parse(b);
    for (let i = 0; i < Math.max(x.length, y.length); i++) {
      const d = (x[i] ?? 0) - (y[i] ?? 0);
      if (d !== 0) return d;
    }
    return 0;
  });
  const series = (v: string): string => {
    const p = parse(v);
    return p[0] === 1 ? `1.${p[1]}` : String(p[0]);
  };
  const groups: string[][] = [];
  for (const v of sorted) {
    const last = groups[groups.length - 1];
    if (last && series(last[0]) === series(v)) last.push(v);
    else groups.push([v]);
  }
  return groups.map((g) => (g.length === 1 ? g[0] : `${g[0]} - ${g[g.length - 1]}`)).join(', ');
}

export function Settings() {
  const { t, settings, updateSettings, accounts, setAccounts, toast, update } = useApp();
  const [sys, setSys] = useState<SystemInfo | null>(null);
  const [javas, setJavas] = useState<JavaInstall[] | null>(null);
  const [downloading, setDownloading] = useState<number | null>(null);
  const [core, setCore] = useState<{ version: string; minecraft: string[] } | null>(null);
  const [tab, setTab] = useState<'game' | 'java' | 'look' | 'accounts' | 'general'>('game');

  useEffect(() => {
    void api.app.systemInfo().then(setSys);
    void api.java.list().then(setJavas);
    void api.app.deuCore().then(setCore);
  }, []);

  if (!settings) return null;
  const maxRam = Math.max(2048, (sys?.totalMemMb ?? 8192) - 1024);
  const ramPct = ((settings.ramMb - 1024) / (maxRam - 1024)) * 100;

  const downloadJava = async (major: number) => {
    setDownloading(major);
    try {
      const j = await api.java.download(major);
      toast(`Java ${j.version} ✓`, 'success');
      setJavas(await api.java.list());
    } catch (e) {
      toast((e as Error).message, 'error');
    } finally {
      setDownloading(null);
    }
  };

  return (
    <div className="mx-auto max-w-6xl space-y-6">
      <div>
        <h2 className="font-display text-3xl font-bold tracking-tight">{t('set.title')}</h2>
        <p className="mt-1 max-w-2xl text-sm text-ink-200/70">{t('set.intro')}</p>
      </div>

      {/* Reiter als Segment, wie im Modpack */}
      <div className="flex w-fit max-w-full items-center gap-1 overflow-x-auto rounded-xl bg-white/[0.05] p-1">
        {([
          ['game', t('set.tab.game'), 'cpu'],
          ['java', t('set.tab.java'), 'coffee'],
          ['look', t('set.tab.look'), 'sparkle'],
          ['accounts', t('set.tab.accounts'), 'users'],
          ['general', t('set.tab.general'), 'settings'],
        ] as const).map(([id, label, icon]) => (
          <button
            key={id}
            onClick={() => setTab(id)}
            className={`flex shrink-0 items-center gap-2 rounded-lg px-4 py-2 text-sm font-semibold transition-colors duration-200 ${
              tab === id ? 'bg-accent-400 text-ink-950' : 'text-ink-100/80 hover:text-white'
            }`}
          >
            <Icon name={icon} size={15} /> {label}
          </button>
        ))}
      </div>

      <div key={tab} className="space-y-6 animate-fade-up">

      {tab === 'game' && (
      <Section icon="cpu" title={t('set.game')}>
        <div>
          <div className="mb-3 flex items-end justify-between">
            <label className="label !mb-0">{t('set.ram')}</label>
            <span className="font-display text-lg font-semibold text-white">{(settings.ramMb / 1024).toFixed(1)} GB</span>
          </div>
          <input
            type="range"
            className="deu-range w-full"
            min={1024}
            max={maxRam}
            step={256}
            value={settings.ramMb}
            style={{ ['--fill' as string]: `${ramPct}%` }}
            onChange={(e) => updateSettings({ ramMb: +e.target.value })}
          />
          <div className="mt-1.5 flex justify-between text-[11px] text-ink-200/65">
            <span>1 GB</span>
            <span>{sys ? `${(sys.totalMemMb / 1024).toFixed(0)} GB System` : ''}</span>
          </div>
        </div>

        <div className="grid grid-cols-[1fr_1fr_auto] items-end gap-3">
          <div>
            <label className="label">{t('set.resolution')}</label>
            <NumberInput min={320} max={7680} step={10} value={settings.width} disabled={settings.fullscreen} onChange={(v) => updateSettings({ width: v })} />
          </div>
          <div>
            <NumberInput min={240} max={4320} step={10} value={settings.height} disabled={settings.fullscreen} onChange={(v) => updateSettings({ height: v })} />
          </div>
          <label className="flex items-center gap-2 pb-2.5 text-sm font-semibold">
            <Toggle checked={settings.fullscreen} onChange={(v) => updateSettings({ fullscreen: v })} /> {t('set.fullscreen')}
          </label>
        </div>

        <div>
          <label className="label">{t('set.jvm')}</label>
          <textarea className="input min-h-[180px] resize-y font-mono text-xs leading-relaxed" value={settings.jvmArgs} onChange={(e) => updateSettings({ jvmArgs: e.target.value })} spellCheck={false} />
          <div className="mt-2 flex flex-wrap items-center gap-2">
            <span className="text-xs font-semibold text-ink-200/80">{t('set.preset')}:</span>
            {(['default', 'performance', 'lowmem'] as const).map((k) => (
              <button key={k} className={`chip ${settings.jvmArgs === JVM_PRESETS[k] ? 'chip-active' : ''}`} onClick={() => updateSettings({ jvmArgs: JVM_PRESETS[k] })}>
                {t(`set.preset.${k}` as const)}
              </button>
            ))}
          </div>
        </div>
      </Section>
      )}

      {tab === 'java' && (
      <Section icon="coffee" title={t('set.java')}>
        <p className="-mt-2 text-sm text-ink-200/80">{t('set.javaHint')}</p>
        <div className="grid grid-cols-2 gap-2">
          <button onClick={() => updateSettings({ javaPath: '' })} className={`rounded-xl border px-4 py-3 text-left transition ${!settings.javaPath ? 'border-accent-400/70 bg-white/[0.05]' : 'border-white/10 hover:border-white/25'}`}>
            <div className="font-bold">{t('set.javaAuto')}</div>
            <div className="text-xs text-ink-200/80">Java 8 / 17 / 21 / 25</div>
          </button>
          <button
            onClick={async () => {
              const p = await api.java.pick();
              if (p) void updateSettings({ javaPath: p });
            }}
            className={`rounded-xl border px-4 py-3 text-left transition ${settings.javaPath ? 'border-accent-400/70 bg-white/[0.05]' : 'border-white/10 hover:border-white/25'}`}
          >
            <div className="font-bold">{t('set.javaManual')}</div>
            <div className="truncate font-mono text-xs text-ink-200/80">{settings.javaPath || `${t('set.javaBrowse')}...`}</div>
          </button>
        </div>
        <div>
          <label className="label">{t('set.javaFound')}</label>
          <div className="max-h-48 space-y-1.5 overflow-y-auto">
            {javas === null && <div className="text-sm text-ink-200/70">{t('common.loading')}</div>}
            {javas?.map((j) => (
              <button
                key={j.path}
                onClick={() => updateSettings({ javaPath: j.path })}
                className={`flex w-full items-center gap-3 rounded-lg border px-3 py-2 text-left text-xs transition ${settings.javaPath === j.path ? 'border-accent-400/60 bg-white/[0.05]' : 'border-white/[0.06] bg-ink-950/40 hover:border-white/20'}`}
              >
                <span className="badge bg-white/[0.07] text-ink-100">Java {j.major}</span>
                <span className="font-mono text-ink-100">{j.version}</span>
                <span className="text-ink-200/65">{j.source}</span>
                <span className="ml-auto truncate font-mono text-[10px] text-ink-200/55">{j.path}</span>
              </button>
            ))}
          </div>
        </div>
        {/* nur Versionen anbieten, die noch nicht installiert sind */}
        {(() => {
          const missing = [8, 17, 21, 25].filter((m) => !javas?.some((j) => j.major === m));
          if (javas === null || !missing.length) return null;
          return (
            <div className="flex flex-wrap items-center gap-2">
              <span className="text-xs font-semibold text-ink-200/80">{t('set.javaDownload')}:</span>
              {missing.map((m) => (
                <button key={m} className="btn-ghost !px-3 !py-1.5 text-xs" disabled={downloading !== null} onClick={() => downloadJava(m)}>
                  <Icon name="download" size={12} className={downloading === m ? 'animate-bounce' : ''} /> Java {m}
                </button>
              ))}
            </div>
          );
        })()}
      </Section>
      )}

      {tab === 'game' && (
      <Section icon="monitor" title={t('set.afterLaunch')}>
        <div className="grid grid-cols-3 gap-2">
          {(['keep', 'minimize', 'close'] as const).map((k) => (
            <button
              key={k}
              onClick={() => updateSettings({ afterLaunch: k })}
              className={`rounded-xl border px-4 py-3 text-sm font-bold transition ${settings.afterLaunch === k ? 'border-accent-400/70 bg-white/[0.05] text-white' : 'border-white/10 text-ink-100/90 hover:border-white/25'}`}
            >
              {t(k === 'keep' ? 'set.keep' : k === 'minimize' ? 'set.minimize' : 'set.close')}
            </button>
          ))}
        </div>
        <label className="flex items-center justify-between text-sm font-semibold">
          {t('set.console')} <Toggle checked={settings.showConsole} onChange={(v) => updateSettings({ showConsole: v })} />
        </label>
        <label className="flex items-center justify-between text-sm font-semibold">
          {t('set.discord')} <Toggle checked={settings.discordPresence} onChange={(v) => updateSettings({ discordPresence: v })} />
        </label>
        <div>
          <div className="mb-2 flex justify-between">
            <label className="label !mb-0">{t('set.parallel')}</label>
            <span className="font-display text-sm font-semibold text-white">{settings.parallelDownloads}</span>
          </div>
          <input
            type="range"
            className="deu-range w-full"
            min={2}
            max={32}
            value={settings.parallelDownloads}
            style={{ ['--fill' as string]: `${((settings.parallelDownloads - 2) / 30) * 100}%` }}
            onChange={(e) => updateSettings({ parallelDownloads: +e.target.value })}
          />
        </div>
      </Section>
      )}

      {tab === 'look' && (
      <Section icon="globe" title={t('set.language')}>
        <div className="grid grid-cols-2 gap-2 min-[900px]:grid-cols-3 xl:grid-cols-5">
          {LANGUAGES.map(([code, label]) => (
            <button
              key={code}
              onClick={() => updateSettings({ language: code })}
              className={`rounded-xl border px-4 py-3 text-sm font-bold transition ${settings.language === code ? 'border-accent-400/70 bg-white/[0.05] text-white' : 'border-white/10 text-ink-100/90 hover:border-white/25'}`}
            >
              {label}
            </button>
          ))}
        </div>
      </Section>
      )}

      {tab === 'look' && (
      <Section icon="sparkle" title={t('set.theme')}>
        <div className="flex flex-wrap items-center gap-2">
          {THEME_PRESETS.map((c) => (
            <button
              key={c}
              title={c}
              onClick={() => updateSettings({ themeColor: c })}
              className={`h-8 w-8 rounded-lg border-2 ${settings.themeColor === c ? 'border-white' : 'border-transparent'}`}
              style={{ background: c }}
            />
          ))}
          <ColorInput compact value={settings.themeColor} onChange={(c) => updateSettings({ themeColor: c })} />
        </div>
        <div className="text-xs text-ink-200/80">{t('set.themeHint')}</div>
      </Section>
      )}

      {tab === 'general' && (
      <Section icon="settings" title={t('set.general')}>
        <label className="flex items-center justify-between text-sm font-semibold">
          {t('set.startup')} <Toggle checked={settings.launchOnStartup} onChange={(v) => updateSettings({ launchOnStartup: v })} />
        </label>
        <label className="flex items-center justify-between text-sm font-semibold">
          {t('set.animations')} <Toggle checked={settings.animations} onChange={(v) => updateSettings({ animations: v })} />
        </label>
        <div>
          <label className="label">{t('set.priority')}</label>
          <div className="grid grid-cols-2 gap-2">
            {(['normal', 'high'] as const).map((k) => (
              <button
                key={k}
                onClick={() => updateSettings({ gamePriority: k })}
                className={`rounded-xl border px-4 py-3 text-sm font-bold transition ${settings.gamePriority === k ? 'border-accent-400/70 bg-white/[0.05] text-white' : 'border-white/10 text-ink-100/90 hover:border-white/25'}`}
              >
                {t(k === 'normal' ? 'set.priority.normal' : 'set.priority.high')}
              </button>
            ))}
          </div>
        </div>
      </Section>
      )}

      {tab === 'general' && (
      <Section icon="folder" title={t('set.maintenance')}>
        <div className="flex flex-wrap gap-2">
          <button className="btn-ghost" onClick={() => api.console.openLogsFolder()}>
            <Icon name="folder" size={15} /> {t('set.openLogs')}
          </button>
          <button
            className="btn-ghost"
            onClick={async () => {
              const mb = await api.app.clearCache();
              toast(`${t('set.cacheCleared')}: ${mb}`, 'success');
            }}
          >
            <Icon name="trash" size={15} /> {t('set.clearCache')}
          </button>
        </div>
      </Section>
      )}

      {tab === 'accounts' && (
      <Section icon="users" title={t('set.accounts')}>
        {accounts.accounts.length === 0 && <div className="text-sm text-ink-200/70">{t('account.none')}</div>}
        {accounts.accounts.map((a) => (
          <div key={a.uuid} className="flex items-center gap-3 rounded-xl border border-white/[0.06] bg-ink-950/40 px-4 py-3">
            <SkinHead url={a.skinUrl} size={32} />
            <div className="min-w-0 flex-1">
              <div className="font-bold">{a.name}</div>
              <div className="truncate font-mono text-[11px] text-ink-200/65">{a.uuid}</div>
            </div>
            {a.uuid === accounts.activeUuid ? (
              <span className="badge bg-white/[0.08] text-ink-100">Aktiv</span>
            ) : (
              <button className="btn-ghost !py-1.5 text-xs" onClick={async () => setAccounts(await api.accounts.select(a.uuid))}>{t('inst.select')}</button>
            )}
            <button className="btn-danger !py-1.5 text-xs" onClick={async () => setAccounts(await api.accounts.remove(a.uuid))}>
              {t('account.remove')}
            </button>
          </div>
        ))}
        <button
          className="btn-accent"
          onClick={async () => {
            try {
              setAccounts(await api.accounts.add());
            } catch (e) {
              toast((e as Error).message, 'error');
            }
          }}
        >
          <Icon name="plus" size={15} /> {t('account.add')}
        </button>
      </Section>
      )}

      {tab === 'general' && (
      <Section icon="sparkle" title={t('set.about')}>
        <div className="grid grid-cols-2 gap-3 text-sm">
          <Info label="DeuClient" value={`v${shortVersion(sys?.appVersion ?? '1.4.0')}`} />
          <Info label="DeuCore" value={core ? `v${core.version} · MC ${summarizeVersions(core.minecraft)}` : '-'} />
          <Info label="System" value={sys?.platform ?? '-'} />
          <Info label="Daten" value={sys?.dataDir ?? '-'} mono />
        </div>
        <div className="flex flex-wrap items-center gap-3">
          <button className="btn-ghost" onClick={() => void updateSettings({ setupDone: false })}>
            <Icon name="sparkle" size={15} /> Einrichtung erneut starten
          </button>
          <button className="btn-ghost" disabled={update.state === 'checking' || update.state === 'downloading'} onClick={() => void api.update.check()}>
            <Icon name="refresh" size={15} className={update.state === 'checking' ? 'animate-spin' : ''} /> {t('update.check')}
          </button>
          <span className="text-sm text-ink-200/90">
            {update.state === 'checking' && t('update.checking')}
            {update.state === 'none' && (update.error ?? t('update.none'))}
            {update.state === 'downloading' && `${t('update.downloading')} ${shortVersion(update.version ?? '')} (${update.percent ?? 0}%)`}
            {update.state === 'ready' && t('update.ready')}
            {update.state === 'error' && <span className="text-red-300">{update.error}</span>}
          </span>
          {update.state === 'ready' && (
            <button className="btn-accent" onClick={() => void api.update.install()}>{t('update.install')} {shortVersion(update.version ?? '')}</button>
          )}
        </div>
        <button className="btn-ghost" onClick={() => api.app.openDataFolder()}>
          <Icon name="folder" size={15} /> {t('set.dataFolder')}
        </button>
      </Section>
      )}
      </div>
    </div>
  );
}

function Info({ label, value, mono }: { label: string; value: string; mono?: boolean }) {
  return (
    <div className="rounded-xl border border-white/[0.06] bg-ink-950/40 px-4 py-3">
      <div className="text-xs font-medium text-ink-200/70">{label}</div>
      <div className={`mt-0.5 select-text truncate ${mono ? 'font-mono text-xs' : 'font-semibold'}`}>{value}</div>
    </div>
  );
}
