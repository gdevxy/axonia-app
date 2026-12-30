package dev.axonia.hub.adapter.in.web;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import dev.axonia.ControllerTestSupport;
import dev.axonia.hub.application.PublicHubs;
import dev.axonia.hub.application.port.out.HubCards;
import dev.axonia.hub.domain.HubCard;
import dev.axonia.hub.domain.HubVisibility;
import dev.axonia.media.api.MediaLinks;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;

@WebMvcTest(controllers = PublicHubController.class)
@Import(PublicHubs.class)
class PublicHubControllerTest extends ControllerTestSupport {

    @MockitoBean
    private HubCards hubCards;

    @MockitoBean
    private MediaLinks mediaLinks;

    private static HubCard rustHub() {
        return HubCard.builder().id("rust-hub").name("Rust Hub").visibility(HubVisibility.PUBLIC)
                .tagline("For Rustaceans").memberCount(42L).badgeKey("communities/1/badge/x.png").accentColor("#1AA6A0")
                .publicAddress("rust-hub").build();
    }

    @Test
    void directory_returnsMatchingPublicHubs() {

        // given
        when(hubCards.publicCards("rust")).thenReturn(List.of(rustHub()));
        when(mediaLinks.urlFor("communities/1/badge/x.png")).thenReturn("https://cdn/x.png");

        // when
        var actual = mvc.get().uri("/public/hubs?q=rust");

        // then
        actual.assertThat().hasStatus2xxSuccessful().bodyJson().extractingPath("$[0].id").isEqualTo("rust-hub");
        actual.assertThat().bodyJson().extractingPath("$[0].address").isEqualTo("rust-hub");
        actual.assertThat().bodyJson().extractingPath("$[0].name").isEqualTo("Rust Hub");
        actual.assertThat().bodyJson().extractingPath("$[0].tagline").isEqualTo("For Rustaceans");
        actual.assertThat().bodyJson().extractingPath("$[0].memberCount").isEqualTo(42);
        actual.assertThat().bodyJson().extractingPath("$[0].badgeUrl").isEqualTo("https://cdn/x.png");
        actual.assertThat().bodyJson().extractingPath("$[0].accentColor").isEqualTo("#1AA6A0");
        actual.assertThat().bodyJson().doesNotHavePath("$[0].communityCount");
        actual.assertThat().bodyJson().doesNotHavePath("$[0].communities");
    }

    @Test
    void directory_worksAnonymously() {

        // given - the public directory must be reachable with no JWT at all
        when(hubCards.publicCards("")).thenReturn(List.of(rustHub()));

        // when
        var actual = mvc.get().uri("/public/hubs").with(anonymous());

        // then
        actual.assertThat().hasStatus2xxSuccessful();
    }

    @Test
    void preview_returnsHubCardFactsByAddress() {
        // given
        when(hubCards.publicCardByAddress("rust-hub")).thenReturn(Optional.of(rustHub()));
        when(mediaLinks.urlFor("communities/1/badge/x.png")).thenReturn("https://cdn/x.png");

        // when
        var actual = mvc.get().uri("/public/hubs/{address}", "rust-hub");

        // then
        actual.assertThat().hasStatus2xxSuccessful().bodyJson().extractingPath("$.id").isEqualTo("rust-hub");
        actual.assertThat().bodyJson().extractingPath("$.address").isEqualTo("rust-hub");
        actual.assertThat().bodyJson().extractingPath("$.name").isEqualTo("Rust Hub");
        actual.assertThat().bodyJson().extractingPath("$.memberCount").isEqualTo(42);
    }

    @Test
    void preview_reportsUnknownAddressAsNotFound() {
        // given
        when(hubCards.publicCardByAddress("secret-hub")).thenReturn(Optional.empty());

        // when
        var actual = mvc.get().uri("/public/hubs/{address}", "secret-hub");

        // then
        actual.assertThat().hasStatus(404);
    }

    @Test
    void preview_withoutLook_servesNulls() {
        // given
        var bare = HubCard.builder().id("rust-hub").name("Rust Hub").visibility(HubVisibility.PUBLIC)
                .tagline("For Rustaceans").memberCount(42L).publicAddress("rust-hub").build();
        when(hubCards.publicCardByAddress("rust-hub")).thenReturn(Optional.of(bare));
        // when
        var actual = mvc.get().uri("/public/hubs/{address}", "rust-hub");
        // then
        actual.assertThat().hasStatus2xxSuccessful().bodyJson().extractingPath("$.badgeUrl").isNull();
        actual.assertThat().bodyJson().extractingPath("$.accentColor").isNull();
    }
}
