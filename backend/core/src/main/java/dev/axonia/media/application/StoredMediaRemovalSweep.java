package dev.axonia.media.application;

import org.springframework.stereotype.Component;

import dev.axonia.media.api.MediaStorage;
import dev.axonia.media.application.port.out.PendingMediaRemovals;
import dev.axonia.media.application.port.out.PendingMediaRemovals.PendingMediaRemoval;
import dev.axonia.media.application.port.out.StoredMediaRemovalStore;
import dev.axonia.shared.api.schedule.SweepHeartbeat;
import dev.axonia.shared.api.schedule.SweepHeartbeat.Sweep;
import dev.axonia.shared.api.tenancy.OrganizationScope;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** Deletes every stored image that still has to go, and forgets it once the store no longer holds it. */
@Component
@RequiredArgsConstructor
@Slf4j
public class StoredMediaRemovalSweep {

    private final PendingMediaRemovals pending;
    private final StoredMediaRemovalStore removals;
    private final MediaStorage mediaStorage;
    private final SweepHeartbeat heartbeat;

    public void tick() {

        heartbeat.record(Sweep.STORED_MEDIA_REMOVAL, () -> pending.all().forEach(this::carryOut));
    }

    private void carryOut(PendingMediaRemoval removal) {

        try {
            mediaStorage.delete(removal.key());
            OrganizationScope.runAs(removal.organizationId(), () -> removals.remove(removal.key()));
        } catch (RuntimeException e) {
            log.warn("Deleting stored image '{}' failed: {}", removal.key(), e.getClass().getSimpleName());
        }
    }
}
