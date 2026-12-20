const fs = require('fs');
const os = require('os');
const path = require('path');
const { spawn } = require('child_process');
const tar = require('tar');

const VERSION = '2.1.0';

async function main() {
  const base = process.env.LOCALAPPDATA || path.join(os.homedir(), 'AppData', 'Local');
  const dest = path.join(base, 'OzgurNet');
  fs.mkdirSync(dest, { recursive: true });

  const marker = path.join(dest, '.version');
  let installed = false;
  try {
    installed = fs.readFileSync(marker, 'utf8').trim() === VERSION &&
      fs.existsSync(path.join(dest, 'OzgurNet.exe'));
  } catch (_) {}

  if (!installed) {
    const payload = path.join(__dirname, 'payload.tar.gz');
    await tar.x({ file: payload, cwd: dest, strip: 1 });
    fs.writeFileSync(marker, VERSION);
  }

  const exe = path.join(dest, 'OzgurNet.exe');
  spawn(exe, [], { detached: true, stdio: 'ignore' }).unref();
}

main().catch((err) => {
  try {
    const p = path.join(os.homedir(), 'Desktop', 'OzgurNet-hata.txt');
    fs.writeFileSync(p, `ÖzgürNet kurulamadı:\n${err && err.stack ? err.stack : err}\n`);
  } catch (_) {}
});
