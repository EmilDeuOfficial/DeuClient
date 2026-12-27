/** Eigene Titelleiste für das rahmenlose Fenster: nur Fenster-Knöpfe, links optional Logo und Titel. */
import { Emblem } from './Emblem';
import { api } from '../api';
import { Icon } from './Icons';

export function TitleBar({ title = 'DeuClient', subtitle, brand = true, right }: { title?: string; subtitle?: string; brand?: boolean; right?: React.ReactNode }) {
  return (
    <header data-tauri-drag-region className="relative z-50 flex h-14 shrink-0 items-center justify-between pl-4">
      <div className="pointer-events-none flex items-center gap-3 pl-4">
        {brand && (
          <>
            <span id="brand-emblem" className="flex">
              <Emblem size={30} />
            </span>
            <span className="ml-3 font-display text-[17px] font-bold tracking-tight text-white">{title}</span>
            {subtitle && <span className="text-xs text-ink-200/70">{subtitle}</span>}
          </>
        )}
      </div>
      <div className="no-drag flex items-center gap-1 pr-3">
        {right && <div className="mr-3">{right}</div>}
        <button
          onClick={() => api.window.minimize()}
          className="flex h-8 w-8 items-center justify-center rounded-lg text-ink-300 transition-colors duration-150 hover:bg-white/10 hover:text-white active:scale-95"
          title="Minimieren"
        >
          <Icon name="minus" size={16} />
        </button>
        <button
          onClick={() => api.window.maximize()}
          className="flex h-8 w-8 items-center justify-center rounded-lg text-ink-300 transition-colors duration-150 hover:bg-white/10 hover:text-white active:scale-95"
          title="Maximieren"
        >
          <Icon name="square" size={13} />
        </button>
        <button
          onClick={() => api.window.close()}
          className="flex h-8 w-8 items-center justify-center rounded-lg text-ink-300 transition-colors duration-150 hover:bg-red-500 hover:text-white active:scale-95"
          title="Schließen"
        >
          <Icon name="x" size={16} />
        </button>
      </div>
    </header>
  );
}
