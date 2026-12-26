/**
 * Drehbare 3D-Vorschau eines Minecraft-Skins mit Cape und Fluegeln (keine Bibliothek).
 * Spieler und Cape sind CSS-3D, die Fluegel sind echte 3D-Modelle (Blockbench, siehe wingModel.ts) und werden von
 * wingRenderer.ts per WebGL als transparentes Canvas mit derselben Kamera darueber gezeichnet.
 * Ziehen mit der Maus dreht den Spieler. Nur Anzeige - nichts wird angelegt.
 */
import { api } from '../api';
import { useEffect, useMemo, useRef, useState } from 'react';
import { WingRenderer, fitWingZoom, loadWingAssets, wingExtent, type WingAssets, type WingLayout } from './wingRenderer';

const S = 5; // Pixel pro Skin-Pixel
const TEX = 8; // Aufloesung der Flaechen-Bilder pro Skin-Pixel

/** Kamera der CSS-Szene: perspective des Containers, Lage der Szenenmitte (top) und Neigung nach vorn */
const SCENE = { perspective: 800, originY: 0.52, tiltX: 0 };
/** Cape in Skin-Pixeln: Groesse w x h x t, Mittelpunkt z (negativ = hinten), Neigung um die Oberkante (pivotY) */
const CAPE = { w: 10, h: 16, t: 1, z: -2.9, tilt: -7, pivotY: -8 };

type Face = 'top' | 'bottom' | 'right' | 'front' | 'left' | 'back';
interface Part { id: string; w: number; h: number; d: number; u: number; v: number; x: number; y: number; hat?: boolean; mirror?: boolean }

/** Mittelpunkte relativ zur Mitte des Spielers (x nach rechts, y nach unten, Skin-Pixel) */
const PARTS: Part[] = [
  { id: 'head', w: 8, h: 8, d: 8, u: 0, v: 0, x: 0, y: -12, hat: true },
  { id: 'body', w: 8, h: 12, d: 4, u: 16, v: 16, x: 0, y: -2 },
  { id: 'rarm', w: 4, h: 12, d: 4, u: 40, v: 16, x: -6, y: -2 },
  { id: 'larm', w: 4, h: 12, d: 4, u: 32, v: 48, x: 6, y: -2, mirror: true },
  { id: 'rleg', w: 4, h: 12, d: 4, u: 0, v: 16, x: -2, y: 10 },
  { id: 'lleg', w: 4, h: 12, d: 4, u: 16, v: 48, x: 2, y: 10, mirror: true },
];

/** Lage jeder Flaeche im Skin (Standard-Layout einer Box) */
function rect(p: Part, f: Face): [number, number, number, number] {
  const { u, v, w, h, d } = p;
  switch (f) {
    case 'top': return [u + d, v, w, d];
    case 'bottom': return [u + d + w, v, w, d];
    case 'right': return [u, v + d, d, h];
    case 'front': return [u + d, v + d, w, h];
    case 'left': return [u + d + w, v + d, d, h];
    default: return [u + d + w + d, v + d, w, h];
  }
}

const FACES: Face[] = ['top', 'bottom', 'right', 'front', 'left', 'back'];

/** Welt der Fluegel im WebGL-Canvas: dieselben Masse wie die CSS-Szene (Koerperteile verdecken die Fluegel nur im Tiefenpuffer) */
const WING_LAYOUT: WingLayout = { unit: S, ...SCENE, parts: PARTS, cape: CAPE };

/** Fremde Bilder (Skin von textures.minecraft.net) kommen ueber das Backend als data:-URL, sonst "verschmutzt" das Canvas */
const remoteImages = new Map<string, Promise<string>>();

function loadImage(src?: string): Promise<HTMLImageElement | null> {
  return new Promise((resolve) => {
    if (!src) return resolve(null);
    const show = (url: string) => {
      const img = new Image();
      img.onload = () => resolve(img);
      img.onerror = () => resolve(null);
      img.src = url;
    };
    if (/^https:\/\//i.test(src)) {
      let p = remoteImages.get(src);
      if (!p) {
        p = api.app.imageData(src);
        remoteImages.set(src, p);
      }
      p.then(show, () => {
        remoteImages.delete(src);
        resolve(null);
      });
    } else {
      show(src);
    }
  });
}

