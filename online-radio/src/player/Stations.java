package player;

import java.util.Vector;

/**
 * The station list.  It is built from the compiled defaults and can be
 * replaced by the user's own text (kept in RecordStore).
 *
 * Text format, one station per line:
 *
 *     Name|http://address|RRGGBB
 *
 * Empty lines and lines starting with # are ignored.  The colour is
 * optional; when it is missing a colour from the palette is used.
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

    static Stations defaults() {
        Stations s = new Stations();
        int n = StationData.names.length;
        s.names = new String[n];
        s.urls = new String[n];
        s.colors = new int[n];
        System.arraycopy(StationData.names, 0, s.names, 0, n);
        System.arraycopy(StationData.urls, 0, s.urls, 0, n);
        System.arraycopy(StationData.colors, 0, s.colors, 0, n);
        return s;
    }

    static Stations parse(String text) {
        Vector n = new Vector();
        Vector u = new Vector();
        Vector c = new Vector();
        if (text != null) {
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
                    n.addElement(name);
                    u.addElement(url);
                    c.addElement(new int[] { color });
                }
            }
        }
        Stations s = new Stations();
        int size = n.size();
        s.names = new String[size];
        s.urls = new String[size];
        s.colors = new int[size];
        for (int i = 0; i < size; i++) {
            s.names[i] = (String) n.elementAt(i);
            s.urls[i] = (String) u.elementAt(i);
            s.colors[i] = ((int[]) c.elementAt(i))[0];
        }
        return s;
    }

    String text() {
        StringBuffer b = new StringBuffer();
        for (int i = 0; i < names.length; i++) {
            b.append(names[i]).append('|').append(urls[i]).append('|')
                    .append(hex6(colors[i])).append('\n');
        }
        return b.toString();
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

    private static String hex6(int value) {
        char[] c = new char[6];
        for (int i = 5; i >= 0; i--) {
            int d = value & 15;
            c[i] = (char) (d < 10 ? '0' + d : 'A' + d - 10);
            value >>>= 4;
        }
        return new String(c);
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
