package javax.microedition.rms;

public class RecordStore {
    public static RecordStore openRecordStore(String name,
            boolean createIfNecessary) throws RecordStoreException {
        return null;
    }

    public void closeRecordStore() throws RecordStoreException {
    }

    public int getNumRecords() throws RecordStoreException {
        return 0;
    }

    public RecordEnumeration enumerateRecords(RecordFilter filter,
            RecordComparator comparator, boolean keepUpdated)
            throws RecordStoreException {
        return null;
    }

    public byte[] getRecord(int recordId) throws RecordStoreException {
        return null;
    }

    public int addRecord(byte[] data, int offset, int numBytes)
            throws RecordStoreException {
        return 0;
    }

    public void setRecord(int recordId, byte[] data, int offset, int numBytes)
            throws RecordStoreException {
    }

    public static void deleteRecordStore(String name)
            throws RecordStoreException {
    }
}