/** Skin als 64x64-Canvas; ohne Skin ein einfacher Platzhalter */
function makeSkin(img: HTMLImageElement | null): HTMLCanvasElement {
  const c = document.createElement('canvas');
  c.width = 64;
  c.height = 64;
  const ctx = c.getContext('2d')!;
  ctx.imageSmoothingEnabled = false;
  if (img) {
    ctx.drawImage(img, 0, 0);
    // alte 64x32-Skins: linke Gliedmassen = gespiegelte rechte
    if (img.height === 32) {
      ctx.drawImage(img, 40, 16, 16, 16, 32, 48, 16, 16);
      ctx.drawImage(img, 0, 16, 16, 16, 16, 48, 16, 16);
    }
  } else {
    const fill = (col: string, x: number, y: number, w: number, h: number) => { ctx.fillStyle = col; ctx.fillRect(x, y, w, h); };
    fill('#c58d6a', 0, 0, 32, 16);
    // Gesicht und Haare, damit der Platzhalter nicht wie ein leerer Klotz aussieht
    fill('#3b2a1c', 8, 0, 8, 8);
    fill('#3b2a1c', 0, 8, 32, 3);
    fill('#ffffff', 9, 11, 2, 1);
    fill('#ffffff', 13, 11, 2, 1);
    fill('#4b3bb0', 10, 11, 1, 1);
    fill('#4b3bb0', 13, 11, 1, 1);
    fill('#8a5a44', 11, 14, 2, 1);
    fill('#2a7f9e', 16, 16, 24, 16);
    fill('#c58d6a', 40, 16, 16, 16);
    fill('#243b5e', 0, 16, 16, 16);
    fill('#c58d6a', 32, 48, 16, 16);
    fill('#243b5e', 16, 48, 16, 16);
  }
  return c;
}

function faceUrl(skin: HTMLCanvasElement, p: Part, f: Face): string {
  const [sx, sy, w, h] = rect(p, f);
  const c = document.createElement('canvas');
  c.width = w * TEX;
  c.height = h * TEX;
  const ctx = c.getContext('2d')!;
  ctx.imageSmoothingEnabled = false;
  ctx.drawImage(skin, sx, sy, w, h, 0, 0, w * TEX, h * TEX);
  if (p.hat) {
    const [hx, hy] = [sx + 32, sy]; // Hut-Ebene liegt 32 Pixel rechts davon
    ctx.drawImage(skin, hx, hy, w, h, 0, 0, w * TEX, h * TEX);
  }
  return c.toDataURL('image/png');
}

/**
 * Die CSS-Figur wird groesser aufgebaut und wieder verkleinert: Chromium rastert 3D-Ebenen in ihrer Layout-Groesse,
 * beim Hochskalieren (scale3d > 1) wurde die Figur sonst unscharf.
 */
const SHARP = 3;
const U = S * SHARP;

function faceStyle(p: Part, f: Face): React.CSSProperties {
  const [, , w, h] = rect(p, f);
  const fw = w * U, fh = h * U;
  const t: Record<Face, string> = {
    front: `translateZ(${(p.d / 2) * U}px)`,
    back: `rotateY(180deg) translateZ(${(p.d / 2) * U}px)`,
    right: `rotateY(-90deg) translateZ(${(p.w / 2) * U}px)`,
    left: `rotateY(90deg) translateZ(${(p.w / 2) * U}px)`,
    top: `rotateX(90deg) translateZ(${(p.h / 2) * U}px)`,
    bottom: `rotateX(-90deg) translateZ(${(p.h / 2) * U}px)`,
  };
  return { position: 'absolute', width: fw, height: fh, left: -fw / 2, top: -fh / 2, transform: t[f], backgroundSize: '100% 100%', imageRendering: 'pixelated' };
}


