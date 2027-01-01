package dev.axonia.hub.application;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionTemplate;

import dev.axonia.community.application.CommunityService;
import dev.axonia.community.application.LookAndFeelService;
import dev.axonia.community.application.MembershipService;
import dev.axonia.community.application.UpdateCommunityRequest;
import dev.axonia.departure.application.MemberRemovals;
import dev.axonia.hub.application.port.out.CommunityInviteStore;
import dev.axonia.hub.domain.HubVisibility;
import dev.axonia.identity.application.scim.ScimGroup;
import dev.axonia.identity.application.scim.ScimGroupService;
import dev.axonia.identity.application.scim.ScimPrincipal;
import dev.axonia.shared.api.error.ConflictException;
import dev.axonia.shared.api.error.ForbiddenException;
import dev.axonia.shared.api.error.NotFoundException;
import dev.axonia.shared.api.tenancy.OrganizationScope;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * A conversion meets whatever else changes the same community, each on a connection of its own and in both orders. The
 * second of the two is only let go once the database says that it waits.
 */
class ConversionRaceTest extends ConversionTestSupport {

    private static final String CAROL = "departure-carol";

    @Autowired
    private MemberRemovals removals;

    @Autowired
    private MembershipService memberships;

    @Autowired
    private CommunityService communityService;

    @Autowired
    private LookAndFeelService looks;

    @Autowired
    private ScimGroupService scimGroups;

    @Autowired
    private TransactionTemplate transactions;

    @MockitoSpyBean
    private CommunityInviteStore inviteStore;

    private final List<String> names = new CopyOnWriteArrayList<>();

    @BeforeEach
    void theIdentityProviderRemembersNames() {

        doAnswer(invocation -> names.add(invocation.getArgument(1))).when(identityOrganizations)
                .renameHubOrganization(any(), any());
    }

    @Test
    void aJoinThatCommitsFirstStopsTheConversion() throws SQLException {

        // given
        var id = communityOfThree(HubVisibility.PUBLIC);
        var seen = membersSeen(id);

        // when
        var converting = whileHeldBy(id, CAROL, () -> hubService.join(id), () -> convertSeeing(id, seen, ALICE));

        // then
        assertThat(failureOf(converting)).isInstanceOfSatisfying(MembersChangedException.class,
                changed -> assertThat(changed.getMembers()).extracting(CommunityMember::userId).contains(CAROL));
        assertThat(isACommunity(id)).isTrue();
        assertThat(communities(id, CAROL)).isOne();
        assertThat(communities(id, ALICE)).isOne();
    }

    @Test
    void aJoinThatWaitsIsRefusedAfterwards() throws SQLException {

        // given
        var id = communityOfThree(HubVisibility.PUBLIC);

        // when
        var joining = duringTheConversionOf(id, CAROL, () -> hubService.join(id));

        // then
        assertThat(failureOf(joining)).isInstanceOf(NotFoundException.class).hasMessage("Hub not found: " + id);
        assertThatCarolIsNobody(id);
    }

    @Test
    void anInviteThatCommitsFirstStopsTheConversion() throws SQLException {

        // given
        var id = communityOfThree(HubVisibility.PRIVATE);
        var code = inviteService.create(id, new CreateInviteRequest(null, null)).code();
        var seen = membersSeen(id);

        // when
        var converting = whileHeldBy(id, CAROL, () -> acceptance.accept(code, null), () -> convertSeeing(id, seen));

        // then
        assertThat(failureOf(converting)).isInstanceOf(MembersChangedException.class);
        assertThat(isACommunity(id)).isTrue();
        assertThat(communities(id, CAROL)).isOne();
    }

    @Test
    void anInviteThatWaitsIsRefusedAfterwards() throws SQLException {

        // given
        var id = communityOfThree(HubVisibility.PRIVATE);
        var code = inviteService.create(id, new CreateInviteRequest(null, null)).code();

        // when
        var accepting = duringTheConversionOf(id, CAROL, () -> acceptance.accept(code, null));

        // then
        assertThat(failureOf(accepting)).isInstanceOf(NotFoundException.class).hasMessage("Invite not found");
        assertThatCarolIsNobody(id);
    }

