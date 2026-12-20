#!/usr/bin/env python3
"""ÖzgürNet Desktop - tek tuşlu, sunucusuz DPI-bypass uygulaması.

Açılınca yerel proxy'yi başlatır, işletim sisteminin HTTP/HTTPS proxy'sini
otomatik ayarlar ve tarayıcıda Android'deki gibi AÇ/KAPAT ekranını gösterir.
Harici bağımlılık yoktur; Python 3 standart kütüphanesi yeterlidir.
"""
import atexit
import ctypes
import json
import os
import platform
import re
import shutil
import signal
import socket
import subprocess
import sys
import threading
import time
import webbrowser
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import urlsplit

PROXY_HOST = "127.0.0.1"
PROXY_PORT = int(os.environ.get("OZGURNET_PROXY_PORT", "8080"))
CONTROL_PORT = int(os.environ.get("OZGURNET_CONTROL_PORT", "8081"))
SPLIT = 1
BUFSIZE = 16384
TIMEOUT = 30
STATE_DIR = Path.home() / ".ozgurnet"
BACKUP_FILE = STATE_DIR / "proxy-backup.json"


def log(msg):
    print(msg, flush=True)


def parse_hostport(target, default_port):
    if target.startswith("["):
        rb = target.find("]")
        if rb != -1:
            host = target[1:rb]
            rest = target[rb + 1:]
            if rest.startswith(":"):
                try:
                    return host, int(rest[1:])
                except ValueError:
                    return host, default_port
            return host, default_port
    if ":" in target:
        host, p = target.rsplit(":", 1)
        try:
            return host, int(p)
        except ValueError:
            return target, default_port
    return target, default_port


def recv_headers(conn):
    data = b""
    while b"\r\n\r\n" not in data:
        chunk = conn.recv(4096)
        if not chunk:
            break
        data += chunk
        if len(data) > 65536:
            raise ValueError("header too large")
    return data


class LocalProxy:
    """Yerel HTTP/HTTPS proxy; ilk payload'u parçalara bölerek DPI'yı zorlaştırır."""

    def __init__(self, host=PROXY_HOST, port=PROXY_PORT, split=SPLIT):
        self.host = host
        self.port = port
        self.split = max(1, split)
        self.alive = False
        self.server = None
        self.thread = None

    def start(self):
        if self.alive:
            return
        srv = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
        srv.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
        srv.bind((self.host, self.port))
        srv.listen(200)
        self.server = srv
        self.alive = True
        self.thread = threading.Thread(target=self._loop, daemon=True, name="ozgurnet-proxy")
        self.thread.start()

    def stop(self):
        self.alive = False
        srv = self.server
        self.server = None
        if srv:
            try:
                srv.close()
            except Exception:
                pass

    def _loop(self):
        while self.alive and self.server:
            try:
                self.server.settimeout(1.0)
                client, addr = self.server.accept()
                threading.Thread(target=self._handle, args=(client, addr), daemon=True).start()
            except socket.timeout:
                continue
            except Exception:
                break

    def _handle(self, client, addr):
        remote = None
        try:
            client.settimeout(TIMEOUT)
            raw = recv_headers(client)
            if not raw:
                client.close()
                return
            text = raw.decode("iso-8859-1")
            lines = text.split("\r\n")
            if not lines or len(lines[0].split()) < 2:
                client.close()
                return
            method, target, _ = (lines[0].split(" ", 2) + [""])[:3]
            method_u = method.upper()

            if method_u == "CONNECT":
                host, port = parse_hostport(target, 443)
                remote = self._connect(host, port)
                client.sendall(b"HTTP/1.1 200 Connection Established\r\n\r\n")
                self._tunnel(client, remote, split_first=True)
                return

            if target.lower().startswith("http://"):
                u = urlsplit(target)
                host = u.hostname
                port = u.port or 80
                path = u.path or "/"
                if u.query:
                    path += "?" + u.query
            else:
                host = None
                port = 80
                path = target
                for ln in lines[1:]:
                    if ln.lower().startswith("host:"):
                        host, port = parse_hostport(ln.split(":", 1)[1].strip(), 80)
                        break
            if not host:
                client.close()
                return

            remote = self._connect(host, port)
            out = f"{method_u} {path} HTTP/1.1\r\n".encode("iso-8859-1")
            has_host = False
            for ln in lines[1:]:
                if not ln:
                    continue
                low = ln.lower()
                if low.startswith("proxy-connection:") or low.startswith("connection:"):
                    continue
                if low.startswith("host:"):
                    has_host = True
                out += (ln + "\r\n").encode("iso-8859-1")
            if not has_host:
                out += f"Host: {host}\r\n".encode("iso-8859-1")
            out += b"Connection: close\r\n\r\n"
            body = raw.split(b"\r\n\r\n", 1)[1]
            if body:
                out += body
            remote.sendall(out)
            self._tunnel(client, remote, split_first=False)
        except Exception:
            pass
        finally:
            for s in (client, remote):
                if s:
                    try:
                        s.close()
                    except Exception:
                        pass

    def _connect(self, host, port):
        s = socket.create_connection((host, port), timeout=TIMEOUT)
        s.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
        return s

    def _tunnel(self, client, remote, split_first):
        sockets = [client, remote]
        first = split_first
        try:
            client.setblocking(False)
            remote.setblocking(False)
            import select

            while self.alive:
                r, _, e = select.select(sockets, [], sockets, TIMEOUT)
                if e or not r:
                    break
                for s in r:
                    try:
                        data = s.recv(BUFSIZE)
                    except BlockingIOError:
                        continue
                    except Exception:
                        return
                    if not data:
                        return
                    dst = remote if s is client else client
                    if first and s is client:
                        first = False
                        off = 0
                        while off < len(data):
                            n = min(self.split, len(data) - off)
                            dst.sendall(data[off:off + n])
                            off += n
                    else:
                        dst.sendall(data)
        except Exception:
            pass


