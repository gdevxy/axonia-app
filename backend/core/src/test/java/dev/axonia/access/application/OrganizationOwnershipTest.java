package dev.axonia.access.application;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;

import dev.axonia.access.api.FormerOwner;
import dev.axonia.access.application.port.out.RoleBindingStore;
import dev.axonia.access.application.port.out.RoleStore;
import dev.axonia.access.domain.RoleDefinition;
import dev.axonia.access.domain.SubjectBinding;
import dev.axonia.identity.api.UserDirectory;
import dev.axonia.identity.api.UserDirectory.DirectoryUser;
import dev.axonia.identity.api.UserDirectory.MemberStatus;
import dev.axonia.organization.api.OrganizationRegistry;
import dev.axonia.shared.api.error.ConflictException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** An Owner stepping down before their account is erased, and stepping up again when it is not. */
@MockitoSettings
class OrganizationOwnershipTest {

    @Mock
    private RoleStore roleStore;

    @Mock
    private RoleBindingStore bindingStore;

    @Mock
    private OrganizationRegistry organizations;

    @Mock
    private UserDirectory directory;

    private OrganizationOwnership sut;

    @BeforeEach
    void setUp() {

        sut = new OrganizationOwnership(roleStore, bindingStore, List.of(), organizations, directory);
        lenient().when(organizations.organizationExists("acme")).thenReturn(true);
        lenient().when(directory.byIds(eq("acme"), any())).thenAnswer(invocation -> invocation
                .<Collection<String>>getArgument(1).stream().map(id -> profile(id, MemberStatus.PRESENT)).toList());
        lenient().when(roleStore.findByName("acme", "Owner"))
                .thenReturn(Optional.of(RoleDefinition.builder().id(7L).name("Owner").build()));
    }

    @Test
    void anOwnerBesideAnotherStandsDownUnderTheLock() {

        // given
        var alice = owner("alice");
        when(bindingStore.boundTo(7L)).thenReturn(List.of(owner("bob"), alice));

        // when
        var actual = sut.standDown("acme", "alice");

        // then
        assertThat(actual).contains(new FormerOwner("acme", "alice", "alice label"));
        var order = inOrder(organizations, bindingStore);
        order.verify(organizations).lockMembership("acme");
        order.verify(bindingStore).delete(alice);
    }

    @Test
    void theOnlyOwnerCannotStandDown() {

        // given
        when(bindingStore.boundTo(7L)).thenReturn(List.of(owner("alice")));

        // when / then
        assertThatThrownBy(() -> sut.standDown("acme", "alice")).isInstanceOf(ConflictException.class)
                .extracting("code").isEqualTo("last_owner");
        verify(bindingStore, never()).delete(any());
    }

    /** A group is whoever the directory asserts at sign-in, so it cannot keep an Organization owned. */
    @Test
    void theOnlyPersonBesideAnOwnerGroupCannotStandDown() {

        // given
        when(bindingStore.boundTo(7L)).thenReturn(List.of(owner("alice"), ownerGroup()));

        // when / then
        assertThat(sut.isLastOwner("acme", "alice")).isTrue();
        assertThatThrownBy(() -> sut.standDown("acme", "alice")).isInstanceOf(ConflictException.class)
                .extracting("code").isEqualTo("last_owner");
        verify(bindingStore, never()).delete(any());
    }

    @Test
    void theOnlyOwnerStandsDownWhereOwnershipIsAnchoredOutsideTheProduct() {

        // given
        var alice = owner("alice");
        when(bindingStore.boundTo(7L)).thenReturn(List.of(alice));
        var anchored = new OrganizationOwnership(roleStore, bindingStore, List.of(organizationId -> Optional.of(true)),
                organizations, directory);

        // when
        var actual = anchored.standDown("acme", "alice");

        // then
        assertThat(actual).isPresent();
        verify(bindingStore).delete(alice);
    }

