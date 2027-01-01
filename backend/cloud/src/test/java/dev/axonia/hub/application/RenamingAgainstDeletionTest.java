package dev.axonia.hub.application;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;
import org.springframework.transaction.support.TransactionTemplate;

import dev.axonia.community.application.CommunityKindService;
import dev.axonia.community.application.CommunityService;
import dev.axonia.community.application.CreateKindRequest;
import dev.axonia.community.application.UpdateCommunityRequest;
import dev.axonia.hub.domain.HubVisibility;
import dev.axonia.organization.api.OrganizationRegistry;
import dev.axonia.shared.api.error.NotFoundException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * A community is renamed or joined while its Owner deletes it, each on a connection of its own. Whoever comes second
 * waits, and the first goes on once the database says so.
 */
class RenamingAgainstDeletionTest extends ConversionTestSupport {

    private static final String CAROL = "departure-carol";

    @Autowired
    private CommunityService communityService;

    @Autowired
    private HubProvisioner hubProvisioner;

    @Autowired
    private CompanyDeletion companyDeletion;

    @Autowired
    private CompanyRenaming companyRenaming;

    @Autowired
    private CommunityKindService kinds;

    @Autowired
    private TransactionTemplate transactions;

    @MockitoSpyBean
    private OrganizationRegistry organizationRegistry;

    @Test
    void aRenameThatIsUnderWayEndsBeforeTheDeletion() throws SQLException {

        // given
        var id = communityOfThree(HubVisibility.PUBLIC);
        var deleting = new CompletableFuture<CompletableFuture<Void>>();
        doAnswer(_ -> {
            deleting.complete(elsewhere(OLIVIA, id, () -> hubService.delete(id)));
            awaitSomebodyWaiting();
            return null;
        }).when(identityOrganizations).renameHubOrganization(id, "Backend Guild");

        // when
        rename(id, kindIn(id));
        settled(deleting.join());

        // then
        assertThat(deleting.join()).isCompletedWithValue(null);
        assertThat(rowsPerTable(id)).isEmpty();
    }

    @Test
    void aRenameThatWaitsForTheDeletionFindsNoCommunity() throws SQLException {

        // given
        var id = communityOfThree(HubVisibility.PUBLIC);
        var kind = kindIn(id);
        var renaming = whenTheLockIsFirstTaken(id, OLIVIA, () -> rename(id, kind));

        // when
        hubService.delete(id);
        settled(renaming.join());

        // then
        assertThat(failureOf(renaming.join())).isInstanceOf(NotFoundException.class)
                .hasMessage("Community not found: " + id);
        assertThat(rowsPerTable(id)).isEmpty();
        verify(identityOrganizations, never()).renameHubOrganization(any(), any());
    }

    @Test
    void aJoinThatIsUnderWayEndsBeforeTheDeletion() throws SQLException {

        // given
        var id = communityOfThree(HubVisibility.PUBLIC);
        var deleting = whenTheLockIsFirstTaken(id, OLIVIA, () -> hubService.delete(id));
        signInTo(null, CAROL);

        // when
        hubService.join(id);
        settled(deleting.join());

        // then
        assertThat(deleting.join()).isCompletedWithValue(null);
        assertThat(rowsPerTable(id)).isEmpty();
    }

    @Test
    void aNewCompanyNameThatWaitsForTheDeletionFindsNoCompany() throws SQLException {

        // given
        var id = openedCompany();
        var late = whenTheLockIsFirstTaken(id, OLIVIA,
                () -> companyRenaming.rename(new RenameCompanyRequest("Southwind")));

        // when
        companyDeletion.delete(id, NORTHWIND);
        settled(late.join());

        // then
        assertThat(failureOf(late.join())).isInstanceOf(NotFoundException.class).hasMessage("Company not found");
        assertThat(rowsPerTable(id)).isEmpty();
        verify(identityOrganizations, never()).renameHubOrganization(any(), any());
    }

