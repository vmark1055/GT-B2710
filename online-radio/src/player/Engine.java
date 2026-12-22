package player;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.Vector;

import javax.microedition.io.Connector;
import javax.microedition.io.HttpConnection;
import javax.microedition.media.Manager;
import javax.microedition.media.Player;

/**
 * Audio engine for the Samsung GT-B2710.
 *
 * The HTTP stream is downloaded in chunks and every chunk is played from
 * memory as a separate Player.  The phone gives its audio device to only
 * one Player at a time, so there is a short pause at every seam.  JSR-135
 * has no API to append data to a running Player; a single Player needs one
 * continuous source, and this firmware waits for its end before playing.
 *
 * Only HTTP (normally port 80) is used: the phone denies other ports to
 * unsigned MIDlets.
 */
final class Engine {

    interface Listener {
        void engineStatus(Engine source, String text);
    }

    /** 128 KB is about 16 seconds of 64 kbps MP3. */
    private static final int CHUNK = 128 * 1024;
    /** At most two chunks (about 32 s) are kept in memory. */
    private static final int QUEUE_MAX = 2;
    /** One chunk is collected before the first sound. */
    private static final int PREBUFFER = 1;

    private final Listener listener;
    private final String url;
    private final Vector queue = new Vector();

    private volatile boolean stopped;
    private volatile boolean finished;
    private volatile boolean netAlive;
    private volatile boolean netCancelled;
    private volatile boolean playing;
    private volatile Player player;

    /** Measured delay until the next player actually starts sounding. */
    private long startLatencyMs = 800;
    private long curStart;
    private long curDurMs;
    private boolean mediaClock;

    private HttpConnection conn;
    private InputStream netIn;

    /** The phone has one audio device; the next engine waits for the old. */
    private static final Object ENGINE_LOCK = new Object();
    private static Engine previousEngine;

    Engine(Listener listener, String url) {
        this.listener = listener;
        this.url = url;
    }

    void start() {
        final Engine prev;
        synchronized (ENGINE_LOCK) {
            prev = previousEngine;
            previousEngine = this;
        }
        Thread t = new Thread() {
            public void run() {
                waitFor(prev);
                work();
            }
        };
        t.start();
    }

    private static void waitFor(Engine engine) {
        if (engine == null) {
            return;
        }
        long t0 = System.currentTimeMillis();
        while (!engine.finished && System.currentTimeMillis() - t0 < 5000) {
            sleep(50);
        }
    }

    /**
     * Signals the engine to stop and returns immediately.  On this phone
     * Player.close() and HttpConnection.close() can wait for the network
     * for several seconds, so they must never run on the UI thread: doing
     * that froze the keypad.
     */
    void stop() {
        if (stopped) {
            return;
        }
        stopped = true;
        netCancelled = true;
        netAlive = false;
        synchronized (queue) {
            queue.removeAllElements();
            queue.notifyAll();
        }
        Thread closer = new Thread() {
            public void run() {
                closeNet();
            }
        };
        closer.start();
    }

    private void work() {
        try {
            if (stopped) {
                return;
            }
            startNetwork();
            if (!waitPrebuffer()) {
                return;
            }
            playLoop();
        } catch (Throwable e) {
            if (!stopped) {
                status(S.s("ОШИБКА: ", err(e)));
            }
        } finally {
            stopped = true;
            netAlive = false;
            closePlayer();
            closeNet();
            synchronized (queue) {
                queue.removeAllElements();
                queue.notifyAll();
            }
            finished = true;
        }
    }

    // --------------------------------------------------------------- network

    private void startNetwork() {
        if (stopped) {
            return;
        }
        netCancelled = false;
        netAlive = true;
        Thread t = new Thread() {
            public void run() {
                network();
            }
        };
        t.start();
    }

    private void network() {
        String current = url;
        try {
            int code = 0;
            for (int hop = 0; hop < 4 && !stopped && !netCancelled; hop++) {
                HttpConnection c = (HttpConnection) Connector.open(current);
                conn = c;
                c.setRequestProperty("User-Agent", "WinampMPEG/5.0");
                c.setRequestProperty("Accept", "*/*");
                code = c.getResponseCode();
                if (code == 301 || code == 302
                        || code == 303 || code == 307) {
                    String loc = c.getHeaderField("Location");
                    conn = null;
                    try {
                        c.close();
                    } catch (Throwable e) {
                    }
                    if (loc == null || loc.length() == 0) {
                        break;
                    }
                    current = resolve(current, loc);
                    continue;
                }
                break;
            }
            if (stopped || netCancelled) {
                return;
            }
            if (code != 200) {
                status(S.s("Сервер ответил HTTP ", code));
                return;
            }

            InputStream in = conn.openInputStream();
            netIn = in;
            status("Буферизация...");

            while (!stopped && !netCancelled) {
                byte[] buf = new byte[CHUNK];
                int total = 0;
                while (total < CHUNK && !stopped && !netCancelled) {
                    int n = in.read(buf, total, CHUNK - total);
                    if (n < 0) {
                        break;
                    }
                    total += n;
                }
                if (stopped || netCancelled || total <= 0) {
                    break;
                }
                if (total < CHUNK) {
                    byte[] cut = new byte[total];
                    System.arraycopy(buf, 0, cut, 0, total);
                    buf = cut;
                }
                synchronized (queue) {
                    while (queue.size() >= QUEUE_MAX && !stopped
                            && !netCancelled) {
                        try {
                            queue.wait(300);
                        } catch (InterruptedException e) {
                        }
                    }
                    if (stopped || netCancelled) {
                        break;
                    }
                    queue.addElement(buf);
                    if (!playing) {
                        status(S.s(S.s("Буферизация ",
                                (queue.size() * CHUNK) / 1024), " КБ"));
                    }
                    queue.notifyAll();
                }
            }
        } catch (Throwable e) {
            if (!stopped && !netCancelled) {
                status(S.s("Сеть: ", err(e)));
            }
        } finally {
            netAlive = false;
            closeNet();
            synchronized (queue) {
                queue.notifyAll();
            }
        }
    }

