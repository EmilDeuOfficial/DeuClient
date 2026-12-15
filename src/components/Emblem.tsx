/**
 * DeuClient-Zeichen in der Themefarbe. Der CSS-Filter hue-rotate machte aus dem Gruen bei Rot ein blasses Rosa;
 * hier wird das Bild pixelweise im HSV-Farbraum umgefaerbt (Farbton aus dem Theme, Saettigung angehoben,
 * Weiss und Dunkel bleiben), damit es so kraeftig aussieht wie der Rest der Oberflaeche.
 */
import { useEffect, useRef } from 'react';
import emblemUrl from '../assets/emblem.png';
import { recolor, themeShift } from '../tint';

let loading: Promise<HTMLImageElement> | null = null;
function loadImage(): Promise<HTMLImageElement> {
  loading ??= new Promise((resolve, reject) => {
    const img = new Image();
    img.onload = () => resolve(img);
    img.onerror = reject;
    img.src = emblemUrl;
  });
  return loading;
}

export function Emblem({ size, className = '', style }: { size: number; className?: string; style?: React.CSSProperties }) {
  const ref = useRef<HTMLCanvasElement>(null);

  useEffect(() => {
    let alive = true;
    const paint = async () => {
      const img = await loadImage().catch(() => null);
      const canvas = ref.current;
      if (!img || !canvas || !alive) return;
      const px = Math.max(1, Math.round(size * (window.devicePixelRatio || 1) * 1.5));
      canvas.width = px;
      canvas.height = px;
      const ctx = canvas.getContext('2d', { willReadFrequently: true });
      if (!ctx) return;
      ctx.clearRect(0, 0, px, px);
      // Das D hat links den Balken und rechts den Bogen: sein Schwerpunkt liegt knapp 4 % links der Bildmitte.
      // Ein kleiner Versatz nach rechts, damit es im Ring und neben dem Namen optisch mittig sitzt.
      ctx.drawImage(img, Math.round(px * 0.024), 0, px, px);
      const { hue, sat } = themeShift();
      if (Math.abs(hue) < 0.5 && sat >= 0.99) return; // Standardgruen: Bild unveraendert
      const data = ctx.getImageData(0, 0, px, px);
      recolor(data, hue, sat);
      ctx.putImageData(data, 0, 0);
    };
    void paint();
    window.addEventListener('deu-theme', paint);
    return () => {
      alive = false;
      window.removeEventListener('deu-theme', paint);
    };
  }, [size]);

  return <canvas ref={ref} role="img" aria-label="DeuClient" className={className} style={{ width: size, height: size, ...style }} />;
}
