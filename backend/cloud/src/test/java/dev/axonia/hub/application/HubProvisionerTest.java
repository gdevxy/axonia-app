package dev.axonia.hub.application;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import dev.axonia.access.api.AccessSeeding;
import dev.axonia.access.api.FoundingRoles;
import dev.axonia.access.api.OwnerBinding;
import dev.axonia.community.api.CommunityKindDefaults;
import dev.axonia.community.api.CommunityProvisioning;
import dev.axonia.community.api.ProvisionCommunityRequest;
import dev.axonia.departure.api.Departures;
import dev.axonia.events.api.DefaultSectionTypes;
import dev.axonia.hub.application.port.out.CommunityInviteStore;
import dev.axonia.hub.application.port.out.HubCards;
import dev.axonia.hub.domain.HubCard;
import dev.axonia.hub.domain.HubVisibility;
import dev.axonia.knowledge.api.DefaultArtifactTypes;
import dev.axonia.organization.api.Organization;
import dev.axonia.organization.api.OrganizationKind;
import dev.axonia.organization.api.OrganizationRegistry;
import dev.axonia.shared.api.error.ConflictException;
import dev.axonia.shared.api.error.ForbiddenException;
import dev.axonia.shared.api.error.NotFoundException;
import dev.axonia.shared.api.metrics.UsageCounters;
import dev.axonia.shared.api.personaldata.OrganizationDataPurger;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HubProvisionerTest {

    @Mock
    private HubRegistry hubRegistry;
    @Mock
    private HubCards hubCards;
    @Mock
    private AccessSeeding accessSeeder;
    @Mock
    private CommunityKindDefaults communityKindDefaults;
    @Mock
    private DefaultArtifactTypes artifactTypeDefaults;
    @Mock
    private DefaultSectionTypes sectionTypeDefaults;
    @Mock
    private CommunityProvisioning communityProvisioning;
    @Mock
    private CommunityInviteStore inviteStore;
    @Mock
    private OrganizationRegistry organizations;
    @Mock
    private Departures departures;

    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();

    /**
     * The real counters rather than a mock, so the assertion below reads the series a dashboard panel reads. A
     * {@code @Spy} is how {@code @InjectMocks} accepts a real collaborator at all.
     */
    @Spy
    private UsageCounters usageCounters = new UsageCounters(meters);

    @InjectMocks
    private HubProvisioner sut;

    private void theHubIsOpen() {

        when(organizations.lockMembershipIfPresent("rust-hub"))
                .thenReturn(Optional.of(Organization.builder().id("rust-hub").kind(OrganizationKind.HUB).build()));
        lenient().when(hubCards.publicCard("rust-hub")).thenReturn(Optional.of(hub()));
        lenient().when(hubCards.card("rust-hub")).thenReturn(Optional.of(hub()));
    }

    private static HubCard hub() {
        return HubCard.builder().id("rust-hub").name("Rust Hub").visibility(HubVisibility.PUBLIC).tagline("hi")
                .memberCount(1L).build();
    }

    @Test
    void provisionHub_registersRowThenSeedsAccessAndTaxonomies() {
        // given
        when(hubRegistry.register(HubRegistration.builder().id("rust-hub").name("Rust Hub")
                .visibility(HubVisibility.PUBLIC).tagline("hi").publicAddress("rust-hub").build())).thenReturn(hub());

        // when
        var actual = sut.provisionHub(ProvisionHubRequest.builder().organizationId("rust-hub").name("Rust Hub")
                .visibility(HubVisibility.PUBLIC).tagline("hi").publicAddress("rust-hub").creatorSubject("sub-1")
                .creatorLabel("Ada").build());

        // then
        assertThat(actual).isEqualTo(hub());
        InOrder inOrder = Mockito.inOrder(hubRegistry, accessSeeder, communityKindDefaults, artifactTypeDefaults,
                sectionTypeDefaults, communityProvisioning);
        inOrder.verify(hubRegistry).register(HubRegistration.builder().id("rust-hub").name("Rust Hub")
                .visibility(HubVisibility.PUBLIC).tagline("hi").publicAddress("rust-hub").build());
        inOrder.verify(accessSeeder).seedAccess("rust-hub", new FoundingRoles(new OwnerBinding.User("sub-1", "Ada"),
                "Full control of this hub", "Baseline hub membership: browse and participate in communities"));
        inOrder.verify(communityKindDefaults).seedFor("rust-hub");
        inOrder.verify(artifactTypeDefaults).seedFor("rust-hub");
        inOrder.verify(sectionTypeDefaults).seedFor("rust-hub");
        inOrder.verify(communityProvisioning)
                .provisionInitial(ProvisionCommunityRequest.builder().organizationId("rust-hub").slug("rust-hub")
                        .name("Rust Hub").tagline("hi").creatorUserId("sub-1").build());
    }

    /**
     * A self-serve hub is an Organization, counted on the same series as an operator-provisioned enterprise one. Left
     * uncounted - as it was, and with its 1:1 community deliberately uncounted too - a week of pure self-serve growth
     * would move exactly one panel on the business row, and would look identical to a week in which hub creation was
     * broken.
     */
    @Test
    void provisionHub_countsOneOrganizationProvisioned() {
        when(hubRegistry.register(HubRegistration.builder().id("rust-hub").name("Rust Hub")
                .visibility(HubVisibility.PUBLIC).tagline("hi").publicAddress("rust-hub").build())).thenReturn(hub());

        sut.provisionHub(ProvisionHubRequest.builder().organizationId("rust-hub").name("Rust Hub")
                .visibility(HubVisibility.PUBLIC).tagline("hi").publicAddress("rust-hub").creatorSubject("sub-1")
                .creatorLabel("Ada").build());

        assertThat(meters.get("axonia.usage.events").tag("event", "organization-provisioned").counter().count())
                .isEqualTo(1.0);
    }

    /** Joining an existing hub provisions no Organization, so the panel must not move. */
    @Test
    void joinHub_countsNoOrganizationProvisioned() {
        theHubIsOpen();
        when(accessSeeder.bindMemberIfAbsent("rust-hub", "sub-2", "Bob")).thenReturn(true);
        when(communityProvisioning.enrollJoiner("rust-hub", "sub-2")).thenReturn(true);

        sut.joinHub("rust-hub", "sub-2", "Bob");

        assertThat(meters.get("axonia.usage.events").tag("event", "organization-provisioned").counter().count())
                .isZero();
    }

    @Test
    void joinHub_bindsMemberEnrollsAndCountsTheJoiner() {
        // given — enrollment inserts a fresh membership row
        theHubIsOpen();
        when(accessSeeder.bindMemberIfAbsent("rust-hub", "sub-2", "Bob")).thenReturn(true);
        when(communityProvisioning.enrollJoiner("rust-hub", "sub-2")).thenReturn(true);

        // when
        var actual = sut.joinHub("rust-hub", "sub-2", "Bob");

        // then — org binding, community enrollment, and the count move together
        assertThat(actual).isEqualTo(hub());
        InOrder inOrder = Mockito.inOrder(accessSeeder, communityProvisioning, hubRegistry);
        inOrder.verify(accessSeeder).bindMemberIfAbsent("rust-hub", "sub-2", "Bob");
        inOrder.verify(communityProvisioning).enrollJoiner("rust-hub", "sub-2");
        inOrder.verify(hubRegistry).incrementMemberCount("rust-hub");
    }

    @Test
    void joinHub_legacyJoinerAlreadyEnrolled_bindsButNeverDoubleCounts() {
        // given — the org binding was absent (so the join proceeds) but a membership row already exists, e.g. a
        // half-cleaned-up account; enrollment is a no-op and reports it
        theHubIsOpen();
        when(accessSeeder.bindMemberIfAbsent("rust-hub", "sub-2", "Bob")).thenReturn(true);
        when(communityProvisioning.enrollJoiner("rust-hub", "sub-2")).thenReturn(false);

        // when
        var actual = sut.joinHub("rust-hub", "sub-2", "Bob");

        // then — the hub is returned but the count does not move without a new row
        assertThat(actual).isEqualTo(hub());
        Mockito.verify(hubRegistry, Mockito.never()).incrementMemberCount("rust-hub");
    }

    @Test
    void purgeHub_runsEveryPurgerThenDeletesTheRegistryRow() {
        // given — two purgers stand in for the module list Spring injects @Order-sorted
        var first = Mockito.mock(OrganizationDataPurger.class);
        var second = Mockito.mock(OrganizationDataPurger.class);
        var provisioner = new HubProvisioner(hubRegistry, hubCards, accessSeeder, communityKindDefaults,
                artifactTypeDefaults, sectionTypeDefaults, communityProvisioning, inviteStore, List.of(first, second),
                usageCounters, organizations, departures);

        when(organizations.lockMembershipIfPresent("rust-practitioners")).thenReturn(
                Optional.of(Organization.builder().id("rust-practitioners").kind(OrganizationKind.HUB).build()));

        // when
        provisioner.purgeHub("rust-practitioners");

        // then — all purgers in list order, then the registry row last
        InOrder inOrder = Mockito.inOrder(communityProvisioning, organizations, first, second, hubRegistry);
        inOrder.verify(communityProvisioning).hold("rust-practitioners");
        inOrder.verify(organizations).lockMembershipIfPresent("rust-practitioners");
        inOrder.verify(first).purge("rust-practitioners");
        inOrder.verify(second).purge("rust-practitioners");
        inOrder.verify(hubRegistry).delete("rust-practitioners");
    }

    /** An instance that knows no departures let them join, so the binding is there and so is the departure. */
    @Test
    void joinHub_endsADepartureThatOutlivedAnEarlierReturn() {

        // given
        theHubIsOpen();
        when(departures.returned("rust-hub", "sub-2")).thenReturn(true);
        when(accessSeeder.bindMemberIfAbsent("rust-hub", "sub-2", "Bob")).thenReturn(false);

        // when
        var actual = sut.joinHub("rust-hub", "sub-2", "Bob");

        // then
        assertThat(actual).isEqualTo(hub());
        Mockito.verify(hubRegistry, Mockito.never()).incrementMemberCount("rust-hub");
    }

    @Test
    void joinHub_rejectsRepeatJoinWithoutCounting() {
        // given
        theHubIsOpen();
        when(accessSeeder.bindMemberIfAbsent("rust-hub", "sub-2", "Bob")).thenReturn(false);

        // then
        assertThatThrownBy(() -> sut.joinHub("rust-hub", "sub-2", "Bob")).isInstanceOf(ConflictException.class)
                .hasMessageContaining("Already a member").extracting("code").isEqualTo("ALREADY_MEMBER");
        Mockito.verify(hubRegistry, Mockito.never()).incrementMemberCount("rust-hub");
        Mockito.verify(communityProvisioning, Mockito.never()).enrollJoiner("rust-hub", "sub-2");
    }

    @Test
    void acceptInvite_joinsThenConsumesAUse() {
        // given
        theHubIsOpen();
        when(inviteStore.consumeUse(11L)).thenReturn(true);
        when(accessSeeder.bindMemberIfAbsent("rust-hub", "sub-1", "Ada")).thenReturn(true);
        when(communityProvisioning.enrollJoiner("rust-hub", "sub-1")).thenReturn(true);

        // when
        var actual = sut.acceptInvite(11L, "rust-hub", "sub-1", "Ada");

        // then
        assertThat(actual.id()).isEqualTo("rust-hub");
        verify(hubRegistry).incrementMemberCount("rust-hub");
        InOrder inOrder = Mockito.inOrder(inviteStore, accessSeeder);
        inOrder.verify(accessSeeder).bindMemberIfAbsent("rust-hub", "sub-1", "Ada");
        inOrder.verify(inviteStore).consumeUse(11L);
    }

    @Test
    void acceptInvite_whenTheInviteDiedInTheMeantime_isNotFound() {
        // given: a racing accept took the last use between lookup and transaction
        theHubIsOpen();
        when(accessSeeder.bindMemberIfAbsent("rust-hub", "sub-1", "Ada")).thenReturn(true);
        when(inviteStore.consumeUse(11L)).thenReturn(false);

        // when / then
        assertThatThrownBy(() -> sut.acceptInvite(11L, "rust-hub", "sub-1", "Ada"))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void acceptInvite_alreadyMember_conflicts() {
        // given
        theHubIsOpen();
        when(accessSeeder.bindMemberIfAbsent("rust-hub", "sub-1", "Ada")).thenReturn(false);

        // when / then
        assertThatThrownBy(() -> sut.acceptInvite(11L, "rust-hub", "sub-1", "Ada"))
                .isInstanceOf(ConflictException.class);
        Mockito.verify(inviteStore, Mockito.never()).consumeUse(11L);
        Mockito.verify(hubRegistry, Mockito.never()).incrementMemberCount("rust-hub");
    }

    @Test
    void aRemovedPersonJoinsNothing() {

        // given
        when(organizations.lockMembershipIfPresent("rust-hub"))
                .thenReturn(Optional.of(Organization.builder().id("rust-hub").kind(OrganizationKind.HUB).build()));
        doThrow(new ForbiddenException("removed_from_organization", "Removed")).when(departures)
                .requireNotRemoved("rust-hub", "sub-1");

        // when / then
        assertThatThrownBy(() -> sut.acceptInvite(11L, "rust-hub", "sub-1", "Ada"))
                .isInstanceOf(ForbiddenException.class);
        verifyNoInteractions(inviteStore, accessSeeder, communityProvisioning);
    }

    @Test
    void aHubThatBecameACompanyMeanwhileIsNotJoined() {

        // given
        when(organizations.lockMembershipIfPresent("rust-hub")).thenReturn(
                Optional.of(Organization.builder().id("rust-hub").kind(OrganizationKind.ENTERPRISE).build()));

        // when / then
        assertThatThrownBy(() -> sut.joinHub("rust-hub", "sub-1", "Ada")).isInstanceOf(NotFoundException.class);
        verifyNoInteractions(accessSeeder, communityProvisioning);
    }

    @Test
    void aHubThatBecamePrivateMeanwhileIsNotJoinedFromTheDirectory() {

        // given
        theHubIsOpen();
        when(hubCards.publicCard("rust-hub")).thenReturn(Optional.empty());

        // when / then
        assertThatThrownBy(() -> sut.joinHub("rust-hub", "sub-1", "Ada")).isInstanceOf(NotFoundException.class);
        verifyNoInteractions(accessSeeder, communityProvisioning);
    }

    @Test
    void joiningAgainEndsAnEarlierDeparture() {

        // given
        theHubIsOpen();
        when(accessSeeder.bindMemberIfAbsent("rust-hub", "sub-1", "Ada")).thenReturn(true);

        // when
        sut.joinHub("rust-hub", "sub-1", "Ada");

        // then
        var order = Mockito.inOrder(organizations, departures, accessSeeder);
        order.verify(organizations).lockMembershipIfPresent("rust-hub");
        order.verify(departures).requireNotRemoved("rust-hub", "sub-1");
        order.verify(departures).returned("rust-hub", "sub-1");
        order.verify(accessSeeder).bindMemberIfAbsent("rust-hub", "sub-1", "Ada");
    }
}
