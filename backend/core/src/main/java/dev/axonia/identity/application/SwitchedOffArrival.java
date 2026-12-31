package dev.axonia.identity.application;

import java.time.Clock;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.identity.api.DirectoryDecision;
import dev.axonia.identity.api.IdentityClaims;
import dev.axonia.identity.api.MemberPresence;
import dev.axonia.identity.application.port.out.UserStore;
import dev.axonia.organization.api.OrganizationRegistry;
import lombok.RequiredArgsConstructor;

/**
 * A directory can switch somebody off before they ever sign in. Their first sign-in takes the profile's subject, so
 * that switching them on again finds them.
 */
@Component
@RequiredArgsConstructor
class SwitchedOffArrival {

    private final MemberPresence presence;
    private final ArrivingProfiles arrivingProfiles;
    private final UserStore users;
    private final OrganizationRegistry organizations;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    /** Reads everything again under the membership lock, since the directory may have decided otherwise meanwhile. */
    @Transactional
    public boolean isStillOut(String organizationId, IdentityClaims caller) {

        organizations.lockMembership(organizationId);
        if (presence.isOut(organizationId, caller.userId())) {
            return true;
        }
        var arriving = arrivingProfiles.of(organizationId, caller);
        if (arriving.switchedOff()) {
            arriving.unclaimed().ifPresent(profile -> {
                users.attachSub(profile.id(), caller.userId(), clock.instant());
                events.publishEvent(new DirectoryDecision(organizationId, caller.userId(), false));
            });
        }
        return arriving.switchedOff();
    }
}
