/**
 * Eingebaute Modpack-Icons: Renderings der Blockbench-Modelle in tools/pack-icons (siehe tools/pack-icons.cjs)
 * auf einer Kachel in der Themefarbe. Die Schluessel (grass, diamond, ...) bleiben gleich, damit gespeicherte Modpacks
 * ihr Icon behalten. Die Bilder behalten ihre Farben (Gruen bleibt Gruen), nur die Kachel folgt der Themefarbe.
 */
import { useEffect, useState } from 'react';
import { tintedUrl } from '../tint';

const IMAGES = import.meta.glob('../assets/pack-icons/*.png', { eager: true, query: '?url', import: 'default' }) as Record<string, string>;
const image = (key: string) => IMAGES[`../assets/pack-icons/${key}.png`];

export const ICON_KEYS = ['deu', 'grass', 'diamond', 'sword', 'pickaxe', 'tnt', 'creeper', 'ender', 'package'];

export function InstanceIcon({ icon, size = 48, className = '' }: { icon: string; size?: number; className?: string }) {
  const key = ICON_KEYS.includes(icon) ? icon : 'deu';
  const href = useThemedImage(key === 'deu' ? image(key) : undefined) ?? image(key);
  return (
    <svg width={size} height={size} viewBox="0 0 48 48" className={className}>
      {/* schlichte Kachel: dunkel mit einem Hauch Themefarbe, ohne Verlauf und Rand */}
      <rect width="48" height="48" rx="12" style={{ fill: 'rgb(var(--c-ink-900))' }} />
      <rect width="48" height="48" rx="12" fillOpacity=".16" style={{ fill: 'rgb(var(--c-accent-400))' }} />
      <image href={href} x="8" y="8" width="32" height="32" />
    </svg>
  );
}

/** Das DeuClient-Zeichen (Schluessel "deu") folgt der Themefarbe, die Minecraft-Bilder behalten ihre Farben */
function useThemedImage(url: string | undefined): string | undefined {
  const [out, setOut] = useState<string>();
  useEffect(() => {
    if (!url) return;
    let alive = true;
    const run = () => void tintedUrl(url).then((u) => alive && setOut(u)).catch(() => undefined);
    run();
    window.addEventListener('deu-theme', run);
    return () => {
      alive = false;
      window.removeEventListener('deu-theme', run);
    };
  }, [url]);
  return out;
}
