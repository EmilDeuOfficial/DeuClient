-- ein Eintrag je Spieler: was er traegt und wann er sich zuletzt gemeldet hat
CREATE TABLE IF NOT EXISTS players (
  uuid      TEXT PRIMARY KEY,
  cape      TEXT NOT NULL DEFAULT '',
  wings     TEXT NOT NULL DEFAULT '',
  elytra    INTEGER NOT NULL DEFAULT 0,
  scale     INTEGER NOT NULL DEFAULT 100,
  cape_png  BLOB,
  cape_hash TEXT NOT NULL DEFAULT '',
  updated   INTEGER NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS players_updated ON players (updated);
