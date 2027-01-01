package dev.axonia.hub.application;

import java.sql.SQLException;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.client.RestClientException;

import dev.axonia.hub.domain.HubVisibility;
import dev.axonia.identity.api.spi.OrganizationMembershipSource.OrganizationMembership;
import dev.axonia.shared.api.security.CurrentToken;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

/**
 * What {@code GET /me/organizations} lists: who belongs is the identity provider's word, the rest is the registry's.
 */
class ListedOrganizationsTest extends CompanyTestSupport {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private CompanyDeletion deletion;

    @BeforeEach
    void aTokenMayNameNoOrganization() {
        CurrentToken.setAllowDefaultFallback(false);
    }

    @AfterEach
    void restoreTheDefault() {
        CurrentToken.setAllowDefaultFallback(true);
    }

    @Test
    void everyOrganizationHasTheNameItHasHere() throws SQLException {

        // given
        var company = openedCompany();
        var hub = hub(HubVisibility.PRIVATE);
        asOwner("UPDATE organization SET name = 'Rust Circle' WHERE id = '%s'".formatted(hub));
        when(membershipSource.membershipsFor(OLIVIA))
                .thenReturn(List.of(new OrganizationMembership(company), new OrganizationMembership(hub)));

        // when
        var actual = listed();

        // then
        assertThat(actual).hasStatusOk().bodyJson().extractingPath("$[*].name").asArray().containsExactly("Northwind",
                "Rust Circle");
        assertThat(actual).bodyJson().extractingPath("$[*].kind").asArray().containsExactly("ENTERPRISE", "HUB");
    }

    @Test
    void aDeletedCompanyIsNotListedWhileTheIdentityProviderStillHoldsIt() throws SQLException {

        // given
        var company = openedCompany();
        when(membershipSource.membershipsFor(OLIVIA)).thenReturn(List.of(new OrganizationMembership(company)));
        doThrow(new RestClientException("no answer")).when(identityOrganizations).deleteHubOrganization(company);
        deletion.delete(company, "Northwind");

        // when
        var actual = listed();

        // then
        assertThat(actual).hasStatusOk().bodyJson().extractingPath("$").asArray().isEmpty();
    }

    private MvcTestResult listed() {

        SecurityContextHolder.clearContext();
        return mvc.get().uri("/axonia/me/organizations")
                .with(jwt().jwt(token -> token.subject(OLIVIA).claim("name", OLIVIA))).exchange();
    }
}