/** Ausschnitte der Cape-Textur im 64x32-Raster: Aussenseite und die vier Kanten */
const CAPE_UV = { out: [1, 1, 10, 16], l: [0, 1, 1, 16], r: [11, 1, 1, 16], t: [1, 0, 10, 1], b: [11, 0, 10, 1] } as const;
type CapeImages = Record<keyof typeof CAPE_UV, string>;

function capeImages(img: HTMLImageElement): CapeImages {
  const k = Math.max(1, Math.round(img.width / 64));
  const cut = ([x, y, w, h]: readonly number[]) => {
    const c = document.createElement('canvas');
    c.width = w * k;
    c.height = h * k;
    const ctx = c.getContext('2d')!;
    ctx.imageSmoothingEnabled = k > 1;
    ctx.drawImage(img, x * k, y * k, w * k, h * k, 0, 0, w * k, h * k);
    return c.toDataURL('image/png');
  };
  return Object.fromEntries(Object.entries(CAPE_UV).map(([key, uv]) => [key, cut(uv)])) as CapeImages;
}

/** Cape als duenner Quader (1 Skin-Pixel dick): Aussenseite mit Motiv, Innenseite dunkel, Kanten aus der Textur */
function capeFaces(urls: CapeImages) {
  const T = CAPE.t * U, W = CAPE.w * U, H = CAPE.h * U;
  const face = (key: string, w: number, h: number, transform: string, style: React.CSSProperties) => (
    <div key={key} style={{ position: 'absolute', width: w, height: h, left: -w / 2, top: -h / 2, transform, ...style }} />
  );
  const tex = (url: string) => ({ backgroundImage: `url(${url})`, backgroundSize: '100% 100%' });
  const img = tex(urls.out);
  return [
    face('out', W, H, `rotateY(180deg) translateZ(${T / 2}px)`, img),
    face('in', W, H, `translateZ(${T / 2}px)`, { ...img, filter: 'brightness(0.45)' }),
    face('l', T, H, `rotateY(-90deg) translateZ(${W / 2}px)`, tex(urls.l)),
    face('r', T, H, `rotateY(90deg) translateZ(${W / 2}px)`, tex(urls.r)),
    face('t', W, T, `rotateX(90deg) translateZ(${H / 2}px)`, tex(urls.t)),
    face('b', W, T, `rotateX(-90deg) translateZ(${H / 2}px)`, tex(urls.b)),
  ];
}

/** Zeichnet die 3D-Fluegel als transparentes Canvas ueber der CSS-Szene (siehe wingRenderer.ts). Ohne WebGL bleibt es leer. */
function WingsCanvas({ assets, angle, zoom, cape, originY, size }: { assets: WingAssets; angle: number; zoom: number; cape: boolean; originY: number; size: number }) {
  const canvasRef = useRef<HTMLCanvasElement>(null);
  const rendererRef = useRef<WingRenderer | null>(null);
  // aktueller Zustand fuer die Animationsschleife, ohne sie bei jeder Drehung neu zu starten
  const live = useRef({ angle, zoom, cape, originY, size });
  useEffect(() => { live.current = { angle, zoom, cape, originY, size }; });

  useEffect(() => {
    if (!canvasRef.current) return;
    const r = new WingRenderer(canvasRef.current, WING_LAYOUT);
    rendererRef.current = r;
    return () => { r.dispose(); rendererRef.current = null; };
  }, []);

  useEffect(() => {
    const r = rendererRef.current;
    if (!r || !r.ok) return;
    r.setModel(assets); // gibt Puffer und Textur des vorigen Modells frei
    let raf = 0;
    const loop = (ms: number) => {
      r.render({ ...live.current, ticks: ms / 50 }); // 20 Ticks pro Sekunde wie im Spiel
      raf = requestAnimationFrame(loop);
    };
    raf = requestAnimationFrame(loop);
    return () => { cancelAnimationFrame(raf); r.setModel(null); };
  }, [assets]);

  return <canvas ref={canvasRef} style={{ position: 'absolute', inset: 0, width: '100%', height: '100%', pointerEvents: 'none', zIndex: 1 }} />;
}

