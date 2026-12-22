/** Hintergrund: die Block-Landschaft, stark weichgezeichnet und abgedunkelt. Die Glasflaechen davor lassen sie durchscheinen. */
import stageUrl from '../assets/stage.svg';

export function Background() {
  return (
    <div className="pointer-events-none fixed inset-0 -z-10 overflow-hidden bg-ink-950">
      <img src={stageUrl} alt="" className="h-full w-full scale-110 object-cover opacity-40 blur-2xl" />
    </div>
  );
}
