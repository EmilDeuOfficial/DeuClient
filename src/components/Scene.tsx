/**
 * Buehnenbild der Startseite: eine in Minecraft aufgebaute Huette. Sie folgt der Maus ein wenig (Tiefe),
 * Kamin und Laternen flackern, und ein paar Funken steigen auf. Nur transform und opacity bewegen sich.
 */
import { useRef } from 'react';
import stageUrl from '../assets/stage.jpg';

/** feste Lagen, damit die Funken beim Neuzeichnen nicht springen: [links %, Groesse px, Dauer s, Start s, Drift px] */
const EMBERS: [number, number, number, number, number][] = [
  [58, 3, 7, 0, 24], [63, 2, 9, 1.4, -18], [67, 3, 8, 3.1, 30], [71, 2, 10, 5.2, -26], [74, 4, 7.5, 2.2, 14],
  [78, 2, 9.5, 6.4, -12], [82, 3, 8.5, 4.3, 20], [66, 2, 11, 7.7, -30], [76, 2, 8, 0.8, 34], [86, 2, 10.5, 3.8, -16],
];

export function Scene() {
  const layer = useRef<HTMLDivElement>(null);

  const follow = (e: React.MouseEvent<HTMLDivElement>) => {
    const box = e.currentTarget.getBoundingClientRect();
    const x = (e.clientX - box.left) / box.width - 0.5;
    const y = (e.clientY - box.top) / box.height - 0.5;
    if (layer.current) layer.current.style.transform = `translate3d(${(-x * 16).toFixed(1)}px, ${(-y * 10).toFixed(1)}px, 0)`;
  };
  const rest = () => {
    if (layer.current) layer.current.style.transform = 'translate3d(0, 0, 0)';
  };

  return (
    <div className="absolute inset-0 overflow-hidden" onMouseMove={follow} onMouseLeave={rest}>
      <div ref={layer} className="scene-layer absolute -inset-3">
        <img src={stageUrl} alt="" draggable={false} className="h-full w-full object-cover object-bottom" />
      </div>
      <div className="scene-glow pointer-events-none absolute inset-0" />
      {EMBERS.map(([left, size, time, start, drift], i) => (
        <span
          key={i}
          className="ember pointer-events-none absolute"
          style={{ left: `${left}%`, width: size, height: size, animationDuration: `${time}s`, animationDelay: `${start}s`, ['--drift' as string]: `${drift}px` }}
        />
      ))}
      <div className="pointer-events-none absolute inset-0" style={{ background: 'radial-gradient(120% 90% at 50% 40%, transparent 55%, rgba(0,0,0,0.55))' }} />
      <div className="pointer-events-none absolute inset-x-0 bottom-0 h-1/2 bg-gradient-to-t from-black/75 to-transparent" />
    </div>
  );
}
