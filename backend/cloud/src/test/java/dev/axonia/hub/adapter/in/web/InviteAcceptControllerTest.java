package dev.axonia.hub.adapter.in.web;

import org.junit.jupiter.api.Test;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import dev.axonia.ControllerTestSupport;
import dev.axonia.hub.application.HubService;
import dev.axonia.hub.domain.Hub;
import dev.axonia.hub.domain.HubVisibility;
import dev.axonia.shared.api.error.ConflictException;
import dev.axonia.shared.api.error.NotFoundException;

import static org.mockito.Mockito.when;

@WebMvcTest(controllers = InviteAcceptController.class)
class InviteAcceptControllerTest extends ControllerTestSupport {

    @MockitoBean
    private HubService hubService;

    @Test
    void accept_returnsTheJoinedHub() {
        // given
        when(hubService.acceptInvite("aB3xK9pQ2fZ"))
                .thenReturn(new Hub("rust-hub", null, "Rust Hub", HubVisibility.PRIVATE, null, 2L));

        // when
        var actual = mvc.post().uri("/axonia/invites/aB3xK9pQ2fZ/accept");

        // then
        actual.assertThat().hasStatus2xxSuccessful().bodyJson().extractingPath("$.id").isEqualTo("rust-hub");
    }

    @Test
    void accept_alreadyMember_is409WithStableCode() {
        // given
        when(hubService.acceptInvite("aB3xK9pQ2fZ"))
                .thenThrow(new ConflictException("ALREADY_MEMBER", "Already a member of this hub"));

        // when
        var actual = mvc.post().uri("/axonia/invites/aB3xK9pQ2fZ/accept");

        // then
        actual.assertThat().hasStatus(409).bodyJson().extractingPath("$.code").isEqualTo("ALREADY_MEMBER");
    }

    @Test
    void accept_deadCode_is404() {
        // given
        when(hubService.acceptInvite("deadCode123")).thenThrow(new NotFoundException("Invite not found"));

        // when
        var actual = mvc.post().uri("/axonia/invites/deadCode123/accept");

        // then
        actual.assertThat().hasStatus(404);
    }
}