    @Test
    void whoeverOwnsNothingHasNothingToGiveUp() {

        // given
        when(bindingStore.boundTo(7L)).thenReturn(List.of(owner("bob")));

        // when / then
        assertThat(sut.standDown("acme", "alice")).isEmpty();
        verify(bindingStore, never()).delete(any());
    }

    @Test
    void anOrganizationTheRegistryDoesNotHoldIsPassedOver() {

        // when / then
        assertThat(sut.standDown("gone", "alice")).isEmpty();
        verifyNoInteractions(bindingStore);
    }

    @Test
    void reinstatingBindsTheOwnerAgain() {

        // when
        sut.reinstate(new FormerOwner("acme", "alice", "alice label"));

        // then
        verify(bindingStore).save(SubjectBinding.builder().organizationId("acme").subjectType("USER").subjectId("alice")
                .subjectLabel("alice label").roleId(7L).build());
    }

    @Test
    void reinstatingAnOwnerWhoIsOneAlreadyAddsNothing() {

        // given
        when(bindingStore.exists("acme", "USER", "alice", 7L)).thenReturn(true);

        // when
        sut.reinstate(new FormerOwner("acme", "alice", "alice label"));

        // then
        verify(bindingStore, never()).save(any());
    }

    private static SubjectBinding ownerGroup() {

        return SubjectBinding.builder().id(99L).organizationId("acme").subjectType("GROUP").subjectId("admins")
                .roleId(7L).build();
    }

    private static SubjectBinding owner(String subject) {

        return SubjectBinding.builder().id((long) subject.hashCode()).organizationId("acme").subjectType("USER")
                .subjectId(subject).subjectLabel(subject + " label").roleId(7L).build();
    }

    @Test
    void anOwnerWhoIsSwitchedOffIsNoOtherOwner() {

        // given
        when(bindingStore.boundTo(7L)).thenReturn(List.of(owner("alice"), owner("bob"), owner("carol")));
        when(directory.byIds("acme", List.of("bob", "carol"))).thenReturn(
                List.of(profile("bob", MemberStatus.DEACTIVATED), profile("carol", MemberStatus.DEACTIVATED)));

        // when / then
        assertThat(sut.isLastOwner("acme", "alice")).isTrue();
        assertThatThrownBy(() -> sut.requireAnotherOwner("acme", "alice")).isInstanceOf(ConflictException.class)
                .extracting("code").isEqualTo("last_owner");
    }

    @Test
    void oneOwnerWhoIsPresentIsEnough() {

        // given
        when(bindingStore.boundTo(7L)).thenReturn(List.of(owner("alice"), owner("bob"), owner("carol")));
        when(directory.byIds("acme", List.of("bob", "carol")))
                .thenReturn(List.of(profile("bob", MemberStatus.DEACTIVATED), profile("carol", MemberStatus.PRESENT)));

        // when / then
        assertThat(sut.isLastOwner("acme", "alice")).isFalse();
    }

    @Test
    void anOwnerWhoHasNotVisitedYetIsAnotherOwner() {

        // given
        when(bindingStore.boundTo(7L)).thenReturn(List.of(owner("alice"), owner("bob")));
        when(directory.byIds("acme", List.of("bob"))).thenReturn(List.of(profile("bob", MemberStatus.ERASED)));

        // when / then
        assertThat(sut.isLastOwner("acme", "alice")).isFalse();
    }

    @Test
    void somebodyWhoIsNoOwnerIsNeverTheLastOne() {

        // given
        when(bindingStore.boundTo(7L)).thenReturn(List.of(owner("bob")));

        // when / then
        assertThat(sut.isLastOwner("acme", "alice")).isFalse();
    }

    private static DirectoryUser profile(String subject, MemberStatus status) {

        return new DirectoryUser(subject, subject, null, null, null, status);
    }

    @Test
    void theOwnersAreThePeopleBoundDirectly() {

        // given
        when(bindingStore.boundTo(7L)).thenReturn(List.of(owner("bob"), owner("alice"), ownerGroup()));

        // when / then
        assertThat(sut.ownersOf("acme")).containsExactlyInAnyOrder("alice", "bob");
    }
}
