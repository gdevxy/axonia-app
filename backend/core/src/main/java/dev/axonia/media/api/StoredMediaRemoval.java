package dev.axonia.media.api;

import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Deletes stored media together with the rows that named it. Object storage has no rollback, so it waits for the
 * commit. A failure there is logged and never fatal: an orphaned image is acceptable residue, a row is not.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StoredMediaRemoval {

    private final MediaStorage mediaStorage;

    /** Must be called inside the transaction that deletes the rows. */
    public void afterCommit(List<String> keys) {

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

            @Override
            public void afterCommit() {

                keys.forEach(StoredMediaRemoval.this::deleteQuietly);
            }
        });
    }

    private void deleteQuietly(String key) {

        try {
            mediaStorage.delete(key);
        } catch (RuntimeException ex) {
            log.warn("Orphaned media blob '{}': storage delete failed after its rows were deleted", key, ex);
        }
    }
}
