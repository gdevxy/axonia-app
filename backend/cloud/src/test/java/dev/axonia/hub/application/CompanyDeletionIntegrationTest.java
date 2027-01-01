package dev.axonia.hub.application;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.client.RestClientException;

import dev.axonia.broker.application.IdentityOrganizationRemovalSweep;
import dev.axonia.hub.domain.HubVisibility;
import dev.axonia.identity.api.spi.OrganizationMembershipSource.OrganizationMembership;
import dev.axonia.shared.api.error.ConflictException;
import dev.axonia.shared.api.error.ForbiddenException;
import dev.axonia.shared.api.error.NotFoundException;
import dev.axonia.shared.api.error.ValidationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Deleting a company, connected as {@code axonia_app}. {@code ManagedMemberCloseTest} drives its Keycloak half. */
class CompanyDeletionIntegrationTest extends CompanyTestSupport {

    private static final String NAME = "Northwind";

    @Autowired
    private CompanyDeletion sut;

    @Autowired
    private IdentityOrganizationRemovalSweep removals;

    @BeforeEach
    @AfterEach
    void nobodyHasAnAccountOrARing() throws SQLException {
        asOwner("DELETE FROM platform_account WHERE subject LIKE 'departure-%'");
        asOwner("DELETE FROM person_ring WHERE subject LIKE 'departure-%'");
        asOwner("DELETE FROM identity_organization_removal");
    }

