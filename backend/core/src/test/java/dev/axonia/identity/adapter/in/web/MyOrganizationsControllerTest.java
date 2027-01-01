package dev.axonia.identity.adapter.in.web;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import dev.axonia.ControllerTestSupport;
import dev.axonia.CoreWebMvcTest;
import dev.axonia.identity.api.OrganizationMembershipView;
import dev.axonia.identity.api.spi.OrganizationCardLookSource;
import dev.axonia.identity.api.spi.OrganizationCardLookSource.RegisteredOrganization;
import dev.axonia.identity.api.spi.OrganizationMembershipSource;
import dev.axonia.identity.api.spi.OrganizationMembershipSource.OrganizationMembership;
import dev.axonia.identity.application.AvatarOverrideService;
import dev.axonia.identity.application.MyOrganizationsService;
import dev.axonia.identity.application.UserService;
import tools.jackson.core.JacksonException;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

@CoreWebMvcTest(controllers = UserController.class)
@Import(MyOrganizationsService.class)
class MyOrganizationsControllerTest extends ControllerTestSupport {

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private OrganizationMembershipSource source;

    @MockitoBean
    private OrganizationCardLookSource cardLookSource;

    @MockitoBean
    private AvatarOverrideService avatarOverrideService;

    @Test
    void myOrganizations_withOrgClaim_returnsSortedList() throws JacksonException {

        // given
        when(source.membershipsFor(DEFAULT_TEST_USER))
                .thenReturn(List.of(new OrganizationMembership("zeta"), new OrganizationMembership("acme")));
        when(cardLookSource.lookFor(any())).thenReturn(Map.of());
        when(cardLookSource.registered(any()))
                .thenReturn(Map.of("acme", new RegisteredOrganization("Acme", "ENTERPRISE"), "zeta",
                        new RegisteredOrganization("Zeta Corp", "ENTERPRISE")));

        // when
        var actual = mvc.get().uri("/axonia/me/organizations");

        // then
        actual.assertThat().hasStatus2xxSuccessful().bodyJson()
                .isEqualTo(jsonMapper.writeValueAsString(
                        List.of(new OrganizationMembershipView("acme", "Acme", null, null, "ENTERPRISE"),
                                new OrganizationMembershipView("zeta", "Zeta Corp", null, null, "ENTERPRISE"))));
        verify(source).membershipsFor(DEFAULT_TEST_USER);
    }

    @Test
    void myOrganizations_withoutOrgClaim_stillReturns200() throws JacksonException {

        // given — a JWT carrying a subject but NO org claim: the endpoint ignores the org claim
        when(source.membershipsFor("no-org-user")).thenReturn(List.of(new OrganizationMembership("acme")));
        when(cardLookSource.lookFor(any())).thenReturn(Map.of());
        when(cardLookSource.registered(any()))
                .thenReturn(Map.of("acme", new RegisteredOrganization("Acme", "ENTERPRISE")));

        // when
        var actual = mvc.get().uri("/axonia/me/organizations").with(jwt().jwt(token -> token.subject("no-org-user")));

        // then
        actual.assertThat().hasStatus2xxSuccessful().bodyJson().isEqualTo(jsonMapper
                .writeValueAsString(List.of(new OrganizationMembershipView("acme", "Acme", null, null, "ENTERPRISE"))));
        verify(source).membershipsFor("no-org-user");
    }

    @Test
    void myOrganizations_decoratesRowsWithKindIndependentlyOfLook() throws JacksonException {

        // given - rust has both look and kind; acme (ENTERPRISE) has no look configured; secret has no
        // registry row, so it is left out
        when(source.membershipsFor(DEFAULT_TEST_USER)).thenReturn(List.of(new OrganizationMembership("rust"),
                new OrganizationMembership("acme"), new OrganizationMembership("secret")));
        when(cardLookSource.lookFor(any()))
                .thenReturn(Map.of("rust", new OrganizationCardLookSource.CardLook("https://cdn/rust.png", "#1AA6A0")));
        when(cardLookSource.registered(any())).thenReturn(Map.of("rust", new RegisteredOrganization("Rust", "HUB"),
                "acme", new RegisteredOrganization("Acme", "ENTERPRISE")));

        // when
        var actual = mvc.get().uri("/axonia/me/organizations");

        // then
        actual.assertThat().hasStatus2xxSuccessful().bodyJson()
                .isEqualTo(jsonMapper.writeValueAsString(List.of(
                        new OrganizationMembershipView("acme", "Acme", null, null, "ENTERPRISE"),
                        new OrganizationMembershipView("rust", "Rust", "https://cdn/rust.png", "#1AA6A0", "HUB"))));
    }
}