export function Player3D({ skinUrl, cape, wings, height = 230, scale = 1, bare = false, spin = false, startAngle = 200, reserve, shadow = false, wingScale = 1 }: {
  /** Fluegelgroesse wie im Spiel eingestellt */
  wingScale?: number;
  skinUrl?: string; cape: string; wings: string;
  /** Hoehe der Buehne in Pixeln */
  height?: number;
  /** Vergroesserung des Spielers (die Buehne muss entsprechend hoch sein) */
  scale?: number;
  /** ohne Hintergrund und Knoepfe (Startseite) */
  bare?: boolean;
  /** dreht sich langsam, solange niemand zieht */
  spin?: boolean;
  startAngle?: number;
  /** mit Fluegeln: oben und unten so viele Pixel freihalten und Spieler samt Fluegeln dazwischen einpassen */
  reserve?: { top: number; bottom: number };
  /** weicher Schatten unter den Fuessen */
  shadow?: boolean;
}) {
  const [faces, setFaces] = useState<Record<string, string>>({});
  const [capeTex, setCapeTex] = useState<CapeImages | null>(null);
  const [angle, setAngle] = useState(startAngle);
  const [wingAssets, setWingAssets] = useState<WingAssets | null>(null);
  const [box, setBox] = useState({ w: 268, h: 230 });
  const boxRef = useRef<HTMLDivElement>(null);
  const drag = useRef<{ x: number; a: number } | null>(null);

  useEffect(() => {
    let off = false;
    if (!wings) { setWingAssets(null); return; }
    // das vorige Modell bleibt sichtbar, bis das neue geladen ist
    loadWingAssets(wings).then((a) => { if (!off) setWingAssets(a); }).catch(() => { if (!off) setWingAssets(null); });
    return () => { off = true; };
  }, [wings]);

  useEffect(() => {
    const el = boxRef.current;
    if (!el || typeof ResizeObserver === 'undefined') return;
    const ro = new ResizeObserver(() => setBox({ w: el.clientWidth, h: el.clientHeight }));
    ro.observe(el);
    return () => ro.disconnect();
  }, []);

  // Fluegel sind breiter und hoeher als der Spieler: die ganze Szene wird verkleinert, bis alles in den Container passt.
  // Sie ragen vor allem nach oben, darum rueckt die Szenenmitte mit freizuhaltendem Rand nach unten.
  const { zoom, originY } = useMemo(() => {
    if (!wingAssets) return { zoom: scale, originY: SCENE.originY };
    if (!reserve) return { zoom: fitWingZoom(wingAssets.data, WING_LAYOUT, box.w / scale, box.h / scale, wingScale) * scale, originY: SCENE.originY };
    const { needX, up, down } = wingExtent(wingAssets.data, WING_LAYOUT, wingScale);
    const room = Math.max(1, box.h - reserve.top - reserve.bottom);
    const k = Math.max(0.3, Math.min(scale, room / (up + down), (box.w / 2) * 0.84 / needX));
    return { zoom: k, originY: (reserve.top + (room - (up + down) * k) / 2 + up * k) / box.h };
  }, [wingAssets, box, scale, wingScale, reserve?.top, reserve?.bottom]);
  /** Fuesse des Spielers (16 Skin-Pixel unter der Mitte) in Pixeln von oben */
  const feet = originY * box.h + 16 * S * zoom;

  // Startseite: der Spieler pendelt ruhig um 30 Grad nach links und rechts, statt sich im Kreis zu drehen.
  // Die Mitte ist immer die Vorderansicht. Zieht man ihn, pendelt er danach um die neue Stelle.
  const swing = useRef({ center: startAngle, phase: 0 });
  useEffect(() => {
    if (!spin) return;
    swing.current.center = 0;
    swing.current.phase = 0;
  }, [spin, wings]);
  useEffect(() => {
    if (!spin) return;
    let raf = 0;
    let last = performance.now();
    const loop = (now: number) => {
      const dt = Math.min(64, now - last);
      last = now;
      const s = swing.current;
      if (!drag.current && !document.hidden) {
        s.phase += dt * ((Math.PI * 2) / 28000); // ein Hin und Her dauert 28 Sekunden, ganz ruhig und gleichmaessig
        setAngle(s.center + 30 * Math.sin(s.phase));
      }
      raf = requestAnimationFrame(loop);
    };
    raf = requestAnimationFrame(loop);
    return () => cancelAnimationFrame(raf);
  }, [spin]);

  /** Nach dem Ziehen pendelt der Spieler um die losgelassene Stelle weiter, ohne zu springen */
  const endDrag = () => {
    if (drag.current && spin) swing.current.center = angle - 30 * Math.sin(swing.current.phase);
    drag.current = null;
  };

  useEffect(() => {
    let off = false;
    void loadImage(skinUrl).then((img) => {
      if (off) return;
      const build = (source: HTMLImageElement | null) => {
        const skin = makeSkin(source);
        const next: Record<string, string> = {};
        for (const p of PARTS) for (const f of FACES) next[`${p.id}.${f}`] = faceUrl(skin, p, f);
        return next;
      };
      try {
        setFaces(build(img));
      } catch {
        setFaces(build(null)); // Skin nicht lesbar: Platzhalter statt leerer Anzeige
      }
    });
    return () => { off = true; };
  }, [skinUrl]);

  useEffect(() => {
    let off = false;
    if (!cape) { setCapeTex(null); return; }
    void loadImage(`./cosmetics/cape/${cape}.png`).then((img) => {
      if (off || !img) return;
      setCapeTex(capeImages(img));
    });
    return () => { off = true; };
  }, [cape]);

  return (
    <div className="space-y-2">
      <div
        ref={boxRef}
        className={`relative cursor-grab select-none overflow-hidden active:cursor-grabbing ${bare ? '' : 'rounded-xl border border-white/[0.07] bg-white/[0.04]'}`}
        style={{ perspective: SCENE.perspective, height }}
        onPointerDown={(e) => { e.currentTarget.setPointerCapture?.(e.pointerId); drag.current = { x: e.clientX, a: angle }; }}
        onPointerMove={(e) => { if (drag.current) setAngle(drag.current.a + (e.clientX - drag.current.x) * 0.8); }}
        onPointerUp={() => { endDrag(); }}
        onPointerCancel={() => { endDrag(); }}
      >
        {shadow && <div className="stage-shadow pointer-events-none absolute left-1/2 -translate-x-1/2" style={{ top: feet - 6, width: 200, height: 26 }} />}
        <div style={{ position: 'absolute', left: '50%', top: `${originY * 100}%`, width: 0, height: 0, transformStyle: 'preserve-3d', transform: `scale3d(${zoom / SHARP}, ${zoom / SHARP}, ${zoom / SHARP}) rotateX(${SCENE.tiltX}deg) rotateY(${angle}deg)` }}>
          {PARTS.map((p) => (
            <div key={p.id} style={{ position: 'absolute', left: p.x * U, top: p.y * U, width: 0, height: 0, transformStyle: 'preserve-3d' }}>
              {FACES.map((f) => (
                <div key={f} style={{ ...faceStyle(p, f), backgroundImage: faces[`${p.id}.${f}`] ? `url(${faces[`${p.id}.${f}`]})` : undefined }} />
              ))}
            </div>
          ))}
          {capeTex && (
            <div style={{ position: 'absolute', left: 0, top: 0, width: 0, height: 0, transformStyle: 'preserve-3d', transformOrigin: `0px ${CAPE.pivotY * U}px`, transform: `translate3d(0, 0, ${CAPE.z * U}px) rotateX(${CAPE.tilt}deg)` }}>
              {capeFaces(capeTex)}
            </div>
          )}
        </div>
        {wingAssets && <WingsCanvas assets={wingAssets} angle={angle} zoom={zoom} originY={originY} cape={!!capeTex} size={wingScale} />}
      </div>
      {!bare && (
        <div className="flex justify-center gap-2">
          <button className="btn-ghost !px-3 !py-1 text-xs" onClick={() => setAngle(0)}>Vorne</button>
          <button className="btn-ghost !px-3 !py-1 text-xs" onClick={() => setAngle(180)}>Hinten</button>
        </div>
      )}
    </div>
  );
}
