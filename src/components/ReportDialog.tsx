/**
 * Fehler melden: Fenster mit Titel und Beschreibung, das an den Meldedienst geschickt wird (siehe report.rs).
 * Geoeffnet ueber das Ereignis "deu-report" (Knopf in der Seitenleiste). Scheitert das Senden, kann die Meldung
 * stattdessen als vorbereitetes GitHub-Issue geoeffnet werden.
 */
import { useEffect, useState } from 'react';
import { api } from '../api';
import { useApp } from '../store';
import { APP_VERSION } from '../version';
import { Modal } from './Common';
import { Checkbox } from './Controls';
import { Icon } from './Icons';

export const openReport = () => window.dispatchEvent(new Event('deu-report'));

export function ReportDialog() {
  const { t, toast, accounts, selectedInstance } = useApp();
  const [open, setOpen] = useState(false);
  const [title, setTitle] = useState('');
  const [text, setText] = useState('');
  const [includeLog, setIncludeLog] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    const on = () => {
      setError('');
      setOpen(true);
    };
    window.addEventListener('deu-report', on);
    return () => window.removeEventListener('deu-report', on);
  }, []);

  const active = accounts.accounts.find((a) => a.uuid === accounts.activeUuid);
  const ready = title.trim().length >= 3 && text.trim().length >= 5;

  const send = async () => {
    if (!ready || busy) return;
    setBusy(true);
    setError('');
    try {
      await api.report.send({ title, text, version: APP_VERSION, mc: selectedInstance?.mcVersion ?? '', player: active?.name ?? '', includeLog });
      toast(t('report.sent'), 'success');
      setTitle('');
      setText('');
      setIncludeLog(false);
      setOpen(false);
    } catch (e) {
      setError((e as Error).message);
    } finally {
      setBusy(false);
    }
  };

  const github = () => {
    const body = `${text}\n\n---\nDeuClient ${APP_VERSION}${selectedInstance ? ` | Minecraft ${selectedInstance.mcVersion}` : ''}`;
    const url = `https://github.com/EmilDeuOfficial/DeuClient/issues/new?title=${encodeURIComponent(title)}&body=${encodeURIComponent(body.slice(0, 1500))}`;
    void api.app.openExternal(url);
  };

  return (
    <Modal open={open} onClose={() => !busy && setOpen(false)} title={t('report.title')} width={560}>
      <div className="flex flex-col gap-4 p-6">
        <p className="text-sm text-ink-200/80">{t('report.intro')}</p>
        <label className="flex flex-col gap-1.5">
          <span className="text-xs font-semibold text-ink-100">{t('report.fieldTitle')}</span>
          <input className="input" value={title} maxLength={120} onChange={(e) => setTitle(e.target.value)} placeholder={t('report.placeholderTitle')} autoFocus />
        </label>
        <label className="flex flex-col gap-1.5">
          <span className="text-xs font-semibold text-ink-100">{t('report.fieldText')}</span>
          <textarea className="input min-h-[150px] resize-y" value={text} maxLength={4000} onChange={(e) => setText(e.target.value)} placeholder={t('report.placeholderText')} />
        </label>
        <div className="flex items-center gap-3">
          <Checkbox checked={includeLog} onChange={setIncludeLog} />
          <button type="button" className="text-left text-sm text-ink-100" onClick={() => setIncludeLog(!includeLog)}>
            {t('report.log')}
          </button>
        </div>
        <p className="text-xs text-ink-200/60">{t('report.hint')}</p>
        {error && (
          <div className="rounded-lg bg-red-500/10 px-3 py-2 text-sm text-red-300">
            {error}
            <button className="ml-2 underline" onClick={github}>
              {t('report.github')}
            </button>
          </div>
        )}
        <div className="flex justify-end gap-2">
          <button className="btn-ghost" onClick={() => setOpen(false)} disabled={busy}>
            {t('report.cancel')}
          </button>
          <button className="btn-accent" onClick={send} disabled={!ready || busy}>
            <Icon name="flag" size={15} /> {busy ? t('report.sending') : t('report.send')}
          </button>
        </div>
      </div>
    </Modal>
  );
}
