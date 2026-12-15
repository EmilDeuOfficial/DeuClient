/** Wiederverwendbare UI-Bausteine: Fortschrittsbalken, Modal, Toasts, Schalter. */
import { useEffect, useState, type ReactNode } from 'react';
import { createPortal } from 'react-dom';
import type { ProgressEvent } from '../../shared/types';
import { api } from '../api';
import { useApp } from '../store';
import { Icon } from './Icons';

/* ---------------- Fortschrittsbalken ---------------- */

export function ProgressBar({ value, className = '' }: { value: number; className?: string }) {
  const indeterminate = value < 0;
  return (
    <div className={`h-1.5 overflow-hidden rounded-full bg-white/[0.07] ${className}`}>
      <div
        className={`h-full rounded-full bg-accent-400 transition-[width] duration-300 ${
          indeterminate ? 'w-1/3 animate-[indeterminate_1.2s_ease-in-out_infinite]' : ''
        }`}
        style={indeterminate ? undefined : { width: `${Math.max(2, Math.min(100, value * 100))}%` }}
      />
    </div>
  );
}

/** Schwebende Leiste unten: Fortschritt beim Spielstart oder bei Downloads */
export function LaunchBar() {
  const { progress, download, t, game } = useApp();
  const ev: ProgressEvent | null = progress ?? download;
  if (!ev) return null;
  const error = ev.stage === 'error';
  const done = ev.stage === 'running' || ev.stage === 'done';
  return (
    <div className="animate-fade-up pointer-events-auto absolute inset-x-0 bottom-0 z-40">
      <div className={`border-t bg-ink-850 px-9 py-4 ${error ? 'border-red-400/30' : 'border-white/[0.06]'}`}>
        <div className="mb-2.5 flex items-center justify-between gap-4">
          <div className="flex min-w-0 items-center gap-2.5">
            <span className={`flex h-7 w-7 shrink-0 items-center justify-center rounded-lg ${error ? 'bg-red-500/15 text-red-300' : 'bg-white/[0.07] text-accent-400'}`}>
              <Icon name={error ? 'x' : done ? 'check' : 'download'} size={15} />
            </span>
            <div className="min-w-0">
              <div className={`truncate text-sm font-semibold ${error ? 'text-red-200' : 'text-white'}`}>{ev.text}</div>
              {ev.detail && <div className="truncate font-mono text-[11px] text-ink-200/70">{ev.detail}</div>}
            </div>
          </div>
          <div className="flex shrink-0 items-center gap-2">
            {(progress || game.running) && (
              <button className="btn-ghost !px-2.5 !py-1 text-xs" onClick={() => api.console.open()}>
                <Icon name="terminal" size={13} /> {t('launch.console')}
              </button>
            )}
            {ev.percent >= 0 && <span className="font-mono text-sm font-semibold text-ink-100">{Math.round(ev.percent * 100)}%</span>}
          </div>
        </div>
        {!error && <ProgressBar value={done ? 1 : ev.percent} />}
      </div>
    </div>
  );
}

/* ---------------- Modal ---------------- */

export function Modal({ open, onClose, title, children, width = 560 }: { open: boolean; onClose: () => void; title?: ReactNode; children: ReactNode; width?: number }) {
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => e.key === 'Escape' && onClose();
    if (open) window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [open, onClose]);
  if (!open) return null;
  // Portal: Modals liegen direkt im <body>, damit animierte Eltern-Elemente (transform) sie nicht einengen
  return createPortal(
    <div className="fixed inset-0 top-9 z-[60] flex items-center justify-center bg-black/60 p-6" onMouseDown={onClose}>
      <div
        className="animate-fade-up flex max-h-full w-full flex-col overflow-hidden rounded-2xl border border-white/[0.07] bg-ink-850 shadow-card"
        style={{ maxWidth: width }}
        onMouseDown={(e) => e.stopPropagation()}
      >
        {title && (
          <div className="flex items-center justify-between border-b border-white/[0.06] px-6 py-4">
            <div className="font-display text-lg font-semibold text-white">{title}</div>
            <button className="btn-icon !h-8 !w-8" onClick={onClose}>
              <Icon name="x" size={15} />
            </button>
          </div>
        )}
        <div className="min-h-0 flex-1 overflow-y-auto">{children}</div>
      </div>
    </div>,
    document.body,
  );
}

/* ---------------- Mod-Icon mit Platzhalter ---------------- */

/** Mod-/Projekt-Icon; fehlt es oder laedt nicht, erscheint ein Platzhalter */
export function ModIcon({ url, className = 'h-12 w-12 rounded-xl', iconSize = 20 }: { url?: string | null; className?: string; iconSize?: number }) {
  const [failed, setFailed] = useState(false);
  useEffect(() => setFailed(false), [url]);
  if (!url || failed) {
    return (
      <div className={`flex shrink-0 items-center justify-center bg-ink-700 text-ink-200/80 ${className}`}>
        <Icon name="package" size={iconSize} />
      </div>
    );
  }
  return <img src={url} alt="" className={`shrink-0 bg-ink-700 object-cover ${className}`} onError={() => setFailed(true)} draggable={false} />;
}

/* ---------------- Toasts ---------------- */

export function Toasts() {
  const { toasts } = useApp();
  return (
    <div className="pointer-events-none fixed bottom-5 right-5 z-[90] flex w-[340px] flex-col gap-2">
      {toasts.map((t) => (
        <div
          key={t.id}
          className={`animate-fade-up pointer-events-auto flex items-start gap-3 rounded-xl border px-4 py-3 text-sm shadow-card ${
            t.kind === 'error'
              ? 'border-red-400/25 bg-ink-800 text-red-200'
              : 'border-white/[0.08] bg-ink-800 text-ink-100'
          }`}
        >
          <Icon name={t.kind === 'error' ? 'x' : t.kind === 'success' ? 'check' : 'sparkle'} size={16} className={`mt-0.5 shrink-0 ${t.kind === 'success' ? 'text-accent-400' : ''}`} />
          <span className="break-words">{t.text}</span>
        </div>
      ))}
    </div>
  );
}

/* ---------------- Schalter ---------------- */

export function Toggle({ checked, onChange, disabled }: { checked: boolean; onChange: (v: boolean) => void; disabled?: boolean }) {
  return (
    <button
      disabled={disabled}
      onClick={() => onChange(!checked)}
      className={`relative h-6 w-11 shrink-0 rounded-full transition-colors duration-300 disabled:opacity-40 ${
        checked ? 'bg-accent-400' : 'bg-white/[0.12]'
      }`}
    >
      <span className={`absolute top-0.5 h-5 w-5 rounded-full bg-white shadow transition-all duration-200 ${checked ? 'left-[22px]' : 'left-0.5'}`} />
    </button>
  );
}

export function formatNumber(n: number): string {
  if (n >= 1_000_000) return `${(n / 1_000_000).toFixed(1)}M`;
  if (n >= 1_000) return `${(n / 1_000).toFixed(1)}k`;
  return String(n);
}
