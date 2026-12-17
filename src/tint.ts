/**
 * Bilder in die Themefarbe umfaerben: pixelweise im HSV-Farbraum (Farbton aus dem Theme, Saettigung angehoben,
 * Weiss, Grau und Dunkel bleiben). Der CSS-Filter hue-rotate machte aus Gruen bei Rot ein blasses Rosa.
 */
function rgbToHsv(r: number, g: number, b: number): [number, number, number] {
  const max = Math.max(r, g, b);
  const min = Math.min(r, g, b);
  const d = max - min;
  let h = 0;
  if (d > 0) h = max === r ? ((g - b) / d) % 6 : max === g ? (b - r) / d + 2 : (r - g) / d + 4;
  return [(h * 60 + 360) % 360, max === 0 ? 0 : d / max, max / 255];
}

function hsvToRgb(h: number, s: number, v: number): [number, number, number] {
  const f = (n: number) => {
    const k = (n + h / 60) % 6;
    return Math.round(255 * (v - v * s * Math.max(0, Math.min(k, 4 - k, 1))));
  };
  return [f(5), f(3), f(1)];
}

/** Farbton-Verschiebung und Saettigung des aktuellen Themes (siehe theme.ts) */
export function themeShift(): { hue: number; sat: number } {
  const style = getComputedStyle(document.documentElement);
  return {
    hue: parseFloat(style.getPropertyValue('--theme-hue')) || 0,
    sat: parseFloat(style.getPropertyValue('--theme-sat')) || 1,
  };
}


/** Faerbt die Pixel eines ImageData um (veraendert es direkt) */
export function recolor(image: ImageData, hue: number, sat: number): void {
  const d = image.data;
  for (let i = 0; i < d.length; i += 4) {
    if (d[i + 3] === 0) continue;
    const [h, s, v] = rgbToHsv(d[i], d[i + 1], d[i + 2]);
    if (s < 0.12) continue; // Weiss und Grau (Innenflaeche, Glanz) bleiben
    const colorful = Math.min(1, s * 1.18); // kraeftiger als die Vorlage
    const [r, g, b] = hsvToRgb((h + hue + 360) % 360, Math.min(0.97, colorful) * sat, Math.min(1, v * 0.93));
    d[i] = r;
    d[i + 1] = g;
    d[i + 2] = b;
  }
}

/** Bild als Data-URL in der Themefarbe; ohne Theme-Aenderung kommt die Original-URL zurueck */
const cache = new Map<string, string>();
export async function tintedUrl(url: string): Promise<string> {
  const { hue, sat } = themeShift();
  if (Math.abs(hue) < 0.5 && sat >= 0.99) return url;
  const key = `${url}|${Math.round(hue)}|${sat}`;
  const hit = cache.get(key);
  if (hit) return hit;
  const img = await new Promise<HTMLImageElement>((resolve, reject) => {
    const el = new Image();
    el.onload = () => resolve(el);
    el.onerror = reject;
    el.src = url;
  });
  const canvas = document.createElement('canvas');
  canvas.width = img.naturalWidth;
  canvas.height = img.naturalHeight;
  const ctx = canvas.getContext('2d', { willReadFrequently: true });
  if (!ctx) return url;
  ctx.drawImage(img, 0, 0);
  const data = ctx.getImageData(0, 0, canvas.width, canvas.height);
  recolor(data, hue, sat);
  ctx.putImageData(data, 0, 0);
  const out = canvas.toDataURL('image/png');
  cache.set(key, out);
  return out;
}

/**
 * Bild auf eine bestimmte Farbe umfaerben (Modpack-Icons): jeder farbige Pixel bekommt den Farbton der Zielfarbe,
 * Helligkeit und Abstufungen bleiben. Weiss, Grau und Dunkel bleiben wie sie sind. Bei Grau als Zielfarbe wird entsaettigt.
 */
export function recolorTo(image: ImageData, hex: string): void {
  const [r0, g0, b0] = [1, 3, 5].map((i) => parseInt(hex.slice(i, i + 2), 16));
  const [hue, hs] = rgbToHsv(r0, g0, b0);
  const satK = hs < 0.15 ? 0.1 : 1;
  const d = image.data;
  for (let i = 0; i < d.length; i += 4) {
    if (d[i + 3] === 0) continue;
    const [, s, v] = rgbToHsv(d[i], d[i + 1], d[i + 2]);
    if (s < 0.12) continue;
    const [r, g, b] = hsvToRgb(hue, Math.min(0.97, Math.min(1, s * 1.18)) * satK, Math.min(1, v * 0.93));
    d[i] = r;
    d[i + 1] = g;
    d[i + 2] = b;
  }
}

const colorized = new Map<string, string>();
const keyOf = (url: string, hex: string) => `${url}|${hex.toLowerCase()}`;
/** Schon berechnetes Bild (damit ein Icon beim ersten Zeichnen nicht kurz in der falschen Farbe steht) */
export const cachedColorized = (url: string, hex: string): string | undefined => colorized.get(keyOf(url, hex));

export async function colorizedUrl(url: string, hex: string): Promise<string> {
  const key = keyOf(url, hex);
  const hit = colorized.get(key);
  if (hit) return hit;
  const img = await new Promise<HTMLImageElement>((resolve, reject) => {
    const el = new Image();
    el.onload = () => resolve(el);
    el.onerror = reject;
    el.src = url;
  });
  const canvas = document.createElement('canvas');
  canvas.width = img.naturalWidth;
  canvas.height = img.naturalHeight;
  const ctx = canvas.getContext('2d', { willReadFrequently: true });
  if (!ctx) return url;
  ctx.drawImage(img, 0, 0);
  const data = ctx.getImageData(0, 0, canvas.width, canvas.height);
  recolorTo(data, hex);
  ctx.putImageData(data, 0, 0);
  const out = canvas.toDataURL('image/png');
  colorized.set(key, out);
  return out;
}
