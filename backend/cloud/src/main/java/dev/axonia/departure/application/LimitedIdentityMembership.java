package dev.axonia.departure.application;

import org.springframework.stereotype.Component;

import dev.axonia.departure.api.IdentityMembership;
import lombok.RequiredArgsConstructor;

/**
 * Adds people once {@link IdentityPlaces} has a place for them. Whoever waits for one holds no connection, so it must
 * not be called inside a transaction.
 */
@Component
@RequiredArgsConstructor
class LimitedIdentityMembership implements IdentityMembership {

    private final LockedIdentityMembership steps;
    private final IdentityPlaces places;

    @Override
    public boolean confirm(String organizationId, String subject) {

        return places.inTurn(subject, () -> steps.confirm(organizationId, subject))
                .orElseThrow(() -> new IdentityProviderBusyException(
                        "This membership is saved, but signing in is not ready yet. Try again in a moment."));
    }

    /** For somebody still recorded as out, whose return here follows. */
    void addAheadOfReturn(String organizationId, String subject) {

        places.inTurn(subject, () -> {
            steps.addAheadOfReturn(organizationId, subject);
            return true;
        }).orElseThrow(() -> new IdentityProviderBusyException(
                "Nothing has changed yet, because sign-in is busy. Try again in a moment."));
    }
}
