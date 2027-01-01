package dev.axonia.media.application;

import java.time.Clock;
import java.util.Collection;
import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import dev.axonia.media.api.MediaStorage;
import dev.axonia.media.api.StoredMediaRemoval;
import dev.axonia.media.application.port.out.StoredMediaRemovalStore;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** The sweep forgets a removal, also one that succeeded here: deleting an object that is gone is no failure. */
@Slf4j
@Component
@RequiredArgsConstructor
public class StoredMediaRemovalService implements StoredMediaRemoval {

    private final StoredMediaRemovalStore removals;
    private final MediaStorage mediaStorage;
    private final Clock clock;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void remove(String organizationId, Collection<String> keys) {

        if (keys.isEmpty()) {
            return;
        }
        removals.add(organizationId, keys, clock.instant());
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

            @Override
            public void afterCommit() {

                keys.forEach(StoredMediaRemovalService.this::deleteNow);
            }
        });
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void remove(String organizationId, String key) {

        if (key != null) {
            remove(organizationId, List.of(key));
        }
    }

    private void deleteNow(String key) {

        try {
            mediaStorage.delete(key);
        } catch (RuntimeException e) {
            log.warn("Stored image '{}' could not be deleted and is tried again later", key, e);
        }
    }
}
