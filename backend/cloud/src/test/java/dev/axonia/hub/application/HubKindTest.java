package dev.axonia.hub.application;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;

import dev.axonia.organization.api.Organization;
import dev.axonia.organization.api.OrganizationKind;
import dev.axonia.organization.api.Organizations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@MockitoSettings
class HubKindTest {

    @Mock
    private Organizations organizations;

    @InjectMocks
    private HubKind sut;

    @Test
    void aHubOrganizationIsAHub() {

        when(organizations.byId("rust-hub"))
                .thenReturn(Optional.of(Organization.builder().id("rust-hub").kind(OrganizationKind.HUB).build()));

        assertThat(sut.isHub("rust-hub")).isTrue();
    }

    @Test
    void anEnterpriseOrganizationIsNot() {

        when(organizations.byId("acme"))
                .thenReturn(Optional.of(Organization.builder().id("acme").kind(OrganizationKind.ENTERPRISE).build()));

        assertThat(sut.isHub("acme")).isFalse();
    }

    @Test
    void anOrganizationTheRegistryDoesNotHoldIsNot() {

        when(organizations.byId("ghost")).thenReturn(Optional.empty());

        assertThat(sut.isHub("ghost")).isFalse();
    }
}
