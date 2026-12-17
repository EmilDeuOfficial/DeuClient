/** Dialog zum Erstellen und Bearbeiten eines Modpacks (Name, Icon, Loader, Minecraft-Version). */
import { useEffect, useState } from 'react';
import type { Instance, LoaderType, McVersion } from '../../shared/types';
import { api } from '../api';
import { Modal, Toggle } from '../components/Common';
import { ColorInput, Select } from '../components/Controls';
import { Icon } from '../components/Icons';
import { ICON_KEYS, InstanceIcon } from '../components/InstanceIcon';
import { useApp } from '../store';
import { LOADERS, loaderName } from '../loaders';
import { THEME_PRESETS } from '../theme';

export function InstanceEditor({ open, instance, onClose }: { open: boolean; instance: Instance | null; onClose: () => void }) {
  const { t, toast, settings } = useApp();
  const [name, setName] = useState('');
  const [icon, setIcon] = useState('grass');
  const [iconColor, setIconColor] = useState(''); // leer = Themefarbe
  const [mcVersion, setMcVersion] = useState('26.4');
  const [loader, setLoader] = useState<LoaderType>('fabric');
  const [noDeu, setNoDeu] = useState(false);
  const [snapshots, setSnapshots] = useState(false);
  const [versions, setVersions] = useState<McVersion[]>([]);
  // Minecraft-Versionen, die der gewaehlte Loader unterstuetzt (leer = noch nicht geladen)
  const [loaderGames, setLoaderGames] = useState<Set<string>>(new Set());
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    if (!open) return;
    setName(instance?.name ?? '');
    setIcon(instance?.icon ?? 'grass');
    setIconColor(instance?.iconColor ?? '');
    setMcVersion(instance?.mcVersion ?? '26.4');
    setLoader(instance?.loader ?? 'fabric');
    setNoDeu(!!instance?.noDeu);
  }, [open, instance]);

  useEffect(() => {
    if (!open) return;
    void api.versions.list(snapshots).then(setVersions).catch(() => setVersions([]));
  }, [open, snapshots]);

  useEffect(() => {
    if (!open || loader === 'vanilla') {
      setLoaderGames(new Set());
      return;
    }
    let alive = true;
    setLoaderGames(new Set());
    void api.versions.loader(loader).then((v) => alive && setLoaderGames(new Set(v))).catch(() => undefined);
    return () => {
      alive = false;
    };
  }, [open, loader]);

  // Alle Minecraft-Versionen anzeigen (auch alte); was der gewählte Loader nicht kennt, wird markiert und lässt sich nicht erstellen
  const options = versions;
  const supported = (id: string) => loader === 'vanilla' || loaderGames.size === 0 || loaderGames.has(id);

  const themeHex = /^#[0-9a-f]{6}$/i.test(settings?.themeColor ?? '') ? (settings?.themeColor as string) : '#2eff7a';
  // eigene Farbe = nicht leer und keine der Schnellfarben
  const customColor = iconColor !== '' && !THEME_PRESETS.includes(iconColor.toLowerCase());

  const save = async () => {
    setSaving(true);
    try {
      if (instance) await api.instances.update(instance.id, { name, icon, iconColor, mcVersion, loader, noDeu: loader === 'fabric' && noDeu });
      else await api.instances.create({ name, icon, iconColor, mcVersion, loader, noDeu: loader === 'fabric' && noDeu });
      toast(`${name || 'Instanz'} ✓`, 'success');
      onClose();
    } catch (e) {
      toast((e as Error).message, 'error');
    } finally {
      setSaving(false);
    }
  };

  return (
    <Modal open={open} onClose={onClose} title={instance ? t('inst.edit') : t('inst.new')}>
      <div className="space-y-5 p-6">
        <div>
          <label className="label">{t('inst.name')}</label>
          <input className="input" value={name} onChange={(e) => setName(e.target.value)} placeholder="Mein Survival" autoFocus />
        </div>
        <div>
          <label className="label">{t('inst.icon')}</label>
          <div className="flex flex-wrap gap-2">
            {ICON_KEYS.map((k) => (
              <button
                key={k}
                onClick={() => setIcon(k)}
                className={`rounded-xl border-2 p-1.5 transition ${icon === k ? 'border-accent-400 bg-white/[0.05]' : 'border-transparent hover:border-white/20'}`}
              >
                <InstanceIcon icon={k} color={iconColor} size={36} />
              </button>
            ))}
          </div>
        </div>
        <div>
          <div className="mb-1.5 flex items-baseline justify-between">
            <label className="label !mb-0">{t('inst.iconColor')}</label>
            <span className="text-xs text-ink-200/70">{iconColor === '' ? t('inst.iconColorTheme') : iconColor.toUpperCase()}</span>
          </div>
          <div className="flex flex-wrap items-center gap-2">
            {/* erste Farbe: die Themefarbe (Standard), folgt dem Theme */}
            <button
              title={t('inst.iconColorTheme')}
              aria-label={t('inst.iconColorTheme')}
              onClick={() => setIconColor('')}
              className={`flex h-8 w-8 items-center justify-center rounded-lg border-2 text-ink-950 transition ${iconColor === '' ? 'border-white' : 'border-transparent hover:border-white/30'}`}
              style={{ background: themeHex }}
            >
              <Icon name="sparkle" size={14} />
            </button>
            {THEME_PRESETS.map((c) => (
              <button
                key={c}
                title={c}
                aria-label={c}
                onClick={() => setIconColor(c)}
                className={`h-8 w-8 rounded-lg border-2 transition ${iconColor.toLowerCase() === c ? 'border-white' : 'border-transparent hover:border-white/30'}`}
                style={{ background: c }}
              />
            ))}
            {/* eigene Farbe: Regenbogen, solange keine eigene gewaehlt ist */}
            <ColorInput compact rainbow={!customColor} className={customColor ? '!border-2 !border-white' : '!border-transparent'} value={customColor ? iconColor : themeHex} onChange={setIconColor} />
          </div>
        </div>
        <div>
          <label className="label">{t('inst.loader')}</label>
          <div className="grid grid-cols-2 gap-2 sm:grid-cols-3">
            {LOADERS.map((l) => (
              <button
                key={l}
                disabled={!!instance?.isDefault}
                onClick={() => setLoader(l)}
                className={`rounded-xl border px-4 py-3 text-left transition disabled:opacity-50 ${loader === l ? 'border-accent-400/70 bg-white/[0.05]' : 'border-white/10 hover:border-white/25'}`}
              >
                <div className="font-bold">{loaderName(l)}</div>
                <div className="text-xs text-ink-200/80">{l === 'fabric' ? t('inst.loaderFabricHint') : l === 'vanilla' ? t('inst.loaderVanillaHint') : t('inst.loaderModsHint')}</div>
              </button>
            ))}
          </div>
        </div>
        {loader === 'fabric' && !instance?.isDefault && (
          <label className="flex cursor-pointer items-center justify-between gap-4 rounded-xl border border-white/10 px-4 py-3">
            <div>
              <div className="font-bold">DeuClient-Mods einbauen</div>
              <div className="text-xs text-ink-200/80">DeuCore, HUD, Discord, Scout und Leistungs-Mods (Sodium, Lithium, FerriteCore, ImmediatelyFast, EntityCulling). Ausschalten für ein reines Mod-Modpack mit eigenen Mods.</div>
            </div>
            <Toggle checked={!noDeu} onChange={(v) => setNoDeu(!v)} />
          </label>
        )}
        <div>
          <div className="mb-1.5 flex items-center justify-between">
            <label className="label !mb-0">{t('inst.version')}</label>
            <label className="flex items-center gap-2 text-xs text-ink-200/90">
              {t('inst.snapshots')} <Toggle checked={snapshots} onChange={setSnapshots} />
            </label>
          </div>
          <Select
            value={mcVersion}
            onChange={setMcVersion}
            disabled={!!instance?.isDefault}
            options={[
              ...(options.some((v) => v.id === mcVersion) ? [] : [{ value: mcVersion, label: mcVersion }]),
              ...options.map((v) => ({ value: v.id, label: v.id, sub: !supported(v.id) ? t('np.unsupported') : v.type === 'snapshot' ? 'Snapshot' : undefined })),
            ]}
          />
          {!supported(mcVersion) && (
            <div className="mt-2 text-xs font-semibold text-amber-300">
              {loaderName(loader)}: {t('np.unsupported')} ({mcVersion})
            </div>
          )}
        </div>
        <div className="flex justify-end gap-2 pt-2">
          <button className="btn-ghost" onClick={onClose}>{t('inst.cancel')}</button>
          <button className="btn-accent" onClick={save} disabled={saving || !name.trim() || !supported(mcVersion)}>
            <Icon name="check" size={15} /> {instance ? t('inst.save') : t('inst.create')}
          </button>
        </div>
      </div>
    </Modal>
  );
}
