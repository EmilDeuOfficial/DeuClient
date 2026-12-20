/**
 * Online-Dienst fuer DeuClient-Cosmetics (Cloudflare Worker + D1).
 *
 * Merkt sich je Spieler, was er traegt, damit andere DeuClient-Spieler Logo, Fluegel und Capes sehen.
 * Anmeldung wie bei einem Minecraft-Server: der Client meldet sich bei Mojang mit einer eigenen Kennung an
 * ("joinServer"), der Dienst fragt Mojang, ob das stimmt. Das Zugangstoken des Spielers bleibt bei Mojang.
 *
 *   POST   /auth        { name, nonce }                         -> { uuid, token, expires }
 *   PUT    /me          { cape, wings, elytraWings, wingScale, aura } -> { ok }
 *   PUT    /me/cape     PNG (hoechstens 16 KB)                  -> { hash }
 *   DELETE /me                                                  -> { ok }
 *   POST   /players     { uuids: [..] }                         -> { players: [{ uuid, cape, wings, elytraWings, wingScale, aura, capeHash }] }
 *   GET    /cape/<uuid>                                         -> PNG
 *
 * Fehlermeldungen (ohne Anmeldung, je Adresse hoechstens 5 pro Stunde):
 *   GET    /report?v=&mc=&kind=&player=&lang=                   -> Formular (Webseite, zum Beispiel aus dem Spiel geoeffnet)
 *   POST   /report      { kind, title, text, version, mc, os, player, info } -> { ok }
 * Ansehen fuer den Betreiber (Umgebungsvariable ADMIN_TOKEN, als "Authorization: Bearer <Token>"):
 *   GET    /admin                                               -> Seite mit allen Meldungen
 *   GET    /admin/reports?status=open|all                       -> { reports: [..] }
 *   POST   /admin/reports/<id>   { status: "open" | "done" }    -> { ok }
 *   DELETE /admin/reports/<id>                                  -> { ok }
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

const OWNER_UUID = '095d0072-032f-4658-b8e5-aba018fa3df4';

async function putMe(request, env, uuid, now) {
  const data = await jsonBody(request);
  if (!data) return fail(400, 'bad request');
  let cape = data.cape ?? '';
  let wings = data.wings ?? '';
  if (!ITEM.test(cape) || !ITEM.test(wings)) return fail(400, 'bad request');
  // Owner-Cape und -Fluegel nur fuer den Besitzer
  if (uuid !== OWNER_UUID) {
    if (cape === 'owner') cape = '';
    if (wings === 'owner') wings = '';
  }
  const elytra = data.elytraWings ? 1 : 0;
  const aura = data.aura === false ? 0 : 1;
  // Fluegelgroesse in Prozent, wie im Kosmetik-Menue
  const scale = Number.isInteger(data.wingScale) ? Math.max(50, Math.min(150, data.wingScale)) : 100;
  const old = await env.DB.prepare('SELECT cape, wings, elytra, scale, aura, updated FROM players WHERE uuid = ?').bind(uuid).first();
  if (old && old.cape === cape && old.wings === wings && old.elytra === elytra && old.scale === scale && old.aura === aura && now - old.updated < REFRESH_MS) {
    return json({ ok: true });
  }
  await env.DB.prepare(
    'INSERT INTO players (uuid, cape, wings, elytra, scale, aura, updated) VALUES (?, ?, ?, ?, ?, ?, ?) '
    + 'ON CONFLICT(uuid) DO UPDATE SET cape = excluded.cape, wings = excluded.wings, elytra = excluded.elytra, '
    + 'scale = excluded.scale, aura = excluded.aura, updated = excluded.updated',
  ).bind(uuid, cape, wings, elytra, scale, aura, now).run();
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
      `SELECT uuid, cape, wings, elytra, scale, aura, cape_hash FROM players WHERE updated >= ? AND uuid IN (${part.map(() => '?').join(',')})`,
    ).bind(now - ACTIVE_MS, ...part).all();
    for (const row of results) {
      found.push({
        uuid: row.uuid, cape: row.cape, wings: row.wings, elytraWings: row.elytra === 1, wingScale: row.scale, aura: row.aura !== 0,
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


// ---------------------------------------------------------------------------------------------------------
// Fehlermeldungen

const REPORT_LIMIT = 5;
const REPORT_WINDOW_MS = 60 * 60_000;
const REPORT_MAX_TOTAL = 5000;
const KINDS = new Set(['launcher', 'game', 'web']);
const clip = (value, max) => String(value ?? '').slice(0, max);

/** Gekuerzte, nicht umkehrbare Kennung der Adresse des Absenders (nur zum Zaehlen) */
async function senderHash(request, env) {
  const address = request.headers.get('x-client-address') ?? request.headers.get('cf-connecting-ip') ?? '';
  return (await sign(env.TOKEN_SECRET || 'report', `address:${address}`)).slice(0, 32);
}

