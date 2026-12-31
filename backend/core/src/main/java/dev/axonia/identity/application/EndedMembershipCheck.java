package dev.axonia.identity.application;

import org.springframework.stereotype.Service;

import dev.axonia.identity.api.IdentityClaims;
import dev.axonia.identity.api.MemberPresence;
import lombok.RequiredArgsConstructor;

/**
 * Whether the caller is out of the Organization they name: their membership has ended, or their profile is off. Holds
 * no transaction of its own, because matching somebody who arrives may ask a remote identity provider.
 */
@Service
@RequiredArgsConstructor
public class EndedMembershipCheck {

    private final MemberPresence presence;
    private final ArrivingProfiles arrivingProfiles;
    private final SwitchedOffArrival switchedOffArrival;

    public boolean isOut(String organizationId, IdentityClaims caller) {

        return switch (presence.of(organizationId, caller.userId())) {
            case OUT -> true;
            case IN -> false;
            case UNKNOWN -> arrivingProfiles.of(organizationId, caller).switchedOff()
                    && switchedOffArrival.isStillOut(organizationId, caller);
        };
    }
}
