package dev.axonia.hub.adapter.out.community;

import java.util.Optional;

import org.springframework.stereotype.Component;

import dev.axonia.community.api.spi.CommunityCountPolicy;
import dev.axonia.hub.application.HubKind;
import lombok.RequiredArgsConstructor;

/**
 * A hub holds exactly one community, provisioned with it and 1:1 with it: joining the hub is joining that community. So
 * no second one can be started there, and the one it has cannot be archived.
 */
@Component
@RequiredArgsConstructor
class HubCommunityCountPolicy implements CommunityCountPolicy {

    private final HubKind hubKind;

    @Override
    public Optional<Boolean> countFixedAtFounding(String organizationId) {

        return hubKind.isHub(organizationId) ? Optional.of(true) : Optional.empty();
    }
}
