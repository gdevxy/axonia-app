package dev.axonia.broker.application;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import dev.axonia.broker.adapter.out.persistence.OrganizationRoutingLockTest;
import dev.axonia.broker.application.ConnectionRouting.RoutePlanRequest;
import dev.axonia.broker.application.port.out.OrganizationRoutingLock;
import dev.axonia.broker.application.port.out.SsoConnectionDomainStore;

import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;

/**
 * {@link OrganizationRoutingLockTest} proves the lock serialises; this proves every broker write actually takes it, and
 * takes it before reading the rows its plan is derived from. A plan read before the lock would be the stale read the
 * lock exists to prevent, held under it.
 */
class ConnectionRoutingLockTest {

    private static final RoutePlanRequest REQUEST = RoutePlanRequest.of(7L, "acme", "acme-okta",
            List.of("acme.example"));

    private final SsoConnectionDomainStore repository = mock(SsoConnectionDomainStore.class);
    private final EmailDomainClaims emailDomainClaims = mock(EmailDomainClaims.class);
    private final OrganizationRoutingLock lock = mock(OrganizationRoutingLock.class);
    private final ConnectionRouting sut = new ConnectionRouting(repository, emailDomainClaims, lock);
    private final InOrder order = inOrder(lock, repository, emailDomainClaims);

    @Test
    void planningACreateLocksTheOrganizationBeforeReadingIt() {

        // when
        sut.planForCreate(REQUEST);

        // then
        order.verify(lock).lock("acme");
        order.verify(emailDomainClaims).verifiedDomainsOf("acme");
    }

    @Test
    void planningAnUpdateLocksTheOrganizationBeforeReadingIt() {

        // when
        sut.planForUpdate(REQUEST);

        // then
        order.verify(lock).lock("acme");
        order.verify(repository).findBySsoConnectionId(7L);
    }

    @Test
    void removingAConnectionLocksItsOrganization() {

        // when
        sut.lockOrganization("acme");

        // then
        order.verify(lock).lock("acme");
        order.verifyNoMoreInteractions();
    }
}
