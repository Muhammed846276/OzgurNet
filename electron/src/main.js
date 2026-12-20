const { app, BrowserWindow, ipcMain, Menu, nativeImage } = require('electron');
const net = require('net');
const fs = require('fs');
const path = require('path');
const { execFile } = require('child_process');

const PROXY_HOST = '127.0.0.1';
const PROXY_PORT = 8080;
const SPLIT = 1;
const MAX_HEADER = 65536;

let proxyServer = null;
let backupPath = null;
let state = {
  running: false,
  status: 'Bağlantı kapalı',
  warning: null,
  proxy: `${PROXY_HOST}:${PROXY_PORT}`,
  platform: process.platform,
};

function run(cmd, args = []) {
  return new Promise((resolve) => {
    execFile(cmd, args, { timeout: 12000, windowsHide: true }, (error, stdout, stderr) => {
      resolve({ code: error ? (error.code || 1) : 0, out: stdout || '', err: stderr || '' });
    });
  });
}

function broadcast() {
  for (const w of BrowserWindow.getAllWindows()) {
    if (!w.isDestroyed()) w.webContents.send('state', state);
  }
}

function setState(patch) {
  state = { ...state, ...patch };
  broadcast();
}

/* ---------------- yerel proxy ---------------- */

function parseHostPort(target, defaultPort) {
  if (target.startsWith('[')) {
    const rb = target.indexOf(']');
    if (rb > 0) {
      const host = target.slice(1, rb);
      const rest = target.slice(rb + 1);
      const port = rest.startsWith(':') ? parseInt(rest.slice(1), 10) || defaultPort : defaultPort;
      return { host, port };
    }
  }
  const idx = target.lastIndexOf(':');
  if (idx > 0 && target.indexOf(':') === idx) {
    return { host: target.slice(0, idx), port: parseInt(target.slice(idx + 1), 10) || defaultPort };
  }
  return { host: target, port: defaultPort };
}

function readHeaders(socket, callback) {
  const chunks = [];
  function onData(data) {
    chunks.push(data);
    const buf = Buffer.concat(chunks);
    const idx = buf.indexOf('\r\n\r\n');
    if (idx !== -1) {
      socket.removeListener('data', onData);
      callback(buf.subarray(0, idx + 4), buf.subarray(idx + 4));
    } else if (buf.length > MAX_HEADER) {
      socket.destroy();
    }
  }
  socket.on('data', onData);
  socket.on('error', () => {});
}

function connectRemote(host, port, callback) {
  const socket = net.createConnection({ host, port });
  let done = false;
  socket.setTimeout(30000, () => socket.destroy());
  socket.once('connect', () => { done = true; callback(null, socket); });
  socket.once('error', (e) => { if (!done) callback(e, null); });
}

function sendSplit(socket, buffer, done) {
  let off = 0;
  function step() {
    if (off >= buffer.length) return done();
    const end = Math.min(off + SPLIT, buffer.length);
    const ok = socket.write(buffer.subarray(off, end));
    off = end;
    if (ok) step(); else socket.once('drain', step);
  }
  step();
}

function tunnel(client, remote, splitFirst, initial) {
  let first = splitFirst;
  function pipe(src, dst, isClient) {
    src.on('data', (data) => {
      if (isClient && first) {
        first = false;
        sendSplit(dst, data, () => {});
      } else if (!dst.write(data)) {
        src.pause();
        dst.once('drain', () => src.resume());
      }
    });
    src.on('end', () => { try { dst.end(); } catch (_) {} });
    src.on('error', () => { try { dst.destroy(); } catch (_) {} });
  }
  pipe(client, remote, true);
  pipe(remote, client, false);
  if (initial && initial.length) sendSplit(remote, initial, () => {});
}

