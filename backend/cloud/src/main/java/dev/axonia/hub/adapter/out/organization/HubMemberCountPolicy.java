package dev.axonia.hub.adapter.out.organization;

import java.util.Optional;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.hub.application.port.out.HubCards;
import dev.axonia.hub.domain.HubCard;
import dev.axonia.organization.api.spi.MemberCountPolicy;
import lombok.RequiredArgsConstructor;

/**
 * A hub counts its members itself: the counter is bumped on every join and dropped on every leave, and it is the number
 * the hub's public directory card shows, so its administrator is told the same one.
 */
@Component
@RequiredArgsConstructor
class HubMemberCountPolicy implements MemberCountPolicy {

    private final HubCards hubCards;

    @Override
    @Transactional(readOnly = true)
    public Optional<Long> memberCount(String organizationId) {

        return hubCards.card(organizationId).map(HubCard::memberCount);
    }
}
