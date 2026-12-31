package dev.axonia.broker.application;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.axonia.broker.application.port.out.IdentityBrokerAdmin.BrokerRoute;
import dev.axonia.broker.domain.OrganizationDomain;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * An Organization's domain list is shared by every connection it has, so one connection's write may decide only its own
 * part of it: bind the domains it routes, unbind the ones still bound to its providers that it no longer routes, and
 * carry every other binding across exactly as Keycloak holds it.
 */
class OrganizationRoutingTest {

    private static final String ALIAS = "acme-saml";
    private static final String SIBLING_ALIAS = "acme-okta";
    private static final Set<String> CONNECTION_ALIASES = Set.of(ALIAS, "acme-saml--old-example");

    private static final Set<String> PROVED_BY_RECORD = Set.of("proved.example", "sibling.example", "spare.example");

    private static OrganizationRouting routing(List<String> domains, BrokerRoute... routes) {
        return OrganizationRouting.of(domains, PROVED_BY_RECORD, List.of(routes), CONNECTION_ALIASES);
    }

    @Test
    void aRoutedDomainIsBoundToThisConnectionsProviderAndRedirectsToIt() {

        // when
        var desired = routing(List.of("acme.example"), new BrokerRoute("acme.example", ALIAS))
                .applyTo(List.of(OrganizationDomain.unrouted("acme.example", false)));

        // then
        assertThat(desired).containsExactly(new OrganizationDomain("acme.example", false, ALIAS, true));
    }

    @Test
    void aDomainTheOrganizationDoesNotHoldYetIsAddedRoutedAndUnverified() {

        // when
        var desired = routing(List.of("acme.example"), new BrokerRoute("acme.example", ALIAS)).applyTo(List.of());

        // then
        assertThat(desired).containsExactly(new OrganizationDomain("acme.example", false, ALIAS, true));
    }

    @Test
    void aDomainIsHeldAsVerifiedExactlyWhenARecordProvesIt() {

        // when
        var desired = routing(List.of("proved.example", "acme.example"), new BrokerRoute("proved.example", ALIAS),
                new BrokerRoute("acme.example", ALIAS))
                .applyTo(List.of(OrganizationDomain.unrouted("proved.example", false),
                        OrganizationDomain.unrouted("acme.example", true)));

        // then
        assertThat(desired).containsExactly(new OrganizationDomain("proved.example", true, ALIAS, true),
                new OrganizationDomain("acme.example", false, ALIAS, true));
    }

    @Test
    void aSiblingConnectionsBindingIsCarriedAcrossUntouched() {

        // given
        var sibling = new OrganizationDomain("sibling.example", true, SIBLING_ALIAS, false);

        // when
        var desired = routing(List.of("acme.example", "sibling.example"), new BrokerRoute("acme.example", ALIAS))
                .applyTo(List.of(OrganizationDomain.unrouted("acme.example", false), sibling));

        // then
        assertThat(desired).containsExactly(new OrganizationDomain("acme.example", false, ALIAS, true), sibling);
    }

    /**
     * A domain still bound to one of this connection's providers that it no longer routes would go on sending people to
     * a provider nothing routes to, and possibly to one about to be deleted.
     */
    @Test
    void aDomainBoundToThisConnectionThatItNoLongerRoutesIsUnbound() {

        // when
        var desired = routing(List.of("acme.example", "old.example"), new BrokerRoute("acme.example", ALIAS))
                .applyTo(List.of(new OrganizationDomain("acme.example", false, ALIAS, true),
                        new OrganizationDomain("old.example", true, "acme-saml--old-example", true)));

        // then
        assertThat(desired).containsExactly(new OrganizationDomain("acme.example", false, ALIAS, true),
                OrganizationDomain.unrouted("old.example", false));
    }

    @Test
    void aDomainNobodyRoutesStaysUnbound() {

        // when
        var desired = routing(List.of("spare.example", "new.example"))
                .applyTo(List.of(OrganizationDomain.unrouted("spare.example", true)));

        // then
        assertThat(desired).containsExactly(OrganizationDomain.unrouted("spare.example", true),
                OrganizationDomain.unrouted("new.example", false));
    }

    /** Dropping a domain from the list is how it stops routing, so a held name the list omits is not written back. */
    @Test
    void aHeldDomainTheListOmitsIsDropped() {

        // when
        var desired = routing(List.of("acme.example"), new BrokerRoute("acme.example", ALIAS))
                .applyTo(List.of(OrganizationDomain.unrouted("removed.example", true),
                        OrganizationDomain.unrouted("acme.example", false)));

        // then
        assertThat(desired).containsExactly(new OrganizationDomain("acme.example", false, ALIAS, true));
    }

    /**
     * An empty list never blanks the Organization's domains, which other connections may be routing by. It still
     * decides this connection's part of them.
     */
    @Test
    void anEmptyDomainListKeepsEveryHeldNameAndStillRoutesThisConnectionsPart() {

        // given
        var sibling = new OrganizationDomain("sibling.example", true, SIBLING_ALIAS, true);

        // when
        var desired = routing(List.of(), new BrokerRoute("acme.example", ALIAS))
                .applyTo(List.of(OrganizationDomain.unrouted("acme.example", true), sibling,
                        new OrganizationDomain("old.example", false, ALIAS, true)));

        // then
        assertThat(desired).containsExactly(new OrganizationDomain("acme.example", false, ALIAS, true), sibling,
                OrganizationDomain.unrouted("old.example", false));
    }

    @Test
    void anEmptyDomainListOnAnOrganizationHoldingNoneWritesNone() {

        assertThat(routing(List.of()).applyTo(List.of())).isEmpty();
    }

    /** Keycloak keeps a domain name unique, so a repeat is a malformed answer, and the first entry it listed wins. */
    @Test
    void aDomainNameHeldTwiceIsReadFromItsFirstEntry() {

        // when
        var desired = routing(List.of())
                .applyTo(List.of(new OrganizationDomain("acme.example", false, SIBLING_ALIAS, true),
                        new OrganizationDomain("acme.example", false, null, false)));

        // then
        assertThat(desired).containsExactly(new OrganizationDomain("acme.example", false, SIBLING_ALIAS, true));
    }

    /** A domain routes to one provider, so of two routes claiming it the first is the one written. */
    @Test
    void ofTwoRoutesSharingADomainTheFirstAliasWins() {

        // when
        var routing = routing(List.of("acme.example"), new BrokerRoute("acme.example", ALIAS),
                new BrokerRoute("acme.example", "acme-saml--acme-example"));

        // then
        assertThat(routing.aliasByDomain()).containsExactly(Map.entry("acme.example", ALIAS));
        assertThat(routing.applyTo(List.of()))
                .containsExactly(new OrganizationDomain("acme.example", false, ALIAS, true));
    }
}
