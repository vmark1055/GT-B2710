package javax.microedition.rms;

public interface RecordEnumeration {
    int numRecords() throws RecordStoreException;

    byte[] nextRecord() throws RecordStoreException;

    int nextRecordId() throws RecordStoreException;

    boolean hasNextElement();

    void destroy();

    void keepUpdated(boolean keepUpdated);
}
