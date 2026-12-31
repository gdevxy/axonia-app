package dev.axonia.broker.domain;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DomainSettlementTest {

    private static final OrganizationDomain ROUTED = OrganizationDomain.unrouted("acme.example", true)
            .routedTo("acme-okta");

    @Test
    void aDomainWithoutAProofIsGivenUpAndTheRestStaysAsItIs() {

        var byHand = OrganizationDomain.unrouted("by-hand.example", false).routedTo("somebody");

        assertThat(due("withdrawn.example").build().applyTo("acme",
                List.of(OrganizationDomain.unrouted("withdrawn.example", true), ROUTED, byHand)))
                .containsExactly(ROUTED, byHand);
    }

    @Test
    void anOrganizationLeftWithoutADomainGetsItsPlaceholder() {

        assertThat(due("acme.example").build().applyTo("acme", List.of(ROUTED)))
                .containsExactly(OrganizationDomain.placeholderOf("acme"));
    }

    @Test
    void aRoutedDomainIsBoundToItsProviderWhetherOrNotTheOrganizationHoldsIt() {

        var settlement = due("acme.example").proved(List.of(ProvedDomain.byRecord("acme.example")))
                .aliasByDomain(Map.of("acme.example", "acme-okta")).build();

        assertThat(settlement.applyTo("acme", List.of())).containsExactly(ROUTED);
        assertThat(settlement.applyTo("acme", List.of(OrganizationDomain.unrouted("acme.example", false))))
                .containsExactly(ROUTED);
    }

    @Test
    void aDomainNoConnectionRoutesIsBoundToNone() {

        var settlement = due("acme.example", "elsewhere.example")
                .proved(List.of(new ProvedDomain("acme.example", 7L), ProvedDomain.byRecord("elsewhere.example")))
                .build();

        assertThat(settlement.applyTo("acme", List.of(ROUTED)))
                .containsExactly(OrganizationDomain.unrouted("acme.example", false));
    }

    @Test
    void aDomainIsBoundOnlyToAProviderTheOrganizationHas() {

        var settlement = due("acme.example").proved(List.of(ProvedDomain.byRecord("acme.example")))
                .aliasByDomain(Map.of("acme.example", "acme-okta")).build();

        assertThat(settlement.servedBy(Set.of("acme-okta")).applyTo("acme", List.of())).containsExactly(ROUTED);
        assertThat(settlement.servedBy(Set.of("acme-entra")).applyTo("acme", List.of(ROUTED)))
                .containsExactly(OrganizationDomain.unrouted("acme.example", true));
    }

    @Test
    void whatWasNeverClaimedIsNamed() {

        var held = List.of(OrganizationDomain.placeholderOf("acme"), ROUTED,
                OrganizationDomain.unrouted("withdrawn.example", true),
                OrganizationDomain.unrouted("by-hand.example", true));

        assertThat(due("withdrawn.example").claimed(Set.of("acme.example")).build().unclaimedAmong(held))
                .containsExactly("by-hand.example");
    }

    private static DomainSettlement.DomainSettlementBuilder due(String... domains) {

        return DomainSettlement.builder().due(Set.of(domains)).claimed(Set.of()).proved(List.of())
                .aliasByDomain(Map.of()).leftovers(Set.of());
    }
}