async function postReport(request, env, now) {
  let data;
  try {
    data = await request.json();
  } catch {
    return fail(400, 'bad request');
  }
  if (!data || typeof data !== 'object') return fail(400, 'bad request');
  const title = clip(data.title, 120).trim();
  const text = clip(data.text, 4000).trim();
  if (title.length < 3 || text.length < 5) return fail(400, 'title and text are required');
  const hash = await senderHash(request, env);
  const recent = await env.DB.prepare('SELECT COUNT(*) AS n FROM reports WHERE ip_hash = ? AND created > ?').bind(hash, now - REPORT_WINDOW_MS).first();
  if (Number(recent?.n ?? 0) >= REPORT_LIMIT) return fail(429, 'too many reports, try again later');
  const total = await env.DB.prepare('SELECT COUNT(*) AS n FROM reports').first();
  if (Number(total?.n ?? 0) >= REPORT_MAX_TOTAL) return fail(503, 'the inbox is full');
  await env.DB.prepare(
    'INSERT INTO reports (created, kind, title, text, version, mc, os, player, info, ip_hash) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)',
  ).bind(
    now,
    KINDS.has(data.kind) ? data.kind : 'web',
    title,
    text,
    clip(data.version, 40),
    clip(data.mc, 40),
    clip(data.os, 80),
    clip(data.player, 32),
    clip(data.info, 6000),
    hash,
  ).run();
  return json({ ok: true });
}

function isAdmin(request, env) {
  const match = /^Bearer (.{16,200})$/.exec(request.headers.get('authorization') ?? '');
  return Boolean(env.ADMIN_TOKEN) && Boolean(match) && sameText(match[1], String(env.ADMIN_TOKEN));
}

async function admin(request, env, pathname, method) {
  if (!isAdmin(request, env)) return fail(401, 'admin token required');
  const url = new URL(request.url);
  if (method === 'GET' && pathname === '/admin/reports') {
    const all = url.searchParams.get('status') === 'all';
    const { results } = await env.DB.prepare(
      `SELECT id, created, kind, title, text, version, mc, os, player, info, status FROM reports ${all ? '' : "WHERE status = 'open'"} ORDER BY created DESC LIMIT 200`,
    ).all();
    return json({ reports: results });
  }
  const one = /^\/admin\/reports\/(\d{1,12})$/.exec(pathname);
  if (one && method === 'DELETE') {
    await env.DB.prepare('DELETE FROM reports WHERE id = ?').bind(Number(one[1])).run();
    return json({ ok: true });
  }
  if (one && method === 'POST') {
    let data;
    try {
      data = await request.json();
    } catch {
      return fail(400, 'bad request');
    }
    if (data?.status !== 'open' && data?.status !== 'done') return fail(400, 'status must be open or done');
    await env.DB.prepare('UPDATE reports SET status = ? WHERE id = ?').bind(data.status, Number(one[1])).run();
    return json({ ok: true });
  }
  return fail(404, 'unknown');
}

/** Seiten bekommen eine strenge Content-Security-Policy: nur das eigene Skript, nur Anfragen an sich selbst */
const page = (html) =>
  new Response(html, {
    headers: {
      'content-type': 'text/html; charset=utf-8',
      'content-security-policy': "default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; connect-src 'self'; base-uri 'none'; form-action 'none'",
      'x-content-type-options': 'nosniff',
      'referrer-policy': 'no-referrer',
      'cache-control': 'no-store',
    },
  });