class SystemProxy:
    """İşletim sistemi proxy ayarlarını uygular / geri alır."""

    def __init__(self):
        self.os = platform.system()
        self.warning = None

    # ---------- ortak ----------
    def _run(self, args):
        try:
            return subprocess.run(args, capture_output=True, text=True, timeout=10)
        except Exception as e:
            return subprocess.CompletedProcess(args, 1, "", str(e))

    def _save(self, backup):
        try:
            STATE_DIR.mkdir(parents=True, exist_ok=True)
            backup["_marker"] = "OzgurNet"
            backup["saved_at"] = time.time()
            BACKUP_FILE.write_text(json.dumps(backup, indent=2), encoding="utf-8")
        except Exception:
            pass

    def _load(self):
        try:
            return json.loads(BACKUP_FILE.read_text(encoding="utf-8"))
        except Exception:
            return None

    def cleanup_stale(self):
        if not BACKUP_FILE.exists():
            return
        backup = self._load()
        if not backup or backup.get("_marker") != "OzgurNet":
            BACKUP_FILE.unlink(missing_ok=True)
            return
        if self._current_is_ours():
            try:
                self.restore(backup=backup)
                log("Önceki oturumdan kalan proxy ayarı temizlendi.")
            except Exception:
                pass
        BACKUP_FILE.unlink(missing_ok=True)

    def _current_is_ours(self):
        target = f"{PROXY_HOST}:{PROXY_PORT}"
        if self.os == "Windows":
            try:
                return target in self._win_get("ProxyServer", "")
            except Exception:
                return False
        if self.os == "Darwin":
            for svc in self._mac_services():
                out = self._run(["networksetup", "-getwebproxy", svc]).stdout
                if target in out and "Enabled: Yes" in out:
                    return True
            return False
        if self.os == "Linux":
            host = self._gsettings("org.gnome.system.proxy.http", "host")
            port = self._gsettings("org.gnome.system.proxy.http", "port")
            return host == PROXY_HOST and str(port) == str(PROXY_PORT)
        return False

    def apply(self, port=PROXY_PORT):
        self.warning = None
        backup = {"os": self.os, "port": port}
        try:
            if self.os == "Windows":
                self._win_apply(port, backup)
            elif self.os == "Darwin":
                self._mac_apply(port, backup)
            elif self.os == "Linux":
                self._linux_apply(port, backup)
            else:
                self.warning = f"{self.os} için otomatik proxy ayarı desteklenmiyor."
            self._save(backup)
        except Exception as e:
            self.warning = f"Proxy ayarlanamadı: {e}"
        return self.warning

    def restore(self, backup=None):
        backup = backup or self._load()
        if not backup:
            return
        try:
            if backup.get("os") == "Windows":
                self._win_restore(backup)
            elif backup.get("os") == "Darwin":
                self._mac_restore(backup)
            elif backup.get("os") == "Linux":
                self._linux_restore(backup)
        except Exception as e:
            self.warning = f"Proxy geri alınamadı: {e}"
        finally:
            BACKUP_FILE.unlink(missing_ok=True)

    # ---------- Windows ----------
    def _win_key(self):
        import winreg

        return winreg.OpenKey(
            winreg.HKEY_CURRENT_USER,
            r"Software\Microsoft\Windows\CurrentVersion\Internet Settings",
            0,
            winreg.KEY_READ | winreg.KEY_WRITE,
        )

    def _win_get(self, name, default=None):
        import winreg

        key = self._win_key()
        try:
            value, _ = winreg.QueryValueEx(key, name)
            return value
        except FileNotFoundError:
            return default
        finally:
            winreg.CloseKey(key)

    def _win_set(self, name, value, kind=None):
        import winreg

        key = self._win_key()
        try:
            if kind is None:
                kind = winreg.REG_DWORD if isinstance(value, int) else winreg.REG_SZ
            winreg.SetValueEx(key, name, 0, kind, value)
        finally:
            winreg.CloseKey(key)

    def _win_notify(self):
        try:
            ctypes.windll.wininet.InternetSetOptionW(0, 39, 0, 0)  # settings changed
            ctypes.windll.wininet.InternetSetOptionW(0, 37, 0, 0)  # refresh
        except Exception:
            pass

    def _win_apply(self, port, backup):
        backup["enable"] = int(self._win_get("ProxyEnable", 0))
        backup["server"] = self._win_get("ProxyServer", "")
        backup["override"] = self._win_get("ProxyOverride", "")
        self._win_set("ProxyEnable", 1)
        self._win_set("ProxyServer", f"{PROXY_HOST}:{port}")
        self._win_set("ProxyOverride", "<local>;127.0.0.1;localhost;*.local")
        self._win_notify()

    def _win_restore(self, backup):
        self._win_set("ProxyEnable", int(backup.get("enable", 0)))
        self._win_set("ProxyServer", backup.get("server", ""))
        self._win_set("ProxyOverride", backup.get("override", ""))
        self._win_notify()

    # ---------- macOS ----------
    def _mac_services(self):
        out = self._run(["networksetup", "-listallnetworkservices"]).stdout
        services = []
        for line in out.splitlines()[1:]:
            name = line.strip()
            if not name or name.startswith("*"):
                continue
            services.append(name)
        return services

    def _mac_read(self, service, kind):
        cmd = "getwebproxy" if kind == "web" else "getsecurewebproxy"
        out = self._run(["networksetup", "-" + cmd, service]).stdout
        enabled = "Enabled: Yes" in out
        host_m = re.search(r"Server:\s*(.+)", out)
        port_m = re.search(r"Port:\s*(\d+)", out)
        return {
            "enabled": enabled,
            "host": host_m.group(1).strip() if host_m else "",
            "port": int(port_m.group(1)) if port_m else 0,
        }

    def _mac_apply(self, port, backup):
        services = self._mac_services()
        if not services:
            self.warning = "Ağ servisi bulunamadı; proxy el ile ayarlanmalı."
        backup["services"] = []
        failed = False
        for svc in services:
            entry = {"name": svc, "web": self._mac_read(svc, "web"), "secure": self._mac_read(svc, "secure")}
            bp = self._run(["networksetup", "-getproxybypassdomains", svc]).stdout.strip().splitlines()
            entry["bypass"] = [x.strip() for x in bp if x.strip()]
            backup["services"].append(entry)
            cmds = [
                ["networksetup", "-setwebproxy", svc, PROXY_HOST, str(port)],
                ["networksetup", "-setsecurewebproxy", svc, PROXY_HOST, str(port)],
                ["networksetup", "-setwebproxystate", svc, "on"],
                ["networksetup", "-setsecurewebproxystate", svc, "on"],
                ["networksetup", "-setproxybypassdomains", svc, "<local>", "127.0.0.1", "localhost", "*.local"],
            ]
            for cmd in cmds:
                if self._run(cmd).returncode != 0:
                    failed = True
        if failed:
            self.warning = "macOS proxy ayarı için yönetici izni gerekebilir. Tarayıcıyı 127.0.0.1:8080_proxy olarak ayarlayın."

    def _mac_restore(self, backup):
        for entry in backup.get("services", []):
            svc = entry["name"]
            for kind in ("web", "secure"):
                old = entry.get(kind, {})
                set_cmd = "setwebproxy" if kind == "web" else "setsecurewebproxy"
                state_cmd = "setwebproxystate" if kind == "web" else "setsecurewebproxystate"
                if old.get("host") and old.get("enabled"):
                    self._run(["networksetup", "-" + set_cmd, svc, old["host"], str(old.get("port", 0))])
                    self._run(["networksetup", "-" + state_cmd, svc, "on"])
                else:
                    self._run(["networksetup", "-" + state_cmd, svc, "off"])
            bypass = entry.get("bypass", [])
            self._run(["networksetup", "-setproxybypassdomains", svc] + (bypass or ["<local>"]))

    # ---------- Linux ----------
    def _gsettings(self, schema, key, value=None):
        if not shutil.which("gsettings"):
            return "" if value is None else False
        cmd = ["gsettings", "get", schema, key]
        if value is not None:
            cmd = ["gsettings", "set", schema, key, value]
        r = self._run(cmd)
        if r.returncode != 0:
            return "" if value is None else False
        out = r.stdout.strip()
        if value is None:
            if out.startswith("'") and out.endswith("'"):
                return out[1:-1]
            return out
        return True

    def _linux_apply(self, port, backup):
        if not shutil.which("gsettings"):
            self.warning = "Bu Linux masaüstünde otomatik proxy ayarı yok; tarayıcıyı 127.0.0.1:8080 yapın."
            return
        backup["gsettings"] = {}
        for schema, key in [
            ("org.gnome.system.proxy", "mode"),
            ("org.gnome.system.proxy.http", "host"),
            ("org.gnome.system.proxy.http", "port"),
            ("org.gnome.system.proxy.https", "host"),
            ("org.gnome.system.proxy.https", "port"),
            ("org.gnome.system.proxy", "ignore-hosts"),
        ]:
            backup["gsettings"][key] = self._gsettings(schema, key)
        self._gsettings("org.gnome.system.proxy.http", "host", f"'{PROXY_HOST}'")
        self._gsettings("org.gnome.system.proxy.http", "port", str(port))
        self._gsettings("org.gnome.system.proxy.https", "host", f"'{PROXY_HOST}'")
        self._gsettings("org.gnome.system.proxy.https", "port", str(port))
        self._gsettings("org.gnome.system.proxy", "ignore-hosts", "['localhost', '127.0.0.1', '::1', '*.local']")
        self._gsettings("org.gnome.system.proxy", "mode", "'manual'")

    def _linux_restore(self, backup):
        g = backup.get("gsettings", {})
        if not g:
            return
        self._gsettings("org.gnome.system.proxy", "mode", "'none'")
        for schema, key in [
            ("org.gnome.system.proxy.http", "host"),
            ("org.gnome.system.proxy.http", "port"),
            ("org.gnome.system.proxy.https", "host"),
            ("org.gnome.system.proxy.https", "port"),
            ("org.gnome.system.proxy", "ignore-hosts"),
        ]:
            val = g.get(key)
            if val not in (None, ""):
                self._gsettings(schema, key, f"'{val}'" if schema.endswith("proxy") and key == "mode" else f"'{val}'" if isinstance(val, str) and not val.isdigit() else str(val))
        mode = g.get("mode", "none")
        self._gsettings("org.gnome.system.proxy", "mode", f"'{mode}'")


