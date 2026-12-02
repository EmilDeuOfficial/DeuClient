/**
 * Online-Dienst fuer DeuClient-Cosmetics (Cloudflare Worker + D1).
 *
 * Merkt sich je Spieler, was er traegt, damit andere DeuClient-Spieler Logo, Fluegel und Capes sehen.
 * Anmeldung wie bei einem Minecraft-Server: der Client meldet sich bei Mojang mit einer eigenen Kennung an
 * ("joinServer"), der Dienst fragt Mojang, ob das stimmt. Das Zugangstoken des Spielers bleibt bei Mojang.
 *
 *   POST   /auth        { name, nonce }                         -> { uuid, token, expires }
 *   PUT    /me          { cape, wings, elytraWings, wingScale } -> { ok }
 *   PUT    /me/cape     PNG (hoechstens 16 KB)                  -> { hash }
 *   DELETE /me                                                  -> { ok }
 *   POST   /players     { uuids: [..] }                         -> { players: [{ uuid, cape, wings, elytraWings, wingScale, capeHash }] }
 *   GET    /cape/<uuid>                                         -> PNG
 */

/** So lange nach der letzten Meldung gilt ein Spieler als "nutzt gerade den DeuClient" */
export const ACTIVE_MS = 8 * 60_000;
/** So lange gilt eine Anmeldung */
const TOKEN_MS = 6 * 60 * 60_000;
/** Unveraenderte Meldungen werden hoechstens so oft gespeichert (spart Schreibzugriffe) */
const REFRESH_MS = 60_000;
/** Nach dieser Zeit ohne Meldung werden Eintraege geloescht */
const FORGET_MS = 30 * 24 * 60 * 60_000;

export const MAX_CAPE_BYTES = 16 * 1024;
const MAX_QUERY = 200;
const CHUNK = 50;

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/;
const NAME = /^[A-Za-z0-9_]{1,16}$/;
/** Zufallszahl des Clients, aus der beide Seiten die Kennung bilden */
const NONCE = /^[0-9a-f]{32}$/;
const ITEM = /^[a-z0-9_-]{0,32}$/;

const json = (data, status = 200) => new Response(JSON.stringify(data), { status, headers: { 'content-type': 'application/json' } });
const fail = (status, error) => json({ error }, status);

const hex = (buffer) => [...new Uint8Array(buffer)].map((b) => b.toString(16).padStart(2, '0')).join('');

async function sign(secret, text) {
  const key = await crypto.subtle.importKey('raw', new TextEncoder().encode(secret), { name: 'HMAC', hash: 'SHA-256' }, false, ['sign']);
  return hex(await crypto.subtle.sign('HMAC', key, new TextEncoder().encode(text)));
}

function sameText(a, b) {
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return diff === 0;
}

/** UUID des angemeldeten Spielers oder null */
async function player(request, env, now) {
  const match = /^Bearer ([0-9a-f-]{36})\.(\d+)\.([0-9a-f]{64})$/.exec(request.headers.get('authorization') ?? '');
  if (!match) return null;
  const [, uuid, expires, signature] = match;
  if (Number(expires) < now) return null;
  return sameText(signature, await sign(env.TOKEN_SECRET, `${uuid}.${expires}`)) ? uuid : null;
}

/** Liest den Koerper mit Obergrenze; null, wenn er zu gross ist */
async function body(request, limit) {
  if (Number(request.headers.get('content-length') ?? 0) > limit) return null;
  const buffer = await request.arrayBuffer();
  return buffer.byteLength > limit ? null : new Uint8Array(buffer);
}

async function jsonBody(request) {
  const bytes = await body(request, 16 * 1024);
  if (!bytes) return null;
  try {
    const value = JSON.parse(new TextDecoder().decode(bytes));
    return value && typeof value === 'object' ? value : null;
  } catch {
    return null;
  }
}

