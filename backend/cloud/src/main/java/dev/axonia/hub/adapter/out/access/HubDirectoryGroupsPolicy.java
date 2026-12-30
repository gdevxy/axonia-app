package dev.axonia.hub.adapter.out.access;

import java.util.Optional;

import org.springframework.stereotype.Component;

import dev.axonia.access.api.spi.DirectoryGroupsPolicy;
import dev.axonia.hub.application.HubKind;
import lombok.RequiredArgsConstructor;

/**
 * A hub brokers no directory of its own: its members arrive through social or native sign-in, so no token reaching it
 * can carry a {@code groups} claim, and a group bound to a role there would grant nothing, forever.
 */
@Component
@RequiredArgsConstructor
class HubDirectoryGroupsPolicy implements DirectoryGroupsPolicy {

    private final HubKind hubKind;

    @Override
    public Optional<Boolean> groupsApply(String organizationId) {

        return hubKind.isHub(organizationId) ? Optional.of(false) : Optional.empty();
    }
}
