package com.buddyapps.dpitunnel;

import java.io.*;
import java.net.*;
import java.util.concurrent.*;

public class ProxyServer implements Runnable {
    interface Logger { void log(String status, boolean running, String msg); }
    interface Protector { boolean protect(Socket s); }
    private final int port;
    private final int split;
    private final Logger logger;
    private final Protector protector;
    private volatile boolean alive = true;
    private ServerSocket server;
    // establish() yalnızca proxy 127.0.0.1:port üzerinde dinlemeye başladıktan
    // sonra çağrılmalı; aksi halde ilk istekler "connection refused" olur.
    private final CountDownLatch ready = new CountDownLatch(1);
    // Sınırsız cached pool yerine sabit üst sınır: aynı anda en fazla 16 istek
    // işlenir, 32 istek bekleyebilir; fazlası RejectedExecutionException ile
    // kapatılır (accept döngüsü çalışmaya devam eder).
    private static final int MAX_WORKERS = 16;
    private static final int MAX_QUEUE = 32;
    private final ThreadPoolExecutor pool = new ThreadPoolExecutor(
            MAX_WORKERS, MAX_WORKERS, 30, TimeUnit.SECONDS,
            new ArrayBlockingQueue<Runnable>(MAX_QUEUE),
            new ThreadPoolExecutor.AbortPolicy());

    public ProxyServer(int port, int split, Logger logger) {
        this(port, split, logger, null);
    }

    public ProxyServer(int port, int split, Logger logger, Protector protector) {
        this.port = port;
        this.split = Math.max(1, split);
        this.logger = logger;
        this.protector = protector;
    }

    public void stop() {
        alive = false;
        try { if (server != null) server.close(); } catch (Exception ignored) {}
        pool.shutdownNow();
        ready.countDown();
    }