const STYLE = `<style>
[hidden]{display:none!important}*{box-sizing:border-box}body{margin:0;background:#0e0e10;color:#e8e9ec;font:15px/1.5 system-ui,Segoe UI,sans-serif;display:flex;justify-content:center;padding:32px 16px}
main{width:100%;max-width:760px}h1{font-size:26px;margin:0 0 4px}p.sub{margin:0 0 20px;color:#8d9099}
label{display:block;margin:14px 0 6px;font-weight:600;font-size:13px}input,textarea{width:100%;background:#19191c;color:#e8e9ec;border:1px solid #2e2e34;border-radius:8px;padding:10px 12px;font:inherit}
textarea{min-height:160px;resize:vertical}input:focus,textarea:focus{outline:none;border-color:#0aeb66}
button{background:#0aeb66;color:#08080a;border:0;border-radius:8px;padding:10px 18px;font:inherit;font-weight:700;cursor:pointer}button.ghost{background:#232327;color:#e8e9ec}
button:disabled{opacity:.5;cursor:default}.msg{margin-top:14px;min-height:22px}.ok{color:#0aeb66}.err{color:#ff6b6b}
.card{background:#131315;border:1px solid #232327;border-radius:12px;padding:16px;margin:12px 0}.card h3{margin:0 0 6px;font-size:16px}.meta{color:#8d9099;font-size:12px;margin-bottom:8px}
pre{white-space:pre-wrap;word-break:break-word;background:#0e0e10;border-radius:8px;padding:10px;font-size:12px;color:#b8bac1;max-height:220px;overflow:auto}.row{display:flex;gap:8px;margin-top:10px}
.pill{display:inline-block;border-radius:999px;padding:1px 9px;font-size:11px;background:#232327;margin-right:6px}.pill.launcher{background:#0a3d22}.pill.game{background:#3d2a0a}
</style>`;

const REPORT_PAGE = `<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>DeuClient - Report a bug</title>${STYLE}</head><body><main>
<h1 id="h"></h1><p class="sub" id="s"></p>
<label id="lt"></label><input id="t" maxlength="120" autocomplete="off">
<label id="ld"></label><textarea id="d" maxlength="4000"></textarea>
<label id="ln"></label><input id="n" maxlength="32" autocomplete="off">
<div class="row"><button id="go"></button></div><div class="msg" id="m"></div>
<script>
const q=new URLSearchParams(location.search);
const de=(q.get('lang')||navigator.language||'de').toLowerCase().startsWith('de');
const T=de?{h:'Fehler melden',s:'Beschreibe, was passiert ist und was du erwartet hast. Die Meldung geht direkt an den Entwickler.',t:'Titel',d:'Was ist passiert? Wie kann man es nachstellen?',n:'Dein Minecraft-Name (freiwillig)',go:'Senden',ok:'Danke, die Meldung ist angekommen.',bad:'Das hat nicht geklappt: ',short:'Bitte Titel und Beschreibung ausfuellen.'}
:{h:'Report a bug',s:'Describe what happened and what you expected. The report goes straight to the developer.',t:'Title',d:'What happened? How can it be reproduced?',n:'Your Minecraft name (optional)',go:'Send',ok:'Thanks, your report was sent.',bad:'That did not work: ',short:'Please fill in the title and the description.'};
document.title='DeuClient - '+T.h;h.textContent=T.h;s.textContent=T.s;lt.textContent=T.t;ld.textContent=T.d;ln.textContent=T.n;go.textContent=T.go;
n.value=(q.get('player')||'').slice(0,32);
go.onclick=async()=>{
  if(t.value.trim().length<3||d.value.trim().length<5){m.className='msg err';m.textContent=T.short;return}
  go.disabled=true;m.className='msg';m.textContent='...';
  try{
    const r=await fetch('report',{method:'POST',headers:{'content-type':'application/json'},body:JSON.stringify({kind:q.get('kind')==='launcher'?'launcher':'game',title:t.value,text:d.value,version:q.get('v')||'',mc:q.get('mc')||'',os:q.get('os')||'',player:n.value,info:''})});
    const j=await r.json().catch(()=>({}));
    if(!r.ok)throw new Error(j.error||r.status);
    m.className='msg ok';m.textContent=T.ok;t.value='';d.value='';
  }catch(e){m.className='msg err';m.textContent=T.bad+e.message}
  go.disabled=false;
};
</script></main></body></html>`;

