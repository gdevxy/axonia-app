package dev.axonia.hub.adapter.in.event;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;
import org.springframework.context.ApplicationEventPublisher;

import dev.axonia.broker.api.IdentityOrganizations;
import dev.axonia.community.api.CommunityDetailsChanged;
import dev.axonia.hub.application.CompanyNameAtIdentityProvider;
import dev.axonia.hub.application.CreateHubRequest;
import dev.axonia.hub.application.HubRegistry;
import dev.axonia.organization.api.Organization;
import dev.axonia.organization.api.OrganizationKind;
import dev.axonia.organization.api.OrganizationRegistry;
import dev.axonia.shared.api.error.ValidationException;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@MockitoSettings
class HubCardSyncListenerTest {

    @Mock
    private OrganizationRegistry organizationService;

    @Mock
    private HubRegistry hubRegistry;

    @Mock
    private IdentityOrganizations identityOrganizations;

    @Mock
    private CompanyNameAtIdentityProvider companyName;

    @Mock
    private ApplicationEventPublisher events;

    @InjectMocks
    private HubCardSyncListener sut;

    private static Organization hub() {
        return Organization.builder().id("rust-hub").name("Rust Hub").kind(OrganizationKind.HUB).build();
    }

    private static Organization enterprise() {
        return Organization.builder().id("acme").name("Acme").kind(OrganizationKind.ENTERPRISE).build();
    }

    @Test
    void hubCommunityChange_updatesTheIdentityNameAndThenTheRegistryCard() {

        // given
        when(organizationService.organization("rust-hub")).thenReturn(Optional.of(hub()));
        when(hubRegistry.updateCard("rust-hub", "Rustaceans", "systems talk")).thenReturn(true);

        // when
        sut.on(new CommunityDetailsChanged("rust-hub", 1L, "Rustaceans", "systems talk"));

        // then
        var order = inOrder(identityOrganizations, hubRegistry);
        order.verify(identityOrganizations).renameHubOrganization("rust-hub", "Rustaceans");
        order.verify(hubRegistry).updateCard("rust-hub", "Rustaceans", "systems talk");
        verifyNoInteractions(events);
    }

    @Test
    void aHubThatBecameACompanyMeanwhileHasItsOwnNamePassedOnAfterTheEdit() {

        // given
        when(organizationService.organization("rust-hub")).thenReturn(Optional.of(hub()),
                Optional.of(hub().toBuilder().name("Northwind").kind(OrganizationKind.ENTERPRISE).build()));

        // when
        sut.on(new CommunityDetailsChanged("rust-hub", 1L, "Rustaceans", "systems talk"));

        // then
        var overtaken = new CompanyNameOvertaken("rust-hub", "Northwind");
        verify(events).publishEvent(overtaken);
        verifyNoInteractions(companyName);
        sut.on(overtaken);
        verify(companyName).tell("rust-hub", "Northwind");
    }

    @Test
    void enterpriseCommunityChange_leavesRegistryAndIdentityUntouched() {

        // given
        when(organizationService.organization("acme")).thenReturn(Optional.of(enterprise()));

        // when
        sut.on(new CommunityDetailsChanged("acme", 1L, "Renamed Guild", "new description"));

        // then
        verify(hubRegistry, never()).updateCard(any(), any(), any());
        verifyNoInteractions(identityOrganizations);
    }

    @Test
    void unknownOrganization_isIgnored() {

        // given
        when(organizationService.organization("ghost")).thenReturn(Optional.empty());

        // when
        sut.on(new CommunityDetailsChanged("ghost", 1L, "Ghost", null));

        // then
        verify(hubRegistry, never()).updateCard(any(), any(), any());
        verifyNoInteractions(identityOrganizations);
    }

    @Test
    void hubName_longerThanCardLimit_isRefusedBeforeAnyWrite() {

        // given
        when(organizationService.organization("rust-hub")).thenReturn(Optional.of(hub()));
        var tooLong = "x".repeat(CreateHubRequest.NAME_MAX_LENGTH + 1);

        // when / then — the veto rolls back the whole community edit
        assertThatThrownBy(() -> sut.on(new CommunityDetailsChanged("rust-hub", 1L, tooLong, "t")))
                .isInstanceOf(ValidationException.class).extracting("code").isEqualTo("HUB_NAME_TOO_LONG");
        verify(hubRegistry, never()).updateCard(any(), any(), any());
        verifyNoInteractions(identityOrganizations);
    }

    @Test
    void description_longerThanTagline_isTruncatedOnTheCard() {

        // given
        when(organizationService.organization("rust-hub")).thenReturn(Optional.of(hub()));
        var description = "d".repeat(CreateHubRequest.TAGLINE_MAX_LENGTH + 40);

        // when
        sut.on(new CommunityDetailsChanged("rust-hub", 1L, "Rustaceans", description));

        // then — the community keeps the full description; the card holds a 160-char preview of it
        verify(hubRegistry).updateCard("rust-hub", "Rustaceans", "d".repeat(CreateHubRequest.TAGLINE_MAX_LENGTH));
    }

    @Test
    void nullDescription_clearsTheTagline() {

        // given
        when(organizationService.organization("rust-hub")).thenReturn(Optional.of(hub()));

        // when
        sut.on(new CommunityDetailsChanged("rust-hub", 1L, "Rustaceans", null));

        // then
        verify(hubRegistry).updateCard("rust-hub", "Rustaceans", null);
    }
}
