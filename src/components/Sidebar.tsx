/** Schmale Seitenleiste: je Eintrag ein Icon mit Beschriftung darunter; unten Spielstatus, Update und Einstellungen. */
import { useApp, type Page } from '../store';
import { api } from '../api';
import { APP_VERSION, shortVersion } from '../version';
import { openReport } from './ReportDialog';
import { Icon, type IconName } from './Icons';

const ITEMS: { page: Page; icon: IconName; key: 'nav.home' | 'nav.modpacks' | 'nav.servers' | 'nav.shop' | 'nav.extras' | 'nav.settings' }[] = [
  { page: 'home', icon: 'home', key: 'nav.home' },
  { page: 'modpacks', icon: 'package', key: 'nav.modpacks' },
  { page: 'servers', icon: 'globe', key: 'nav.servers' },
  { page: 'shop', icon: 'bag', key: 'nav.shop' },
  { page: 'extras', icon: 'bolt', key: 'nav.extras' },
];

function NavButton({ icon, label, active, onClick, dot }: { icon: IconName; label: string; active?: boolean; onClick: () => void; dot?: boolean }) {
  return (
    <button
      onClick={onClick}
      title={label}
      data-active={active ? 'true' : 'false'}
      className={`group relative flex h-[58px] w-full flex-col items-center justify-center gap-1.5 rounded-xl transition duration-200 ease-out active:scale-95 ${
        active ? 'bg-white/[0.09] text-white' : 'text-ink-200/70 hover:bg-white/[0.05] hover:text-white'
      }`}
    >
      <Icon name={icon} size={19} className={`transition-transform duration-200 ease-out group-hover:-translate-y-0.5 ${active ? 'text-accent-400' : ''}`} />
      {/* lange Woerter anderer Sprachen: erst kleiner, dann umbrechen statt abschneiden */}
      <span className={`line-clamp-2 w-full px-0.5 text-center font-semibold leading-[1.15] tracking-tight [overflow-wrap:anywhere] ${label.length > 11 ? 'text-[9.5px]' : 'text-[10.5px]'}`}>{label}</span>
      {dot && <span className="absolute right-3 top-2 h-2 w-2 rounded-full bg-accent-400" />}
    </button>
  );
}

export function Sidebar() {
  const { page, setPage, t, game, update } = useApp();
  return (
    <nav className="flex w-[100px] shrink-0 flex-col items-stretch px-2 pb-2 pt-1">
      <ul className="flex flex-col gap-1">
        {ITEMS.map((item, idx) => (
          <li key={item.page} className="slide-in" style={{ ['--i' as string]: idx + 1 }}>
            <NavButton icon={item.icon} label={t(item.key)} active={page === item.page} onClick={() => setPage(item.page)} />
          </li>
        ))}
      </ul>

      <div className="slide-in mt-auto flex flex-col gap-1" style={{ ['--i' as string]: 7 }}>
        <div className="mx-3 mb-1 h-px bg-white/[0.08]" />
        {game.running && <NavButton icon="terminal" label={t('launch.console')} onClick={() => api.console.open()} dot />}
        {update.state === 'downloading' && (
          <div className="flex flex-col items-center gap-1 py-2 text-ink-200/80" title={t('update.downloading')}>
            <Icon name="download" size={18} />
            <span className="font-mono text-[10px]">{update.percent ?? 0}%</span>
          </div>
        )}
        {update.state === 'ready' && (
          <button
            onClick={() => void api.update.install()}
            title={`${t('update.install')} ${shortVersion(update.version ?? '')}`}
            className="flex h-[52px] w-full flex-col items-center justify-center gap-1 rounded-xl bg-accent-400 text-ink-950 transition-colors hover:bg-accent-300"
          >
            <Icon name="download" size={18} />
            <span className="text-[10px] font-bold">{shortVersion(update.version ?? '')}</span>
          </button>
        )}
        <NavButton icon="flag" label={t('report.nav')} onClick={openReport} />
        <NavButton icon="settings" label={t('nav.settings')} active={page === 'settings'} onClick={() => setPage('settings')} />
        <div className="pt-1 text-center text-[10px] text-ink-200/45">v{APP_VERSION}</div>
      </div>
    </nav>
  );
}