function handleClient(client) {
  client.setTimeout(30000, () => client.destroy());
  readHeaders(client, (headerBuf, initialBody) => {
    const text = headerBuf.toString('latin1');
    const lines = text.split('\r\n');
    const parts = (lines[0] || '').split(' ');
    if (parts.length < 2) return client.destroy();
    const method = parts[0].toUpperCase();
    const target = parts[1];

    if (method === 'CONNECT') {
      const { host, port } = parseHostPort(target, 443);
      return connectRemote(host, port, (err, remote) => {
        if (err) return client.destroy();
        client.write('HTTP/1.1 200 Connection Established\r\n\r\n');
        tunnel(client, remote, true, null);
      });
    }

    let host, port, requestPath;
    if (/^http:\/\//i.test(target)) {
      const u = new URL(target);
      host = u.hostname;
      port = u.port ? parseInt(u.port, 10) : 80;
      requestPath = (u.pathname || '/') + (u.search || '');
    } else {
      requestPath = target;
      for (const line of lines.slice(1)) {
        if (/^host:/i.test(line)) {
          const hp = parseHostPort(line.slice(5).trim(), 80);
          host = hp.host; port = hp.port;
          break;
        }
      }
    }
    if (!host) return client.destroy();

    connectRemote(host, port, (err, remote) => {
      if (err) return client.destroy();
      let req = `${method} ${requestPath} HTTP/1.1\r\n`;
      let hasHost = false;
      for (const line of lines.slice(1)) {
        if (!line) continue;
        const low = line.toLowerCase();
        if (low.startsWith('proxy-connection:') || low.startsWith('connection:')) continue;
        if (low.startsWith('host:')) hasHost = true;
        req += line + '\r\n';
      }
      if (!hasHost) req += `Host: ${host}\r\n`;
      req += 'Connection: close\r\n\r\n';
      remote.write(Buffer.from(req, 'latin1'));
      tunnel(client, remote, false, initialBody);
    });
  });
}

function startLocalProxy() {
  return new Promise((resolve, reject) => {
    const server = net.createServer(handleClient);
    server.once('error', reject);
    server.listen(PROXY_PORT, PROXY_HOST, () => {
      proxyServer = server;
      resolve();
    });
  });
}

function stopLocalProxy() {
  return new Promise((resolve) => {
    if (!proxyServer) return resolve();
    const s = proxyServer;
    proxyServer = null;
    s.close(() => resolve());
  });
}

/* ---------------- sistem proxy'si ---------------- */

const WIN_KEY = 'HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Internet Settings';

async function winGet(name) {
  const r = await run('reg', ['query', WIN_KEY, '/v', name]);
  const m = r.out.match(new RegExp(`${name}\\s+REG_\\w+\\s+(.+)`));
  return m ? m[1].trim() : null;
}

async function winSet(name, value, type) {
  await run('reg', ['add', WIN_KEY, '/v', name, '/t', type, '/d', String(value), '/f']);
}

async function winDelete(name) {
  await run('reg', ['delete', WIN_KEY, '/v', name, '/f']);
}

async function winNotify() {
  await run('rundll32', ['user32.dll,UpdatePerUserSystemParameters']);
}

async function applyWindows(backup) {
  backup.enable = await winGet('ProxyEnable');
  backup.server = await winGet('ProxyServer');
  backup.override = await winGet('ProxyOverride');
  await winSet('ProxyEnable', 1, 'REG_DWORD');
  await winSet('ProxyServer', `${PROXY_HOST}:${PROXY_PORT}`, 'REG_SZ');
  await winSet('ProxyOverride', '<local>;127.0.0.1;localhost;*.local', 'REG_SZ');
  await winNotify();
}

async function restoreWindows(backup) {
  if (backup.enable == null) await winDelete('ProxyEnable'); else await winSet('ProxyEnable', backup.enable.replace(/0x1/i, '1').replace(/0x0/i, '0'), 'REG_DWORD');
  if (backup.server == null) await winDelete('ProxyServer'); else await winSet('ProxyServer', backup.server, 'REG_SZ');
  if (backup.override == null) await winDelete('ProxyOverride'); else await winSet('ProxyOverride', backup.override, 'REG_SZ');
  await winNotify();
}

function macServices(out) {
  return out.split('\n').slice(1).map(s => s.trim()).filter(s => s && !s.startsWith('*'));
}

function macParse(out) {
  return {
    enabled: /Enabled:\s+Yes/i.test(out),
    host: (out.match(/Server:\s*(.+)/) || [])[1]?.trim() || '',
    port: parseInt((out.match(/Port:\s*(\d+)/) || [])[1] || '0', 10),
  };
}

async function macRun(args, admin = false) {
  let r = await run('networksetup', args);
  if (r.code === 0 || !admin) return r;
  const quoted = ['networksetup', ...args].map(a => `'${a.replace(/'/g, `'\\''`)}'`).join(' ');
  const script = `do shell script "${quoted.replace(/\\/g, '\\\\').replace(/"/g, '\\"')}" with administrator privileges`;
  return run('osascript', ['-e', script]);
}

