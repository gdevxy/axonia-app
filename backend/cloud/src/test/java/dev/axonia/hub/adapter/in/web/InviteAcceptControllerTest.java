package dev.axonia.hub.adapter.in.web;

import org.junit.jupiter.api.Test;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import dev.axonia.ControllerTestSupport;
import dev.axonia.hub.application.AcceptedInvite;
import dev.axonia.hub.application.InviteAcceptance;
import dev.axonia.hub.domain.HubVisibility;
import dev.axonia.organization.api.OrganizationKind;
import dev.axonia.shared.api.error.ConflictException;
import dev.axonia.shared.api.error.NotFoundException;

import static org.mockito.Mockito.when;

@WebMvcTest(controllers = InviteAcceptController.class)
class InviteAcceptControllerTest extends ControllerTestSupport {

    @MockitoBean
    private InviteAcceptance acceptance;

    @Test
    void accept_returnsTheJoinedHub() {
        // given
        when(acceptance.accept("aB3xK9pQ2fZ", null)).thenReturn(AcceptedInvite.builder().id("rust-hub").name("Rust Hub")
                .visibility(HubVisibility.PRIVATE).memberCount(2L).kind(OrganizationKind.HUB).build());

        // when
        var actual = mvc.post().uri("/axonia/invites/aB3xK9pQ2fZ/accept");

        // then
        actual.assertThat().hasStatus2xxSuccessful().bodyJson().extractingPath("$.id").isEqualTo("rust-hub");
    }

    @Test
    void accept_alreadyMember_is409WithStableCode() {
        // given
        when(acceptance.accept("aB3xK9pQ2fZ", null))
                .thenThrow(new ConflictException("ALREADY_MEMBER", "Already a member of this hub"));

        // when
        var actual = mvc.post().uri("/axonia/invites/aB3xK9pQ2fZ/accept");

        // then
        actual.assertThat().hasStatus(409).bodyJson().extractingPath("$.code").isEqualTo("ALREADY_MEMBER");
    }

    @Test
    void accept_deadCode_is404() {
        // given
        when(acceptance.accept("deadCode123", null)).thenThrow(new NotFoundException("Invite not found"));

        // when
        var actual = mvc.post().uri("/axonia/invites/deadCode123/accept");

        // then
        actual.assertThat().hasStatus(404);
    }

    @Test
    void accept_answersTheCompanyAndTheCommunityJoined() {

        // given
        when(acceptance.accept("aB3xK9pQ2fZ", "platform-guild")).thenReturn(AcceptedInvite.builder().id("01hzco")
                .name("Northwind").kind(OrganizationKind.ENTERPRISE).communitySlug("platform-guild").build());

        // when
        var actual = mvc.post().uri("/axonia/invites/aB3xK9pQ2fZ/accept?community=platform-guild");

        // then
        actual.assertThat().hasStatusOk().bodyJson().isStrictlyEqualTo("""
                {"id":"01hzco","address":null,"name":"Northwind","visibility":null,"tagline":null,"memberCount":null,
                 "kind":"ENTERPRISE","communitySlug":"platform-guild"}
                """);
    }
}
