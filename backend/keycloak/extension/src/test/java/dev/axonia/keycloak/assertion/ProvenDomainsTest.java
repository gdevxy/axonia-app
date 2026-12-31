package dev.axonia.keycloak.assertion;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.OrganizationDomainModel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class ProvenDomainsTest {

    @ParameterizedTest
    @ValueSource(strings = {"ada@northwind.example", "ada@NORTHWIND.example"})
    void anAddressOnARoutedDomainIsCovered(String address) {
        assertThat(ProvenDomains.cover(Arrivals.northwind(), Arrivals.connection(), address)).isTrue();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "ada", "ada@", "ada@elsewhere.example", "ada@eu.northwind.example",
            "ada@northwind.example.elsewhere.example", "a da@northwind.example"})
    void anyOtherAddressIsNot(String address) {
        assertThat(ProvenDomains.cover(Arrivals.northwind(), Arrivals.connection(), address)).isFalse();
    }

    @Test
    void aDomainRoutedToAnotherProviderOfTheOrganizationIsCoveredToo() {

        var session = Arrivals.session(new OrganizationDomainModel("northwind.example", true, "another", true));

        assertThat(ProvenDomains.cover(session, Arrivals.connection(), "ada@northwind.example")).isTrue();
    }

    @Test
    void aDomainADirectoryVouchedForCoversItsOwnConnectionOnly() {

        var session = Arrivals.session(Arrivals.vouchedFor("northwind.example", "northwind--eu"));
        Arrivals.realmHolds(session, List.of(Arrivals.provider("northwind--eu", Arrivals.CONNECTION)));

        assertThat(ProvenDomains.cover(session, Arrivals.connection(), "ada@northwind.example")).isTrue();
        assertThat(ProvenDomains.cover(session, Arrivals.provider("other", "other-connection", Arrivals.ORGANIZATION),
                "ada@northwind.example")).isFalse();
    }

    @Test
    void aDomainNoProviderIsRoutedForIsNotProven() {

        var session = Arrivals.session(new OrganizationDomainModel("northwind.example", true),
                new OrganizationDomainModel("northwind.example", true, Arrivals.ALIAS, false));

        assertThat(ProvenDomains.cover(session, Arrivals.connection(), "ada@northwind.example")).isFalse();
    }

    @Test
    void theDomainOfAnOrganizationTheProviderIsNotLinkedToDoesNotCount() {

        var unlinked = Arrivals.provider(Arrivals.ALIAS, Arrivals.CONNECTION);
        var linkedElsewhere = Arrivals.provider(Arrivals.ALIAS, Arrivals.CONNECTION, "gone");

        assertThat(ProvenDomains.cover(Arrivals.northwind(), unlinked, "ada@northwind.example")).isFalse();
        assertThat(ProvenDomains.cover(Arrivals.northwind(), linkedElsewhere, "ada@northwind.example")).isFalse();
    }

    @Test
    void aServerWithoutOrganizationsProvesNothing() {
        assertThat(ProvenDomains.cover(mock(KeycloakSession.class), Arrivals.connection(), "ada@northwind.example"))
                .isFalse();
    }
}
