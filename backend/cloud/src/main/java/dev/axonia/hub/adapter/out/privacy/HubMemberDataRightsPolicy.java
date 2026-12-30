package dev.axonia.hub.adapter.out.privacy;

import java.util.Optional;

import org.springframework.stereotype.Component;

import dev.axonia.hub.application.HubKind;
import dev.axonia.privacy.api.spi.MemberDataRightsPolicy;
import lombok.RequiredArgsConstructor;

/**
 * A hub's members exercise their own data rights: each can export what the hub holds about them and erase their account
 * from it. For the same reason a hub offers no whole-Organization export: its Owner already gets everything the hub
 * holds by leaving it, and that export exists for the enterprise tenants that have no such escape hatch.
 */
@Component
@RequiredArgsConstructor
class HubMemberDataRightsPolicy implements MemberDataRightsPolicy {

    private final HubKind hubKind;

    @Override
    public Optional<Boolean> exercisedByMembers(String organizationId) {

        return hubKind.isHub(organizationId) ? Optional.of(true) : Optional.empty();
    }
}
