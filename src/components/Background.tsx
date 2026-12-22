/**
 * Hintergrund: die Buehnen-Szene, weichgezeichnet und abgedunkelt. Das Bild ist schon fertig weichgezeichnet
 * (kein CSS-Filter), damit die Oberflaeche beim Animieren fluessig bleibt.
 */
import blurUrl from '../assets/stage-blur.jpg';

export function Background() {
  return (
    <div className="pointer-events-none fixed inset-0 -z-10 overflow-hidden bg-ink-950">
      <img src={blurUrl} alt="" className="h-full w-full object-cover opacity-45" />
    </div>
  );
}