    @Test
    void nothingOfTheCompanyRemains() throws SQLException {

        // given
        var other = openedCompany();
        invites.linkOrNew();
        var company = openedCompany();
        invites.linkOrNew();
        profile(company, ALICE);
        var before = rowsPerTable(other);
        assertThat(rowsPerTable(company)).containsKeys("organization", "company_space", "communities", "memberships",
                "role", "role_binding", "community_kind", "community_invite", "identity_user");

        // when
        sut.delete(company, NAME);

        // then
        assertThat(rowsPerTable(company)).isEmpty();
        assertThat(rowsPerTable(other)).isEqualTo(before);
        verify(identityOrganizations).deleteHubOrganization(company);
        verify(identityOrganizations, never()).deleteHubOrganization(other);
        assertThatThrownBy(() -> companies.current()).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> sut.delete(company, NAME)).isInstanceOf(NotFoundException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"DRAFT", "ENABLED", "DISABLED"})
    void aConnectionRefuses(String status) throws SQLException {

        // given
        var company = openedCompany();
        connection(company, status);

        // when / then
        assertRefused(company, () -> sut.delete(company, NAME), "company_login_connected");
    }

    @Test
    void aDirectoryAloneGoesWithTheCompany() throws SQLException {

        // given
        var company = openedCompany();
        profile(company, ALICE);
        directoryKey(company);
        directoryGroup(company, ALICE);
        assertThat(companies.current()).isEqualTo(new CompanyState(true, true, true, false));
        assertThat(rowsPerTable(company)).containsKeys("scim_token", "directory_group", "directory_group_member");

        // when
        sut.delete(company, NAME);

        // then
        assertThat(rowsPerTable(company)).isEmpty();
        verify(identityOrganizations).deleteHubOrganization(company);
    }

    @Test
    void aProvisionedCompanyRefuses() throws SQLException {

        // given
        var company = company();
        signInTo(company, OLIVIA);

        // when / then
        assertRefused(company, () -> sut.delete(company, NAME), "provisioned_company");

        // when
        invites.switchLinks(true);

        // then
        assertRefused(company, () -> sut.delete(company, NAME), "provisioned_company");
    }

    @ParameterizedTest
    @ValueSource(strings = {"Southwind", "northwind", ""})
    void aWrongNameRefuses(String name) throws SQLException {

        // given
        var company = openedCompany();

        // when / then
        assertThatThrownBy(() -> sut.delete(company, name)).isInstanceOf(ValidationException.class);
        assertUntouched(company);
    }

    @Test
    void onlyAnOwnerDeletes() throws SQLException {

        // given
        var company = openedCompany();
        profile(company, ALICE);
        signInTo(company, ALICE);

        // when / then
        assertThatThrownBy(() -> sut.delete(company, NAME)).isInstanceOf(ForbiddenException.class);
        assertUntouched(company);
    }

    @Test
    void onlyTheCurrentCompanyIsReached() throws SQLException {

        // given
        var other = openedCompany();
        var company = openedCompany();
        var hub = hub(HubVisibility.PRIVATE);

        // when / then
        signInTo(company, OLIVIA);
        assertThatThrownBy(() -> sut.delete(other, NAME)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> sut.delete(hub, NAME)).isInstanceOf(NotFoundException.class);
        signInTo(hub, OLIVIA);
        assertThatThrownBy(() -> sut.delete(hub, NAME)).isInstanceOf(NotFoundException.class);
        assertUntouched(other);
        assertUntouched(company);
        assertUntouched(hub);
    }

    @Test
    void membersKeepTheirAccounts() throws SQLException {

        // given
        var company = openedCompany();
        profile(company, ALICE);
        accountAndRing(ALICE);

        // when
        sut.delete(company, NAME);

        // then
        assertThat(accountsAndRings(ALICE)).isEqualTo(2);
        verifyNoInteractions(identityAccounts);
    }

    @ParameterizedTest
    @ValueSource(strings = {"google", "github", "southwind-okta", "password"})
    void anOwnedAccountOutlivesTheCompany(String wayIn) throws SQLException {

        // given
        var company = openedCompany();
        accountAndRing(ALICE);
        managed(company, ALICE);
        if ("password".equals(wayIn)) {
            when(passwords.hasPassword(ALICE)).thenReturn(true);
        } else {
            when(identityLinks.federatedIdentitiesOf(ALICE)).thenReturn(List.of(wayIn));
        }

        // when
        sut.delete(company, NAME);

        // then
        assertThat(accountsAndRings(ALICE)).isEqualTo(2);
        verify(identityOrganizations).removeMember(company, ALICE);
        verify(identityAccounts, never()).deleteAccount(any());
        verify(identityOrganizations).deleteHubOrganization(company);
    }

    @Test
    void aCompanyAccountGoesWithItsRing() throws SQLException {

        // given
        var company = openedCompany();
        accountAndRing(ALICE);
        accountAndRing(BOB);
        managed(company, ALICE);
        when(membershipSource.membershipsFor(ALICE)).thenReturn(List.of(new OrganizationMembership(company)));

        // when
        sut.delete(company, NAME);

        // then
        assertThat(accountsAndRings(ALICE)).isZero();
        assertThat(accountsAndRings(BOB)).isEqualTo(2);
        verify(identityAccounts).deleteAccount(ALICE);
    }

    @Test
    void aRingStaysWithSomebodyInAnotherCompany() throws SQLException {

        // given
        var company = openedCompany();
        accountAndRing(ALICE);
        managed(company, ALICE);
        when(membershipSource.membershipsFor(ALICE))
                .thenReturn(List.of(new OrganizationMembership(company), new OrganizationMembership("southwind")));

        // when
        sut.delete(company, NAME);

        // then
        assertThat(accountsAndRings(ALICE)).isEqualTo(2);
        verify(identityOrganizations).removeMember(company, ALICE);
        verify(identityAccounts, never()).deleteAccount(any());
    }

    @Test
    void closingStopsWhenOwnershipCannotBeRead() throws SQLException {

        // given
        var company = openedCompany();
        accountAndRing(ALICE);
        managed(company, ALICE);
        when(passwords.hasPassword(ALICE)).thenThrow(new RestClientException("no answer"));

        // when
        sut.delete(company, NAME);

        // then
        assertThat(rowsPerTable(company)).containsOnlyKeys("identity_organization_removal");
        assertThat(accountsAndRings(ALICE)).isEqualTo(2);
        verify(identityAccounts, never()).deleteAccount(any());
        verify(identityOrganizations, never()).deleteHubOrganization(company);

        // when
        doReturn(true).when(passwords).hasPassword(ALICE);
        managed(company, ALICE);
        removals.tick();

        // then
        assertThat(rowsPerTable(company)).isEmpty();
        assertThat(accountsAndRings(ALICE)).isEqualTo(2);
        verify(identityOrganizations).deleteHubOrganization(company);
    }

    @Test
    void anIdentityProviderDownHalfwayIsFinishedLater() throws SQLException {

        // given
        var company = openedCompany();
        accountAndRing(ALICE);
        managed(company, ALICE);
        doThrow(new RestClientException("no answer")).when(identityAccounts).deleteAccount(ALICE);

        // when
        sut.delete(company, NAME);

        // then
        assertThat(rowsPerTable(company)).containsOnlyKeys("identity_organization_removal");
        verify(identityOrganizations, never()).deleteHubOrganization(company);

        // when
        doNothing().when(identityAccounts).deleteAccount(ALICE);
        clearInvocations(identityAccounts);
        managed(company, ALICE);
        removals.tick();

        // then
        assertThat(rowsPerTable(company)).isEmpty();
        verify(identityAccounts).deleteAccount(ALICE);
        verify(identityOrganizations).deleteHubOrganization(company);
    }

    /** The identity provider deletes the account of every managed member along with the Organization. */
    @Test
    void theOrganizationStaysWhileSomebodyIsStillManagedByIt() throws SQLException {

        // given
        var company = openedCompany();
        when(identityLinks.federatedIdentitiesOf(ALICE)).thenReturn(List.of("google"));
        when(closingOrganizations.managedMembersOf(company)).thenReturn(List.of(ALICE));

        // when
        sut.delete(company, NAME);

        // then
        verify(identityOrganizations, never()).deleteHubOrganization(company);
        assertThat(rowsPerTable(company)).containsOnlyKeys("identity_organization_removal");
    }

    @Test
    void aRemovalNeverReachesAnOrganizationThatExists() throws SQLException {

        // given
        var company = company();
        managed(company, ALICE);
        asOwner("INSERT INTO identity_organization_removal (organization_id, due_at) VALUES ('" + company
                + "', now() - interval '1 minute')");

        // when
        removals.tick();

        // then
        verify(identityOrganizations, never()).deleteHubOrganization(any());
        verify(identityAccounts, never()).deleteAccount(any());
        verify(closingOrganizations, never()).removeConnections(any());
    }

    private void managed(String organizationId, String subject) {
        when(closingOrganizations.managedMembersOf(organizationId)).thenReturn(List.of(subject)).thenReturn(List.of());
    }

    private void assertRefused(String company, ThrowingCallable deletion, String code) throws SQLException {
        assertThatThrownBy(deletion).isInstanceOf(ConflictException.class).extracting("code").isEqualTo(code);
        assertUntouched(company);
    }

    private void assertUntouched(String organizationId) throws SQLException {
        assertThat(countAsOwner("SELECT count(*) FROM organization WHERE id = '" + organizationId + "'")).isOne();
        assertThat(countAsOwner("SELECT count(*) FROM role_binding WHERE organization_id = '" + organizationId + "'"))
                .isPositive();
        verify(identityOrganizations, never()).deleteHubOrganization(organizationId);
    }

    private static void directoryGroup(String company, String subject) throws SQLException {
        asOwner(("INSERT INTO directory_group (organization_id, scim_id, display_name, reconciliation_key, created_at, "
                + "updated_at, version) VALUES ('%1$s', '%1$s-group', 'Engineering', 'engineering', now(), now(), 0)")
                .formatted(company));
        asOwner(("INSERT INTO directory_group_member (organization_id, group_id, user_scim_id, created_at, updated_at, "
                + "version) SELECT organization_id, id, '%s', now(), now(), 0 FROM directory_group "
                + "WHERE organization_id = '%s'").formatted(subject, company));
    }

    private static void accountAndRing(String subject) throws SQLException {
        asOwner("INSERT INTO platform_account (subject, email, display_name, first_seen_at, last_seen_at) VALUES ('"
                + subject + "', 'somebody@example.test', 'Somebody', now(), now())");
        asOwner("INSERT INTO person_ring (subject, ring, created_at, updated_at) VALUES ('" + subject
                + "', 'AURORA', now(), now())");
    }

    private static long accountsAndRings(String subject) throws SQLException {
        return countAsOwner("SELECT (SELECT count(*) FROM platform_account WHERE subject = '" + subject
                + "') + (SELECT count(*) FROM person_ring WHERE subject = '" + subject + "')");
    }

    private Map<String, Long> rowsPerTable(String organizationId) throws SQLException {

        var held = new TreeMap<String, Long>();
        for (var table : organizationTables()) {
            var column = "organization".equals(table) ? "id" : "organization_id";
            var rows = countAsOwner("SELECT count(*) FROM %s WHERE %s = '%s'".formatted(table, column, organizationId));
            if (rows > 0) {
                held.put(table, rows);
            }
        }
        return held;
    }

    private Set<String> organizationTables() {
        return jdbc.queryForList("""
                SELECT c.table_name FROM information_schema.columns c
                JOIN information_schema.tables t USING (table_schema, table_name)
                WHERE c.column_name = 'organization_id' AND c.table_schema = 'public' AND t.table_type = 'BASE TABLE'
                UNION SELECT 'organization'
                """, Map.of(), String.class).stream().collect(Collectors.toSet());
    }
}
