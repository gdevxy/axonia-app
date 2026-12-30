package dev.axonia.broker.domain;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * An Organization's domains are read out of whatever Keycloak answered with, and a domain whose binding cannot be read
 * must come back as routing nobody rather than as routing somewhere.
 */
class OrganizationDomainTest {

    @Test
    void readsEveryDomainInTheOrderKeycloakAnsweredWithThem() {

        // given
        var organization = Map.<String, Object>of("domains",
                List.of(Map.of("name", "acme.example", "verified", true, "identityProviderAlias", "acme-saml",
                        "autoRedirect", true), Map.of("name", "other.example", "verified", false)));

        // when
        var domains = OrganizationDomain.of(organization);

        // then
        assertThat(domains).containsExactly(new OrganizationDomain("acme.example", true, "acme-saml", true),
                new OrganizationDomain("other.example", false, null, false));
    }

    @Test
    void anOrganizationWithoutADomainsListHasNoDomains() {

        assertThat(OrganizationDomain.of(Map.of())).isEmpty();
        assertThat(OrganizationDomain.of(Map.of("domains", "acme.example"))).isEmpty();
    }

    @Test
    void anEntryThatIsNotAnObjectIsSkipped() {

        // when
        var domains = OrganizationDomain.of(Map.of("domains", List.of("acme.example", Map.of("name", "acme.example"))));

        // then
        assertThat(domains).containsExactly(OrganizationDomain.unrouted("acme.example", false));
    }

    /** Only a literal {@code true} redirects, and only a string names a provider: anything else routes nobody. */
    @Test
    void fieldsThatAreMissingOrMistypedReadAsUnroutedAndUnverified() {

        // given
        var domain = new HashMap<String, Object>();
        domain.put("name", "acme.example");
        domain.put("verified", "true");
        domain.put("identityProviderAlias", 42);
        domain.put("autoRedirect", null);

        // when
        var domains = OrganizationDomain.of(Map.of("domains", List.of(domain)));

        // then
        assertThat(domains).containsExactly(new OrganizationDomain("acme.example", false, null, false));
    }

    @Test
    void routedToBindsTheDomainAndRedirectsToTheProviderKeepingItsVerification() {

        assertThat(OrganizationDomain.unrouted("acme.example", true).routedTo("acme-saml"))
                .isEqualTo(new OrganizationDomain("acme.example", true, "acme-saml", true));
    }

    @Test
    void routesToHoldsOnlyForTheBoundProviderWithTheRedirectOn() {

        assertThat(new OrganizationDomain("acme.example", false, "acme-saml", true).routesTo("acme-saml")).isTrue();
        assertThat(new OrganizationDomain("acme.example", false, "acme-saml", false).routesTo("acme-saml")).isFalse();
        assertThat(new OrganizationDomain("acme.example", false, "acme-okta", true).routesTo("acme-saml")).isFalse();
        assertThat(OrganizationDomain.unrouted("acme.example", false).routesTo("acme-saml")).isFalse();
    }
}