async function applyMac(backup) {
  const listed = await run('networksetup', ['-listallnetworkservices']);
  const services = macServices(listed.out);
  backup.services = [];
  let failed = false;
  for (const svc of services) {
    const web = macParse((await run('networksetup', ['-getwebproxy', svc])).out);
    const secure = macParse((await run('networksetup', ['-getsecurewebproxy', svc])).out);
    const bypass = (await run('networksetup', ['-getproxybypassdomains', svc])).out.split('\n').map(s => s.trim()).filter(Boolean);
    backup.services.push({ name: svc, web, secure, bypass });
    const cmds = [
      ['-setwebproxy', svc, PROXY_HOST, String(PROXY_PORT)],
      ['-setsecurewebproxy', svc, PROXY_HOST, String(PROXY_PORT)],
      ['-setwebproxystate', svc, 'on'],
      ['-setsecurewebproxystate', svc, 'on'],
      ['-setproxybypassdomains', svc, '<local>', '127.0.0.1', 'localhost', '*.local'],
    ];
    for (const c of cmds) {
      const r = await macRun(c, true);
      if (r.code !== 0) failed = true;
    }
  }
  return failed ? 'macOS yönetici izni isteyebilir; çıkan parolayı onaylayın.' : null;
}

async function restoreMac(backup) {
  for (const entry of backup.services || []) {
    for (const kind of ['web', 'secure']) {
      const old = entry[kind] || {};
      const setCmd = kind === 'web' ? '-setwebproxy' : '-setsecurewebproxy';
      const stateCmd = kind === 'web' ? '-setwebproxystate' : '-setsecurewebproxystate';
      if (old.host && old.enabled) await macRun([setCmd, entry.name, old.host, String(old.port || 0)], true);
      await macRun([stateCmd, entry.name, old.host && old.enabled ? 'on' : 'off'], true);
    }
    await macRun(['-setproxybypassdomains', entry.name, ...((entry.bypass || []).length ? entry.bypass : ['<local>'])], true);
  }
}

async function gsettingsGet(schema, key) {
  const r = await run('gsettings', ['get', schema, key]);
  if (r.code !== 0) return null;
  let v = r.out.trim();
  if (v.startsWith("'") && v.endsWith("'")) v = v.slice(1, -1);
  return v;
}

async function gsettingsSet(schema, key, value) {
  await run('gsettings', ['set', schema, key, value]);
}

async function applyLinux(backup) {
  const has = await run('which', ['gsettings']);
  if (has.code !== 0) return 'Bu Linux masaüstünde otomatik ayar yok; uygulama yerel proxy olarak çalışır.';
  backup.gsettings = {};
  for (const [schema, key] of [
    ['org.gnome.system.proxy', 'mode'],
    ['org.gnome.system.proxy.http', 'host'],
    ['org.gnome.system.proxy.http', 'port'],
    ['org.gnome.system.proxy.https', 'host'],
    ['org.gnome.system.proxy.https', 'port'],
    ['org.gnome.system.proxy', 'ignore-hosts'],
  ]) backup.gsettings[key] = await gsettingsGet(schema, key);
  await gsettingsSet('org.gnome.system.proxy.http', 'host', `'${PROXY_HOST}'`);
  await gsettingsSet('org.gnome.system.proxy.http', 'port', String(PROXY_PORT));
  await gsettingsSet('org.gnome.system.proxy.https', 'host', `'${PROXY_HOST}'`);
  await gsettingsSet('org.gnome.system.proxy.https', 'port', String(PROXY_PORT));
  await gsettingsSet('org.gnome.system.proxy', 'ignore-hosts', "['localhost', '127.0.0.1', '::1', '*.local']");
  await gsettingsSet('org.gnome.system.proxy', 'mode', "'manual'");
  return null;
}

async function restoreLinux(backup) {
  const g = backup.gsettings || {};
  if (!Object.keys(g).length) return;
  await gsettingsSet('org.gnome.system.proxy', 'mode', "'none'");
  const map = [
    ['org.gnome.system.proxy.http', 'host'],
    ['org.gnome.system.proxy.http', 'port'],
    ['org.gnome.system.proxy.https', 'host'],
    ['org.gnome.system.proxy.https', 'port'],
    ['org.gnome.system.proxy', 'ignore-hosts'],
  ];
  for (const [schema, key] of map) {
    const v = g[key];
    if (v == null) continue;
    await gsettingsSet(schema, key, /^\d+$/.test(String(v)) ? String(v) : `'${v}'`);
  }
  await gsettingsSet('org.gnome.system.proxy', 'mode', `'${g.mode || 'none'}'`);
}

/* ---------------- durum / backup ---------------- */

function readBackup() {
  try {
    return JSON.parse(fs.readFileSync(backupPath, 'utf8'));
  } catch (_) {
    return null;
  }
}

function writeBackup(backup) {
  try {
    backup.marker = 'OzgurNet';
    backup.savedAt = Date.now();
    fs.mkdirSync(path.dirname(backupPath), { recursive: true });
    fs.writeFileSync(backupPath, JSON.stringify(backup, null, 2));
  } catch (_) {}
}