    @Test
    void aRenameThatCommitsFirstNamesTheCommunityOnly() throws SQLException {

        // given
        var id = communityOfThree(HubVisibility.PUBLIC);
        var seen = membersSeen(id);

        // when
        var converting = whileHeldBy(id, OLIVIA, () -> rename(id), () -> convertSeeing(id, seen));

        // then
        converting.join();
        assertThat(isACompanyNamedNorthwind(id)).isTrue();
        assertThat(communityName(id)).isEqualTo("Backend Guild");
        assertThat(names).containsExactly("Backend Guild", NORTHWIND);
    }

    @Test
    void aRenameThatWaitsNeverRestoresTheOldKind() throws SQLException {

        // given
        var id = communityOfThree(HubVisibility.PUBLIC);

        // when
        duringTheConversionOf(id, OLIVIA, () -> rename(id)).join();

        // then
        assertThat(isACompanyNamedNorthwind(id)).isTrue();
        assertThat(rowsPerTable(id)).doesNotContainKey("hub_card");
        assertThat(communityName(id)).isEqualTo("Backend Guild");
        assertThat(names).startsWith("Backend Guild").endsWith(NORTHWIND);
    }

    /** The whole conversion fits between what the rename tells the identity provider and what it writes here. */
    @Test
    void aRenameTheIdentityProviderHeardOfBeforeLeavesItWithTheCompanyName() throws SQLException {

        // given
        var id = communityOfThree(HubVisibility.PUBLIC);
        var seen = membersSeen(id);
        doAnswer(_ -> {
            elsewhere(OLIVIA, id, () -> convertSeeing(id, seen)).join();
            return names.add("Backend Guild");
        }).when(identityOrganizations).renameHubOrganization(id, "Backend Guild");

        // when
        signInTo(id, OLIVIA);
        rename(id);

        // then
        assertThat(isACompanyNamedNorthwind(id)).isTrue();
        assertThat(communityName(id)).isEqualTo("Backend Guild");
        assertThat(names).containsExactly(NORTHWIND, "Backend Guild", NORTHWIND);
    }

    @Test
    void aNewLookThatCommitsFirstIsKept() throws SQLException {

        // given
        var id = communityOfThree(HubVisibility.PUBLIC);
        var seen = membersSeen(id);

        // when
        var converting = whileHeldBy(id, OLIVIA, () -> looks.setAccentColor(id, "#1AA6A0"),
                () -> convertSeeing(id, seen));

        // then
        converting.join();
        assertThat(isACompanyNamedNorthwind(id)).isTrue();
        assertThat(accentColor(id)).isEqualToIgnoringCase("#1AA6A0");
    }

    @Test
    void aNewLookOnACardThatIsGoneIsTheCommunitysAlone() throws SQLException {

        // given
        var id = communityOfThree(HubVisibility.PUBLIC);
        var waiting = new CompletableFuture<CompletableFuture<Void>>();

        // when
        OrganizationScope.runAs(id, () -> transactions.executeWithoutResult(_ -> {
            jdbc.update("DELETE FROM hub_card WHERE organization_id = :id", Map.of("id", id));
            waiting.complete(elsewhere(OLIVIA, id, () -> looks.setAccentColor(id, "#1AA6A0")));
            awaitSomebodyWaiting();
        }));
        waiting.join().join();

        // then
        assertThat(accentColor(id)).isEqualToIgnoringCase("#1AA6A0");
    }

    @Test
    void aRemovalThatCommitsFirstIsNoChangeToStopFor() throws SQLException {

        // given
        var id = communityOfThree(HubVisibility.PRIVATE);
        var seen = membersSeen(id);

        // when
        var converting = whileHeldBy(id, OLIVIA, () -> removals.remove(ALICE, false), () -> convertSeeing(id, seen));

        // then
        converting.join();
        assertThat(isACompanyNamedNorthwind(id)).isTrue();
        assertThat(departures(id, ALICE, "REMOVED")).isOne();
        assertThat(noticesOf(id, ALICE)).isZero();
        assertThat(noticesOf(id, BOB)).isOne();
    }

