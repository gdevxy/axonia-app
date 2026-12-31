package dev.axonia.departure.adapter.in.event;

import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import dev.axonia.departure.application.IdentityMembershipOutdated;
import dev.axonia.departure.application.IdentityRemoval;
import dev.axonia.departure.application.IdentityReturn;
import dev.axonia.departure.application.MembershipErased;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Tells the identity provider that somebody is out or back, once that is committed. A failure is logged and harmless:
 * the recorded departure decides about every request, and {@code IdentityCatchUpSweep} repeats it.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class IdentityMembershipListener {

    private final IdentityRemoval identityRemoval;
    private final IdentityReturn identityReturn;

    /** At most one of the two is still due, whichever decision came last. */
    @TransactionalEventListener
    void on(IdentityMembershipOutdated event) {

        try {
            identityRemoval.catchUp(event.organizationId(), event.subject());
            identityReturn.catchUp(event.organizationId(), event.subject());
        } catch (RuntimeException ex) {
            log.error("The identity provider missed a change of membership in Organization '{}': it stands here and is "
                    + "repeated", event.organizationId(), ex);
        }
    }

    /** Erasing again repeats this one, as nothing recorded is left to repeat it. */
    @TransactionalEventListener
    void on(MembershipErased event) {

        try {
            identityRemoval.erased(event.organizationId(), event.subject());
        } catch (RuntimeException ex) {
            log.error("The identity provider missed an erasure in Organization '{}': erasing the account ends the "
                    + "membership too", event.organizationId(), ex);
        }
    }
}
