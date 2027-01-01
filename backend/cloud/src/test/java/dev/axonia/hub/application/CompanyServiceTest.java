package dev.axonia.hub.application;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.client.RestClientException;

import dev.axonia.broker.application.IdentityOrganizationRemovalSweep;
import dev.axonia.departure.application.DepartureTestSupport;
import dev.axonia.hub.domain.HubVisibility;
import dev.axonia.shared.api.error.ConflictException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CompanyServiceTest extends DepartureTestSupport {

    private static final int LIMIT = 10;
    private static final OpenCompanyRequest NORTHWIND = new OpenCompanyRequest("Northwind", "Platform Guild");

    @Autowired
    private CompanyService sut;

    @Autowired
    private IdentityOrganizationRemovalSweep removals;

    private String founder;

    @BeforeEach
    void somebodyNewSignsIn() {
        founder = "founder-" + UUID.randomUUID();
        signInTo(null, founder);
    }

    @Test
    void aCompanyIsFoundedWithItsOwnerAndFirstCommunity() throws SQLException {

        // when
        var opened = sut.open(NORTHWIND);

        // then
        assertThat(opened.name()).isEqualTo("Northwind");
        assertThat(opened.communitySlug()).isEqualTo("platform-guild");
        assertThat(count("organization WHERE id = '%s' AND kind = 'ENTERPRISE' AND name = 'Northwind'", opened.id()))
                .isOne();
        assertThat(ownersOf(opened.id(), founder)).containsExactly(founder);
        assertThat(count(
                "communities WHERE organization_id = '%s' AND slug = 'platform-guild' " + "AND name = 'Platform Guild'",
                opened.id())).isOne();
        assertThat(
                count("company_space WHERE organization_id = '%s' AND opened_by_person AND invite_links", opened.id()))
                .isOne();
        assertThat(count("hub_card WHERE organization_id = '%s'", opened.id())).isZero();
        verify(identityOrganizations).createFreshHubOrganization(opened.id(), "Northwind");
        verify(identityOrganizations).addMember("kc-org", founder);
    }

    @Test
    void theOwnerIsBoundAsAPerson() throws SQLException {

        // when
        var opened = sut.open(NORTHWIND);

        // then
        assertThat(count("role_binding WHERE organization_id = '%s' AND subject_type = 'USER'", opened.id())).isOne();
        assertThat(count("role_binding WHERE organization_id = '%s' AND subject_type = 'GROUP'", opened.id())).isZero();
    }

    @Test
    void theCreatorOrganizesTheFirstCommunity() throws SQLException {

        // when
        var opened = sut.open(NORTHWIND);

        // then
        assertThat(
                count("memberships WHERE role = 'ORGANIZER' AND user_id = '" + founder + "' AND organization_id = '%s'",
                        opened.id()))
                .isOne();
    }

    @Test
    void anOpenedCompanyStaysAtTheIdentityProvider() throws SQLException {

        // given
        var opened = sut.open(NORTHWIND);

        // when
        everyRemovalIsDue();
        removals.tick();

        // then
        assertThat(count("identity_organization_removal WHERE organization_id = '%s'", opened.id())).isZero();
        verify(identityOrganizations, never()).deleteHubOrganization(opened.id());
    }

    @Test
    void aFailureLeavesNothingBehind() throws SQLException {

        // given
        doThrow(new RestClientException("no answer")).when(identityOrganizations).addMember(any(), eq(founder));

        // when / then
        assertThatThrownBy(() -> sut.open(NORTHWIND)).isInstanceOf(RestClientException.class);
        var id = idAskedOfTheIdentityProvider();
        assertNothingIsHeldBy(id);
        verify(identityOrganizations).deleteHubOrganization(id);
    }

    @Test
    void aFailureIsClearedUpLaterWhenTheIdentityProviderIsDown() throws SQLException {

        // given
        doThrow(new RestClientException("no answer")).when(identityOrganizations).addMember(any(), eq(founder));
        doThrow(new RestClientException("no answer")).when(identityOrganizations).deleteHubOrganization(any());

        // when
        assertThatThrownBy(() -> sut.open(NORTHWIND)).isInstanceOf(RestClientException.class);

        // then
        var id = idAskedOfTheIdentityProvider();
        assertThat(count("organization WHERE id = '%s'", id)).isZero();
        assertThat(count("identity_organization_removal WHERE organization_id = '%s'", id)).isOne();

        // when
        doNothing().when(identityOrganizations).deleteHubOrganization(any());
        everyRemovalIsDue();
        removals.tick();

        // then
        assertNothingIsHeldBy(id);
    }

    @Test
    void anOpeningOvertakenByItsOwnRemovalFoundsNothing() throws SQLException {

        // given
        when(identityOrganizations.createFreshHubOrganization(any(), any())).thenAnswer(invocation -> {
            asOwner("UPDATE identity_organization_removal SET begun_at = now() WHERE organization_id = '"
                    + invocation.getArgument(0) + "'");
            return "kc-org";
        });

        // when / then
        assertThatThrownBy(() -> sut.open(NORTHWIND)).isInstanceOf(IllegalStateException.class);
        assertNothingIsHeldBy(idAskedOfTheIdentityProvider());
    }

    @Test
    void aRefusedCommunityLeavesNothingBehindEither() throws SQLException {

        // given
        spacesOwned(LIMIT - 1, "HUB");
        when(identityOrganizations.createFreshHubOrganization(any(), any())).thenAnswer(invocation -> {
            spacesOwned(1, "HUB");
            return "kc-org";
        });

        // when / then
        assertThatThrownBy(() -> hubService.create(aCommunity())).isInstanceOf(ConflictException.class)
                .extracting("code").isEqualTo("owned_spaces_limit");
        var id = idAskedOfTheIdentityProvider();
        assertNothingIsHeldBy(id);
        verify(identityOrganizations).deleteHubOrganization(id);
    }

    @Test
    void theEleventhSpaceIsRefused() throws SQLException {

        // given
        spacesOwned(LIMIT, "ENTERPRISE");

        // when / then
        assertRefused(() -> sut.open(NORTHWIND));
        assertRefused(() -> hubService.create(aCommunity()));
        verify(identityOrganizations, never()).createFreshHubOrganization(any(), any());
    }

    @Test
    void theTenthSpaceIsNot() throws SQLException {

        // given
        spacesOwned(LIMIT - 1, "ENTERPRISE");

        // when
        var opened = sut.open(NORTHWIND);

        // then
        assertThat(ownersOf(opened.id(), founder)).containsExactly(founder);
    }

    @Test
    void whoeverOwnsMoreKeepsThem() throws SQLException {

        // given
        spacesOwned(LIMIT + 2, "HUB");

        // when
        assertRefused(() -> sut.open(NORTHWIND));

        // then
        assertThat(count("role_binding WHERE subject_id = '%s'", founder)).isEqualTo(LIMIT + 2L);
    }

    @Test
    void communitiesAndCompaniesCountTogether() throws SQLException {

        // given
        spacesOwned(LIMIT / 2, "HUB");
        spacesOwned(LIMIT / 2, "ENTERPRISE");

        // when / then
        assertRefused(() -> sut.open(NORTHWIND));
    }

    @Test
    void aSpaceOwnedBySomebodyElseDoesNotCount() throws SQLException {

        // given
        spacesOwned(LIMIT, "HUB");
        signInTo(null, "somebody-" + UUID.randomUUID());

        // when / then
        assertThat(sut.open(NORTHWIND).id()).isNotBlank();
    }

    @Test
    void twoOpenedAtOnceNeverExceedTheLimit() throws Exception {

        // given
        spacesOwned(LIMIT - 1, "ENTERPRISE");
        var bothWereLetThrough = new CyclicBarrier(2);
        when(identityOrganizations.createFreshHubOrganization(any(), any())).thenAnswer(invocation -> {
            bothWereLetThrough.await(20, TimeUnit.SECONDS);
            return "kc-org";
        });

        // when
        var outcomes = atOnce(() -> sut.open(NORTHWIND), () -> hubService.create(aCommunity()));

        // then
        assertThat(outcomes).containsExactlyInAnyOrder("opened", "owned_spaces_limit");
        assertThat(count("role_binding WHERE subject_id = '%s'", founder)).isEqualTo(LIMIT);
    }

    private List<String> atOnce(Callable<?>... openings) throws Exception {

        var outcomes = new ArrayList<String>();
        try (var pool = Executors.newFixedThreadPool(openings.length)) {
            var running = List.of(openings).stream().map(opening -> pool.submit(() -> outcomeOf(opening))).toList();
            for (var outcome : running) {
                outcomes.add(outcome.get(40, TimeUnit.SECONDS));
            }
        }
        return outcomes;
    }

    private String outcomeOf(Callable<?> opening) throws Exception {

        signInTo(null, founder);
        try {
            opening.call();
            return "opened";
        } catch (ConflictException refused) {
            return refused.getCode();
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private static CreateHubRequest aCommunity() {
        return new CreateHubRequest("Limits " + UUID.randomUUID(), "Tagline", HubVisibility.PRIVATE);
    }

    private static void assertRefused(ThrowingCallable opening) {
        assertThatThrownBy(opening).isInstanceOf(ConflictException.class).extracting("code")
                .isEqualTo("owned_spaces_limit");
    }

    private void spacesOwned(int spaces, String kind) throws SQLException {

        for (var i = 0; i < spaces; i++) {
            var id = "limit-" + UUID.randomUUID();
            asOwner("INSERT INTO organization (id, name, kind, created_at, updated_at) VALUES ('%s', 'Limit', '%s', "
                    .formatted(id, kind) + "now(), now())");
            asOwner("INSERT INTO role (organization_id, name, description, system, slug, created_at, updated_at, "
                    + "version) VALUES ('%s', 'Owner', '', true, 'owner', now(), now(), 0)".formatted(id));
            owner(id, founder);
        }
    }

    private String idAskedOfTheIdentityProvider() {

        var id = ArgumentCaptor.forClass(String.class);
        verify(identityOrganizations).createFreshHubOrganization(id.capture(), any());
        return id.getValue();
    }

    private static void everyRemovalIsDue() throws SQLException {
        asOwner("UPDATE identity_organization_removal SET due_at = now() - interval '1 minute'");
    }

    private void assertNothingIsHeldBy(String organizationId) throws SQLException {

        for (var table : organizationTables()) {
            assertThat(count(table + " WHERE " + ("organization".equals(table) ? "id" : "organization_id") + " = '%s'",
                    organizationId)).as(table).isZero();
        }
    }

    private List<String> organizationTables() {

        return jdbc.queryForList("""
                SELECT c.table_name FROM information_schema.columns c
                JOIN information_schema.tables t USING (table_schema, table_name)
                WHERE c.column_name = 'organization_id' AND c.table_schema = 'public' AND t.table_type = 'BASE TABLE'
                UNION SELECT 'organization'
                """, Map.of(), String.class);
    }

    private static long count(String from, String id) throws SQLException {
        return countAsOwner(("SELECT count(*) FROM " + from).formatted(id));
    }
}
