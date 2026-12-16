/** Seitenleiste: Logo, Navigation mit Beschriftung, unten Spielstatus, Update, Einstellungen und Konto. */
import { useApp, type Page } from '../store';
import { api } from '../api';
import { APP_VERSION, shortVersion } from '../version';
import { AccountMenu } from './AccountMenu';
import { openReport } from './ReportDialog';
import { Icon, type IconName } from './Icons';

const ITEMS: { page: Page; icon: IconName; key: 'nav.home' | 'nav.modpacks' | 'nav.servers' | 'nav.shop' | 'nav.extras' | 'nav.settings' }[] = [
  { page: 'home', icon: 'home', key: 'nav.home' },
  { page: 'modpacks', icon: 'package', key: 'nav.modpacks' },
  { page: 'servers', icon: 'globe', key: 'nav.servers' },
  { page: 'shop', icon: 'bag', key: 'nav.shop' },
  { page: 'extras', icon: 'bolt', key: 'nav.extras' },
];

function NavButton({ icon, label, active, onClick, trailing }: { icon: IconName; label: string; active?: boolean; onClick: () => void; trailing?: React.ReactNode }) {
  return (
    <button
      onClick={onClick}
      data-active={active ? 'true' : 'false'}
      className={`nav-btn group flex h-10 w-full items-center gap-3 rounded-lg px-3 text-sm font-medium ${
        active ? 'text-white' : 'text-ink-200/80 hover:text-ink-100'
      }`}
    >
      <Icon name={icon} size={18} className={`nav-icon shrink-0 ${active ? 'text-accent-400' : 'text-ink-200/70 group-hover:text-accent-300'}`} />
      <span className="nav-label min-w-0 flex-1 truncate text-left">{label}</span>
      {trailing}
    </button>
  );
}

export function Sidebar() {
  const { page, setPage, t, game, update } = useApp();
  return (
    <nav className="flex w-[228px] shrink-0 flex-col px-3 pb-3 pt-3">
      <ul className="flex flex-col gap-1.5">
        {ITEMS.map((item, idx) => (
          <li key={item.page} className="slide-in" style={{ ['--i' as string]: idx + 1 }}>
            <NavButton icon={item.icon} label={t(item.key)} active={page === item.page} onClick={() => setPage(item.page)} />
          </li>
        ))}
      </ul>

      <div className="slide-in mt-auto flex flex-col gap-0.5" style={{ ['--i' as string]: 7 }}>
        {game.running && (
          <NavButton
            icon="terminal"
            label={t('launch.console')}
            onClick={() => api.console.open()}
            trailing={<span className="h-2 w-2 shrink-0 rounded-full bg-accent-400" title="Minecraft läuft" />}
          />
        )}
        {update.state === 'downloading' && (
          <div className="flex h-10 items-center gap-3 px-3 text-sm text-ink-200/80">
            <Icon name="download" size={18} className="shrink-0 text-ink-200/70" />
            <span className="flex-1">{t('update.downloading')}</span>
            <span className="font-mono text-xs">{update.percent ?? 0}%</span>
          </div>
        )}
        {update.state === 'ready' && (
          <button
            onClick={() => void api.update.install()}
            className="mb-1 flex h-10 w-full items-center gap-3 rounded-lg bg-accent-400 px-3 text-sm font-semibold text-ink-950 transition-colors hover:bg-accent-300"
          >
            <Icon name="download" size={18} className="shrink-0" />
            <span className="min-w-0 flex-1 truncate text-left">{`${t('update.install')} ${shortVersion(update.version ?? '')}`}</span>
          </button>
        )}
        <NavButton icon="flag" label={t('report.nav')} onClick={openReport} />
        <NavButton icon="settings" label={t('nav.settings')} active={page === 'settings'} onClick={() => setPage('settings')} />
        <div className="my-2 h-px bg-white/[0.06]" />
        <AccountMenu />
        <div className="px-3 pt-2 text-[11px] text-ink-200/50">v{APP_VERSION}</div>
      </div>
    </nav>
  );
}
