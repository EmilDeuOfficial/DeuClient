/** Schmale Navigationsleiste mit Icons (Name als Tooltip), unten Spielstatus, Update und Version. */
import { useApp, type Page } from '../store';
import { api } from '../api';
import { APP_VERSION, shortVersion } from '../version';
import { Icon, type IconName } from './Icons';

const ITEMS: { page: Page; icon: IconName; key: 'nav.home' | 'nav.modpacks' | 'nav.servers' | 'nav.shop' | 'nav.extras' | 'nav.settings' }[] = [
  { page: 'home', icon: 'home', key: 'nav.home' },
  { page: 'modpacks', icon: 'package', key: 'nav.modpacks' },
  { page: 'servers', icon: 'globe', key: 'nav.servers' },
  { page: 'shop', icon: 'bag', key: 'nav.shop' },
  { page: 'extras', icon: 'bolt', key: 'nav.extras' },
];

/** Kleine Beschriftung rechts neben dem Icon, erscheint beim Darueberfahren */
function Tip({ children }: { children: string }) {
  return (
    <span className="pointer-events-none absolute left-[calc(100%+12px)] top-1/2 z-50 -translate-y-1/2 whitespace-nowrap rounded-lg border border-white/10 bg-ink-900 px-2.5 py-1.5 text-xs font-semibold text-ink-100 opacity-0 shadow-card transition-opacity duration-150 group-hover:opacity-100">
      {children}
    </span>
  );
}

function RailButton({ icon, label, active, onClick }: { icon: IconName; label: string; active: boolean; onClick: () => void }) {
  return (
    <button
      onClick={onClick}
      aria-label={label}
      className={`group relative flex h-11 w-11 items-center justify-center rounded-2xl border transition duration-200 ${
        active
          ? 'border-accent-400/25 bg-accent-400/[0.12] text-accent-300'
          : 'border-transparent text-ink-100/55 hover:bg-white/[0.06] hover:text-white'
      }`}
    >
      {/* Markierung am linken Rand */}
      <span className={`absolute -left-[14px] top-1/2 h-5 w-[3px] -translate-y-1/2 rounded-r-full bg-accent-400 transition-all duration-200 ${active ? 'opacity-100' : 'scale-y-0 opacity-0'}`} />
      <Icon name={icon} size={20} />
      <Tip>{label}</Tip>
    </button>
  );
}

export function Sidebar() {
  const { page, setPage, t, game, update } = useApp();
  return (
    <nav className="flex w-[76px] shrink-0 flex-col items-center border-r border-white/[0.06] bg-ink-950/50 pb-4 pt-5">
      <ul className="flex flex-col items-center gap-2">
        {ITEMS.map((item) => (
          <li key={item.page}>
            <RailButton icon={item.icon} label={t(item.key)} active={page === item.page} onClick={() => setPage(item.page)} />
          </li>
        ))}
      </ul>

      <div className="mt-auto flex flex-col items-center gap-2">
        {game.running && (
          <button
            onClick={() => api.console.open()}
            aria-label={t('launch.console')}
            className="group relative flex h-11 w-11 items-center justify-center rounded-2xl border border-emerald-400/25 bg-emerald-500/10 text-emerald-200 transition hover:bg-emerald-500/20"
          >
            <Icon name="terminal" size={19} />
            <span className="absolute right-2 top-2 flex h-2 w-2">
              <span className="absolute inline-flex h-full w-full animate-ping rounded-full bg-emerald-400 opacity-75" />
              <span className="relative inline-flex h-2 w-2 rounded-full bg-emerald-400" />
            </span>
            <Tip>{`Minecraft läuft · ${t('launch.console')}`}</Tip>
          </button>
        )}
        {update.state === 'downloading' && (
          <div className="flex h-11 w-11 flex-col items-center justify-center rounded-2xl border border-white/10 text-[10px] font-bold text-ink-100/80" title={t('update.downloading')}>
            {update.percent ?? 0}%
          </div>
        )}
        {update.state === 'ready' && (
          <button
            onClick={() => void api.update.install()}
            aria-label={t('update.install')}
            className="group relative flex h-11 w-11 items-center justify-center rounded-2xl bg-accent-400 text-ink-950 transition hover:bg-accent-300"
          >
            <Icon name="download" size={19} />
            <Tip>{`${t('update.install')} ${shortVersion(update.version ?? '')}`}</Tip>
          </button>
        )}
        <RailButton icon="settings" label={t('nav.settings')} active={page === 'settings'} onClick={() => setPage('settings')} />
        <div className="pt-1 text-[9px] font-semibold tracking-wider text-ink-200/35">v{APP_VERSION}</div>
      </div>
    </nav>
  );
}
