package dev.axonia.hub.application;

import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.client.RestClientException;

import dev.axonia.access.api.AuthorizationGate;
import dev.axonia.access.api.Permission;
import dev.axonia.broker.api.IdentityOrganizations;
import dev.axonia.hub.application.port.out.CommunityInviteStore;
import dev.axonia.hub.application.port.out.HubCards;
import dev.axonia.hub.domain.CommunityInvite;
import dev.axonia.hub.domain.HubCard;
import dev.axonia.hub.domain.HubVisibility;
import dev.axonia.identity.api.ClaimsReader;
import dev.axonia.identity.api.IdentityClaims;
import dev.axonia.organization.api.Organization;
import dev.axonia.organization.api.OrganizationKind;
import dev.axonia.organization.api.Organizations;
import dev.axonia.shared.api.error.ConflictException;
import dev.axonia.shared.api.error.ForbiddenException;
import dev.axonia.shared.api.error.NotFoundException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HubServiceTest {

    @Mock
    private IdentityOrganizations identityOrganizations;
    @Mock
    private HubRegistry hubRegistry;
    @Mock
    private HubCards hubCards;
    @Mock
    private HubProvisioner provisioner;
    @Mock
    private ClaimsReader claimsReader;
    @Mock
    private AuthorizationGate gate;
    @Mock
    private Organizations organizations;
    @Mock
    private CommunityInviteStore inviteStore;
    @Mock
    private dev.axonia.organization.api.OrganizationIdGenerator idGenerator;

    @InjectMocks
    private HubService sut;

    private void stubCurrentOrganization(String id, OrganizationKind kind) {
        when(organizations.current()).thenReturn(Organization.builder().id(id).kind(kind).build());
    }

    private static IdentityClaims ada() {
        return IdentityClaims.builder().userId("sub-1").organizationId(null).displayName("Ada").build();
    }

    private static HubCard publicHub() {
        return HubCard.builder().id("rust-practitioners").name("Rust Practitioners").visibility(HubVisibility.PUBLIC)
                .publicAddress("rust-practitioners").memberCount(1L).build();
    }

    private static CommunityInvite liveInvite() {
        return CommunityInvite.builder().id(11L).organizationId("rust-practitioners").code("aB3xK9pQ2fZ")
                .createdBy("sub-9").useCount(0).build();
    }

    private static HubCard privateHub() {
        return HubCard.builder().id("rust-practitioners").name("Rust Practitioners").visibility(HubVisibility.PRIVATE)
                .memberCount(1L).build();
    }

    @Test
    void create_public_mintsUlidDerivesAddressThenProvisions() {
        // given
        when(claimsReader.read()).thenReturn(ada());
        when(idGenerator.newId()).thenReturn("01hzid");
        when(hubRegistry.publicAddressTaken("rust-practitioners")).thenReturn(false);
        when(identityOrganizations.createFreshHubOrganization("01hzid", "Rust Practitioners")).thenReturn("kc-1");
        when(provisioner.provisionHub(rustProvision())).thenReturn(publicHub());

        // when
        var actual = sut.create(new CreateHubRequest("Rust Practitioners", null, HubVisibility.PUBLIC));

        // then - Keycloak org keyed by the opaque id, not the address
        assertThat(actual.address()).isEqualTo("rust-practitioners");
        InOrder inOrder = Mockito.inOrder(identityOrganizations, provisioner);
        inOrder.verify(identityOrganizations).createFreshHubOrganization("01hzid", "Rust Practitioners");
        inOrder.verify(identityOrganizations).addMember("kc-1", "sub-1");
        inOrder.verify(provisioner).provisionHub(rustProvision());
    }

    @Test
    void create_private_mintsUlidWithNoAddressAndNoAvailabilityCheck() {
        // given
        when(claimsReader.read()).thenReturn(ada());
        when(idGenerator.newId()).thenReturn("01hzid");
        when(identityOrganizations.createFreshHubOrganization("01hzid", "Rust Practitioners")).thenReturn("kc-1");
        when(provisioner.provisionHub(privateProvision())).thenReturn(privateHub());

        // when
        sut.create(new CreateHubRequest("Rust Practitioners", null, HubVisibility.PRIVATE));

        // then - private hubs never consult the public-address namespace
        verify(hubRegistry, Mockito.never()).publicAddressTaken(Mockito.anyString());
        verify(provisioner).provisionHub(privateProvision());
    }

    @Test
    void create_public_rejectsTakenAddressBeforeTouchingKeycloak() {
        // given
        when(claimsReader.read()).thenReturn(ada());
        when(idGenerator.newId()).thenReturn("01hzid");
        when(hubRegistry.publicAddressTaken("rust-practitioners")).thenReturn(true);
        when(hubRegistry.nextFreePublicAddress("rust-practitioners")).thenReturn("rust-practitioners-2");

        // then
        assertThatThrownBy(() -> sut.create(new CreateHubRequest("Rust Practitioners", null, HubVisibility.PUBLIC)))
                .isInstanceOf(ConflictException.class).hasMessageContaining("rust-practitioners-2")
                .satisfies(ex -> assertThat(ex.getMessage()).doesNotContain("%s")).extracting("code")
                .isEqualTo("HUB_ADDRESS_TAKEN");
        Mockito.verifyNoInteractions(identityOrganizations);
    }

    private static ProvisionHubRequest rustProvision() {
        return ProvisionHubRequest.builder().organizationId("01hzid").name("Rust Practitioners")
                .visibility(HubVisibility.PUBLIC).publicAddress("rust-practitioners").creatorSubject("sub-1")
                .creatorLabel("Ada").build();
    }

    private static ProvisionHubRequest privateProvision() {
        return ProvisionHubRequest.builder().organizationId("01hzid").name("Rust Practitioners")
                .visibility(HubVisibility.PRIVATE).publicAddress(null).creatorSubject("sub-1").creatorLabel("Ada")
                .build();
    }

    @Test
    void join_joinsLocallyThenTellsKeycloak() {
        // given
        when(claimsReader.read()).thenReturn(ada());
        when(hubCards.publicCard("rust-practitioners")).thenReturn(Optional.of(publicHub()));
        when(identityOrganizations.ensureHubOrganization("rust-practitioners", "Rust Practitioners"))
                .thenReturn("kc-1");
        when(provisioner.joinHub("rust-practitioners", "sub-1", "Ada")).thenReturn(publicHub());

        // when
        var actual = sut.join("rust-practitioners");

        // then
        assertThat(actual.id()).isEqualTo("rust-practitioners");
        var order = Mockito.inOrder(provisioner, identityOrganizations);
        order.verify(provisioner).joinHub("rust-practitioners", "sub-1", "Ada");
        order.verify(identityOrganizations).addMember("kc-1", "sub-1");
    }

    @Test
    void aRefusedJoinTellsKeycloakNothing() {

        // given
        when(claimsReader.read()).thenReturn(ada());
        when(hubCards.publicCard("rust-practitioners")).thenReturn(Optional.of(publicHub()));
        when(provisioner.joinHub("rust-practitioners", "sub-1", "Ada"))
                .thenThrow(new ForbiddenException("removed_from_organization", "Removed"));

        // when / then
        assertThatThrownBy(() -> sut.join("rust-practitioners")).isInstanceOf(ForbiddenException.class);
        verifyNoInteractions(identityOrganizations);
    }

    @Test
    void aFailedIdentityStepHealsOnRetry() {

        // given
        when(claimsReader.read()).thenReturn(ada());
        when(hubCards.publicCard("rust-practitioners")).thenReturn(Optional.of(publicHub()));
        when(provisioner.joinHub("rust-practitioners", "sub-1", "Ada")).thenReturn(publicHub())
                .thenThrow(new ConflictException("ALREADY_MEMBER", "Already a member of this hub"));
        when(identityOrganizations.ensureHubOrganization("rust-practitioners", "Rust Practitioners"))
                .thenThrow(new RestClientException("kc down")).thenReturn("kc-1");

        // when / then
        assertThatThrownBy(() -> sut.join("rust-practitioners")).isInstanceOf(RestClientException.class);
        assertThatThrownBy(() -> sut.join("rust-practitioners")).isInstanceOf(ConflictException.class);
        verify(identityOrganizations).addMember("kc-1", "sub-1");
    }

    @Test
    void delete_checksPermissionPurgesThenRemovesIdentityOrganization() {
        // given
        stubCurrentOrganization("rust-practitioners", OrganizationKind.HUB);

        // when
        sut.delete("rust-practitioners");

        // then — permission gate first, DB purge before the identity-provider delete
        InOrder inOrder = Mockito.inOrder(gate, provisioner, identityOrganizations);
        inOrder.verify(gate).requirePermission(Permission.ORGANIZATION_DELETE);
        inOrder.verify(provisioner).purgeHub("rust-practitioners");
        inOrder.verify(identityOrganizations).deleteHubOrganization("rust-practitioners");
    }

    @Test
    void delete_refusesASlugThatIsNotTheActiveOrganization() {
        // given
        stubCurrentOrganization("rust-practitioners", OrganizationKind.HUB);

        // when / then — a hub you are not standing in is indistinguishable from absent
        assertThatThrownBy(() -> sut.delete("other-hub")).isInstanceOf(NotFoundException.class);
        verifyNoInteractions(gate, provisioner);
    }

    @Test
    void delete_propagatesNotFoundWhenTheRegistryHasNoRowForTheCurrentToken() {
        // given — a repeat delete (or any stale-token request): current() is a pure read now and 404s on a
        // registry miss instead of resurrecting the organization
        when(organizations.current()).thenThrow(new NotFoundException("Organization not found: rust-practitioners"));

        // when / then
        assertThatThrownBy(() -> sut.delete("rust-practitioners")).isInstanceOf(NotFoundException.class);
        verifyNoInteractions(gate, provisioner);
    }

    @Test
    void delete_refusesAnEnterpriseOrganization() {
        // given
        stubCurrentOrganization("acme", OrganizationKind.ENTERPRISE);

        // when / then
        assertThatThrownBy(() -> sut.delete("acme")).isInstanceOf(NotFoundException.class);
        verifyNoInteractions(gate, provisioner);
    }

    @Test
    void delete_succeedsEvenWhenTheIdentityProviderDeleteFails() {
        // given — the local purge is committed; a Keycloak hiccup must not fail the act
        stubCurrentOrganization("rust-practitioners", OrganizationKind.HUB);
        doThrow(new RestClientException("kc down")).when(identityOrganizations)
                .deleteHubOrganization("rust-practitioners");

        // when / then — no exception
        assertThatCode(() -> sut.delete("rust-practitioners")).doesNotThrowAnyException();
        verify(provisioner).purgeHub("rust-practitioners");
    }

    @Test
    void join_reportsPrivateOrUnknownHubsAsNotFound() {
        // given - publicCard() is empty for unknown, private, AND enterprise ids: deliberately indistinguishable,
        // so a private hub's existence never leaks (deviation #3 from the spec's 403)
        when(claimsReader.read()).thenReturn(ada());
        when(hubCards.publicCard("secret-hub")).thenReturn(Optional.empty());

        // then
        assertThatThrownBy(() -> sut.join("secret-hub")).isInstanceOf(NotFoundException.class);
        Mockito.verifyNoInteractions(identityOrganizations);
    }

    @Test
    void acceptInvite_joinsAPrivateHubThenTellsKeycloak() {
        // given
        when(claimsReader.read()).thenReturn(ada());
        when(inviteStore.findByCode("aB3xK9pQ2fZ")).thenReturn(Optional.of(liveInvite()));
        when(hubCards.card("rust-practitioners")).thenReturn(Optional.of(privateHub()));
        when(identityOrganizations.ensureHubOrganization("rust-practitioners", "Rust Practitioners"))
                .thenReturn("kc-1");
        when(provisioner.acceptInvite(11L, "rust-practitioners", "sub-1", "Ada")).thenReturn(privateHub());

        // when
        var actual = sut.acceptInvite("aB3xK9pQ2fZ");

        // then
        assertThat(actual.id()).isEqualTo("rust-practitioners");
        var inOrder = Mockito.inOrder(identityOrganizations, provisioner);
        inOrder.verify(provisioner).acceptInvite(11L, "rust-practitioners", "sub-1", "Ada");
        inOrder.verify(identityOrganizations).addMember("kc-1", "sub-1");
    }

    @Test
    void acceptInvite_deadCode_isNotFound() {
        // given
        when(inviteStore.findByCode("deadCode123")).thenReturn(
                Optional.of(liveInvite().toBuilder().revokedAt(Instant.parse("2026-07-01T00:00:00Z")).build()));

        // when / then
        assertThatThrownBy(() -> sut.acceptInvite("deadCode123")).isInstanceOf(NotFoundException.class);
        verifyNoInteractions(identityOrganizations);
    }

    @Test
    void acceptInvite_unknownCode_isNotFound() {
        // given
        when(inviteStore.findByCode("nope")).thenReturn(Optional.empty());

        // when / then
        assertThatThrownBy(() -> sut.acceptInvite("nope")).isInstanceOf(NotFoundException.class);
    }

    @Test
    void acceptInvite_reclaimedAddressThatIsNoHub_isNotFound() {
        // given - the invite predates a delete-and-reclaim; the current hub card must decide, and neither an absent
        // Organization nor an enterprise one that reclaimed the id has one
        when(claimsReader.read()).thenReturn(ada());
        when(inviteStore.findByCode("aB3xK9pQ2fZ")).thenReturn(Optional.of(liveInvite()));
        when(hubCards.card("rust-practitioners")).thenReturn(Optional.empty());

        // when / then
        assertThatThrownBy(() -> sut.acceptInvite("aB3xK9pQ2fZ")).isInstanceOf(NotFoundException.class);
        verifyNoInteractions(identityOrganizations);
    }
}
