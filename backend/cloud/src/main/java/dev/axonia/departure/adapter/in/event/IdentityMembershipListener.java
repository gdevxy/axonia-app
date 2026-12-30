package dev.axonia.departure.adapter.in.event;

import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import dev.axonia.broker.api.IdentityOrganizations;
import dev.axonia.departure.application.IdentityRemoval;
import dev.axonia.departure.application.MembershipEnded;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Tells the identity provider that somebody is out, once that is committed. A failure is logged and harmless: the
 * recorded departure decides about every request, and {@code IdentityRemovalSweep} repeats it.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class IdentityMembershipListener {

    private final IdentityOrganizations identityOrganizations;
    private final IdentityRemoval identityRemoval;

    @TransactionalEventListener
    void on(MembershipEnded event) {

        try {
            identityOrganizations.removeMember(event.organizationId(), event.subject());
            identityRemoval.confirm(event.organizationId(), event.subject());
        } catch (RuntimeException ex) {
            log.error("Identity-provider member removal failed for Organization '{}': the local departure is committed "
                    + "and refuses every request", event.organizationId(), ex);
        }
    }
}
