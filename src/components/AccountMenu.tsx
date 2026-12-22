/** Konto oben rechts: Skin-Kopf + Spielername, Menü nach unten zum Wechseln/Hinzufügen/Abmelden. */
import { useEffect, useRef, useState } from 'react';
import { api } from '../api';
import { useApp } from '../store';
import { Icon } from './Icons';
import { SkinHead } from './SkinHead';

export function AccountMenu() {
  const { accounts, setAccounts, t, toast } = useApp();
  const [open, setOpen] = useState(false);
  const [busy, setBusy] = useState(false);
  const ref = useRef<HTMLDivElement>(null);
  const active = accounts.accounts.find((a) => a.uuid === accounts.activeUuid);

  // Klick außerhalb schließt das Menü
  useEffect(() => {
    const onClick = (e: MouseEvent) => {
      if (ref.current && !ref.current.contains(e.target as Node)) setOpen(false);
    };
    document.addEventListener('mousedown', onClick);
    return () => document.removeEventListener('mousedown', onClick);
  }, []);

  const login = async () => {
    setBusy(true);
    try {
      const s = await api.accounts.add();
      setAccounts(s);
      const acc = s.accounts.find((a) => a.uuid === s.activeUuid);
      toast(acc?.name ?? '', 'success');
    } catch (e) {
      toast((e as Error).message, 'error');
    } finally {
      setBusy(false);
      setOpen(false);
    }
  };

  if (!active) {
    return (
      <button onClick={login} disabled={busy} className="btn-accent h-9 whitespace-nowrap !px-3 !text-[13px]">
        <svg width="15" height="15" viewBox="0 0 23 23">
          <path fill="#f35325" d="M1 1h10v10H1z" />
          <path fill="#81bc06" d="M12 1h10v10H12z" />
          <path fill="#05a6f0" d="M1 12h10v10H1z" />
          <path fill="#ffba08" d="M12 12h10v10H12z" />
        </svg>
        {busy ? t('account.loggingIn') : t('account.login')}
      </button>
    );
  }

  return (
    <div className="relative" ref={ref}>
      <button
        onClick={() => setOpen((o) => !o)}
        className={`glass flex h-9 items-center gap-2.5 rounded-lg pl-2 pr-3 transition-colors duration-200 hover:bg-white/[0.09] ${open ? 'bg-white/[0.09]' : ''}`}
      >
        <SkinHead url={active.skinUrl} size={22} />
        <span className="max-w-[140px] truncate text-sm font-semibold text-white">{active.name}</span>
        <Icon name="chevronDown" size={14} className={`shrink-0 text-ink-200/65 transition-transform duration-200 ${open ? 'rotate-180' : ''}`} />
      </button>

      {open && (
        <div className="animate-fade-up absolute right-0 top-[calc(100%+6px)] z-50 w-60 origin-top overflow-hidden rounded-xl border border-white/[0.08] bg-ink-800 p-1.5 shadow-card">
          <div className="px-2.5 pb-1 pt-1.5 text-[11px] font-medium text-ink-200/65">{t('account.switch')}</div>
          {accounts.accounts.map((a) => (
            <div key={a.uuid} className={`group flex items-center gap-2 rounded-lg px-1 py-0.5 transition-colors ${a.uuid === active.uuid ? 'bg-white/[0.06]' : 'hover:bg-white/[0.04]'}`}>
              <button className="flex min-w-0 flex-1 items-center gap-2.5 px-1.5 py-1.5 text-left" onClick={async () => { setAccounts(await api.accounts.select(a.uuid)); setOpen(false); }}>
                <SkinHead url={a.skinUrl} size={22} />
                <span className="min-w-0 flex-1 truncate text-sm font-medium">{a.name}</span>
                {a.uuid === active.uuid && <Icon name="check" size={14} className="shrink-0 text-accent-400" />}
              </button>
              <button
                title={t('account.remove')}
                className="rounded-md p-1.5 text-ink-200/60 opacity-0 transition hover:bg-red-500/15 hover:text-red-300 group-hover:opacity-100"
                onClick={async () => setAccounts(await api.accounts.remove(a.uuid))}
              >
                <Icon name="logout" size={14} />
              </button>
            </div>
          ))}
          <div className="my-1 h-px bg-white/[0.06]" />
          <button onClick={login} disabled={busy} className="flex w-full items-center gap-2 rounded-lg px-2.5 py-2 text-sm font-medium text-ink-100 transition-colors hover:bg-white/[0.05]">
            <Icon name="plus" size={15} /> {busy ? t('account.loggingIn') : t('account.add')}
          </button>
        </div>
      )}
    </div>
  );
}
