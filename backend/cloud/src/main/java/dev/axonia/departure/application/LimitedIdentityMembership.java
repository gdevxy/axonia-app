package dev.axonia.departure.application;

import java.util.Collection;

import org.springframework.stereotype.Component;

import dev.axonia.departure.api.IdentityMembership;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Adds and removes people once {@link IdentityPlaces} has a place for them. Whoever waits for one holds no connection,
 * so it must not be called inside a transaction.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class LimitedIdentityMembership implements IdentityMembership {

    static final int PASSED_ON_AT_ONCE = 20;

    private final LockedIdentityMembership steps;
    private final IdentityPlaces places;
    private final IdentityRemoval removals;

    @Override
    public void passOn(String organizationId, Collection<String> subjects) {

        try {
            var passedOn = subjects.stream().limit(PASSED_ON_AT_ONCE)
                    .takeWhile(subject -> places.ifFree(() -> removals.catchUp(organizationId, subject))).count();
            log.info(
                    "{} of {} memberships of Organization '{}' ended at the identity provider, the sweep ends the rest",
                    passedOn, subjects.size(), organizationId);
        } catch (RuntimeException ex) {
            log.warn("The identity provider missed memberships that ended in Organization '{}': the sweep repeats them",
                    organizationId, ex);
        }
    }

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
