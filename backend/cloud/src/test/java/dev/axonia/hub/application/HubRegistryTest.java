package dev.axonia.hub.application;

import java.time.Clock;
import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoSettings;

import dev.axonia.hub.application.port.out.HubCards;
import dev.axonia.hub.domain.HubCard;
import dev.axonia.hub.domain.HubVisibility;
import dev.axonia.organization.api.OrganizationKind;
import dev.axonia.organization.api.OrganizationRegistration;
import dev.axonia.organization.api.OrganizationRegistry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@MockitoSettings
class HubRegistryTest {

    private static final Instant NOW = Instant.parse("2026-07-28T00:00:00Z");

    @Mock
    private OrganizationRegistry organizationService;

    @Mock
    private HubCards hubCards;

    @Mock
    private Clock clock;

    @InjectMocks
    private HubRegistry sut;

    @Test
    void registerRegistersAHubOrganizationThenItsCardCountingTheCreator() {

        // when
        var actual = sut.register(HubRegistration.builder().id("rust-hub").name("Rust Hub")
                .visibility(HubVisibility.PUBLIC).tagline("All things Rust").publicAddress("rust").build());

        // then
        var card = HubCard.builder().id("rust-hub").name("Rust Hub").visibility(HubVisibility.PUBLIC)
                .tagline("All things Rust").publicAddress("rust").memberCount(1L).build();
        InOrder inOrder = Mockito.inOrder(organizationService, hubCards);
        inOrder.verify(organizationService).register(
                OrganizationRegistration.builder().id("rust-hub").name("Rust Hub").kind(OrganizationKind.HUB).build());
        inOrder.verify(hubCards).add(card);
        assertThat(actual).isEqualTo(card);
    }

    @Test
    void publicAddressTakenAsksTheCards() {

        when(hubCards.publicAddressTaken("rust")).thenReturn(true);

        assertThat(sut.publicAddressTaken("rust")).isTrue();
    }

    @Test
    void nextFreePublicAddressIsTheBaseWhenFree() {

        when(hubCards.publicAddressTaken("rust")).thenReturn(false);

        assertThat(sut.nextFreePublicAddress("rust")).isEqualTo("rust");
    }

    @Test
    void nextFreePublicAddressSkipsTakenSuffixes() {

        when(hubCards.publicAddressTaken("rust")).thenReturn(true);
        when(hubCards.publicAddressTaken("rust-2")).thenReturn(true);
        when(hubCards.publicAddressTaken("rust-3")).thenReturn(false);

        assertThat(sut.nextFreePublicAddress("rust")).isEqualTo("rust-3");
    }

    @Test
    void updateCardRenamesTheOrganizationAndReplacesTheTagline() {

        // given
        when(organizationService.renameWhile(OrganizationKind.HUB, "rust-hub", "Rustaceans")).thenReturn(true);

        // when / then
        assertThat(sut.updateCard("rust-hub", "Rustaceans", "systems talk")).isTrue();
        InOrder inOrder = Mockito.inOrder(organizationService, hubCards);
        inOrder.verify(organizationService).renameWhile(OrganizationKind.HUB, "rust-hub", "Rustaceans");
        inOrder.verify(hubCards).updateTagline("rust-hub", "systems talk");
    }

    @Test
    void updateLookReplacesTheBadgeAndAccent() {

        // given
        when(clock.instant()).thenReturn(NOW);

        // when
        sut.updateLook("rust-hub", "communities/1/badge/x.png", "#1AA6A0");

        // then
        verify(hubCards).updateLook("rust-hub", "communities/1/badge/x.png", "#1AA6A0", NOW);
    }

    @Test
    void membersAreCountedOnTheCard() {

        when(clock.instant()).thenReturn(NOW);

        sut.incrementMemberCount("rust-hub");
        sut.decrementMemberCount("rust-hub");

        verify(hubCards).incrementMemberCount("rust-hub", NOW);
        verify(hubCards).decrementMemberCount("rust-hub", NOW);
    }

    @Test
    void deleteRemovesTheHubsOrganization() {

        sut.delete("rust-hub");

        verify(organizationService).delete("rust-hub", OrganizationKind.HUB);
    }

    @Test
    void aCompanyKeepsItsNameWhenItsCommunityIsRenamed() {

        // when / then
        assertThat(sut.updateCard("rust-hub", "Rustaceans", "systems talk")).isFalse();
        verifyNoInteractions(hubCards);
    }

    @Test
    void becomingACompanyTakesTheCardAndChangesTheKind() {

        // when
        sut.becomeCompany("rust-hub", "Northwind");

        // then
        verify(hubCards).remove("rust-hub");
        verify(organizationService).convert("rust-hub", OrganizationKind.HUB, OrganizationKind.ENTERPRISE, "Northwind");
    }
}
