package dev.axonia.hub.adapter.in.web;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import dev.axonia.ControllerTestSupport;
import dev.axonia.hub.application.CreateInviteRequest;
import dev.axonia.hub.application.InviteService;
import dev.axonia.hub.domain.Invite;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;

@WebMvcTest(controllers = InviteController.class)
class InviteControllerTest extends ControllerTestSupport {

    @MockitoBean
    private InviteService inviteService;

    private static Invite invite() {
        return new Invite(11L, "aB3xK9pQ2fZ", "sub-1", "Ada", null, 25, 3, Instant.parse("2026-07-08T12:00:00Z"));
    }

    @Test
    void create_returns201WithTheInvite() {

        // given
        when(inviteService.create("rust-hub", new CreateInviteRequest(7, 25))).thenReturn(invite());

        // when
        var actual = mvc.post().uri("/axonia/hubs/rust-hub/invites").contentType(MediaType.APPLICATION_JSON)
                .content("{\"expiresInDays\":7,\"maxUses\":25}");

        // then
        actual.assertThat().hasStatus(201).bodyJson().extractingPath("$.code").isEqualTo("aB3xK9pQ2fZ");
        actual.assertThat().bodyJson().extractingPath("$.creatorName").isEqualTo("Ada");
        actual.assertThat().bodyJson().extractingPath("$.useCount").isEqualTo(3);
    }

    @Test
    void create_rejectsNonPositiveLimits() {

        // when
        var actual = mvc.post().uri("/axonia/hubs/rust-hub/invites").contentType(MediaType.APPLICATION_JSON)
                .content("{\"expiresInDays\":0,\"maxUses\":25}");

        // then
        actual.assertThat().hasStatus(400);
    }

    @Test
    void list_returnsActiveInvites() {

        // given
        when(inviteService.list("rust-hub")).thenReturn(List.of(invite()));

        // when
        var actual = mvc.get().uri("/axonia/hubs/rust-hub/invites");

        // then
        actual.assertThat().hasStatus2xxSuccessful().bodyJson().extractingPath("$[0].id").isEqualTo(11);
    }

    @Test
    void revoke_returns204() {

        // when
        var actual = mvc.delete().uri("/axonia/hubs/rust-hub/invites/11");

        // then
        actual.assertThat().hasStatus(204);
        verify(inviteService).revoke("rust-hub", 11L);
    }

    @Test
    void endpointsRequireAuthentication() {

        // when — no JWT at all (overrides the default forged one)
        var actual = mvc.get().uri("/axonia/hubs/rust-hub/invites").with(anonymous());

        // then
        actual.assertThat().hasStatus(401);
    }
}