/** Nur echte Capes: PNG, 64x32 oder ein Vielfaches davon */
export function isCape(bytes) {
  const signature = [137, 80, 78, 71, 13, 10, 26, 10];
  if (bytes.length < 33 || signature.some((b, i) => bytes[i] !== b)) return false;
  const view = new DataView(bytes.buffer, bytes.byteOffset, bytes.byteLength);
  if (view.getUint32(12) !== 0x49484452) return false; // IHDR
  const width = view.getUint32(16);
  const height = view.getUint32(20);
  return width >= 64 && width <= 2048 && width % 64 === 0 && height === width / 2;
}

/**
 * Kennung fuer "joinServer" aus der Zufallszahl des Clients. Mojang nimmt nur das Format echter Server an
 * (Hex-Zahl mit Vorzeichen, wie Javas BigInteger.toString(16)). Weil der Dienst die Kennung selbst per
 * SHA-256 bildet und keine fertige annimmt, kann ein fremder Server, dem ein Spieler beitritt, dessen
 * Anmeldung (SHA-1 ueber den Handshake) nicht hier wiederverwenden.
 */
export async function serverIdFor(nonce) {
  const digest = new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(`deuclient:${nonce}`))).slice(0, 20);
  const unsigned = BigInt(`0x${hex(digest)}`);
  return (digest[0] & 0x80 ? unsigned - (1n << 160n) : unsigned).toString(16);
}

async function auth(request, env, now) {
  const data = await jsonBody(request);
  if (!data || !NAME.test(data.name ?? '') || !NONCE.test(data.nonce ?? '')) return fail(400, 'bad request');
  const base = env.SESSION_URL || 'https://sessionserver.mojang.com';
  const url = `${base}/session/minecraft/hasJoined?username=${encodeURIComponent(data.name)}&serverId=${await serverIdFor(data.nonce)}`;
  const answer = await fetch(url);
  if (answer.status !== 200) return fail(401, 'not confirmed by Mojang');
  const profile = await answer.json().catch(() => null);
  const raw = String(profile?.id ?? '').toLowerCase();
  if (!/^[0-9a-f]{32}$/.test(raw)) return fail(401, 'not confirmed by Mojang');
  const uuid = `${raw.slice(0, 8)}-${raw.slice(8, 12)}-${raw.slice(12, 16)}-${raw.slice(16, 20)}-${raw.slice(20)}`;
  const expires = now + TOKEN_MS;
  return json({ uuid, token: `${uuid}.${expires}.${await sign(env.TOKEN_SECRET, `${uuid}.${expires}`)}`, expires });
}

async function putMe(request, env, uuid, now) {
  const data = await jsonBody(request);
  if (!data) return fail(400, 'bad request');
  const cape = data.cape ?? '';
  const wings = data.wings ?? '';
  if (!ITEM.test(cape) || !ITEM.test(wings)) return fail(400, 'bad request');
  const elytra = data.elytraWings ? 1 : 0;
  // Fluegelgroesse in Prozent, wie im Kosmetik-Menue
  const scale = Number.isInteger(data.wingScale) ? Math.max(50, Math.min(150, data.wingScale)) : 100;
  const old = await env.DB.prepare('SELECT cape, wings, elytra, scale, updated FROM players WHERE uuid = ?').bind(uuid).first();
  if (old && old.cape === cape && old.wings === wings && old.elytra === elytra && old.scale === scale && now - old.updated < REFRESH_MS) {
    return json({ ok: true });
  }
  await env.DB.prepare(
    'INSERT INTO players (uuid, cape, wings, elytra, scale, updated) VALUES (?, ?, ?, ?, ?, ?) '
    + 'ON CONFLICT(uuid) DO UPDATE SET cape = excluded.cape, wings = excluded.wings, elytra = excluded.elytra, '
    + 'scale = excluded.scale, updated = excluded.updated',
  ).bind(uuid, cape, wings, elytra, scale, now).run();
  return json({ ok: true });
}

