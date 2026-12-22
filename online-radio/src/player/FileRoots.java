package player;

import java.util.Enumeration;

import javax.microedition.io.Connection;
import javax.microedition.io.Connector;
import javax.microedition.io.file.FileSystemRegistry;

/**
 * Opens the first available filesystem root.
 *
 * The canonical list comes from JSR-75 FileSystemRegistry; a short list of
 * common Samsung roots is used as a fallback.  This class is only loaded
 * after FileConnection has been found, so phones without JSR-75 never touch
 * the optional API.
 */
final class FileRoots {

    static String lastError = "нет доступа";

    private FileRoots() {
    }

    static String openFirst() {
        lastError = "нет доступа";
        String root = fromRegistry();
        if (root != null) {
            return root;
        }
        return fromList();
    }

    private static String fromRegistry() {
        try {
            Enumeration e = FileSystemRegistry.listRoots();
            while (e != null && e.hasMoreElements()) {
                String root = (String) e.nextElement();
                if (root != null && root.length() > 0) {
                    if (root.charAt(root.length() - 1) != '/') {
                        root = S.s(root, "/");
                    }
                    if (canOpen(root)) {
                        return root;
                    }
                }
            }
        } catch (Throwable t) {
            lastError = reason(t);
        }
        return null;
    }

    private static String fromList() {
        String[] roots = {
            "file:///", "file:///C:/", "file:///D:/", "file:///E:/",
            "file:///F:/", "file:///c:/", "file:///e:/", "file:///sdcard/",
            "file:///SDCard/", "file:///Phone/", "file:///MemoryCard/"
        };
        for (int i = 0; i < roots.length; i++) {
            if (canOpen(roots[i])) {
                return roots[i];
            }
        }
        return null;
    }

    private static boolean canOpen(String root) {
        Connection c = null;
        try {
            c = Connector.open(root, Connector.READ);
            return c != null;
        } catch (Throwable t) {
            lastError = reason(t);
            return false;
        } finally {
            if (c != null) {
                try {
                    c.close();
                } catch (Throwable t) {
                }
            }
        }
    }

    private static String reason(Throwable t) {
        if (t instanceof SecurityException) {
            return "нет разрешения";
        }
        if (t instanceof java.io.IOException) {
            return "нет доступа к корню";
        }
        return "ошибка";
    }
}
