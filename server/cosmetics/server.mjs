/**
 * Der Dienst auf dem eigenen Server (statt Cloudflare). Braucht nur Node.js 22.13 oder neuer:
 *   node server.mjs [Port]
 * Einstellungen ueber Umgebungsvariablen (alle optional):
 *   PORT       Port, Standard 8787 (wenn nicht als Argument angegeben)
 *   HOST       Standard 127.0.0.1 (nur ueber den eigenen Webserver erreichbar); 0.0.0.0 = direkt aus dem Netz
 *   TLS_CERT   Zertifikat und Schluessel (PEM-Dateien) fuer HTTPS ohne Webserver davor
 *   TLS_KEY
 *   DATA       Ordner fuer Datenbank und Geheimnis, Standard ./data neben dieser Datei
 *   ADMIN_TOKEN Zugangswort fuer /admin; ohne Angabe steht ein erzeugtes Wort in DATA/admin
 * Die Mod verbindet sich nur ueber https:// (Einrichtung siehe README).
 */
import { randomBytes } from 'node:crypto';
import { appendFileSync, existsSync, mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { database, serve } from './node.mjs';
import worker from './worker.js';

const { HOST = '127.0.0.1', TLS_CERT, TLS_KEY } = process.env;
const PORT = process.argv[2] || process.env.PORT || '8787';
const data = process.env.DATA || fileURLToPath(new URL('./data', import.meta.url));
mkdirSync(data, { recursive: true });

// Meldungen auch in eine Datei: beim Autostart sieht niemand die Konsole
for (const name of ['log', 'error']) {
  const print = console[name];
  console[name] = (message) => {
    print(message);
    try {
      appendFileSync(join(data, 'server.log'), `${new Date().toISOString()} ${message}\n`);
    } catch {
      // ohne Protokoll weiterlaufen
    }
  };
}

// Geheimnis fuer die Anmeldungen: einmal erzeugen und behalten
const secretFile = join(data, 'secret');
if (!existsSync(secretFile)) writeFileSync(secretFile, randomBytes(32).toString('hex'), { mode: 0o600 });
// Zugangswort fuer /admin (Fehlermeldungen ansehen): Umgebungsvariable ADMIN_TOKEN oder die Datei "admin" im Datenordner
const adminFile = join(data, 'admin');
if (!process.env.ADMIN_TOKEN && !existsSync(adminFile)) writeFileSync(adminFile, randomBytes(24).toString('hex'), { mode: 0o600 });
const env = {
  DB: database(join(data, 'cosmetics.db')),
  TOKEN_SECRET: readFileSync(secretFile, 'utf8').trim(),
  ADMIN_TOKEN: process.env.ADMIN_TOKEN || readFileSync(adminFile, 'utf8').trim(),
};

const tls = TLS_CERT && TLS_KEY ? { cert: readFileSync(TLS_CERT), key: readFileSync(TLS_KEY) } : undefined;
// nur wenn ausschliesslich der eigene Webserver herankommt, darf er die Adresse der Spieler vorgeben
const proxy = !tls && (HOST === '127.0.0.1' || HOST === '::1');
const server = serve(env, { tls, proxy });
server.on('error', (error) => {
  console.error(`Start nicht moeglich: ${error.message}`);
  process.exit(1);
});
server.listen(Number(PORT), HOST, () => console.log(`DeuClient-Cosmetics auf ${tls ? 'https' : 'http'}://${HOST}:${PORT}, Daten in ${data}`));

// lange nicht gesehene Spieler vergessen: beim Start und einmal am Tag
const cleanUp = () => worker.scheduled(null, env).catch((error) => console.error(`Aufraeumen: ${error.message}`));
cleanUp();
setInterval(cleanUp, 24 * 60 * 60_000).unref();

for (const signal of ['SIGINT', 'SIGTERM']) {
  process.on(signal, () => {
    server.close();
    env.DB.close();
    process.exit(0);
  });
}
