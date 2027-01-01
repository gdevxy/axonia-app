package dev.axonia.media.api;

import java.util.Collection;

/**
 * Deletes stored media together with the rows that named it. Object storage has no rollback, so the objects go after
 * the commit, and one that is still there then is tried again until the store no longer holds it.
 */
public interface StoredMediaRemoval {

    /** Must be called inside the transaction that drops the last row naming these keys. */
    void remove(String organizationId, Collection<String> keys);

    /** The same for one key. A {@code null} names nothing and removes nothing. */
    void remove(String organizationId, String key);
}