class App:
    def __init__(self):
        self.proxy = LocalProxy()
        self.sysproxy = SystemProxy()
        self.running = False
        self.status = "Bağlantı kapalı"
        self.lock = threading.Lock()

    def boot(self):
        self.sysproxy.cleanup_stale()

    def state(self):
        return {
            "running": self.running,
            "status": self.status,
            "warning": self.sysproxy.warning,
            "proxy": f"{PROXY_HOST}:{PROXY_PORT}",
            "os": self.sysproxy.os,
        }

    def toggle(self):
        with self.lock:
            if self.running:
                self._stop()
            else:
                self._start()
        return self.state()

    def _start(self):
        self.status = "Açılıyor..."
        try:
            self.proxy.start()
        except OSError as e:
            self.status = f"Hata: port {PROXY_PORT} kullanılıyor"
            self.sysproxy.warning = str(e)
            return
        self.sysproxy.apply(PROXY_PORT)
        self.running = True
        self.status = "Bağlantı açık"

    def _stop(self):
        self.status = "Kapatılıyor..."
        self.sysproxy.restore()
        self.proxy.stop()
        self.running = False
        self.status = "Bağlantı kapalı"

    def shutdown(self):
        with self.lock:
            if self.running:
                self._stop()


PAGE = """<!doctype html>
<html lang=\"tr\">
<head>
<meta charset=\"utf-8\">
<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">
<title>ÖzgürNet</title>
<style>
*{box-sizing:border-box;margin:0;padding:0}
body{font-family:system-ui,-apple-system,Segoe UI,Roboto,sans-serif;background:#101418;color:#fff;
     min-height:100vh;display:flex;align-items:center;justify-content:center;text-align:center;padding:24px}
.card{max-width:420px;width:100%}
.logo{width:112px;height:112px;margin:0 auto 18px;display:block}
h1{font-size:34px;letter-spacing:.5px}
.sub{color:#90a4ae;font-size:14px;margin:8px 0 30px}
#status{font-size:18px;font-weight:700;color:#cfd8dc;margin-bottom:34px;transition:color .25s}
#status.on{color:#7ce7c4}
button{width:170px;height:170px;border-radius:50%;border:5px solid #7fdbf2;background:#1e88a8;
       color:#fff;font-size:26px;font-weight:800;cursor:pointer;box-shadow:0 12px 36px rgba(30,136,168,.35);
       transition:transform .12s,background .25s,border-color .25s}
button:active{transform:scale(.96)}
button.on{background:#2e7d5b;border-color:#7ce7c4;box-shadow:0 12px 36px rgba(46,125,91,.35)}
button:disabled{opacity:.6;cursor:wait}
#warn{margin-top:24px;color:#ffb4a2;font-size:12px;line-height:1.5;display:none}
.foot{margin-top:28px;color:#607d8b;font-size:11px}
</style>
</head>
<body>
<div class=\"card\">
  <svg class=\"logo\" viewBox=\"0 0 108 108\" xmlns=\"http://www.w3.org/2000/svg\">
    <circle cx=\"54\" cy=\"54\" r=\"44\" fill=\"#12324A\"/>
    <path d=\"M54 18 L82 30 L82 54 C82 73 69 88 54 96 C39 88 26 73 26 54 L26 30 Z\" fill=\"#1E88A8\"/>
    <path d=\"M54 24 L76 34 L76 54 C76 70 66 82 54 89 C42 82 32 70 32 54 L32 34 Z\" fill=\"#2BB3C9\"/>
    <path d=\"M46 42 C38 50 38 62 46 70 M62 42 C70 50 70 62 62 70 M54 46 C48 52 48 60 54 66 M54 46 C60 52 60 60 54 66\"
          stroke=\"#E8FBFF\" stroke-width=\"3\" fill=\"none\" stroke-linecap=\"round\"/>
    <circle cx=\"54\" cy=\"56\" r=\"3.5\" fill=\"#fff\"/>
  </svg>
  <h1>ÖzgürNet</h1>
  <div class=\"sub\">Açık internet, tek dokunuş</div>
  <div id=\"status\">Yükleniyor...</div>
  <button id=\"btn\" disabled>AÇ</button>
  <div id=\"warn\"></div>
  <div class=\"foot\">Yerel proxy · Sunucu yok · v2.0</div>
</div>
<script>
const btn=document.getElementById('btn'), st=document.getElementById('status'), warn=document.getElementById('warn');
async function refresh(){
  try{
    const s=await (await fetch('/status',{cache:'no-store'})).json();
    st.textContent=s.status;
    st.classList.toggle('on',s.running);
    btn.textContent=s.running?'KAPAT':'AÇ';
    btn.classList.toggle('on',s.running);
    btn.disabled=false;
    if(s.warning){warn.style.display='block';warn.textContent=s.warning;}else{warn.style.display='none';}
  }catch(e){st.textContent='Bağlantı yok';}
}
btn.addEventListener('click',async()=>{
  btn.disabled=true;st.textContent='İşleniyor...';
  await fetch('/toggle',{method:'POST'});
  await refresh();
});
refresh();setInterval(refresh,1200);
</script>
</body>
</html>"""


