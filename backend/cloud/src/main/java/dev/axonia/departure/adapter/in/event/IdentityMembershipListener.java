package dev.axonia.departure.adapter.in.event;

import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import dev.axonia.departure.application.IdentityMembershipOutdated;
import dev.axonia.departure.application.IdentityPlaces;
import dev.axonia.departure.application.IdentityRemoval;
import dev.axonia.departure.application.IdentityReturn;
import dev.axonia.departure.application.MembershipErased;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Tells the identity provider that somebody is out or back, once that is committed. The request still holds its
 * connection then and the step takes another, so it runs only where a place is free and never waits for one. A change
 * that is not passed on is harmless: what is recorded decides about every request, and {@code IdentityCatchUpSweep}
 * repeats it.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class IdentityMembershipListener {

    private final IdentityPlaces places;
    private final IdentityRemoval identityRemoval;
    private final IdentityReturn identityReturn;

    /** At most one of the two is still due, whichever decision came last. */
    @TransactionalEventListener
    void on(IdentityMembershipOutdated event) {

        try {
            var passedOn = places.ifFree(() -> {
                identityRemoval.catchUp(event.organizationId(), event.subject());
                identityReturn.catchUp(event.organizationId(), event.subject());
            });
            if (!passedOn) {
                log.info(
                        "A change of membership in Organization '{}' is passed on to the identity provider by the sweep",
                        event.organizationId());
            }
        } catch (RuntimeException ex) {
            log.error("The identity provider missed a change of membership in Organization '{}': it stands here and is "
                    + "repeated", event.organizationId(), ex);
        }
    }

    /** Nothing recorded is left to repeat this one: the erasure deletes the whole account right after. */
    @TransactionalEventListener
    void on(MembershipErased event) {

        try {
            if (!places.ifFree(() -> identityRemoval.erased(event.organizationId(), event.subject()))) {
                log.info("A membership of Organization '{}' ends at the identity provider with the erased account",
                        event.organizationId());
            }
        } catch (RuntimeException ex) {
            log.error("The identity provider missed an erasure in Organization '{}': erasing the account ends the "
                    + "membership too", event.organizationId(), ex);
        }
    }
}