    /** Proxy'nin dinlemeye hazır olmasını bekler. */
    public boolean awaitReady(long timeoutMs) {
        try {
            return ready.await(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    @Override public void run() {
        try {
            server = new ServerSocket();
            server.setReuseAddress(true);
            server.bind(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), port), 128);
            ready.countDown();
            while (alive) {
                final Socket client = server.accept();
                try {
                    pool.execute(new Runnable() {
                        @Override public void run() { handle(client); }
                    });
                } catch (RejectedExecutionException re) {
                    // Kapasite doluysa bu bağlantıyı reddet, sunucuyu kapatma.
                    try { client.close(); } catch (Exception ignored) {}
                }
            }
        } catch (Exception e) {
            ready.countDown();
            if (alive) {
                // Teknik detay yalnızca debug log'unda; yayına/kullanıcıya
                // genel mesaj gönderilir (ham exception metni sızdırılmaz).
                android.util.Log.d("OzgurNet", "Proxy sunucu hatası", e);
                logger.log("ERROR", false, null);
            }
        }
    }

    private void handle(Socket client) {
        Socket remote = null;
        try {
            client.setSoTimeout(60000);
            client.setTcpNoDelay(true);
            InputStream cin = client.getInputStream();
            OutputStream cout = client.getOutputStream();
            ByteArrayOutputStream headerBuf = new ByteArrayOutputStream();
            int b;
            int state = 0;
            while ((b = cin.read()) != -1) {
                headerBuf.write(b);
                if (state == 0 && b == '\r') state = 1;
                else if (state == 1 && b == '\n') state = 2;
                else if (state == 2 && b == '\r') state = 3;
                else if (state == 3 && b == '\n') break;
                else if (state == 2) state = 0;
                else if (state == 1) state = 0;
                if (headerBuf.size() > 65536) throw new IOException("Header too large");
            }
            String req = headerBuf.toString("ISO-8859-1");
            if (req.length() == 0) { client.close(); return; }
            String[] lines = req.split("\r\n");
            String first = lines[0];
            String[] parts = first.split(" ");
            if (parts.length < 2) { client.close(); return; }
            String method = parts[0].toUpperCase();
            String target = parts[1];

            String host;
            int rport;
            if ("CONNECT".equals(method)) {
                HostPort hp = parseHostPort(target, 443);
                host = hp.host; rport = hp.port;
                remote = connectRemote(host, rport);
                cout.write("HTTP/1.1 200 Connection Established\r\n\r\n".getBytes("ISO-8859-1"));
                cout.flush();
                tunnel(client, remote, true);
            } else {
                String urlHost = null;
                int urlPort = 80;
                String path = target;
                if (target.startsWith("http://")) {
                    URL u = new URL(target);
                    urlHost = u.getHost();
                    urlPort = u.getPort() == -1 ? 80 : u.getPort();
                    path = u.getFile();
                    if (path.isEmpty()) path = "/";
                } else {
                    for (int i = 1; i < lines.length; i++) {
                        String ln = lines[i];
                        if (ln.toLowerCase().startsWith("host:")) {
                            HostPort hp = parseHostPort(ln.substring(5).trim(), 80);
                            urlHost = hp.host; urlPort = hp.port;
                            break;
                        }
                    }
                }
                if (urlHost == null) { client.close(); return; }
                remote = connectRemote(urlHost, urlPort);
                StringBuilder sb = new StringBuilder();
                sb.append(method).append(" ").append(path).append(" HTTP/1.1\r\n");
                boolean hasHost = false;
                for (int i = 1; i < lines.length; i++) {
                    String ln = lines[i];
                    if (ln.isEmpty()) continue;
                    String low = ln.toLowerCase();
                    if (low.startsWith("proxy-connection:")) continue;
                    if (low.startsWith("connection:")) continue;
                    if (low.startsWith("host:")) hasHost = true;
                    sb.append(ln).append("\r\n");
                }
                if (!hasHost) sb.append("Host: ").append(urlHost).append("\r\n");
                sb.append("Connection: close\r\n\r\n");
                remote.getOutputStream().write(sb.toString().getBytes("ISO-8859-1"));
                remote.getOutputStream().flush();
                tunnel(client, remote, false);
            }
        } catch (Exception e) {
        } finally {
            try { if (client != null) client.close(); } catch (Exception ignored) {}
            try { if (remote != null) remote.close(); } catch (Exception ignored) {}
        }
    }

    private Socket connectRemote(String host, int port) throws IOException {
        Socket s = new Socket();
        if (protector != null) protector.protect(s);
        s.setTcpNoDelay(true);
        s.connect(new InetSocketAddress(host, port), 10000);
        return s;
    }

    private static class HostPort { String host; int port; HostPort(String h,int p){host=h;port=p;} }
    private static HostPort parseHostPort(String s, int def) {
        s = s.trim();
        if (s.startsWith("[")) {
            int rb = s.indexOf(']');
            if (rb > 0) {
                String h = s.substring(1, rb);
                int p = def;
                if (rb + 1 < s.length() && s.charAt(rb+1) == ':') {
                    try { p = Integer.parseInt(s.substring(rb+2)); } catch (Exception ignored) {}
                }
                return new HostPort(h, p);
            }
        }
        int idx = s.lastIndexOf(':');
        if (idx > 0 && s.indexOf(':') == idx) {
            String h = s.substring(0, idx);
            int p = def;
            try { p = Integer.parseInt(s.substring(idx+1)); } catch (Exception ignored) {}
            return new HostPort(h, p);
        }
        return new HostPort(s, def);
    }

    private void tunnel(Socket client, Socket remote, boolean splitFirst) {
        final Socket c = client;
        final Socket r = remote;
        Thread t = new Thread(new Runnable() {
            @Override public void run() { pipe(r, c, false); }
        }, "t-down");
        t.setDaemon(true);
        t.start();
        pipe(client, remote, splitFirst);
        try { remote.close(); } catch (Exception ignored) {}
        try { client.close(); } catch (Exception ignored) {}
    }

    private void pipe(Socket from, Socket to, boolean splitFirst) {
        try {
            InputStream in = from.getInputStream();
            OutputStream out = to.getOutputStream();
            byte[] buf = new byte[16384];
            int n;
            boolean first = splitFirst;
            while ((n = in.read(buf)) != -1) {
                if (first && n > 0) {
                    first = false;
                    // fragment the first payload into chunks of 'split' bytes
                    int off = 0;
                    while (off < n) {
                        int len = Math.min(split, n - off);
                        out.write(buf, off, len);
                        out.flush();
                        off += len;
                        if (off < n) {
                            try { Thread.sleep(1); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); break; }
                        }
                    }
                } else {
                    out.write(buf, 0, n);
                    out.flush();
                }
            }
        } catch (Exception ignored) {
        } finally {
            try { to.shutdownOutput(); } catch (Exception ignored) {}
        }
    }
}
