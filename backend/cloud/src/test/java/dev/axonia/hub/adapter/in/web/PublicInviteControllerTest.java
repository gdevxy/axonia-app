package dev.axonia.hub.adapter.in.web;

import org.junit.jupiter.api.Test;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import dev.axonia.ControllerTestSupport;
import dev.axonia.hub.application.InvitePreview;
import dev.axonia.hub.application.InviteService;
import dev.axonia.shared.api.error.NotFoundException;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;

@WebMvcTest(controllers = PublicInviteController.class)
class PublicInviteControllerTest extends ControllerTestSupport {

    @MockitoBean
    private InviteService inviteService;

    @Test
    void preview_worksAnonymously() {
        // given
        when(inviteService.preview("aB3xK9pQ2fZ")).thenReturn(
                new InvitePreview("01hzid", "rust-hub", "Rust Hub", "For Rustaceans", 42L, null, "#1AA6A0", "Ada"));

        // when
        var actual = mvc.get().uri("/public/invites/aB3xK9pQ2fZ").with(anonymous());

        // then
        actual.assertThat().hasStatus2xxSuccessful().bodyJson().extractingPath("$.name").isEqualTo("Rust Hub");
        actual.assertThat().bodyJson().extractingPath("$.inviterName").isEqualTo("Ada");
        actual.assertThat().bodyJson().extractingPath("$.id").isEqualTo("01hzid");
        actual.assertThat().bodyJson().extractingPath("$.address").isEqualTo("rust-hub");
    }

    @Test
    void preview_privateHub_hasNullAddress() {
        // given
        when(inviteService.preview("privCode123")).thenReturn(
                new InvitePreview("01hzpriv", null, "Rust Inner Circle", "Invite-only", 7L, null, null, "Ada"));

        // when
        var actual = mvc.get().uri("/public/invites/privCode123").with(anonymous());

        // then
        actual.assertThat().hasStatus2xxSuccessful().bodyJson().extractingPath("$.id").isEqualTo("01hzpriv");
        actual.assertThat().bodyJson().extractingPath("$.address").isNull();
    }

    @Test
    void preview_deadCode_is404() {
        // given
        when(inviteService.preview("deadCode123")).thenThrow(new NotFoundException("Invite not found"));

        // when
        var actual = mvc.get().uri("/public/invites/deadCode123").with(anonymous());

        // then
        actual.assertThat().hasStatus(404);
    }
}
