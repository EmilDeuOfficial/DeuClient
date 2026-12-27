/**
 * Die Buehne: eine in Minecraft aufgebaute und fotografierte Huette, als eine Szene ueber das ganze Fenster.
 * Auf der Startseite zeigt die grosse Flaeche sie scharf, an Leisten und Raendern scheint dieselbe Szene weich
 * durch (wie Milchglas). Beide Ebenen liegen deckungsgleich und bewegen sich gemeinsam mit der Maus; Kamin und
 * Laternen flackern, Funken steigen auf.
 */
import { useEffect, useLayoutEffect, useRef } from 'react';
import stageUrl from '../assets/stage.jpg';
import blurUrl from '../assets/stage-blur.jpg';

/** die grosse Flaeche der Startseite: die Mitte der Huette sitzt in ihrer Mitte */
let stage: HTMLElement | null = null;
/** waagerechte Mitte der Szene als Anteil der Fensterbreite; bleibt auf den anderen Seiten stehen */
let middle = 0.5;
/** aktueller Versatz durch die Maus */
const shift = { x: 0, y: 0 };

/** Lage nach dem Layout, ohne laufende Bewegungen (transform): sonst springt die Szene beim Einblenden */
function layoutBox(el: HTMLElement) {
  let left = el.offsetLeft;
  let top = el.offsetTop;
  for (let n = el.offsetParent as HTMLElement | null; n; n = n.offsetParent as HTMLElement | null) {
    left += n.offsetLeft + n.clientLeft;
    top += n.offsetTop + n.clientTop;
  }
  for (let n = el.parentElement; n; n = n.parentElement) {
    left -= n.scrollLeft;
    top -= n.scrollTop;
  }
  return { left, top, width: el.offsetWidth };
}

function place() {
  const width = window.innerWidth;
  const height = window.innerHeight;
  const box = stage ? layoutBox(stage) : null;
  if (box && box.width) middle = (box.left + box.width / 2) / width;
  const x = middle * width;
  // so gross, dass auch beim Bewegen nirgends ein Rand sichtbar wird
  const w = Math.ceil(Math.max(2 * Math.max(x, width - x) + 64, ((height + 48) * 16) / 9));
  const style = document.documentElement.style;
  style.setProperty('--scene-w', `${w}px`);
  style.setProperty('--scene-left', `${Math.round(x - w / 2)}px`);
  style.setProperty('--scene-top', `${Math.round((height - (w * 9) / 16) / 2)}px`);
  if (box) {
    style.setProperty('--scene-ox', `${-box.left}px`);
    style.setProperty('--scene-oy', `${-box.top}px`);
  }
}

function move(layer: HTMLElement) {
  layer.style.transform = `translate3d(${shift.x.toFixed(2)}px, ${shift.y.toFixed(2)}px, 0)`;
}

/** eine Ebene der Szene; alle haben dieselbe Lage im Fenster */
export function Layer({ image, sharp }: { image: string; sharp?: boolean }) {
  const ref = useRef<HTMLDivElement>(null);
  useLayoutEffect(() => {
    if (ref.current) move(ref.current);
  }, []);
  // alle Ebenen flackern im selben Takt, auch wenn sie spaeter dazukommen
  const phase = useRef(`-${((performance.now() / 1000) % 3.4).toFixed(2)}s`);
  return (
    <div ref={ref} className="scene-layer">
      <img src={image} alt="" decoding="sync" draggable={false} className="h-full w-full" />
      <div className="scene-glow pointer-events-none absolute inset-0" style={{ animationDelay: phase.current }} />
      {sharp &&
        EMBERS.map(([left, size, time, start, drift], i) => (
          <span
            key={i}
            className="ember pointer-events-none absolute"
            style={{ left: `${left}%`, width: size, height: size, animationDuration: `${time}s`, animationDelay: `${start}s`, ['--drift' as string]: `${drift}px` }}
          />
        ))}
    </div>
  );
}

/** feste Lagen ueber dem Kamin: [links %, Groesse px, Dauer s, Start s, Drift px] */
const EMBERS: [number, number, number, number, number][] = [
  [67.5, 3, 7, 0, 24], [68.5, 2, 9, 1.4, -18], [69.5, 3, 8, 3.1, 30], [70.5, 2, 10, 5.2, -26], [71.5, 4, 7.5, 2.2, 14],
  [72.5, 2, 9.5, 6.4, -12], [68, 3, 8.5, 4.3, 20], [70, 2, 11, 7.7, -30], [72, 2, 8, 0.8, 34], [69, 2, 10.5, 3.8, -16],
];

/** Hintergrund hinter der ganzen Oberflaeche; fuehrt auch die Mausbewegung fuer alle Ebenen */
export function SceneBackdrop() {
  // Die Maus wird am ganzen Fenster verfolgt: ueber der Szene liegen Figur, Karten und Knoepfe.
  // Die Ebenen gleiten Bild fuer Bild zum Ziel und ruhen, sobald sie angekommen sind.
  useEffect(() => {
    let toX = 0, toY = 0, raf = 0, last = 0;
    const step = (now: number) => {
      const k = 1 - Math.exp(-Math.min(50, last ? now - last : 16) / 140);
      last = now;
      shift.x += (toX - shift.x) * k;
      shift.y += (toY - shift.y) * k;
      const there = Math.abs(toX - shift.x) < 0.05 && Math.abs(toY - shift.y) < 0.05;
      document.querySelectorAll<HTMLElement>('.scene-layer').forEach(move);
      raf = there ? 0 : requestAnimationFrame(step);
      if (there) last = 0;
    };
    const aim = (x: number, y: number) => {
      toX = x;
      toY = y;
      raf ||= requestAnimationFrame(step);
    };
    const follow = (e: MouseEvent) => aim(-(e.clientX / window.innerWidth - 0.5) * 48, -(e.clientY / window.innerHeight - 0.5) * 32);
    const rest = () => aim(0, 0);
    place();
    window.addEventListener('resize', place);
    // nach den Einlauf-Animationen steht die Startseite an ihrem Platz
    document.addEventListener('animationend', place);
    window.addEventListener('mousemove', follow);
    document.documentElement.addEventListener('mouseleave', rest);
    return () => {
      window.removeEventListener('resize', place);
      document.removeEventListener('animationend', place);
      window.removeEventListener('mousemove', follow);
      document.documentElement.removeEventListener('mouseleave', rest);
      cancelAnimationFrame(raf);
    };
  }, []);

  return (
    <div className="pointer-events-none fixed inset-0 -z-10 overflow-hidden bg-ink-950">
      <Layer image={blurUrl} />
      <div className="absolute inset-0 bg-black/50" />
    </div>
  );
}

/** die scharfe Flaeche der Startseite: ein Fenster auf dieselbe Szene */
export function SceneWindow() {
  const ref = useRef<HTMLDivElement>(null);
  useLayoutEffect(() => {
    stage = ref.current;
    place();
    const observer = new ResizeObserver(place);
    if (ref.current) observer.observe(ref.current);
    return () => {
      observer.disconnect();
      stage = null;
    };
  }, []);

  return (
    <div ref={ref} className="absolute inset-0 overflow-hidden">
      <div className="scene-box">
        <Layer image={stageUrl} sharp />
      </div>
      <div className="pointer-events-none absolute inset-x-0 bottom-0 h-1/2 bg-gradient-to-t from-black/75 to-transparent" />
    </div>
  );
}
