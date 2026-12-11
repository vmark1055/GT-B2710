package player;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Vector;

/**
 * Loads the station list from the text file /stations.txt inside the JAR.
 *
 * File format, one station per line:
 *
 *     Name|http://address|RRGGBB
 *
 * Empty lines and lines starting with # are ignored.  If the resource is
 * missing or damaged, a small built-in list is used so the program still
 * starts.  Parsing is plain CLDC 1.1: no split(), no regex, no parseInt.
 */
final class Stations {

    String[] names = new String[0];
    String[] urls = new String[0];
    int[] colors = new int[0];

    private static final int[] PALETTE = {
        0x1E3A8A, 0xB91C1C, 0x0F766E, 0x7C2D12,
        0x9D174D, 0x4C1D95, 0x111827, 0x065F46,
        0x1D4ED8, 0x374151, 0x92400E, 0x155E75
    };

    void load() {
        Vector n = new Vector();
        Vector u = new Vector();
        Vector c = new Vector();
        InputStream in = null;
        try {
            in = Stations.class.getResourceAsStream("/stations.txt");
            if (in != null) {
                byte[] data = readAll(in);
                parse(decode(data), n, u, c);
            }
        } catch (Throwable e) {
            /* Fall through to the built-in list. */
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (Throwable e) {
                }
            }
        }
        if (n.size() == 0) {
            add(n, u, c, "Радио России",
                    "http://icecast.vgtrk.cdnvideo.ru/rrzonam_mp3_64kbps",
                    0x1E3A8A);
            add(n, u, c, "Вести FM",
                    "http://icecast.vgtrk.cdnvideo.ru/vestifm_mp3_64kbps",
                    0xB91C1C);
            add(n, u, c, "Маяк",
                    "http://icecast.vgtrk.cdnvideo.ru/mayakfm_mp3_64kbps",
                    0x0F766E);
            add(n, u, c, "Культура",
                    "http://icecast.vgtrk.cdnvideo.ru/kulturafm_mp3_64kbps",
                    0x7C2D12);
            add(n, u, c, "Jukin Oldies",
                    "http://ice3.securenetsystems.net/JUKIN", 0x9D174D);
            add(n, u, c, "Jazz 93.5",
                    "http://ice9.securenetsystems.net/JAZZ9352", 0x4C1D95);
            add(n, u, c, "MAX 93.1 Rock",
                    "http://mbsradio.leanstream.co/CHLQFM-MP3", 0x111827);
            add(n, u, c, "RNZ Concert",
                    "http://radionz-ice.streamguys.com/concert.mp3", 0x065F46);
        }
        int size = n.size();
        names = new String[size];
        urls = new String[size];
        colors = new int[size];
        for (int i = 0; i < size; i++) {
            names[i] = (String) n.elementAt(i);
            urls[i] = (String) u.elementAt(i);
            colors[i] = ((int[]) c.elementAt(i))[0];
        }
    }

    private static void add(Vector n, Vector u, Vector c,
            String name, String url, int color) {
        n.addElement(name);
        u.addElement(url);
        c.addElement(new int[] { color });
    }

    private static void parse(String text, Vector n, Vector u, Vector c) {
        if (text == null) {
            return;
        }
        int start = 0;
        int len = text.length();
        for (int i = 0; i <= len; i++) {
            if (i == len || text.charAt(i) == '\n') {
                String line = trim(text.substring(start, i));
                start = i + 1;
                if (line.length() == 0 || line.charAt(0) == '#') {
                    continue;
                }
                int a = line.indexOf('|');
                if (a <= 0) {
                    continue;
                }
                int b = line.indexOf('|', a + 1);
                String name = trim(line.substring(0, a));
                String url = trim(b < 0 ? line.substring(a + 1)
                        : line.substring(a + 1, b));
                String col = b < 0 ? "" : trim(line.substring(b + 1));
                if (name.length() == 0 || url.length() == 0) {
                    continue;
                }
                int color = hex(col);
                if (color < 0) {
                    color = PALETTE[n.size() % PALETTE.length];
                }
                add(n, u, c, name, url, color);
            }
        }
    }

    private static int hex(String s) {
        if (s == null || s.length() != 6) {
            return -1;
        }
        int value = 0;
        for (int i = 0; i < 6; i++) {
            int d = digit(s.charAt(i));
            if (d < 0) {
                return -1;
            }
            value = (value << 4) | d;
        }
        return value;
    }

    private static int digit(char ch) {
        if (ch >= '0' && ch <= '9') {
            return ch - '0';
        }
        if (ch >= 'a' && ch <= 'f') {
            return ch - 'a' + 10;
        }
        if (ch >= 'A' && ch <= 'F') {
            return ch - 'A' + 10;
        }
        return -1;
    }

    private static byte[] readAll(InputStream in) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[512];
        int n;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    private static String decode(byte[] data) {
        try {
            return new String(data, "UTF-8");
        } catch (Throwable e) {
            return new String(data);
        }
    }

    private static String trim(String s) {
        if (s == null) {
            return "";
        }
        int a = 0;
        int b = s.length();
        while (a < b && s.charAt(a) <= ' ') {
            a++;
        }
        while (b > a && s.charAt(b - 1) <= ' ') {
            b--;
        }
        return s.substring(a, b);
    }
}
