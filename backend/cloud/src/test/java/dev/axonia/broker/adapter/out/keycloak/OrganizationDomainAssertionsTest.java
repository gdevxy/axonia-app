package dev.axonia.broker.adapter.out.keycloak;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.axonia.broker.application.port.out.IdentityBrokerAdmin.BrokerRoute;
import dev.axonia.broker.application.port.out.IdentityBrokerAdmin.ConnectionCheck;
import dev.axonia.broker.application.port.out.IdentityBrokerAdmin.ConnectionCheckSpec;
import dev.axonia.broker.domain.OrganizationDomain;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Since Keycloak 26.8 which provider an email domain selects is a fact about the Organization. A provider routing a
 * domain needs the Organization to bind that domain to it and redirect there, and no other domain to still name it.
 * Each detail names what an administrator has to fix.
 */
class OrganizationDomainAssertionsTest {

    private static final String ALIAS = "acme-saml";
    private static final String DOMAIN = "acme.example";

    private static BrokerVerification verificationOf(String domain) {
        return BrokerVerification.builder()
                .spec(ConnectionCheckSpec.builder().organizationId("default").baseAlias(ALIAS).build())
                .write(new ProviderWrite(ALIAS, domain, null)).build();
    }

    private static ConnectionCheck check(String domain, OrganizationDomain... domains) {
        return OrganizationDomainAssertions.organizationDomains(verificationOf(domain), List.of(domains));
    }

    /** The provider written for {@code domain}, on a connection routing every one of {@code routed} to it. */
    private static ConnectionCheck checkSharing(String domain, List<String> routed, OrganizationDomain... domains) {
        var routes = routed.stream().map(d -> new BrokerRoute(d, ALIAS)).toList();
        var verification = BrokerVerification.builder()
                .spec(ConnectionCheckSpec.builder().organizationId("default").baseAlias(ALIAS).routes(routes).build())
                .write(new ProviderWrite(ALIAS, domain, null)).build();
        return OrganizationDomainAssertions.organizationDomains(verification, List.of(domains));
    }

    @Test
    void aDomainRoutedToTheProviderPasses() {

        assertThat(check(DOMAIN, OrganizationDomain.unrouted("other.example", false),
                new OrganizationDomain(DOMAIN, false, ALIAS, true))).isNull();
    }

    @Test
    void aDomainBoundToNoProviderIsNamedAsRoutingNowhere() {

        assertThat(check(DOMAIN, OrganizationDomain.unrouted(DOMAIN, true)).detail())
                .isEqualTo("organization default does not route acme.example to identity provider acme-saml"
                        + " (routes it to no identity provider)");
    }

    @Test
    void aDomainBoundToAnotherProviderNamesThatProvider() {

        assertThat(check(DOMAIN, new OrganizationDomain(DOMAIN, false, "acme-okta", true)).detail())
                .isEqualTo("organization default does not route acme.example to identity provider acme-saml"
                        + " (routes it to acme-okta)");
    }

    @Test
    void aBindingWithoutTheRedirectIsNamedAsSuch() {

        assertThat(check(DOMAIN, new OrganizationDomain(DOMAIN, false, ALIAS, false)).detail())
                .isEqualTo("organization default does not route acme.example to identity provider acme-saml"
                        + " (routes it to acme-saml without redirecting to it)");
    }

    @Test
    void theProvisioningPlaceholderIsNamedRatherThanFoldedIntoAMissingDomain() {

        assertThat(check(DOMAIN, OrganizationDomain.unrouted("acme.hub.invalid", false)).detail())
                .isEqualTo("organization default still carries the provisioning placeholder domain acme.hub.invalid"
                        + " instead of acme.example; Keycloak cannot route by email domain");
    }

    @Test
    void aMissingDomainListsTheDomainsTheOrganizationDoesCarry() {

        assertThat(check(DOMAIN, OrganizationDomain.unrouted("other.example", false)).detail())
                .isEqualTo("organization default does not carry email domain acme.example (has [other.example])");
        assertThat(check(DOMAIN).detail())
                .isEqualTo("organization default does not carry email domain acme.example (has [])");
    }

    @Test
    void aProviderServingNoDomainPassesWhenNothingRoutesToIt() {

        assertThat(check(null, OrganizationDomain.unrouted(DOMAIN, false),
                new OrganizationDomain("other.example", false, "acme-okta", true))).isNull();
        assertThat(check(null)).isNull();
    }

    /** Bound without the redirect it still names the provider, which is a binding nobody intended. */
    @Test
    void aProviderServingNoDomainFailsWhileADomainStillNamesIt() {

        assertThat(check(null, OrganizationDomain.unrouted("other.example", false),
                new OrganizationDomain(DOMAIN, false, ALIAS, false)).detail())
                .isEqualTo("organization default still routes acme.example to identity provider acme-saml,"
                        + " which does not serve it");
    }

    /**
     * A provider routing one domain while a second it gave up still names it: the second domain's members are still
     * sent to a provider nobody routed them to.
     */
    @Test
    void aRoutedProviderFailsWhileADomainItNoLongerServesStillNamesIt() {

        assertThat(check(DOMAIN, new OrganizationDomain(DOMAIN, false, ALIAS, true),
                new OrganizationDomain("old.example", false, ALIAS, true)).detail())
                .isEqualTo("organization default still routes old.example to identity provider acme-saml,"
                        + " which does not serve it");
    }

    /**
     * Two routes whose aliases truncate to one name are one provider, and the Organization routes both domains to it.
     * The second domain is served, not stray.
     */
    @Test
    void aProviderServingTwoRoutesPassesWithBothDomainsNamingIt() {

        assertThat(checkSharing(DOMAIN, List.of(DOMAIN, "second.example"),
                new OrganizationDomain(DOMAIN, false, ALIAS, true),
                new OrganizationDomain("second.example", false, ALIAS, true))).isNull();
    }
}
