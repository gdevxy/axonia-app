package dev.axonia.broker.adapter.out.access;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;

import dev.axonia.broker.application.OrganizationAliases;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@MockitoSettings
class ConnectionGroupsPolicyTest {

    private static final String NORTHWIND = "northwind";

    @Mock
    private OrganizationAliases aliases;

    @InjectMocks
    private ConnectionGroupsPolicy sut;

    @Test
    void aGroupOfTheOrganizationsOwnConnectionCountsByItsPlainName() {

        givenAConnection();

        assertThat(sut.counting(NORTHWIND, List.of("northwind-sso:engineering"))).containsExactly("engineering");
    }

    @Test
    void aGroupThatArrivedThroughAnyRouteOfTheConnectionCounts() {

        givenAConnection();

        assertThat(sut.counting(NORTHWIND, List.of("northwind-sso--eu:engineering"))).containsExactly("engineering");
    }

    @Test
    void aGroupOfAnotherOrganizationsConnectionCountsNowhereHere() {

        givenAConnection();

        assertThat(sut.counting(NORTHWIND, List.of("other-sso:engineering", "northwind-sso2:engineering"))).isEmpty();
    }

    @Test
    void aGroupNamingNoConnectionCountsNowhere() {

        givenAConnection();

        assertThat(sut.counting(NORTHWIND, List.of("engineering", ":engineering", "northwind-sso"))).isEmpty();
    }

    @Test
    void aGroupMayContainTheSeparator() {

        givenAConnection();

        assertThat(sut.counting(NORTHWIND, List.of("northwind-sso:urn:team:a"))).containsExactly("urn:team:a");
    }

    @Test
    void aGroupTwoRoutesAssertedCountsOnce() {

        givenAConnection();

        assertThat(sut.counting(NORTHWIND, List.of("northwind-sso:engineering", "northwind-sso--eu:engineering")))
                .containsExactly("engineering");
    }

    @Test
    void anOrganizationWithoutAConnectionCountsNoGroup() {
        assertThat(sut.counting("a-community", List.of("northwind-sso:engineering"))).isEmpty();
    }

    @Test
    void anEmptyClaimAsksNothing() {

        assertThat(sut.counting(NORTHWIND, List.of())).isEmpty();

        verifyNoInteractions(aliases);
    }

    private void givenAConnection() {

        when(aliases.of(NORTHWIND)).thenReturn(Set.of("northwind-sso", "northwind-sso--eu"));
    }
}
