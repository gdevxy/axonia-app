package dev.axonia.hub.adapter.in.web;

import org.junit.jupiter.api.Test;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import dev.axonia.ControllerTestSupport;
import dev.axonia.hub.application.InvitePreview;
import dev.axonia.hub.application.InviteService;
import dev.axonia.organization.api.OrganizationKind;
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
        when(inviteService.preview("aB3xK9pQ2fZ", null)).thenReturn(
                InvitePreview.builder().id("01hzid").address("rust-hub").name("Rust Hub").tagline("For Rustaceans")
                        .memberCount(42L).accentColor("#1AA6A0").inviterName("Ada").kind(OrganizationKind.HUB).build());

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
        when(inviteService.preview("privCode123", null))
                .thenReturn(InvitePreview.builder().id("01hzpriv").name("Rust Inner Circle").tagline("Invite-only")
                        .memberCount(7L).inviterName("Ada").kind(OrganizationKind.HUB).build());

        // when
        var actual = mvc.get().uri("/public/invites/privCode123").with(anonymous());

        // then
        actual.assertThat().hasStatus2xxSuccessful().bodyJson().extractingPath("$.id").isEqualTo("01hzpriv");
        actual.assertThat().bodyJson().extractingPath("$.address").isNull();
    }

    @Test
    void preview_deadCode_is404() {
        // given
        when(inviteService.preview("deadCode123", null)).thenThrow(new NotFoundException("Invite not found"));

        // when
        var actual = mvc.get().uri("/public/invites/deadCode123").with(anonymous());

        // then
        actual.assertThat().hasStatus(404);
    }

    @Test
    void preview_namesTheCompanyItsInviterAndTheCommunity() {

        // given
        when(inviteService.preview("aB3xK9pQ2fZ", "platform-guild"))
                .thenReturn(InvitePreview.builder().id("01hzco").name("Northwind").inviterName("Ada")
                        .kind(OrganizationKind.ENTERPRISE).communityName("Platform Guild").build());

        // when
        var actual = mvc.get().uri("/public/invites/aB3xK9pQ2fZ?community=platform-guild").with(anonymous());

        // then
        actual.assertThat().hasStatusOk().bodyJson().isStrictlyEqualTo("""
                {"id":"01hzco","address":null,"name":"Northwind","tagline":null,"memberCount":null,"badgeUrl":null,
                 "accentColor":null,"inviterName":"Ada","kind":"ENTERPRISE","communityName":"Platform Guild"}
                """);
    }
}
