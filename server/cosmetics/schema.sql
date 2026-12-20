-- ein Eintrag je Spieler: was er traegt und wann er sich zuletzt gemeldet hat
CREATE TABLE IF NOT EXISTS players (
  uuid      TEXT PRIMARY KEY,
  cape      TEXT NOT NULL DEFAULT '',
  wings     TEXT NOT NULL DEFAULT '',
  elytra    INTEGER NOT NULL DEFAULT 0,
  scale     INTEGER NOT NULL DEFAULT 100,
  aura      INTEGER NOT NULL DEFAULT 1,
  cape_png  BLOB,
  cape_hash TEXT NOT NULL DEFAULT '',
  updated   INTEGER NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS players_updated ON players (updated);

-- Fehlermeldungen aus Launcher, Spiel und Webseite (ansehen unter /admin)
CREATE TABLE IF NOT EXISTS reports (
  id      INTEGER PRIMARY KEY AUTOINCREMENT,
  created INTEGER NOT NULL,
  kind    TEXT NOT NULL DEFAULT 'web',
  title   TEXT NOT NULL,
  text    TEXT NOT NULL,
  version TEXT NOT NULL DEFAULT '',
  mc      TEXT NOT NULL DEFAULT '',
  os      TEXT NOT NULL DEFAULT '',
  player  TEXT NOT NULL DEFAULT '',
  info    TEXT NOT NULL DEFAULT '',
  status  TEXT NOT NULL DEFAULT 'open',
  ip_hash TEXT NOT NULL DEFAULT ''
);
CREATE INDEX IF NOT EXISTS reports_created ON reports (created);