function clearBackup() {
  try { fs.unlinkSync(backupPath); } catch (_) {}
}

async function currentIsOurs() {
  const target = `${PROXY_HOST}:${PROXY_PORT}`;
  if (process.platform === 'win32') return (await winGet('ProxyServer') || '').includes(target);
  if (process.platform === 'darwin') {
    const listed = await run('networksetup', ['-listallnetworkservices']);
    for (const svc of macServices(listed.out)) {
      const p = macParse((await run('networksetup', ['-getwebproxy', svc])).out);
      if (p.enabled && p.host === PROXY_HOST && p.port === PROXY_PORT) return true;
    }
    return false;
  }
  if (process.platform === 'linux') {
    const h = await gsettingsGet('org.gnome.system.proxy.http', 'host');
    const p = await gsettingsGet('org.gnome.system.proxy.http', 'port');
    return h === PROXY_HOST && String(p) === String(PROXY_PORT);
  }
  return false;
}

async function cleanupStale() {
  const backup = readBackup();
  if (!backup || backup.marker !== 'OzgurNet') return;
  if (await currentIsOurs()) {
    try {
      if (process.platform === 'win32') await restoreWindows(backup);
      else if (process.platform === 'darwin') await restoreMac(backup);
      else if (process.platform === 'linux') await restoreLinux(backup);
    } catch (_) {}
  }
  clearBackup();
}

async function applySystemProxy() {
  const backup = { platform: process.platform };
  let warning = null;
  try {
    if (process.platform === 'win32') await applyWindows(backup);
    else if (process.platform === 'darwin') warning = await applyMac(backup);
    else if (process.platform === 'linux') warning = await applyLinux(backup);
    else warning = 'Bu işletim sistemi için otomatik proxy ayarı yok.';
    writeBackup(backup);
  } catch (e) {
    warning = `Proxy ayarlanamadı: ${e.message}`;
  }
  return warning;
}

async function restoreSystemProxy() {
  const backup = readBackup();
  if (!backup) return;
  try {
    if (process.platform === 'win32') await restoreWindows(backup);
    else if (process.platform === 'darwin') await restoreMac(backup);
    else if (process.platform === 'linux') await restoreLinux(backup);
  } catch (e) {
    setState({ warning: `Proxy geri alınamadı: ${e.message}` });
  }
  clearBackup();
}

/* ---------------- uygulama ---------------- */

async function startVpn() {
  setState({ status: 'Açılıyor...', warning: null });
  try {
    await startLocalProxy();
  } catch (e) {
    setState({ status: `Hata: port ${PROXY_PORT} kullanılıyor`, warning: e.message });
    return;
  }
  const warning = await applySystemProxy();
  state.running = true;
  setState({ status: 'Bağlantı açık', warning });
}

async function stopVpn() {
  setState({ status: 'Kapatılıyor...' });
  await restoreSystemProxy();
  await stopLocalProxy();
  state.running = false;
  setState({ status: 'Bağlantı kapalı' });
}

let stopping = false;
async function shutdown() {
  if (stopping) return;
  stopping = true;
  try { if (state.running) await stopVpn(); } catch (_) {}
}

app.whenReady().then(async () => {
  backupPath = path.join(app.getPath('userData'), 'proxy-backup.json');
  await cleanupStale();
  Menu.setApplicationMenu(null);

  ipcMain.handle('get-state', () => state);
  ipcMain.handle('toggle', async () => {
    if (state.running) await stopVpn(); else await startVpn();
    return state;
  });

  const win = new BrowserWindow({
    width: 420,
    height: 560,
    resizable: false,
    maximizable: false,
    backgroundColor: '#101418',
    title: 'ÖzgürNet',
    icon: nativeImage.createFromPath(path.join(__dirname, '..', 'build', 'icon.png')),
    webPreferences: {
      preload: path.join(__dirname, 'preload.js'),
      contextIsolation: true,
      nodeIntegration: false,
    },
  });
  win.loadFile(path.join(__dirname, 'index.html'));

  app.on('activate', () => {
    if (BrowserWindow.getAllWindows().length === 0) {
      const w = new BrowserWindow({
        width: 420, height: 560, resizable: false, maximizable: false,
        backgroundColor: '#101418', title: 'ÖzgürNet',
        webPreferences: { preload: path.join(__dirname, 'preload.js'), contextIsolation: true, nodeIntegration: false },
      });
      w.loadFile(path.join(__dirname, 'index.html'));
    }
  });
});

app.on('before-quit', (e) => {
  if (!stopping) {
    e.preventDefault();
    shutdown().finally(() => app.quit());
  }
});

app.on('window-all-closed', () => app.quit());
