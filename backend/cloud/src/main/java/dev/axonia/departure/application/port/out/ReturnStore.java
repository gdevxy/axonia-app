package dev.axonia.departure.application.port.out;

import java.util.List;

/** Who is back in an Organization and still has to be added to it at the identity provider. */
public interface ReturnStore {

    /** Recording somebody twice keeps the one record. */
    void record(String organizationId, String subject);

    List<String> pendingIn(String organizationId);

    /** Never waits: whoever holds the record, such as a deletion, is taking it away. */
    void settled(String organizationId, String subject);
}
