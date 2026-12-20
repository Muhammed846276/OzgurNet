#!/usr/bin/env python3
"""
ÖzgürNet Desktop - local DPI-bypass proxy (Windows/macOS/Linux)
- No remote server: runs a local HTTP/HTTPS proxy.
- Bypasses simple DPI by fragmenting the first TLS/HTTP payload.
Usage:
  python ozgurnet.py            # starts proxy on 127.0.0.1:8080
  python ozgurnet.py --port 8888 --split 1
Then set your system/browser proxy to 127.0.0.1:<port> (HTTP/HTTPS).
"""
import argparse
import socket
import threading
import select
import sys
from urllib.parse import urlsplit

DEFAULT_PORT = 8080
SPLIT = 1  # bytes per chunk for the first payload (1 = most aggressive)
TIMEOUT = 30
BUFSIZE = 16384


def log(msg):
    print(msg, flush=True)


def parse_hostport(target, default_port):
    if target.startswith('['):
        rb = target.find(']')
        if rb != -1:
            host = target[1:rb]
            rest = target[rb+1:]
            if rest.startswith(':'):
                try:
                    return host, int(rest[1:])
                except ValueError:
                    return host, default_port
            return host, default_port
    if ':' in target:
        host, p = target.rsplit(':', 1)
        try:
            return host, int(p)
        except ValueError:
            return target, default_port
    return target, default_port


def recv_headers(conn):
    data = b''
    while b'\r\n\r\n' not in data:
        chunk = conn.recv(4096)
        if not chunk:
            break
        data += chunk
        if len(data) > 65536:
            raise ValueError('header too large')
    return data


def tunnel(client, remote, split_first):
    sockets = [client, remote]
    first = split_first
    try:
        client.setblocking(False)
        remote.setblocking(False)
        while True:
            r, _, e = select.select(sockets, [], sockets, TIMEOUT)
            if e:
                break
            if not r:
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
                        n = min(SPLIT, len(data) - off)
                        dst.sendall(data[off:off+n])
                        off += n
                else:
                    dst.sendall(data)
    except Exception:
        pass
    finally:
        for s in (client, remote):
            try:
                s.close()
            except Exception:
                pass


def handle(client, addr):
    remote = None
    try:
        client.settimeout(TIMEOUT)
        header_bytes = recv_headers(client)
        if not header_bytes:
            client.close()
            return
        header_text = header_bytes.decode('iso-8859-1')
        lines = header_text.split('\r\n')
        if not lines or len(lines[0].split()) < 2:
            client.close()
            return
        method, target, _ = lines[0].split(' ', 2)
        method_u = method.upper()

        if method_u == 'CONNECT':
            host, port = parse_hostport(target, 443)
            remote = socket.create_connection((host, port), timeout=TIMEOUT)
            remote.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
            client.sendall(b'HTTP/1.1 200 Connection Established\r\n\r\n')
            tunnel(client, remote, True)
            return
        else:
            if target.startswith('http://'):
                u = urlsplit(target)
                host = u.hostname
                port = u.port or 80
                path = u.path or '/'
                if u.query:
                    path += '?' + u.query
            else:
                host = None
                port = 80
                path = target
                for ln in lines[1:]:
                    if ln.lower().startswith('host:'):
                        host, port = parse_hostport(ln.split(':', 1)[1].strip(), 80)
                        break
            if not host:
                client.close()
                return
            remote = socket.create_connection((host, port), timeout=TIMEOUT)
            remote.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
            # rebuild request
            out = f"{method_u} {path} HTTP/1.1\r\n".encode('iso-8859-1')
            has_host = False
            for ln in lines[1:]:
                if not ln:
                    continue
                low = ln.lower()
                if low.startswith('proxy-connection:') or low.startswith('connection:'):
                    continue
                if low.startswith('host:'):
                    has_host = True
                out += (ln + '\r\n').encode('iso-8859-1')
            if not has_host:
                out += f"Host: {host}\r\n".encode('iso-8859-1')
            out += b"Connection: close\r\n\r\n"
            # forward any body bytes already read
            body = header_bytes.split(b'\r\n\r\n', 1)[1]
            if body:
                out += body
            remote.sendall(out)
            tunnel(client, remote, False)
            return
    except Exception:
        try:
            client.close()
        except Exception:
            pass
        try:
            if remote:
                remote.close()
        except Exception:
            pass


def main():
    global SPLIT
    ap = argparse.ArgumentParser(description='ÖzgürNet local DPI-bypass proxy')
    ap.add_argument('--host', default='127.0.0.1')
    ap.add_argument('--port', type=int, default=DEFAULT_PORT)
    ap.add_argument('--split', type=int, default=SPLIT, help='first-payload chunk size (1 = strongest)')
    args = ap.parse_args()
    SPLIT = max(1, args.split)

    srv = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
    srv.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    srv.bind((args.host, args.port))
    srv.listen(200)
    log(f'ÖzgürNet proxy running on http://{args.host}:{args.port} (split={SPLIT})')
    log('Set your system/browser HTTP & HTTPS proxy to this address. Ctrl+C to stop.')
    try:
        while True:
            c, a = srv.accept()
            t = threading.Thread(target=handle, args=(c, a), daemon=True)
            t.start()
    except KeyboardInterrupt:
        log('\nStopping...')
    finally:
        srv.close()


if __name__ == '__main__':
    main()
