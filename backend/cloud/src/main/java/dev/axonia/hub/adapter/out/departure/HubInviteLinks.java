package dev.axonia.hub.adapter.out.departure;

import java.time.Clock;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.departure.api.spi.ResettableInvites;
import dev.axonia.hub.application.port.out.CommunityInviteStore;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
class HubInviteLinks implements ResettableInvites {

    private final CommunityInviteStore inviteStore;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public boolean existIn(String organizationId) {

        var now = clock.instant();
        return inviteStore.listNewestFirst(organizationId).stream().anyMatch(invite -> invite.isUsable(now));
    }
}
