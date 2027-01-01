package dev.axonia.broker.application;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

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
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Keeps an Organization's hold on an email domain at Keycloak in line with its claim and its route.
 *
 * <p>
 * What is stored here decides. A change writes down which domains are due in its own transaction, Keycloak follows once
 * that is committed, and {@link EmailDomainReleaseSweep} repeats whatever is still due.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class EmailDomainRelease {

    private final OrganizationRoutingLock routingLock;
    private final SsoConnectionDomainStore routes;
    private final SsoConnectionStore connections;
    private final EmailDomainClaimStore claims;
    private final DomainSettlementStore settlements;
    private final IdentityBrokerAdmin identityBrokerAdmin;
    private final ApplicationEventPublisher events;

    @Transactional(propagation = Propagation.MANDATORY)
    public void lock(String organizationId) {
        routingLock.lock(organizationId);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void free(String organizationId, List<String> domains) {

        var freed = Set.copyOf(domains);
        routes.deleteAll(routes.findByOrganizationId(organizationId).stream()
                .filter(row -> freed.contains(EmailDomainClaims.normalised(row.getDomain()))).toList());
        due(organizationId, freed);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void due(String organizationId, Collection<String> domains) {

        settlements.due(organizationId, domains);
        events.publishEvent(new EmailDomainsDue(organizationId));
    }

    /**
     * For a write to a connection, which reaches Keycloak before it is committed: its domains and the providers it
     * creates stay due unless it is. Once it is, no provider it provisions is due any more, whichever write left it so.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void connectionWritten(String organizationId, Collection<String> domains, Set<String> createdAliases,
            Set<String> provisionedAliases) {

        var earlier = settlements.dueIn(organizationId).stream()
                .filter(due -> due.afterAConnectionWrite() && provisionedAliases.contains(due.providerAlias()))
                .map(Due::id);
        var written = settlements.dueAfterAConnectionWrite(organizationId, domains, createdAliases);
        settlements.settled(Stream.concat(earlier, written.stream()).toList());
    }

    @Transactional(readOnly = true)
    public boolean isDue(String organizationId) {
        return !settlements.dueIn(organizationId).isEmpty();
    }

    /** Under the routing lock, because Keycloak replaces the whole list of domains and every writer reads it first. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void settle(String organizationId) {

        routingLock.lock(organizationId);
        var due = settlements.dueIn(organizationId);
        if (due.isEmpty()) {
            return;
        }
        if (due.stream().anyMatch(Due::afterAConnectionWrite)) {
            log.warn("A write to a connection of organization {} did not complete, and the providers it created go",
                    organizationId);
        }
        identityBrokerAdmin.settle(organizationId, settlementOf(organizationId, due));
        settlements.settled(due.stream().map(Due::id).toList());
    }

    private DomainSettlement settlementOf(String organizationId, List<Due> due) {

        var claimed = claims.findByOrganizationIdOrderByDomain(organizationId);
        var proved = claimed.stream().filter(claim -> claim.getVerifiedAt() != null)
                .map(EmailDomainClaimRecord::provedDomain).toList();
        var routed = routes.findByOrganizationId(organizationId);
        return DomainSettlement.builder()
                .due(due.stream().map(Due::domain).filter(Objects::nonNull).collect(Collectors.toSet()))
                .claimed(claimed.stream().map(EmailDomainClaimRecord::getDomain).collect(Collectors.toSet()))
                .proved(proved).aliasByDomain(aliasByDomain(routed, proved))
                .leftovers(leftovers(organizationId, due, routed)).build();
    }

    private Set<String> leftovers(String organizationId, List<Due> due, List<SsoConnectionDomainRecord> routed) {

        var inUse = Stream
                .concat(connections.findByOrganizationId(organizationId).stream()
                        .map(SsoConnectionRecord::getKeycloakIdpAlias),
                        routed.stream().map(SsoConnectionDomainRecord::getKeycloakIdpAlias))
                .collect(Collectors.toSet());
        return due.stream().filter(Due::afterAConnectionWrite).map(Due::providerAlias)
                .filter(alias -> !inUse.contains(alias)).collect(Collectors.toSet());
    }

    private static Map<String, String> aliasByDomain(List<SsoConnectionDomainRecord> routed,
            List<ProvedDomain> proved) {

        return routed.stream()
                .filter(row -> proved.stream()
                        .anyMatch(domain -> domain.name().equals(EmailDomainClaims.normalised(row.getDomain()))
                                && domain.covers(row.getSsoConnectionId())))
                .collect(Collectors.toMap(row -> EmailDomainClaims.normalised(row.getDomain()),
                        SsoConnectionDomainRecord::getKeycloakIdpAlias));
    }
}