class Handler(BaseHTTPRequestHandler):
    app = None

    def log_message(self, *_):
        pass

    def _send(self, code, body, ctype):
        data = body.encode("utf-8") if isinstance(body, str) else body
        self.send_response(code)
        self.send_header("Content-Type", ctype)
        self.send_header("Content-Length", str(len(data)))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        self.wfile.write(data)

    def do_GET(self):
        path = self.path.split("?", 1)[0]
        if path in ("/", "/index.html"):
            self._send(200, PAGE, "text/html; charset=utf-8")
        elif path == "/status":
            self._send(200, json.dumps(Handler.app.state()), "application/json; charset=utf-8")
        else:
            self._send(404, "Bulunamadı", "text/plain; charset=utf-8")

    def do_POST(self):
        if self.path.split("?", 1)[0] == "/toggle":
            state = Handler.app.toggle()
            self._send(200, json.dumps(state), "application/json; charset=utf-8")
        else:
            self._send(404, "Bulunamadı", "text/plain; charset=utf-8")


def main():
    app = App()
    app.boot()
    Handler.app = app

    try:
        httpd = ThreadingHTTPServer((PROXY_HOST, CONTROL_PORT), Handler)
    except OSError as e:
        log(f"Kontrol portu {CONTROL_PORT} açılamadı: {e}")
        return 1
    threading.Thread(target=httpd.serve_forever, daemon=True).start()

    def shutdown(*_):
        try:
            app.shutdown()
        finally:
            try:
                httpd.shutdown()
            except Exception:
                pass

    atexit.register(shutdown)
    signal.signal(signal.SIGINT, shutdown)
    signal.signal(signal.SIGTERM, shutdown)

    url = f"http://{PROXY_HOST}:{CONTROL_PORT}"
    log(f"ÖzgürNet hazır: {url}")
    log("Tarayıcı açılmadıysa bu adresi ziyaret edin.")
    try:
        webbrowser.open(url)
    except Exception:
        pass

    try:
        while True:
            time.sleep(1)
    except KeyboardInterrupt:
        pass
    return 0


if __name__ == "__main__":
    sys.exit(main())
