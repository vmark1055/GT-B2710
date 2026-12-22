package player;

/**
 * Checks whether this firmware exposes JSR-75 FileConnection and whether
 * the MIDlet is allowed to open a filesystem root.
 *
 * The class is looked up by name first, so a phone without the optional
 * file API does not crash while loading the MIDlet.  The check runs off the
 * UI thread.
 */
final class FileCheck {

    private FileCheck() {
    }

    static String result() {
        boolean api = false;
        try {
            Class.forName("javax.microedition.io.file.FileConnection");
            api = true;
        } catch (Throwable t) {
        }
        if (!api) {
            return "Файлы: API нет";
        }
        String root = FileRoots.openFirst();
        if (root != null) {
            return S.s("Файлы: есть, ", root);
        }
        return S.s("Файлы: API есть, ", FileRoots.lastError);
    }
}
