package dev.axonia.broker.application;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.web.client.ResourceAccessException;

import dev.axonia.broker.application.port.out.DomainSettlementStore;
import dev.axonia.broker.application.port.out.DomainSettlementStore.Due;
import dev.axonia.broker.application.port.out.EmailDomainClaimStore;
import dev.axonia.broker.application.port.out.IdentityBrokerAdmin;
import dev.axonia.broker.application.port.out.OrganizationRoutingLock;
import dev.axonia.broker.application.port.out.SsoConnectionDomainStore;
import dev.axonia.broker.application.port.out.SsoConnectionStore;
import dev.axonia.broker.domain.DomainSettlement;
import dev.axonia.broker.domain.EmailDomainClaimRecord;
import dev.axonia.broker.domain.ProvedDomain;
import dev.axonia.broker.domain.SsoConnectionDomainRecord;
import dev.axonia.broker.domain.SsoConnectionRecord;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class EmailDomainReleaseTest {

    private static final Instant PROVED = Instant.parse("2026-09-11T04:00:00Z");
    private static final Due WITHDRAWN = new Due(UUID.randomUUID(), "withdrawn.example", null);
    private static final Due WRITTEN = new Due(UUID.randomUUID(), null, "acme-new");
    private static final Due HELD = new Due(UUID.randomUUID(), null, "acme-okta");
    private static final Due ROUTED = new Due(UUID.randomUUID(), null, "acme-okta--vouched");

    private final OrganizationRoutingLock lock = mock(OrganizationRoutingLock.class);
    private final SsoConnectionDomainStore routes = mock(SsoConnectionDomainStore.class);
    private final SsoConnectionStore connections = mock(SsoConnectionStore.class);
    private final EmailDomainClaimStore claims = mock(EmailDomainClaimStore.class);
    private final DomainSettlementStore settlements = mock(DomainSettlementStore.class);
    private final IdentityBrokerAdmin keycloak = mock(IdentityBrokerAdmin.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final EmailDomainRelease sut = new EmailDomainRelease(lock, routes, connections, claims, settlements,
            keycloak, events);

    @BeforeEach
    void anOrganizationWithTwoConnections() {

        when(connections.findByOrganizationId("acme"))
                .thenReturn(List.of(SsoConnectionRecord.builder().keycloakIdpAlias("acme-okta").build(),
                        SsoConnectionRecord.builder().keycloakIdpAlias("acme-entra").build()));
        when(claims.findByOrganizationIdOrderByDomain("acme"))
                .thenReturn(List.of(claim("asked.example").build(), claim("kept.example").verifiedAt(PROVED).build(),
                        claim("vouched.example").verifiedAt(PROVED).vouchedByConnectionId(7L).build()));
        when(routes.findByOrganizationId("acme")).thenReturn(List.of(route(1L, "Kept.example", "acme-okta"),
                route(1L, "asked.example", "acme-okta"), route(1L, "vouched.example", "acme-okta--vouched")));
    }

    @Test
    void aFreedDomainLosesItsRouteAndIsDueAtKeycloakOnceThatIsCommitted() {

        var routed = routes.findByOrganizationId("acme").getFirst();

        sut.free("acme", List.of("kept.example"));

        verify(routes).deleteAll(List.of(routed));
        verify(settlements).due("acme", Set.of("kept.example"));
        verify(events).publishEvent(new EmailDomainsDue("acme"));
        verifyNoInteractions(keycloak);
    }

    @Test
    void aWriteToAConnectionLeavesNothingDueWhenItIsCommitted() {

        var written = List.of(UUID.randomUUID());
        when(settlements.dueAfterAConnectionWrite("acme", List.of("kept.example"), Set.of())).thenReturn(written);

        sut.connectionWritten("acme", List.of("kept.example"), Set.of(), Set.of());

        verify(settlements).settled(written);
    }

    @Test
    void itAlsoSettlesTheProviderAnEarlierWriteLeftDueUnderTheSameAlias() {

        var written = UUID.randomUUID();
        when(settlements.dueIn("acme")).thenReturn(List.of(WITHDRAWN, WRITTEN, HELD));
        when(settlements.dueAfterAConnectionWrite("acme", List.of(), Set.of("acme-new"))).thenReturn(List.of(written));

        sut.connectionWritten("acme", List.of(), Set.of("acme-new"), Set.of("acme-new"));

        verify(settlements).settled(List.of(WRITTEN.id(), written));
    }

    @Test
    void aProviderAnEarlierWriteLeftDueStaysWhenThisWriteProvisionsIt() {

        when(settlements.dueIn("acme")).thenReturn(List.of(WITHDRAWN, WRITTEN, HELD));

        sut.connectionWritten("acme", List.of(), Set.of(), Set.of("acme-new"));

        verify(settlements).settled(List.of(WRITTEN.id()));
    }

    @Test
    void whatIsDueIsSettledFromTheClaimsAndTheRoutesUnderTheRoutingLock() {

        when(settlements.dueIn("acme")).thenReturn(List.of(WITHDRAWN, WRITTEN, HELD, ROUTED));
        var order = inOrder(lock, settlements, claims, keycloak);

        sut.settle("acme");

        order.verify(lock).lock("acme");
        order.verify(settlements).dueIn("acme");
        order.verify(claims).findByOrganizationIdOrderByDomain("acme");
        order.verify(keycloak).settle("acme",
                DomainSettlement.builder().due(Set.of("withdrawn.example"))
                        .claimed(Set.of("asked.example", "kept.example", "vouched.example"))
                        .proved(List.of(ProvedDomain.byRecord("kept.example"), new ProvedDomain("vouched.example", 7L)))
                        .aliasByDomain(Map.of("kept.example", "acme-okta")).leftovers(Set.of("acme-new")).build());
        order.verify(settlements).settled(List.of(WITHDRAWN.id(), WRITTEN.id(), HELD.id(), ROUTED.id()));
    }

    @Test
    void whatKeycloakDoesNotAnswerStaysDue() {

        when(settlements.dueIn("acme")).thenReturn(List.of(WITHDRAWN));
        doThrow(new ResourceAccessException("down")).when(keycloak).settle(any(), any());

        assertThatThrownBy(() -> sut.settle("acme")).isInstanceOf(ResourceAccessException.class);

        verify(settlements, never()).settled(any());
        assertThat(sut.isDue("acme")).isTrue();
    }

    @Test
    void withNothingDueKeycloakIsNotAsked() {

        sut.settle("acme");

        assertThat(sut.isDue("acme")).isFalse();
        verifyNoInteractions(keycloak);
    }

    @Test
    void theLockIsTheOneRoutingTakes() {

        sut.lock("acme");

        verify(lock).lock("acme");
    }

    private static EmailDomainClaimRecord.EmailDomainClaimRecordBuilder claim(String domain) {
        return EmailDomainClaimRecord.builder().domain(domain);
    }

    private static SsoConnectionDomainRecord route(Long connectionId, String domain, String alias) {
        return SsoConnectionDomainRecord.builder().ssoConnectionId(connectionId).domain(domain).keycloakIdpAlias(alias)
                .build();
    }
}
