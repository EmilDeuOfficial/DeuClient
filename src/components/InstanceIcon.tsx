/**
 * Eingebaute Modpack-Icons: Renderings der Blockbench-Modelle in tools/pack-icons (siehe tools/pack-icons.cjs)
 * auf einer Kachel. Die Schluessel (grass, diamond, ...) bleiben gleich, damit gespeicherte Modpacks ihr Icon behalten.
 * Das Icon ist einfarbig eingefaerbt: standardmaessig in der Themefarbe, oder in einer eigenen Farbe des Modpacks.
 */
import { useEffect, useState } from 'react';
import { useApp } from '../store';
import { DEFAULT_THEME } from '../theme';
import { cachedColorized, colorizedUrl } from '../tint';

const IMAGES = import.meta.glob('../assets/pack-icons/*.png', { eager: true, query: '?url', import: 'default' }) as Record<string, string>;
const image = (key: string) => IMAGES[`../assets/pack-icons/${key}.png`];

export const ICON_KEYS = ['deu', 'grass', 'diamond', 'sword', 'pickaxe', 'tnt', 'creeper', 'ender', 'package'];

const isHex = (c: string | undefined): c is string => !!c && /^#[0-9a-f]{6}$/i.test(c);

/** color: eigene Icon-Farbe (#rrggbb); leer = Themefarbe */
export function InstanceIcon({ icon, color, size = 48, className = '' }: { icon: string; color?: string; size?: number; className?: string }) {
  const { settings } = useApp();
  const key = ICON_KEYS.includes(icon) ? icon : 'deu';
  const custom = isHex(color) ? color : undefined;
  const hex = custom ?? (isHex(settings?.themeColor) ? settings.themeColor : DEFAULT_THEME);
  const src = image(key);
  const href = useColorized(src, hex);
  return (
    <svg width={size} height={size} viewBox="0 0 48 48" className={className}>
      {/* schlichte Kachel: dunkel mit einem Hauch der Icon-Farbe, ohne Verlauf und Rand */}
      <rect width="48" height="48" rx="12" style={{ fill: 'rgb(var(--c-ink-900))' }} />
      <rect width="48" height="48" rx="12" fillOpacity=".16" style={{ fill: custom ?? 'rgb(var(--c-accent-400))' }} />
      {href && <image href={href} x="8" y="8" width="32" height="32" />}
    </svg>
  );
}

function useColorized(url: string, hex: string): string | undefined {
  const [out, setOut] = useState<string | undefined>(() => cachedColorized(url, hex));
  useEffect(() => {
    const hit = cachedColorized(url, hex);
    if (hit) {
      setOut(hit);
      return;
    }
    let alive = true;
    void colorizedUrl(url, hex).then((u) => alive && setOut(u)).catch(() => alive && setOut(url));
    return () => {
      alive = false;
    };
  }, [url, hex]);
  return out;
}
