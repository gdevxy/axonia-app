package dev.axonia.hub.application;

import java.sql.SQLException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.client.ResourceAccessException;

import dev.axonia.hub.domain.HubVisibility;
import dev.axonia.organization.api.OrganizationRegistry;
import dev.axonia.shared.api.error.ForbiddenException;
import dev.axonia.shared.api.error.NotFoundException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class CompanyRenamingTest extends CompanyTestSupport {

    @Autowired
    private CompanyRenaming sut;

    @Autowired
    private OrganizationRegistry organizationRegistry;

    @Test
    void anOwnerRenamesTheCompanyAndNothingElse() throws SQLException {

        // given
        var company = openedCompany();
        var link = invites.linkOrNew();
        var before = rowsPerTable(company);

        // when
        sut.rename(new RenameCompanyRequest(" Southwind "));

        // then
        assertThat(nameOf(company)).isEqualTo("Southwind");
        assertThat(rowsPerTable(company)).isEqualTo(before);
        assertThat(inviteService.preview(link.code(), null).name()).isEqualTo("Southwind");
        verify(identityOrganizations).renameHubOrganization(company, "Southwind");
    }

    @Test
    void aProvisionedCompanyIsRenamedByItsOwnerToo() throws SQLException {

        // given
        var company = company();
        signInTo(company, OLIVIA);

        // when
        sut.rename(new RenameCompanyRequest("Southwind"));

        // then
        assertThat(nameOf(company)).isEqualTo("Southwind");
    }

    @Test
    void onlyAnOwnerRenames() throws SQLException {

        // given
        var company = openedCompany();
        profile(company, ALICE);
        signInTo(company, ALICE);

        // when / then
        assertThatThrownBy(() -> sut.rename(new RenameCompanyRequest("Southwind")))
                .isInstanceOf(ForbiddenException.class);
        assertUntouched(company, "Northwind");
    }

    @Test
    void aCommunityIsNotRenamedHere() {

        // given
        signInTo(null, OLIVIA);
        var community = hubService.create(new CreateHubRequest("Rust Guild", "Tagline", HubVisibility.PRIVATE)).id();
        signInTo(community, OLIVIA);

        // when / then
        assertThatThrownBy(() -> sut.rename(new RenameCompanyRequest("Southwind")))
                .isInstanceOf(NotFoundException.class);
        assertUntouched(community, "Rust Guild");
    }

    @Test
    void theNameStaysWhenTheIdentityProviderIsDown() throws SQLException {

        // given
        var company = openedCompany();
        doThrow(new ResourceAccessException("down")).when(identityOrganizations).renameHubOrganization(any(), any());

        // when
        sut.rename(new RenameCompanyRequest("Southwind"));

        // then
        assertThat(nameOf(company)).isEqualTo("Southwind");
    }

    @Test
    void ofTwoRenamesAtOnceBothSidesKeepTheSameName() throws Exception {

        // given
        var company = openedCompany();
        List<String> told = new CopyOnWriteArrayList<>();
        doAnswer(invocation -> told.add(invocation.getArgument(1))).when(identityOrganizations)
                .renameHubOrganization(eq(company), any());

        // when
        atOnce(() -> renamed(company, "Southwind"), () -> renamed(company, "Eastwind"));

        // then
        assertThat(told).hasSize(2).endsWith(nameOf(company));
    }

    private String renamed(String company, String name) {

        signInTo(company, OLIVIA);
        sut.rename(new RenameCompanyRequest(name));
        return name;
    }

    private void assertUntouched(String organizationId, String name) {

        assertThat(nameOf(organizationId)).isEqualTo(name);
        verify(identityOrganizations, never()).renameHubOrganization(any(), any());
    }

    private String nameOf(String organizationId) {
        return organizationRegistry.organization(organizationId).orElseThrow().name();
    }
}