    private boolean waitPrebuffer() {
        synchronized (queue) {
            long t0 = System.currentTimeMillis();
            while (!stopped && queue.size() < PREBUFFER) {
                if (!netAlive) {
                    break;
                }
                long dt = System.currentTimeMillis() - t0;
                if (dt > 15000 && queue.size() > 0) {
                    break;
                }
                if (dt > 30000) {
                    break;
                }
                try {
                    queue.wait(200);
                } catch (InterruptedException e) {
                }
            }
            return !stopped && queue.size() > 0;
        }
    }

    // ---------------------------------------------------------------- chunks

    private void playLoop() {
        byte[] data = take();
        if (data == null) {
            if (!stopped) {
                status("Поток завершён");
            }
            return;
        }
        Player cur = prepare(data, true);
        if (cur == null) {
            return;
        }
        long base = mediaTime(cur);
        long first = System.currentTimeMillis();
        if (!startPlayer(cur)) {
            closePlayer(cur);
            return;
        }
        long lat = base >= 0 ? waitAudible(cur, base, first, 2000) : -1;
        if (lat > 0) {
            mediaClock = true;
            startLatencyMs = lat;
            curStart = first + lat;
        } else {
            mediaClock = false;
            startLatencyMs = System.currentTimeMillis() - first;
            curStart = first;
        }
        data = null;
        player = cur;
        playing = true;
        curDurMs = durationMs(cur, CHUNK);
        status("Играет (кусками)");

        while (!stopped) {
            /*
             * Wait for the next piece while the current one still plays,
             * then build and prefill its player immediately.
             */
            byte[] nextData = take();
            if (nextData == null) {
                waitEnd(cur);
                break;
            }
            Player next = prepare(nextData, false);
            if (next == null) {
                waitEnd(cur);
                break;
            }
            /*
             * start() takes a while on this phone.  Start the ready
             * player that much before the current chunk ends, so its
             * sound begins exactly at the seam and no silence is heard.
             */
            waitSwitchTime(cur, mediaClock ? startLatencyMs + 80L : 0L);
            if (stopped) {
                closePlayer(next);
                break;
            }
            long nbase = mediaTime(next);
            long t0 = System.currentTimeMillis();
            if (!startPlayer(next)) {
                closePlayer(next);
                waitEnd(cur);
                break;
            }
            long nextStart;
            if (mediaClock && nbase >= 0) {
                /*
                 * Do not cut the old chunk until the new player's clock
                 * actually moves: that is the moment its sound begins.
                 * The measured delay aligns the following seams.
                 */
                long audible = waitAudible(next, nbase, t0, 2500);
                if (audible > 0) {
                    startLatencyMs = audible;
                    nextStart = t0 + audible;
                } else {
                    nextStart = System.currentTimeMillis();
                }
            } else {
                waitUntil(curStart + curDurMs);
                nextStart = System.currentTimeMillis();
            }
            closePlayer(cur);
            nextData = null;

            cur = next;
            player = cur;
            curStart = nextStart;
            curDurMs = durationMs(cur, CHUNK);
        }
        closePlayer(cur);
        player = null;
        if (!stopped) {
            status("Поток завершён");
        }
    }

    private static long mediaTime(Player p) {
        if (p == null) {
            return -1;
        }
        try {
            return p.getMediaTime();
        } catch (Throwable e) {
            return -1;
        }
    }

    private void waitUntil(long target) {
        while (!stopped) {
            long left = target - System.currentTimeMillis();
            if (left <= 0) {
                return;
            }
            sleep(left > 100 ? 100 : left);
        }
    }

    /**
     * Waits until the player's media clock advances past base and returns
     * how long that took since the start() call, or -1 on timeout.
     */
    private long waitAudible(Player p, long base, long startCall, long limitMs) {
        if (base < 0) {
            base = 0;
        }
        while (!stopped) {
            long now = System.currentTimeMillis();
            long mt = mediaTime(p);
            if (mt >= 0 && mt > base) {
                return now - startCall;
            }
            if (now - startCall >= limitMs) {
                return -1;
            }
            sleep(20);
        }
        return -1;
    }

