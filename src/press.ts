/**
 * Dezentes Druck-Feedback fuer jeden Knopf der Oberflaeche: beim Druecken federt er kurz ein.
 * Grosse Flaechen (Karten) bewegen sich nur minimal. Ein einziger Listener am Fenster, kein Eingriff in die Komponenten.
 * Laeuft ueber die Web Animations API nur auf der Eigenschaft "scale": eine CSS-Animation am Element (Einlaufen von
 * Karten und Listen) bleibt dadurch unberuehrt und startet nicht neu.
 */
const SELECTOR = 'button, [role="button"], [role="tab"], summary';
const EASE = 'cubic-bezier(0.23, 1, 0.32, 1)';

window.addEventListener(
  'pointerdown',
  (e) => {
    if (e.button !== 0) return;
    const el = (e.target as Element | null)?.closest<HTMLElement>(SELECTOR);
    if (!el || el.matches(':disabled, [aria-disabled="true"], .nav-btn, .no-press') || el.closest('.no-motion')) return;
    if (window.matchMedia('(prefers-reduced-motion: reduce)').matches) return;
    const big = el.offsetWidth > 220 && el.offsetHeight > 48;
    const dip = big ? 0.99 : 0.955;
    el.animate([{ scale: 1 }, { scale: dip, offset: 0.35 }, { scale: 1 }], { duration: big ? 300 : 260, easing: EASE });
  },
  { capture: true, passive: true },
);
