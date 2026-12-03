/**
 * Hintergrund: ruhiges Dunkel mit sehr weichem Farbschimmer in der Themefarbe (oben) und einer leichten
 * Abdunklung zu den Raendern. Nichts bewegt sich, nichts blinkt.
 */
export function Background() {
  return (
    <div className="pointer-events-none fixed inset-0 -z-10 bg-ink-950">
      <div
        className="absolute inset-0"
        style={{
          background:
            'radial-gradient(900px 520px at 58% -10%, rgb(var(--c-accent-500) / 0.13), transparent 70%),' +
            'radial-gradient(760px 520px at -5% 105%, rgb(var(--c-accent-700) / 0.14), transparent 70%)',
        }}
      />
      <div className="absolute inset-0" style={{ background: 'radial-gradient(ellipse at 50% 45%, transparent 55%, rgba(0,0,0,0.42) 100%)' }} />
    </div>
  );
}
