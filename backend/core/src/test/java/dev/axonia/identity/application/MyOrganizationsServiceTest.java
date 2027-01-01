package dev.axonia.identity.application;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import dev.axonia.identity.api.OrganizationMembershipView;
import dev.axonia.identity.api.spi.OrganizationCardLookSource;
import dev.axonia.identity.api.spi.OrganizationCardLookSource.CardLook;
import dev.axonia.identity.api.spi.OrganizationCardLookSource.RegisteredOrganization;
import dev.axonia.identity.api.spi.OrganizationMembershipSource;
import dev.axonia.identity.api.spi.OrganizationMembershipSource.OrganizationMembership;
import dev.axonia.identity.api.spi.PastMemberships;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MyOrganizationsServiceTest {

    private static final RegisteredOrganization ACME = new RegisteredOrganization("Acme", "ENTERPRISE");

    @Mock
    private OrganizationMembershipSource source;

    @Mock
    private OrganizationCardLookSource cardLookSource;

    @Mock
    private PastMemberships pastMemberships;

    private MyOrganizationsService service;

    @BeforeEach
    void buildService() {

        service = new MyOrganizationsService(source, cardLookSource, List.of(pastMemberships));
    }

    @AfterEach
    void clearSecurityContext() {

        SecurityContextHolder.clearContext();
    }

    @Test
    void anOrganizationThePersonIsOutOfIsHidden() {

        // given
        authenticate("alice-sub");
        when(source.membershipsFor("alice-sub"))
                .thenReturn(List.of(new OrganizationMembership("zeta"), new OrganizationMembership("acme")));
        when(pastMemberships.of("alice-sub")).thenReturn(List.of("zeta"));
        when(cardLookSource.registered(List.of("acme"))).thenReturn(Map.of("acme", ACME));

        // when
        var actual = service.myOrganizations();

        // then
        assertThat(actual).extracting(OrganizationMembershipView::id).containsExactly("acme");
    }

    @Test
    void theRegistryNamesThemAndNamesDecideTheirOrder() {

        // given
        authenticate("alice-sub");
        when(source.membershipsFor("alice-sub"))
                .thenReturn(List.of(new OrganizationMembership("zeta"), new OrganizationMembership("acme")));
        when(cardLookSource.registered(List.of("zeta", "acme")))
                .thenReturn(Map.of("zeta", new RegisteredOrganization("Zeta Corp", "HUB"), "acme", ACME));

        // when
        var actual = service.myOrganizations();

        // then
        assertThat(actual).containsExactly(new OrganizationMembershipView("acme", "Acme", null, null, "ENTERPRISE"),
                new OrganizationMembershipView("zeta", "Zeta Corp", null, null, "HUB"));
    }

    @Test
    void twoOfOneNameAreOrderedByTheirId() {

        // given
        authenticate("alice-sub");
        when(source.membershipsFor("alice-sub"))
                .thenReturn(List.of(new OrganizationMembership("b-org"), new OrganizationMembership("a-org")));
        when(cardLookSource.registered(List.of("b-org", "a-org"))).thenReturn(Map.of("b-org", ACME, "a-org", ACME));

        // when
        var actual = service.myOrganizations();

        // then
        assertThat(actual).extracting(OrganizationMembershipView::id).containsExactly("a-org", "b-org");
    }

    @Test
    void nobodyBelongingAnywhereGetsAnEmptyList() {

        // given
        authenticate("alice-sub");
        when(source.membershipsFor("alice-sub")).thenReturn(List.of());

        // when
        var actual = service.myOrganizations();

        // then
        assertThat(actual).isEmpty();
    }

    @Test
    void aLookOnlyDecoratesAndNeverFilters() {

        // given
        authenticate("alice-sub");
        when(source.membershipsFor("alice-sub"))
                .thenReturn(List.of(new OrganizationMembership("rust"), new OrganizationMembership("acme")));
        when(cardLookSource.lookFor(List.of("rust", "acme")))
                .thenReturn(Map.of("rust", new CardLook("https://cdn/x.png", "#1AA6A0")));
        when(cardLookSource.registered(List.of("rust", "acme")))
                .thenReturn(Map.of("rust", new RegisteredOrganization("Rust", "HUB"), "acme", ACME));

        // when
        var actual = service.myOrganizations();

        // then
        assertThat(actual).containsExactly(new OrganizationMembershipView("acme", "Acme", null, null, "ENTERPRISE"),
                new OrganizationMembershipView("rust", "Rust", "https://cdn/x.png", "#1AA6A0", "HUB"));
    }

    @Test
    void anOrganizationTheRegistryDoesNotHoldIsLeftOut() {

        // given
        authenticate("alice-sub");
        when(source.membershipsFor("alice-sub"))
                .thenReturn(List.of(new OrganizationMembership("deleted"), new OrganizationMembership("acme")));
        when(cardLookSource.registered(List.of("deleted", "acme"))).thenReturn(Map.of("acme", ACME));

        // when
        var actual = service.myOrganizations();

        // then
        assertThat(actual).extracting(OrganizationMembershipView::id).containsExactly("acme");
    }

    private static void authenticate(String subject) {

        var jwt = Jwt.withTokenValue("token").header("alg", "none").subject(subject).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }
}
