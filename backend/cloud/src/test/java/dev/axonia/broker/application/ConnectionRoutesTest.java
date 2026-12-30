package dev.axonia.broker.application;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.axonia.broker.application.ConnectionRoutes.ConnectionRoutesRequest;
import dev.axonia.broker.application.port.out.IdentityBrokerAdmin.BrokerRoute;
import dev.axonia.broker.domain.SsoConnectionDomainRecord;

import static org.assertj.core.api.Assertions.assertThat;

class ConnectionRoutesTest {

    @Test
    void assign_keepsTheAliasADomainAlreadyRoutesOn() {

        var existing = List.of(route("acme.example", "org1-acme"));

        var actual = ConnectionRoutes.assign(request("org1", "org1-acme", List.of("acme.example"), existing));

        assertThat(actual).containsExactly(new BrokerRoute("acme.example", "org1-acme"));
    }

    @Test
    void assign_givesTheBaseAliasToTheFirstDomainWhenNothingIsRoutingYet() {

        var actual = ConnectionRoutes.assign(request("org1", "org1-acme", List.of("acme.example"), List.of()));

        assertThat(actual).containsExactly(new BrokerRoute("acme.example", "org1-acme"));
    }

    @Test
    void assign_derivesAFreshAliasForEachAdditionalDomain() {

        var existing = List.of(route("acme.example", "org1-acme"));

        var actual = ConnectionRoutes
                .assign(request("org1", "org1-acme", List.of("acme.example", "acme.co.uk"), existing));

        assertThat(actual).containsExactly(new BrokerRoute("acme.example", "org1-acme"),
                new BrokerRoute("acme.co.uk", "org1-acme--acme-co-uk"));
    }

    @Test
    void assign_neverReassignsTheBaseAliasToADifferentDomain() {

        // the original domain is dropped; its alias must not migrate to another domain, because every
        // federated_identity row on it belongs to people who signed in from the domain it was created for
        var existing = List.of(route("acme.example", "org1-acme"));

        var actual = ConnectionRoutes.assign(request("org1", "org1-acme", List.of("acme.co.uk"), existing));

        assertThat(actual).containsExactly(new BrokerRoute("acme.co.uk", "org1-acme--acme-co-uk"));
    }

    /**
     * {@code x.com} claims the base alias, then {@code abc.def.com} and {@code abc-def.com} - two different, valid
     * domains that a naive collapsing slug would both derive as {@code abc-def-com} - must still land on two different
     * aliases. Two domains sharing one Keycloak alias means the second write repoints the first domain's
     * {@code federated_identity} rows at whichever domain wrote last.
     */
    @Test
    void assign_neverGivesTwoDifferentDomainsTheSameAlias() {

        var actual = ConnectionRoutes
                .assign(request("org1", "org1-acme", List.of("x.com", "abc.def.com", "abc-def.com"), List.of()));

        assertThat(actual).extracting(BrokerRoute::alias).doesNotHaveDuplicates();
        assertThat(actual).containsExactly(new BrokerRoute("x.com", "org1-acme"),
                new BrokerRoute("abc.def.com", "org1-acme--abc-def-com"),
                new BrokerRoute("abc-def.com", "org1-acme--abc--def-com"));
    }

    @Test
    void assign_collapsesARepeatedDomainIntoOneRoute() {

        var actual = ConnectionRoutes
                .assign(request("org1", "org1-acme", List.of("acme.example", "acme.example"), List.of()));

        assertThat(actual).containsExactly(new BrokerRoute("acme.example", "org1-acme"));
    }

    private static SsoConnectionDomainRecord route(String domain, String alias) {

        return SsoConnectionDomainRecord.builder().domain(domain).keycloakIdpAlias(alias).build();
    }

    private static ConnectionRoutesRequest request(String organizationId, String baseAlias,
            List<String> routableDomains, List<SsoConnectionDomainRecord> existing) {

        return ConnectionRoutesRequest.builder().organizationId(organizationId).baseAlias(baseAlias)
                .routableDomains(routableDomains).existing(existing).build();
    }
}
