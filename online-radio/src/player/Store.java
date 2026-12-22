package player;

import javax.microedition.rms.RecordEnumeration;
import javax.microedition.rms.RecordStore;

/**
 * Persists the user's station list in the MIDP RecordStore (RMS).
 *
 * RecordStore is private to the MIDlet: it is not a file in the phone's
 * file manager.  The list survives application restarts and is removed
 * when the application or its data is deleted.
 */
final class Store {

    private static final String NAME = "radio2-stations";

    private Store() {
    }

    static Stations load() {
        RecordStore rs = null;
        RecordEnumeration e = null;
        try {
            rs = RecordStore.openRecordStore(NAME, false);
            e = rs.enumerateRecords(null, null, false);
            if (!e.hasNextElement()) {
                return null;
            }
            int id = e.nextRecordId();
            byte[] data = rs.getRecord(id);
            if (data == null || data.length == 0) {
                return null;
            }
            Stations s = Stations.parse(decode(data));
            return s.names.length > 0 ? s : null;
        } catch (Throwable t) {
            return null;
        } finally {
            if (e != null) {
                try {
                    e.destroy();
                } catch (Throwable t) {
                }
            }
            if (rs != null) {
                try {
                    rs.closeRecordStore();
                } catch (Throwable t) {
                }
            }
        }
    }

    static boolean save(Stations stations) {
        RecordStore rs = null;
        RecordEnumeration e = null;
        try {
            byte[] data = encode(stations.text());
            rs = RecordStore.openRecordStore(NAME, true);
            e = rs.enumerateRecords(null, null, false);
            if (e.hasNextElement()) {
                int id = e.nextRecordId();
                rs.setRecord(id, data, 0, data.length);
            } else {
                rs.addRecord(data, 0, data.length);
            }
            return true;
        } catch (Throwable t) {
            return false;
        } finally {
            if (e != null) {
                try {
                    e.destroy();
                } catch (Throwable t) {
                }
            }
            if (rs != null) {
                try {
                    rs.closeRecordStore();
                } catch (Throwable t) {
                }
            }
        }
    }

    static void reset() {
        try {
            RecordStore.deleteRecordStore(NAME);
        } catch (Throwable t) {
        }
    }

    private static byte[] encode(String text) {
        try {
            return text.getBytes("UTF-8");
        } catch (Throwable t) {
            return text.getBytes();
        }
    }

    private static String decode(byte[] data) {
        try {
            return new String(data, "UTF-8");
        } catch (Throwable t) {
            return new String(data);
        }
    }
}