    @Test
    void aRemovalThatWaitsRemovesFromTheCompany() throws SQLException {

        // given
        var id = communityOfThree(HubVisibility.PRIVATE);

        // when
        duringTheConversionOf(id, OLIVIA, () -> removals.remove(ALICE, true)).join();

        // then
        assertThat(isACompanyNamedNorthwind(id)).isTrue();
        assertThat(departures(id, ALICE, "REMOVED")).isOne();
        assertThat(noticesOf(id, ALICE)).isZero();
    }

    @Test
    void anOwnerRemovedFirstConvertsNothing() throws SQLException {

        // given
        var id = communityOfThree(HubVisibility.PRIVATE);
        owner(id, ALICE);
        var seen = membersSeen(id);

        // when
        var converting = whileHeldBy(id, ALICE, () -> removals.remove(OLIVIA, false), () -> convertSeeing(id, seen));

        // then
        assertThat(failureOf(converting)).isInstanceOf(ForbiddenException.class);
        assertThat(isACommunity(id)).isTrue();
        assertThat(names).isEmpty();
    }

    @Test
    void somebodyLeavingFirstDoesNotComeAlong() throws SQLException {

        // given
        var id = communityOfThree(HubVisibility.PRIVATE);
        var seen = membersSeen(id);

        // when
        var converting = whileHeldBy(id, ALICE, () -> memberships.leave(id), () -> convertSeeing(id, seen));

        // then
        converting.join();
        assertThat(isACompanyNamedNorthwind(id)).isTrue();
        assertThat(departures(id, ALICE, "LEFT")).isOne();
        assertThat(noticesOf(id, ALICE)).isZero();
    }

    @Test
    void somebodyLeavingTheCommunityAfterwardsStaysInTheCompany() throws SQLException {

        // given
        var id = communityOfThree(HubVisibility.PRIVATE);

        // when
        duringTheConversionOf(id, ALICE, () -> memberships.leave(id)).join();

        // then
        assertThat(communities(id, ALICE)).isZero();
        assertThat(bindings(id, ALICE)).isOne();
        assertThat(noticesOf(id, ALICE)).isOne();
    }

    @Test
    void aDeletionThatCommitsFirstLeavesNothingToConvert() throws SQLException {

        // given
        var id = communityOfThree(HubVisibility.PRIVATE);
        var seen = membersSeen(id);

        // when
        var converting = whileHeldBy(id, OLIVIA, () -> hubService.delete(id), () -> convertSeeing(id, seen));

        // then
        assertThat(failureOf(converting)).isInstanceOf(NotFoundException.class);
        assertThat(rowsPerTable(id)).isEmpty();
    }

    @Test
    void aDeletionThatWaitsFindsNoCommunity() throws SQLException {

        // given
        var id = communityOfThree(HubVisibility.PRIVATE);

        // when
        var deleting = duringTheConversionOf(id, OLIVIA, () -> hubService.delete(id));

        // then
        assertThat(failureOf(deleting)).isInstanceOf(NotFoundException.class);
        assertThat(isACompanyNamedNorthwind(id)).isTrue();
        assertThat(communities(id, ALICE)).isOne();
        verify(identityOrganizations, never()).deleteHubOrganization(id);
    }

    @Test
    void aLinkThatIsMadeFirstIsGoneAfterwards() throws SQLException {

        // given
        var id = communityOfThree(HubVisibility.PRIVATE);
        var seen = membersSeen(id);

        // when
        var converting = whileHeldBy(id, OLIVIA, () -> inviteService.create(id, new CreateInviteRequest(null, null)),
                () -> convertSeeing(id, seen));

        // then
        converting.join();
        assertThat(rowsPerTable(id)).doesNotContainKey("community_invite");
    }

