/**
 * Dienst auf dem eigenen Rechner (nur zum Testen):
 *   node server/cosmetics/local.mjs [Port]
 * Statt bei Mojang nachzufragen, bestaetigt ein Ersatz jede Anmeldung (Offline-UUID zum Namen).
 * Der Client nutzt ihn mit -Ddeuclient.service=http://127.0.0.1:<Port>
 * Fuer den echten Betrieb: server.mjs
 */
import { createHash } from 'node:crypto';
import { database, serve } from './node.mjs';

/** UUID, die Minecraft im Offline-Modus zu einem Namen bildet (ohne Striche) */
export function offlineId(name) {
  const hash = createHash('md5').update(`OfflinePlayer:${name}`).digest();
  hash[6] = (hash[6] & 0x0f) | 0x30;
  hash[8] = (hash[8] & 0x3f) | 0x80;
  return hash.toString('hex');
}

export function start(port) {
  const env = { DB: database(), TOKEN_SECRET: 'nur-zum-testen', SESSION_URL: `http://127.0.0.1:${port}/fake-mojang` };
  const fakeMojang = (url, res) => {
    if (url.pathname !== '/fake-mojang/session/minecraft/hasJoined') return false;
    const name = url.searchParams.get('username');
    res.writeHead(200, { 'content-type': 'application/json' });
    res.end(JSON.stringify({ id: offlineId(name), name }));
    return true;
  };
  const server = serve(env, { before: fakeMojang, log: console.log });
  return new Promise((resolve) => server.listen(port, '127.0.0.1', () => resolve(server)));
}

if (process.argv[1]?.endsWith('local.mjs')) {
  const port = Number(process.argv[2] ?? 8787);
  await start(port);
  console.log(`DeuClient-Cosmetics (Test) auf http://127.0.0.1:${port}`);
}
