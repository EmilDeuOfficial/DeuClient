/** Mod-Loader eines Modpacks: Anzeigename und Loader-Namen fuer Modrinth */
import type { LoaderType } from '../shared/types';

export const LOADERS: LoaderType[] = ['fabric', 'quilt', 'forge', 'neoforge', 'vanilla'];

const NAMES: Record<LoaderType, string> = { vanilla: 'Vanilla', fabric: 'Fabric', quilt: 'Quilt', forge: 'Forge', neoforge: 'NeoForge' };
export const loaderName = (l: string | undefined): string => NAMES[(l as LoaderType) ?? 'vanilla'] ?? 'Vanilla';

/** Loader-Filter fuer die Modrinth-Suche (leer = kein Loader, z. B. Vanilla) */
export const searchLoader = (l: string | undefined): string => (l && l !== 'vanilla' ? l : '');

/** Loader-Namen, mit denen Mods fuer dieses Modpack laufen (Quilt laedt auch Fabric-Mods) */
export function modLoaders(l: string | undefined): string[] {
  if (l === 'quilt') return ['quilt', 'fabric'];
  return l && l !== 'vanilla' ? [l] : ['minecraft'];
}
