package player;

import javax.microedition.io.Connection;
import javax.microedition.io.Connector;

/**
 * Checks whether this firmware exposes JSR-75 FileConnection.
 *
 * The class is looked up by name first, so a phone without the optional
 * file API does not crash while loading the MIDlet.  Then a few common
 * roots are tried.  The check runs off the UI thread.
 */
final class FileCheck {

    private FileCheck() {
    }

    static String result() {
        boolean api = false;
        try {
            Class.forName("javax.microedition.io.file.FileConnection");
            api = true;
        } catch (Throwable e) {
        }
        String root = openRoot();
        if (root != null) {
            return S.s("Файлы: есть, ", root);
        }
        if (api) {
            return "Файлы: API есть, корень не открылся";
        }
        return "Файлы: API нет";
    }

    private static String openRoot() {
        String[] roots = {
            "file:///", "file:///C:/", "file:///D:/", "file:///E:/",
            "file:///F:/", "file:///e:/", "file:///sdcard/",
            "file:///SDCard/", "file:///Phone/", "file:///MemoryCard/"
        };
        for (int i = 0; i < roots.length; i++) {
            Connection c = null;
            try {
                c = Connector.open(roots[i], Connector.READ);
                if (c != null) {
                    return roots[i];
                }
            } catch (Throwable e) {
            } finally {
                if (c != null) {
                    try {
                        c.close();
                    } catch (Throwable e) {
                    }
                }
            }
        }
        return null;
    }
}