    /** It was asked for while the company was a community. */
    @Test
    void aCommunitysDeletionThatMeetsTheCompanysFindsNoCommunity() throws SQLException {

        // given
        var id = communityOfThree(HubVisibility.PRIVATE);
        convert(id);
        var late = whenTheLockIsFirstTaken(id, OLIVIA, () -> hubProvisioner.purgeHub(id));

        // when
        companyDeletion.delete(id, NORTHWIND);
        settled(late.join());

        // then
        assertThat(failureOf(late.join())).isInstanceOf(NotFoundException.class);
        assertThat(rowsPerTable(id)).isEmpty();
    }

    /**
     * The older community got its address last, so a scan meets the newer one first, and that one is held until both
     * wait.
     */
    @Test
    void deletingAKindAndTheCompanyTakeTheCommunitiesInOneOrder() throws SQLException {

        // given
        var id = openedCompany();
        community(id, "newer-" + id, "Newer Guild", "ACTIVE");
        asOwner("UPDATE communities SET slug = 'older-%1$s' WHERE organization_id = '%1$s' AND slug <> 'newer-%1$s'"
                .formatted(id));
        var kind = kindIn(id);
        var target = kinds.create(new CreateKindRequest("Chapter")).id();

        // when
        var both = transactions.execute(_ -> {
            jdbc.queryForList("SELECT id FROM communities WHERE slug = :slug FOR NO KEY UPDATE",
                    Map.of("slug", "newer-" + id), Long.class);
            var kindDeletion = elsewhere(OLIVIA, id, () -> kinds.delete(kind, target));
            awaitWaiting(1);
            var companyDeletionUnderWay = elsewhere(OLIVIA, id, () -> companyDeletion.delete(id, NORTHWIND));
            awaitWaiting(2);
            return List.of(kindDeletion, companyDeletionUnderWay);
        });
        both.forEach(ConversionTestSupport::settled);

        // then
        assertThat(both).allSatisfy(running -> assertThat(running).isCompletedWithValue(null));
        assertThat(rowsPerTable(id)).isEmpty();
    }

    /** The kind is read while the company is still there, and goes once the company's deletion is committed. */
    @Test
    void deletingAKindThatMeetsTheCompanysDeletionFindsNoKind() throws SQLException {

        // given
        var id = openedCompany();
        var unused = kinds.create(new CreateKindRequest("Chapter")).id();
        var late = new CompletableFuture<CompletableFuture<Void>>();

        // when
        transactions.executeWithoutResult(_ -> {
            jdbc.queryForList("SELECT id FROM community_kind WHERE id = :id FOR UPDATE", Map.of("id", unused),
                    Long.class);
            late.complete(elsewhere(OLIVIA, id, () -> kinds.delete(unused, null)));
            awaitWaiting(1);
            companyDeletion.delete(id, NORTHWIND);
        });
        settled(late.join());

        // then
        assertThat(failureOf(late.join())).isInstanceOf(NotFoundException.class)
                .hasMessage("Kind not found: " + unused);
        assertThat(rowsPerTable(id)).isEmpty();
    }

    /** Starts {@code other} once the membership lock is held, and goes on when the other one waits. */
    private CompletableFuture<CompletableFuture<Void>> whenTheLockIsFirstTaken(String id, String subject,
            Runnable other) {

        var waiting = new CompletableFuture<CompletableFuture<Void>>();
        var taken = new AtomicBoolean();
        doAnswer(invocation -> {
            var held = (Optional<?>) invocation.callRealMethod();
            if (taken.compareAndSet(false, true)) {
                waiting.complete(elsewhere(subject, id, other));
                awaitSomebodyWaiting();
            }
            return held;
        }).when(AopTestUtils.<OrganizationRegistry>getUltimateTargetObject(organizationRegistry))
                .lockMembershipIfPresent(id);
        return waiting;
    }

    private void rename(String id, Long kind) {

        communityService.update(id, new UpdateCommunityRequest("Backend Guild", kind, "New"));
    }
}
