/** Dateien aus dem Explorer in ein Modpack ziehen: Ziele, Anzeige und Rückmeldung */
import { useEffect, useRef, useState, type DragEvent, type HTMLAttributes } from 'react';
import type { AddFilesResult, ContentType } from '../../shared/types';
import { api } from '../api';
import { useApp } from '../store';
import { Icon } from './Icons';

const hasFiles = (e: DragEvent | globalThis.DragEvent) => !!e.dataTransfer?.types.includes('Files');

/** Kopiert die Dateien ins Modpack und meldet, was passiert ist */
export function useAddFiles() {
  const { t, toast } = useApp();
  return async (instId: string, files: File[], prefer?: ContentType): Promise<AddFilesResult | null> => {
    try {
      const res = await api.content.addFiles(instId, files, prefer);
      if (res.added.length) toast(`${t('drop.added')}: ${res.added.map((a) => a.name).join(', ')}`, 'success');
      if (res.replaced.length) toast(`${t('drop.replaced')}: ${res.replaced.join(', ')}`, 'info');
      for (const f of res.failed) toast(`${f.name}: ${t(`drop.fail.${f.reason}`)}`, 'error');
      return res;
    } catch (e) {
      toast((e as Error).message, 'error');
      return null;
    }
  };
}

/** Das ganze Fenster als Ziel (in der Ansicht eines Modpacks) */
export function useWindowFileDrop(onFiles: (files: File[]) => void): boolean {
  const [over, setOver] = useState(false);
  const handler = useRef(onFiles);
  handler.current = onFiles;
  useEffect(() => {
    let depth = 0;
    const change = (by: number) => (e: globalThis.DragEvent) => {
      if (!hasFiles(e)) return;
      depth = Math.max(0, depth + by);
      setOver(depth > 0);
    };
    const enter = change(1);
    const leave = change(-1);
    const drop = (e: globalThis.DragEvent) => {
      depth = 0;
      setOver(false);
      const files = [...(e.dataTransfer?.files ?? [])];
      if (files.length) handler.current(files);
    };
    window.addEventListener('dragenter', enter);
    window.addEventListener('dragleave', leave);
    window.addEventListener('drop', drop);
    return () => {
      window.removeEventListener('dragenter', enter);
      window.removeEventListener('dragleave', leave);
      window.removeEventListener('drop', drop);
    };
  }, []);
  return over;
}

export function DropOverlay({ label }: { label: string }) {
  return (
    <div className="pointer-events-none fixed inset-0 z-[60] flex items-center justify-center bg-ink-950/80 p-8">
      <div className="flex h-full w-full flex-col items-center justify-center gap-3 rounded-3xl border-2 border-dashed border-accent-400/70 text-center">
        <Icon name="upload" size={40} className="text-accent-300" />
        <div className="font-display text-xl font-bold">{label}</div>
      </div>
    </div>
  );
}

/** Ein einzelnes Ziel, z. B. die Karte eines Modpacks in der Übersicht */
export function DropTarget({ onFiles, className = '', children, ...rest }: HTMLAttributes<HTMLDivElement> & { onFiles: (files: File[]) => void }) {
  const [over, setOver] = useState(false);
  return (
    <div
      {...rest}
      className={`relative ${className} ${over ? '!border-accent-400 ring-2 ring-accent-400/50' : ''}`}
      onDragOver={(e) => {
        if (!hasFiles(e)) return;
        e.preventDefault();
        setOver(true);
      }}
      onDragLeave={(e) => {
        if (!e.currentTarget.contains(e.relatedTarget as Node | null)) setOver(false);
      }}
      onDrop={(e) => {
        e.preventDefault();
        setOver(false);
        if (e.dataTransfer.files.length) onFiles([...e.dataTransfer.files]);
      }}
    >
      {children}
    </div>
  );
}
