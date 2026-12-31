package dev.axonia.broker.application;

import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import dev.axonia.broker.adapter.out.persistence.OrganizationRoutingLockTest;
import dev.axonia.broker.application.ConnectionRouting.RoutePlanRequest;
import dev.axonia.broker.application.port.out.OrganizationRoutingLock;
import dev.axonia.broker.application.port.out.SsoConnectionDomainStore;
import dev.axonia.broker.domain.ProvedDomain;
import dev.axonia.broker.domain.SsoAliases;
import dev.axonia.broker.domain.SsoConnectionDomainRecord;

import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
    private final EmailDomainRelease release = mock(EmailDomainRelease.class);
    private final ConnectionRouting sut = new ConnectionRouting(repository, emailDomainClaims, lock, release);
    private final InOrder order = inOrder(lock, repository, emailDomainClaims);

    @Test
    void planningACreateLocksTheOrganizationBeforeReadingIt() {

        // when
        sut.planForCreate(REQUEST);

        // then
        order.verify(lock).lock("acme");
        order.verify(emailDomainClaims).provedDomainsOf("acme");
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

    @Test
    void theProvedDomainsAWriteTouchesStayDueUntilItIsCommitted() {

        when(emailDomainClaims.provedDomainsOf("acme"))
                .thenReturn(Stream.of("acme.example", "before.example", "routed.example", "other.example")
                        .map(ProvedDomain::byRecord).toList());
        when(repository.findBySsoConnectionId(7L)).thenReturn(List.of(SsoConnectionDomainRecord.builder()
                .ssoConnectionId(7L).domain("routed.example").keycloakIdpAlias("acme-okta").build()));

        sut.planForUpdate(RoutePlanRequest.builder().connectionId(7L).organizationId("acme").baseAlias("acme-okta")
                .typedDomains(List.of("Acme.example", "unproved.example")).previousDomains(List.of("before.example"))
                .build());

        verify(release).connectionWritten("acme", List.of("acme.example", "before.example", "routed.example"),
                Set.of(SsoAliases.forDomain("acme", "acme-okta", "acme.example")));
    }

    @Test
    void aNewConnectionCreatesTheProviderOfItsBaseAlias() {

        sut.planForCreate(RoutePlanRequest.builder().connectionId(7L).organizationId("acme").baseAlias("acme-okta")
                .typedDomains(List.of()).previousDomains(List.of()).build());

        verify(release).connectionWritten("acme", List.of(), Set.of("acme-okta"));
    }

    @Test
    void aDomainThatLostItsRowKeepsTheProviderItHad() {

        when(emailDomainClaims.provedDomainsOf("acme"))
                .thenReturn(List.of(ProvedDomain.byRecord("again.example"), ProvedDomain.byRecord("routed.example")));
        when(repository.findBySsoConnectionId(7L)).thenReturn(List.of(SsoConnectionDomainRecord.builder()
                .ssoConnectionId(7L).domain("routed.example").keycloakIdpAlias("acme-okta").build()));

        sut.planForUpdate(RoutePlanRequest.builder().connectionId(7L).organizationId("acme").baseAlias("acme-okta")
                .typedDomains(List.of("again.example", "routed.example"))
                .previousDomains(List.of("again.example", "routed.example")).build());

        verify(release).connectionWritten("acme", List.of("again.example", "routed.example"), Set.of());
    }
}
