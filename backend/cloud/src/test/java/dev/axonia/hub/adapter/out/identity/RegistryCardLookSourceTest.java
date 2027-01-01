package dev.axonia.hub.adapter.out.identity;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;
import org.springframework.security.core.context.SecurityContextHolder;

import dev.axonia.hub.application.port.out.HubCards;
import dev.axonia.hub.domain.HubCard;
import dev.axonia.hub.domain.HubVisibility;
import dev.axonia.identity.api.spi.OrganizationCardLookSource.CardLook;
import dev.axonia.identity.api.spi.OrganizationCardLookSource.RegisteredOrganization;
import dev.axonia.media.api.MediaLinks;
import dev.axonia.organization.api.Organization;
import dev.axonia.organization.api.OrganizationKind;
import dev.axonia.organization.api.OrganizationRegistry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@MockitoSettings
class RegistryCardLookSourceTest {

    @Mock
    private OrganizationRegistry organizationService;

    @Mock
    private HubCards hubCards;

    @Mock
    private MediaLinks mediaLinks;

    @InjectMocks
    private RegistryCardLookSource sut;

    @AfterEach
    void clearSecurityContext() {

        SecurityContextHolder.clearContext();
    }

    @Test
    void lookFor_resolvesBadgeUrlsForVisibleRows() {

        // given - RLS already filtered: only the visible card comes back
        var rust = HubCard.builder().id("rust").name("Rust").visibility(HubVisibility.PUBLIC).memberCount(1L)
                .badgeKey("k").accentColor("#1AA6A0").build();
        when(hubCards.cards(List.of("rust", "secret"))).thenReturn(List.of(rust));
        when(mediaLinks.urlFor("k")).thenReturn("https://cdn/x.png");

        // when
        var actual = sut.lookFor(List.of("rust", "secret"));

        // then
        assertThat(actual).containsOnlyKeys("rust");
        assertThat(actual.get("rust")).isEqualTo(new CardLook("https://cdn/x.png", "#1AA6A0"));
    }

    @Test
    void lookFor_keepsNullBadgeUnresolved() {

        // given
        var bare = HubCard.builder().id("plain").name("Plain").visibility(HubVisibility.PUBLIC).memberCount(1L)
                .accentColor("#DE3B78").build();
        when(hubCards.cards(List.of("plain"))).thenReturn(List.of(bare));

        // when
        var actual = sut.lookFor(List.of("plain"));

        // then
        assertThat(actual.get("plain")).isEqualTo(new CardLook(null, "#DE3B78"));
        verifyNoInteractions(mediaLinks);
    }

    @Test
    void registered_resolvesAHubEvenWithNoCardLookConfigured() {

        // given - no badge, no accent colour at all: name and kind must not ride on look
        var bare = Organization.builder().id("split-check").name("Split Check Hub").kind(OrganizationKind.HUB).build();
        when(organizationService.organization("split-check")).thenReturn(Optional.of(bare));

        // when
        var actual = sut.registered(List.of("split-check"));

        // then
        assertThat(actual).containsEntry("split-check", new RegisteredOrganization("Split Check Hub", "HUB"));
    }

    @Test
    void registered_resolvesACompanyEvenWithNoCardLookConfigured() {

        // given
        var acme = Organization.builder().id("acme").name("Acme").kind(OrganizationKind.ENTERPRISE).build();
        when(organizationService.organization("acme")).thenReturn(Optional.of(acme));

        // when
        var actual = sut.registered(List.of("acme"));

        // then
        assertThat(actual).containsEntry("acme", new RegisteredOrganization("Acme", "ENTERPRISE"));
    }

    @Test
    void registered_omitsAnIdWhoseRegistryRowDoesNotExist() {

        // given — genuine invisibility: the row cannot be resolved even under its own assumed scope
        when(organizationService.organization("ghost")).thenReturn(Optional.empty());

        // when
        var actual = sut.registered(List.of("ghost"));

        // then
        assertThat(actual).isEmpty();
    }

    @Test
    void registered_restoresThePriorSecurityContextAfterEachLookup() {

        // given
        var rust = Organization.builder().id("rust").name("Rust").kind(OrganizationKind.HUB).build();
        when(organizationService.organization("rust")).thenReturn(Optional.of(rust));
        SecurityContextHolder.clearContext();
        var before = SecurityContextHolder.getContext().getAuthentication();

        // when
        sut.registered(List.of("rust"));

        // then - the transient per-id scope assumed never leaks past the call
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isEqualTo(before);
    }
}
