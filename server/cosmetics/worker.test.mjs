// Tests des Dienstes: node --test server/cosmetics/worker.test.mjs
import assert from 'node:assert/strict';
import { createServer } from 'node:http';
import { after, before, test } from 'node:test';
import { offlineId } from './local.mjs';
import { database, serve } from './node.mjs';
import worker, { ACTIVE_MS, handle, isCape, serverIdFor } from './worker.js';

let mojang;
let env;
const asked = [];

before(async () => {
  // Ersatz fuer Mojang: kennt nur die Spieler "Alex" und "Steve"
  mojang = createServer((req, res) => {
    const url = new URL(req.url, 'http://x');
    const id = url.searchParams.get('serverId');
    asked.push(id);
    const name = url.searchParams.get('username');
    // wie Mojang: nur Kennungen im Format echter Server
    if (!/^-?[0-9a-f]{1,40}$/.test(id) || (name !== 'Alex' && name !== 'Steve')) return res.writeHead(204).end();
    res.writeHead(200, { 'content-type': 'application/json' });
    res.end(JSON.stringify({ id: offlineId(name), name }));
  });
  await new Promise((resolve) => mojang.listen(0, '127.0.0.1', resolve));
  env = { DB: database(), TOKEN_SECRET: 'test', SESSION_URL: `http://127.0.0.1:${mojang.address().port}` };
});
after(() => mojang.close());

const nonce = 'a1'.repeat(16);
const call = async (method, path, { token, body, raw, now } = {}) => {
  const headers = token ? { authorization: `Bearer ${token}` } : {};
  const request = new Request(`https://example.invalid${path}`, { method, headers, body: raw ?? (body && JSON.stringify(body)) });
  const answer = await handle(request, env, now);
  const type = answer.headers.get('content-type');
  return { status: answer.status, data: type === 'application/json' ? await answer.json() : new Uint8Array(await answer.arrayBuffer()) };
};
const signIn = async (name, now) => (await call('POST', '/auth', { body: { name, nonce }, now })).data;

/** PNG-Kopf mit den angegebenen Massen (mehr prueft der Dienst nicht) */
const png = (width, height, size = 64) => {
  const bytes = new Uint8Array(size);
  bytes.set([137, 80, 78, 71, 13, 10, 26, 10, 0, 0, 0, 13, 73, 72, 68, 82]);
  new DataView(bytes.buffer).setUint32(16, width);
  new DataView(bytes.buffer).setUint32(20, height);
  return bytes;
};

test('Anmeldung nur mit Mojang-Bestaetigung', async () => {
  const alex = await signIn('Alex');
  assert.match(alex.uuid, /^[0-9a-f]{8}-/);
  assert.equal(alex.uuid.replaceAll('-', ''), offlineId('Alex'));
  assert.equal((await call('POST', '/auth', { body: { name: 'Fremd', nonce } })).status, 401);
});

test('die Kennung bildet nur der Dienst selbst: fertige Kennungen werden abgelehnt', async () => {
  const before = asked.length;
  for (const body of [{ serverId: '-5a1f' }, { serverId: 'a'.repeat(40) }, { nonce: 'a'.repeat(40) }, { nonce: 'xyz' }]) {
    assert.equal((await call('POST', '/auth', { body: { name: 'Alex', ...body } })).status, 400);
  }
  assert.equal(asked.length, before, 'Mojang wird dafuer nicht gefragt');
  await call('POST', '/auth', { body: { name: 'Alex', nonce, serverId: '-5a1f' } });
  assert.equal(asked.at(-1), await serverIdFor(nonce));
});

test('Kennung wie in der Mod (Java: BigInteger.toString(16) ueber SHA-256)', async () => {
  // Vergleichswerte mit Java berechnet, je eine positive und eine negative
  assert.equal(await serverIdFor('0'.repeat(32)), '38efff66d0898736f3a435d7d2f87d0e215a4e21');
  assert.equal(await serverIdFor('f'.repeat(32)), '-58107b1ee5bdf4c862d9c3cef0a5e4728bbccd7a');
  assert.equal(await serverIdFor('0123456789abcdef'.repeat(2)), '-29dcef5fb7623b347727c695083517688c064762');
});

test('ohne gueltige Anmeldung geht nichts', async () => {
  assert.equal((await call('PUT', '/me', { body: {} })).status, 401);
  const { token, uuid } = await signIn('Alex');
  const forged = token.replace(uuid, '00000000-0000-0000-0000-000000000000');
  assert.equal((await call('PUT', '/me', { token: forged, body: {} })).status, 401);
  assert.equal((await call('PUT', '/me', { token, body: {}, now: Date.now() + 7 * 3600_000 })).status, 401);
});

