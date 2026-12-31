package dev.axonia.identity.application;

import org.springframework.stereotype.Component;

import dev.axonia.identity.api.IdentityClaims;
import dev.axonia.identity.application.port.out.UserStore;
import dev.axonia.identity.application.port.out.VouchedAddresses;
import dev.axonia.identity.domain.ArrivingProfile;
import lombok.RequiredArgsConstructor;

/**
 * Matches somebody who has no profile yet to the one their directory pushed: by the address their token carries, then
 * by those their Organization vouches for, where one that is switched off decides over any other. The second question
 * may leave the application, so it is asked only where a profile waits for an answer.
 */
@Component
@RequiredArgsConstructor
public class ArrivingProfiles {

    private final UserStore users;
    private final VouchedAddresses vouchedAddresses;

    public ArrivingProfile of(String organizationId, IdentityClaims caller) {

        var byToken = at(organizationId, caller.email());
        if (byToken.isKnown() || !users.hasProfilesAwaitingArrival(organizationId)) {
            return byToken;
        }
        var matches = vouchedAddresses.of(organizationId, caller.userId()).stream()
                .map(address -> at(organizationId, address)).filter(ArrivingProfile::isKnown).toList();
        return matches.stream().filter(ArrivingProfile::switchedOff).findFirst().or(() -> matches.stream().findFirst())
                .orElse(ArrivingProfile.NONE);
    }

    private ArrivingProfile at(String organizationId, String address) {

        return address == null || address.isBlank()
                ? ArrivingProfile.NONE
                : ArrivingProfile.among(users.findAllByEmail(organizationId, address));
    }
}
