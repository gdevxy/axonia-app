package dev.axonia.identity.application;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.identity.api.EndedMemberships;
import dev.axonia.identity.api.MemberPresence;
import dev.axonia.identity.api.UserDirectory;
import dev.axonia.identity.api.UserDirectory.MemberStatus;
import dev.axonia.identity.application.port.out.UserStore;
import dev.axonia.identity.domain.UserAccount;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
class MemberPresenceAdapter implements MemberPresence {

    private final EndedMemberships endedMemberships;
    private final UserStore users;

    @Override
    @Transactional(readOnly = true)
    public Presence of(String organizationId, String userId) {

        if (endedMemberships.hasEnded(organizationId, userId)) {
            return Presence.OUT;
        }
        return users.findByOrganizationIdAndUserId(organizationId, userId).map(MemberPresenceAdapter::presenceOf)
                .orElse(Presence.UNKNOWN);
    }

    private static Presence presenceOf(UserAccount account) {

        return UserDirectory.statusOf(account.active()) == MemberStatus.DEACTIVATED ? Presence.OUT : Presence.IN;
    }
}