test('andere sehen, was ein Spieler traegt', async () => {
  const alex = await signIn('Alex');
  const steve = await signIn('Steve');
  assert.equal((await call('PUT', '/me', { token: alex.token, body: { cape: 'gold', wings: 'engel', elytraWings: true, wingScale: 70 } })).status, 200);
  const seen = await call('POST', '/players', { token: steve.token, body: { uuids: [alex.uuid, steve.uuid, 'kaputt'] } });
  assert.deepEqual(seen.data.players, [{ uuid: alex.uuid, cape: 'gold', wings: 'engel', elytraWings: true, wingScale: 70, capeHash: '' }]);
});

test('wer sich nicht mehr meldet, verschwindet; Abmelden loescht sofort', async () => {
  const alex = await signIn('Alex');
  const steve = await signIn('Steve');
  await call('PUT', '/me', { token: alex.token, body: { wings: 'eis' } });
  const query = (now) => call('POST', '/players', { token: steve.token, body: { uuids: [alex.uuid] }, now });
  assert.equal((await query(Date.now() + ACTIVE_MS + 1000)).data.players.length, 0);
  assert.equal((await query()).data.players.length, 1);
  await call('DELETE', '/me', { token: alex.token });
  assert.equal((await query()).data.players.length, 0);
});

test('unsinnige Werte werden abgelehnt', async () => {
  const { token } = await signIn('Alex');
  assert.equal((await call('PUT', '/me', { token, body: { cape: '../x' } })).status, 400);
  assert.equal((await call('PUT', '/me', { token, raw: 'kein json' })).status, 400);
  assert.equal((await call('POST', '/players', { token, body: { uuids: Array(201).fill('x') } })).status, 400);
});

test('eigenes Cape hochladen und laden', async () => {
  const alex = await signIn('Alex');
  const steve = await signIn('Steve');
  assert.equal(isCape(png(64, 32)), true);
  assert.equal((await call('PUT', '/me/cape', { token: alex.token, raw: png(64, 64) })).status, 400);
  assert.equal((await call('PUT', '/me/cape', { token: alex.token, raw: png(64, 32, 17 * 1024) })).status, 400);
  const cape = png(128, 64);
  const stored = await call('PUT', '/me/cape', { token: alex.token, raw: cape });
  assert.equal(stored.status, 200);
  assert.deepEqual((await call('PUT', '/me/cape', { token: alex.token, raw: cape })).data, stored.data);
  await call('PUT', '/me', { token: alex.token, body: { cape: 'custom' } });
  const seen = await call('POST', '/players', { token: steve.token, body: { uuids: [alex.uuid] } });
  assert.equal(seen.data.players[0].capeHash, stored.data.hash);
  const loaded = await call('GET', `/cape/${alex.uuid}`, { token: steve.token });
  assert.deepEqual(loaded.data, cape);
});

test('ohne Geheimnis laeuft der Dienst nicht', async () => {
  const answer = await worker.fetch(new Request('https://example.invalid/auth', { method: 'POST' }), { DB: env.DB });
  assert.equal(answer.status, 500);
});

test('als eigener Server: antwortet, begrenzt Groesse und Anzahl', async () => {
  const server = serve(env, { proxy: true, perMinute: 3 });
  await new Promise((resolve) => server.listen(0, '127.0.0.1', resolve));
  const url = `http://127.0.0.1:${server.address().port}`;
  const from = (address, options = {}) => fetch(url + (options.path ?? '/'), { ...options, headers: { 'x-forwarded-for': address, ...options.headers } });
  try {
    assert.deepEqual(await (await from('10.0.0.1')).json(), { service: 'deuclient-cosmetics' });
    const signedIn = await from('10.0.0.2', { path: '/auth', method: 'POST', body: JSON.stringify({ name: 'Alex', nonce }) });
    assert.equal(signedIn.status, 200);
    const { token } = await signedIn.json();
    const stored = await from('10.0.0.2', { path: '/me/cape', method: 'PUT', headers: { authorization: `Bearer ${token}` }, body: png(64, 32) });
    assert.equal(stored.status, 200);
    assert.equal((await from('10.0.0.3', { path: '/auth', method: 'POST', body: new Uint8Array(70 * 1024) })).status, 413);
    for (let i = 0; i < 3; i++) await from('10.0.0.4');
    assert.equal((await from('10.0.0.4')).status, 429);
    assert.equal((await from('10.0.0.5')).status, 200, 'andere Adressen sind nicht betroffen');
  } finally {
    server.close();
    server.closeAllConnections();
  }
});
