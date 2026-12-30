package dev.axonia.hub.adapter.in.event;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;

import dev.axonia.community.api.CommunityLookChanged;
import dev.axonia.hub.application.HubRegistry;
import dev.axonia.organization.api.Organization;
import dev.axonia.organization.api.OrganizationKind;
import dev.axonia.organization.api.OrganizationRegistry;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@MockitoSettings
class HubLookSyncListenerTest {

    @Mock
    private OrganizationRegistry organizationService;

    @Mock
    private HubRegistry hubRegistry;

    @InjectMocks
    private HubLookSyncListener sut;

    private static Organization hub() {
        return Organization.builder().id("rust-hub").name("Rust Hub").kind(OrganizationKind.HUB).build();
    }

    private static Organization enterprise() {
        return Organization.builder().id("acme").name("Acme").kind(OrganizationKind.ENTERPRISE).build();
    }

    @Test
    void hubLookChange_syncsTheHubCard() {

        // given
        when(organizationService.organization("rust-hub")).thenReturn(Optional.of(hub()));

        // when
        sut.on(new CommunityLookChanged("rust-hub", "communities/1/badge/x.png", "#1AA6A0"));

        // then
        verify(hubRegistry).updateLook("rust-hub", "communities/1/badge/x.png", "#1AA6A0");
    }

    @Test
    void enterpriseLookChange_leavesRegistryUntouched() {

        // given
        when(organizationService.organization("acme")).thenReturn(Optional.of(enterprise()));

        // when
        sut.on(new CommunityLookChanged("acme", "k", "#1AA6A0"));

        // then
        verify(hubRegistry, never()).updateLook(any(), any(), any());
    }

    @Test
    void unknownOrganization_isIgnored() {

        // given
        when(organizationService.organization("ghost")).thenReturn(Optional.empty());

        // when
        sut.on(new CommunityLookChanged("ghost", "k", "#1AA6A0"));

        // then
        verify(hubRegistry, never()).updateLook(any(), any(), any());
    }
}