    @Test
    void aLinkThatWaitsIsNeverMade() throws SQLException {

        // given
        var id = communityOfThree(HubVisibility.PRIVATE);

        // when
        var creating = duringTheConversionOf(id, OLIVIA,
                () -> inviteService.create(id, new CreateInviteRequest(null, null)));

        // then
        assertThat(failureOf(creating)).isInstanceOf(ConflictException.class).extracting("code")
                .isEqualTo("INVITES_HUB_ONLY");
        assertThat(rowsPerTable(id)).doesNotContainKey("community_invite");
    }

    @Test
    void aGroupADirectoryPushesFirstComesAlong() throws SQLException {

        // given
        var id = communityOfThree(HubVisibility.PRIVATE);
        var seen = membersSeen(id);

        // when
        var converting = whileHeldBy(id, OLIVIA, () -> pushGroup(id), () -> convertSeeing(id, seen));

        // then
        converting.join();
        assertThat(isACompanyNamedNorthwind(id)).isTrue();
        assertThat(rowsPerTable(id)).containsEntry("directory_group", 1L);
    }

    @Test
    void aGroupADirectoryPushesMeanwhileArrivesInTheCompany() throws SQLException {

        // given
        var id = communityOfThree(HubVisibility.PRIVATE);

        // when
        duringTheConversionOf(id, OLIVIA, () -> pushGroup(id)).join();

        // then
        assertThat(isACompanyNamedNorthwind(id)).isTrue();
        assertThat(rowsPerTable(id)).containsEntry("directory_group", 1L);
    }

    @Test
    void oneOfTwoConversionsIsRefused() throws SQLException {

        // given
        var id = communityOfThree(HubVisibility.PRIVATE);
        var seen = membersSeen(id);

        // when
        var second = duringTheConversionOf(id, OLIVIA, () -> convertSeeing(id, seen, BOB));

        // then
        assertThat(failureOf(second)).isInstanceOf(NotFoundException.class);
        assertThat(communities(id, BOB)).isOne();
        assertThat(rowsPerTable(id)).containsEntry("company_space", 1L);
    }

    /** Runs {@code first} in a transaction that stays open until {@code second} waits for it. */
    private CompletableFuture<Void> whileHeldBy(String id, String subject, Runnable first, Runnable second) {

        signInTo(id, subject);
        var waiting = transactions.execute(_ -> {
            first.run();
            var running = elsewhere(OLIVIA, id, second);
            awaitSomebodyWaiting();
            return running;
        });
        settled(waiting);
        return waiting;
    }

    /** Runs {@code other} from the moment the conversion holds its lock, and converts on once the other one waits. */
    private CompletableFuture<Void> duringTheConversionOf(String id, String subject, Runnable other) {

        var waiting = new CompletableFuture<CompletableFuture<Void>>();
        doAnswer(invocation -> {
            waiting.complete(elsewhere(subject, id, other));
            awaitSomebodyWaiting();
            return invocation.callRealMethod();
        }).when(inviteStore).deleteAll(id);
        var seen = membersSeen(id);
        clearInvocations(identityOrganizations);
        convertSeeing(id, seen);
        settled(waiting.join());
        return waiting.join();
    }

    private void assertThatCarolIsNobody(String id) throws SQLException {

        assertThat(isACompanyNamedNorthwind(id)).isTrue();
        assertThat(communities(id, CAROL)).isZero();
        assertThat(bindings(id, CAROL)).isZero();
        assertThat(rows("organization_return", "subject", id, CAROL)).isZero();
        verify(identityOrganizations, never()).addMember(any(), eq(CAROL));
        verify(identityOrganizations, never()).ensureHubOrganization(eq(id), any());
    }

    private void rename(String id) {

        communityService.update(id, new UpdateCommunityRequest("Backend Guild", kindIn(id), "New"));
    }

    private void pushGroup(String id) {

        scimGroups.create(new ScimPrincipal(id), ScimGroup.builder().displayName("Engineering").build());
    }

    private String accentColor(String id) {

        return OrganizationScope.runAs(id,
                () -> jdbc.queryForObject("SELECT accent_color FROM communities " + "WHERE slug = :id",
                        Map.of("id", id), String.class));
    }
}