async function putCape(request, env, uuid, now) {
  const bytes = await body(request, MAX_CAPE_BYTES);
  if (!bytes || !isCape(bytes)) return fail(400, 'not a cape (PNG 64x32 or a multiple, at most 16 KB)');
  const hash = hex(await crypto.subtle.digest('SHA-256', bytes)).slice(0, 16);
  const old = await env.DB.prepare('SELECT cape_hash FROM players WHERE uuid = ?').bind(uuid).first();
  if (old?.cape_hash === hash) return json({ hash }); // unveraendert: nicht noch einmal speichern
  await env.DB.prepare(
    'INSERT INTO players (uuid, cape_png, cape_hash, updated) VALUES (?, ?, ?, ?) '
    + 'ON CONFLICT(uuid) DO UPDATE SET cape_png = excluded.cape_png, cape_hash = excluded.cape_hash, updated = excluded.updated',
  ).bind(uuid, bytes, hash, now).run();
  return json({ hash });
}

async function players(request, env, now) {
  const data = await jsonBody(request);
  if (!data || !Array.isArray(data.uuids) || data.uuids.length > MAX_QUERY) return fail(400, 'bad request');
  const uuids = [...new Set(data.uuids.filter((u) => typeof u === 'string' && UUID.test(u)))];
  const found = [];
  for (let i = 0; i < uuids.length; i += CHUNK) {
    const part = uuids.slice(i, i + CHUNK);
    const { results } = await env.DB.prepare(
      `SELECT uuid, cape, wings, elytra, scale, cape_hash FROM players WHERE updated >= ? AND uuid IN (${part.map(() => '?').join(',')})`,
    ).bind(now - ACTIVE_MS, ...part).all();
    for (const row of results) {
      found.push({
        uuid: row.uuid, cape: row.cape, wings: row.wings, elytraWings: row.elytra === 1, wingScale: row.scale,
        capeHash: row.cape === 'custom' ? row.cape_hash : '',
      });
    }
  }
  return json({ players: found });
}

async function getCape(env, uuid) {
  const row = await env.DB.prepare('SELECT cape_png FROM players WHERE uuid = ?').bind(uuid).first();
  if (!row?.cape_png) return fail(404, 'no cape');
  return new Response(new Uint8Array(row.cape_png), { headers: { 'content-type': 'image/png' } });
}

export async function handle(request, env, now = Date.now()) {
  const { pathname } = new URL(request.url);
  const method = request.method;
  if (method === 'GET' && pathname === '/') return json({ service: 'deuclient-cosmetics' });
  if (!env.TOKEN_SECRET) return fail(500, 'TOKEN_SECRET is missing');
  if (method === 'POST' && pathname === '/auth') return auth(request, env, now);

  const uuid = await player(request, env, now);
  if (!uuid) return fail(401, 'sign in first');
  if (method === 'PUT' && pathname === '/me') return putMe(request, env, uuid, now);
  if (method === 'PUT' && pathname === '/me/cape') return putCape(request, env, uuid, now);
  if (method === 'DELETE' && pathname === '/me') {
    await env.DB.prepare('DELETE FROM players WHERE uuid = ?').bind(uuid).run();
    return json({ ok: true });
  }
  if (method === 'POST' && pathname === '/players') return players(request, env, now);
  const cape = /^\/cape\/([0-9a-f-]{36})$/.exec(pathname);
  if (method === 'GET' && cape && UUID.test(cape[1])) return getCape(env, cape[1]);
  return fail(404, 'unknown');
}

export default {
  fetch: (request, env) => handle(request, env).catch(() => fail(500, 'internal error')),
  /** einmal am Tag: lange nicht gesehene Spieler vergessen */
  scheduled: (event, env) => env.DB.prepare('DELETE FROM players WHERE updated < ?').bind(Date.now() - FORGET_MS).run(),
};
