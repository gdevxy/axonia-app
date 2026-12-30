package dev.axonia.hub.adapter.out.roundup;

import java.util.Optional;

import org.springframework.stereotype.Component;

import dev.axonia.hub.application.HubKind;
import dev.axonia.roundup.api.spi.RoundupAvailabilityPolicy;
import lombok.RequiredArgsConstructor;

/**
 * A hub has no provisioned directory a roundup could be addressed to, so none is produced for it and its administrators
 * are not offered a switch for a message that would never be sent.
 */
@Component
@RequiredArgsConstructor
class HubRoundupAvailabilityPolicy implements RoundupAvailabilityPolicy {

    private final HubKind hubKind;

    @Override
    public Optional<Boolean> available(String organizationId) {

        return hubKind.isHub(organizationId) ? Optional.of(false) : Optional.empty();
    }
}
