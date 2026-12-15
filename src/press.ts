/**
 * Dezentes Druck-Feedback fuer jeden Knopf der Oberflaeche: beim Druecken federt er kurz ein (CSS-Klasse .press).
 * Grosse Flaechen (Karten) bewegen sich nur minimal. Ein einziger Listener am Fenster, kein Eingriff in die Komponenten.
 */
const SELECTOR = 'button, [role="button"], [role="tab"], summary';

window.addEventListener(
  'pointerdown',
  (e) => {
    if (e.button !== 0) return;
    const el = (e.target as Element | null)?.closest<HTMLElement>(SELECTOR);
    if (!el || el.matches(':disabled, [aria-disabled="true"], .nav-btn, .no-press')) return;
    const big = el.offsetWidth > 220 && el.offsetHeight > 48;
    const cls = big ? 'press-lg' : 'press';
    el.classList.remove('press', 'press-lg');
    void el.offsetWidth; // Animation neu starten, auch bei schnellen Doppelklicks
    el.classList.add(cls);
    el.addEventListener('animationend', (ev) => { if ((ev as AnimationEvent).animationName.startsWith('press')) el.classList.remove(cls); }, { once: false });
  },
  { capture: true, passive: true },
);