const ADMIN_PAGE = `<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>DeuClient - Reports</title>${STYLE}</head><body><main>
<h1>Reports</h1><p class="sub">Bug reports from the launcher and the game.</p>
<div class="row" id="login"><input id="tok" type="password" placeholder="Admin token" autocomplete="off"><button id="go">Open</button></div>
<div class="row" id="bar" hidden><button class="ghost" id="all"></button><button class="ghost" id="reload">Reload</button></div>
<div class="msg" id="m"></div><div id="list"></div>
<script>
let all=false;
const el=(tag,cls,text)=>{const e=document.createElement(tag);if(cls)e.className=cls;if(text!==undefined)e.textContent=text;return e};
const token=()=>sessionStorage.getItem('tok')||'';
async function api(path,opt={}){const r=await fetch(path,{...opt,headers:{authorization:'Bearer '+token(),'content-type':'application/json'}});const j=await r.json().catch(()=>({}));if(!r.ok)throw new Error(j.error||r.status);return j}
async function load(){
  m.className='msg';m.textContent='...';
  try{
    const {reports}=await api('admin/reports?status='+(all?'all':'open'));
    login.hidden=true;bar.hidden=false;m.textContent=reports.length?'':'No reports.';
    all_btn();list.replaceChildren(...reports.map(card));
  }catch(e){login.hidden=false;bar.hidden=true;list.replaceChildren();m.className='msg err';m.textContent=e.message}
}
function all_btn(){document.getElementById('all').textContent=all?'Only open':'Show done too'}
function card(r){
  const c=el('div','card');
  const head=el('h3',null,r.title);
  const meta=el('div','meta');
  meta.append(el('span','pill '+r.kind,r.kind));
  if(r.status==='done')meta.append(el('span','pill','done'));
  meta.append(new Date(r.created).toLocaleString()+[r.version&&' | v'+r.version,r.mc&&' | MC '+r.mc,r.os&&' | '+r.os,r.player&&' | '+r.player].filter(Boolean).join(''));
  c.append(head,meta,el('pre',null,r.text));
  if(r.info)c.append(el('pre',null,r.info));
  const row=el('div','row');
  const done=el('button','ghost',r.status==='done'?'Reopen':'Mark as done');
  done.onclick=async()=>{await api('admin/reports/'+r.id,{method:'POST',body:JSON.stringify({status:r.status==='done'?'open':'done'})});load()};
  const del=el('button','ghost','Delete');
  del.onclick=async()=>{if(confirm('Delete this report?')){await api('admin/reports/'+r.id,{method:'DELETE'});load()}};
  row.append(done,del);c.append(row);return c;
}
go.onclick=()=>{sessionStorage.setItem('tok',tok.value.trim());tok.value='';load()};
tok.onkeydown=(e)=>{if(e.key==='Enter')go.click()};
document.getElementById('all').onclick=()=>{all=!all;load()};
reload.onclick=load;
if(token())load();
</script></main></body></html>`;

export async function handle(request, env, now = Date.now()) {
  const { pathname } = new URL(request.url);
  const method = request.method;
  if (method === 'GET' && pathname === '/') return json({ service: 'deuclient-cosmetics' });
  // Fehlermeldungen und Ansicht fuer den Betreiber brauchen keine Spieler-Anmeldung
  if (pathname === '/report' && method === 'GET') return page(REPORT_PAGE);
  if (pathname === '/report' && method === 'POST') return postReport(request, env, now);
  if (pathname === '/admin' && method === 'GET') return page(ADMIN_PAGE);
  if (pathname.startsWith('/admin/')) return admin(request, env, pathname, method);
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
