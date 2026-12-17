/** Dialog zum Erstellen und Bearbeiten eines Modpacks (Name, Icon, Loader, Minecraft-Version). */
import { useEffect, useMemo, useState } from 'react';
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

  // Nur Versionen anbieten, die der gewählte Loader unterstützt
  const options = useMemo(
    () => (loader !== 'vanilla' && loaderGames.size ? versions.filter((v) => loaderGames.has(v.id)) : versions),
    [versions, loaderGames, loader],
  );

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
          <div className="mt-3 flex flex-wrap items-center gap-2">
            <span className="text-xs font-semibold text-ink-200/80">{t('inst.iconColor')}</span>
            <button onClick={() => setIconColor('')} className={`chip ${iconColor === '' ? 'chip-active' : ''}`}>
              {t('inst.iconColorTheme')}
            </button>
            {THEME_PRESETS.map((c) => (
              <button
                key={c}
                aria-label={c}
                onClick={() => setIconColor(c)}
                className={`h-7 w-7 rounded-lg border-2 transition ${iconColor.toLowerCase() === c ? 'border-white' : 'border-transparent hover:border-white/30'}`}
                style={{ background: c }}
              />
            ))}
            <ColorInput compact value={iconColor || settings?.themeColor || '#2eff7a'} onChange={setIconColor} />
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
              ...options.map((v) => ({ value: v.id, label: v.id, sub: v.type === 'snapshot' ? 'Snapshot' : undefined })),
            ]}
          />
        </div>
        <div className="flex justify-end gap-2 pt-2">
          <button className="btn-ghost" onClick={onClose}>{t('inst.cancel')}</button>
          <button className="btn-accent" onClick={save} disabled={saving || !name.trim()}>
            <Icon name="check" size={15} /> {instance ? t('inst.save') : t('inst.create')}
          </button>
        </div>
      </div>
    </Modal>
  );
}
