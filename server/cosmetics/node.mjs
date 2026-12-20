/** Laesst den Dienst unter Node laufen (eigener Server und lokaler Test), ohne Zusatzpakete */
import { readFileSync } from 'node:fs';
import { createServer } from 'node:http';
import { createServer as createTlsServer } from 'node:https';
import { DatabaseSync } from 'node:sqlite';
import { handle } from './worker.js';

/** mehr schickt kein Client (das Groesste ist ein Cape mit 16 KB) */
const MAX_BODY = 64 * 1024;

/** Bildet die Teile der D1-Schnittstelle nach, die der Dienst benutzt */
export function database(file = ':memory:') {
  const db = new DatabaseSync(file);
  if (file !== ':memory:') db.exec('PRAGMA journal_mode = WAL');
  db.exec(readFileSync(new URL('./schema.sql', import.meta.url), 'utf8'));
  // Datenbanken aus aelteren Versionen bekommen die neuen Spalten nachtraeglich
  if (!db.prepare('PRAGMA table_info(players)').all().some((c) => c.name === 'aura')) db.exec('ALTER TABLE players ADD COLUMN aura INTEGER NOT NULL DEFAULT 1');
  const statement = (sql, values = []) => ({
    bind: (...next) => statement(sql, next),
    first: async () => db.prepare(sql).get(...values) ?? null,
    all: async () => ({ results: db.prepare(sql).all(...values) }),
    run: async () => db.prepare(sql).run(...values),
  });
  return { prepare: (sql) => statement(sql), close: () => db.close() };
}

/** Zaehlt Anfragen je Adresse und Minute; false = zu viele */
function limiter(perMinute) {
  let minute = 0;
  const counts = new Map();
  return (key) => {
    const now = Math.floor(Date.now() / 60_000);
    if (now !== minute) {
      minute = now;
      counts.clear();
    }
    const count = (counts.get(key) ?? 0) + 1;
    counts.set(key, count);
    return count <= perMinute;
  };
}

/**
 * HTTP(S)-Server um den Dienst.
 * @param env wie beim Worker: DB, TOKEN_SECRET, SESSION_URL (nur zum Testen)
 * @param tls { cert, key } fuer HTTPS ohne vorgeschalteten Webserver
 * @param proxy true: die Adresse des Spielers steht in X-Forwarded-For (nur hinter einem eigenen Webserver)
 * @param before eigene Antworten vor dem Dienst (Test: Ersatz fuer Mojang)
 */
export function serve(env, { tls, proxy = false, perMinute = 600, signInsPerMinute = 30, before, log } = {}) {
  const any = limiter(perMinute);
  const signIns = limiter(signInsPerMinute);
  const answerWith = async (req, res) => {
    const url = new URL(req.url, 'http://service');
    if (before?.(url, res)) return;
    // der eigene Webserver haengt die echte Adresse hinten an
    const forwarded = proxy ? String(req.headers['x-forwarded-for'] ?? '').split(',').pop().trim() : '';
    const address = forwarded || req.socket.remoteAddress;
    if (!any(address) || (url.pathname === '/auth' && !signIns(address))) {
      res.writeHead(429, { connection: 'close' }).end();
      return;
    }
    const chunks = [];
    let size = 0;
    for await (const chunk of req) {
      size += chunk.length;
      if (size > MAX_BODY) {
        res.writeHead(413, { connection: 'close' }).end();
        return;
      }
      chunks.push(chunk);
    }
    const body = size && req.method !== 'GET' && req.method !== 'HEAD' ? Buffer.concat(chunks) : undefined;
    const headers = new Headers();
    for (const name of ['authorization', 'content-type']) if (req.headers[name]) headers.set(name, req.headers[name]);
    headers.set('x-client-address', address ?? ''); // fuer die Zaehlung der Fehlermeldungen je Absender
    const answer = await handle(new Request(url, { method: req.method, headers, body }), env);
    log?.(`${req.method} ${url.pathname} ${answer.status}`);
    res.writeHead(answer.status, Object.fromEntries(answer.headers));
    res.end(Buffer.from(await answer.arrayBuffer()));
  };
  const listener = (req, res) => {
    answerWith(req, res).catch((error) => {
      console.error(`${req.method} ${req.url}: ${error.message}`);
      if (!res.headersSent) res.writeHead(500);
      res.end();
    });
  };
  const server = tls ? createTlsServer(tls, listener) : createServer(listener);
  server.requestTimeout = 15_000;
  server.headersTimeout = 10_000;
  return server;
}