    /** Waits until it is time to start the prepared next player. */
    private void waitSwitchTime(Player p, long lead) {
        long dur = curDurMs;
        if (dur <= 0) {
            dur = 8000;
        }
        if (lead < 0) {
            lead = 0;
        }
        if (lead > dur / 2) {
            lead = dur / 2;
        }
        long target = curStart + dur - lead;
        while (!stopped) {
            long now = System.currentTimeMillis();
            if (now >= target) {
                return;
            }
            try {
                if (p.getState() != Player.STARTED) {
                    return;
                }
            } catch (Throwable e) {
                return;
            }
            long wait = target - now;
            if (wait > 100) {
                wait = 100;
            }
            sleep(wait);
        }
    }

    /** Length of a chunk in milliseconds; the player knows it exactly. */
    private static long durationMs(Player p, int bytes) {
        long d = -1;
        try {
            d = p.getDuration();
        } catch (Throwable e) {
        }
        if (d > 0) {
            d = d / 1000L;
            if (d >= 1000 && d <= 120000) {
                return d;
            }
        }
        /* 64 kbps: bytes * 8 / 64000 * 1000 = bytes / 8. */
        return ((long) bytes) / 8L;
    }

    private byte[] take() {
        synchronized (queue) {
            while (!stopped && queue.size() == 0) {
                if (!netAlive) {
                    return null;
                }
                try {
                    queue.wait(300);
                } catch (InterruptedException e) {
                }
            }
            if (stopped || queue.size() == 0) {
                return null;
            }
            byte[] b = (byte[]) queue.elementAt(0);
            queue.removeElementAt(0);
            queue.notifyAll();
            return b;
        }
    }

    private Player prepare(byte[] data, boolean verbose) {
        Player p = null;
        try {
            p = Manager.createPlayer(
                    new ByteArrayInputStream(data, 0, data.length),
                    "audio/mpeg");
            if (stopped) {
                closePlayer(p);
                return null;
            }
            p.realize();
            if (stopped) {
                closePlayer(p);
                return null;
            }
            p.prefetch();
            if (stopped) {
                closePlayer(p);
                return null;
            }
            return p;
        } catch (Throwable e) {
            if (verbose) {
                status(S.s("Плеер: ", err(e)));
            }
            closePlayer(p);
            return null;
        }
    }

    private boolean startPlayer(Player p) {
        try {
            p.start();
            long t0 = System.currentTimeMillis();
            while (!stopped && System.currentTimeMillis() - t0 < 5000) {
                int state = p.getState();
                if (state == Player.STARTED) {
                    return true;
                }
                if (state == Player.CLOSED) {
                    return false;
                }
                sleep(20);
            }
        } catch (Throwable e) {
            if (!stopped) {
                status(S.s("Плеер: ", err(e)));
            }
        }
        return false;
    }

    private void waitEnd(Player p) {
        while (!stopped) {
            try {
                if (p.getState() != Player.STARTED) {
                    return;
                }
            } catch (Throwable e) {
                return;
            }
            sleep(50);
        }
    }

    // ---------------------------------------------------------------- helper

    private void closePlayer() {
        Player p = player;
        player = null;
        closePlayer(p);
    }

    private static void closePlayer(Player p) {
        if (p == null) {
            return;
        }
        try {
            p.stop();
        } catch (Throwable e) {
        }
        try {
            p.deallocate();
        } catch (Throwable e) {
        }
        try {
            p.close();
        } catch (Throwable e) {
        }
    }

    private void closeNet() {
        InputStream in = netIn;
        netIn = null;
        if (in != null) {
            try {
                in.close();
            } catch (Throwable e) {
            }
        }
        HttpConnection c = conn;
        conn = null;
        if (c != null) {
            try {
                c.close();
            } catch (Throwable e) {
            }
        }
    }

    void status(String text) {
        Listener l = listener;
        if (l != null) {
            l.engineStatus(this, text);
        }
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
        }
    }

    static String resolve(String base, String loc) {
        if (loc.startsWith("http://")) {
            return loc;
        }
        String rest = base.substring(7);
        int slash = rest.indexOf('/');
        String authority = slash < 0 ? rest : rest.substring(0, slash);
        if (loc.startsWith("/")) {
            return S.s(S.s("http://", authority), loc);
        }
        String basePath = slash < 0 ? "/" : rest.substring(slash);
        int q = basePath.indexOf('?');
        if (q >= 0) {
            basePath = basePath.substring(0, q);
        }
        int last = basePath.lastIndexOf('/');
        String dir = last < 0 ? "/" : basePath.substring(0, last + 1);
        return S.s(S.s("http://", authority), S.s(dir, loc));
    }

    static String err(Throwable e) {
        if (e == null) {
            return "?";
        }
        String m = e.getMessage();
        return S.s(e.getClass().getName(), m == null ? "" : S.s(": ", m));
    }
}
