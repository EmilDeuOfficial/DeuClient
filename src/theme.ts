/** Themefarbe: dreht alle Gruentoene der Oberflaeche auf die gewaehlte Farbe (Helligkeit bleibt). */
export const DEFAULT_THEME = '#2eff7a';

export const THEME_PRESETS = ['#2eff7a', '#3b9dff', '#9b6bff', '#ff4d5e', '#ff8a2e', '#ffd12e', '#ff5cb8', '#2ee6d6', '#e8ecef'];

/** Ausgangsfarben; Namen wie in tailwind.config.js (CSS-Variablen --c-<name>) */
const BASE: Record<string, string> = {
  // Flaechen und Text: neutrales Grau, die Akzentfarbe folgt dem Thema (kraeftig, gesaettigt)
  'ink-950': '#08080a', 'ink-900': '#0e0e10', 'ink-850': '#131315', 'ink-800': '#19191c', 'ink-700': '#232327', 'ink-600': '#2e2e34',
  'ink-500': '#52525c', 'ink-400': '#7a7a86', 'ink-300': '#a8a8b3', 'ink-200': '#d4d4dc', 'ink-100': '#f7f7f9',
  'accent-50': '#e9fff2', 'accent-100': '#c4fcdd', 'accent-200': '#86f9b8', 'accent-300': '#43f58a', 'accent-400': '#0aeb66',
  'accent-500': '#07cc55', 'accent-600': '#05a444', 'accent-700': '#047c34',
  text: '#f0f0f4',
};

function toHsv(hex: string): [number, number, number] {
  const [r, g, b] = [1, 3, 5].map((i) => parseInt(hex.slice(i, i + 2), 16) / 255);
  const max = Math.max(r, g, b), d = max - Math.min(r, g, b);
  let h = 0;
  if (d > 0) h = max === r ? ((g - b) / d) % 6 : max === g ? (b - r) / d + 2 : (r - g) / d + 4;
  return [(h * 60 + 360) % 360, max === 0 ? 0 : d / max, max];
}

function toRgb(h: number, s: number, v: number): string {
  const f = (n: number) => {
    const k = (n + h / 60) % 6;
    return Math.round(255 * (v - v * s * Math.max(0, Math.min(k, 4 - k, 1))));
  };
  return `${f(5)} ${f(3)} ${f(1)}`;
}

export function applyTheme(color: string | undefined) {
  const hex = color && /^#[0-9a-f]{6}$/i.test(color) ? color : DEFAULT_THEME;
  const [hue, sat] = toHsv(hex);
  const grey = sat < 0.15;
  const shift = grey ? 0 : hue - toHsv(DEFAULT_THEME)[0];
  const root = document.documentElement.style;
  for (const [name, base] of Object.entries(BASE)) {
    const [h, s, v] = toHsv(base);
    root.setProperty(`--c-${name}`, toRgb((h + shift + 360) % 360, grey ? s * 0.08 : s, v));
  }
  // Bilder (Emblem, Schriftzug) mitfaerben
  root.setProperty('--theme-hue', `${Math.round(shift)}deg`);
  root.setProperty('--theme-sat', grey ? '0.1' : '1');
  window.dispatchEvent(new Event('deu-theme')); // Emblem neu einfaerben
}
