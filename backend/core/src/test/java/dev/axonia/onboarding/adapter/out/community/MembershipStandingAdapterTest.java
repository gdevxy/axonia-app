package dev.axonia.onboarding.adapter.out.community;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import dev.axonia.community.api.MemberCommunity;
import dev.axonia.community.api.Memberships;
import dev.axonia.onboarding.application.port.out.MembershipStanding.Standing;
import dev.axonia.shared.api.security.CurrentToken;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@MockitoSettings
class MembershipStandingAdapterTest {

    private static final MemberCommunity GUILD = new MemberCommunity(7L, "guild", "Guild");

    @Mock
    private Memberships memberships;

    @InjectMocks
    private MembershipStandingAdapter adapter;

    @BeforeEach
    void authenticate() {
        authenticate(jwt().claim("org", "acme").build());
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
        CurrentToken.setAllowDefaultFallback(true);
    }

    @Test
    void anOrganizerMembershipMapsToOrganizerStanding() {

        when(memberships.activeCommunitiesOf("acme", "gabriel")).thenReturn(List.of(GUILD));
        when(memberships.isOrganizer(7L, "gabriel")).thenReturn(true);

        assertThat(adapter.standingIn("guild")).contains(new Standing(7L, "acme", true));
    }

    @Test
    void aMemberMembershipMapsToNonOrganizerStanding() {

        when(memberships.activeCommunitiesOf("acme", "gabriel")).thenReturn(List.of(GUILD));

        assertThat(adapter.standingIn("guild")).contains(new Standing(7L, "acme", false));
    }

    @Test
    void aCommunityTheCallerDoesNotBelongToYieldsNoStanding() {

        when(memberships.activeCommunitiesOf("acme", "gabriel")).thenReturn(List.of(GUILD));

        assertThat(adapter.standingIn("another-guild")).isEmpty();
    }

    @Test
    void aTokenWithoutAnOrganizationYieldsNoStanding() {

        CurrentToken.setAllowDefaultFallback(false);
        authenticate(jwt().build());

        assertThat(adapter.standingIn("guild")).isEmpty();
        verifyNoInteractions(memberships);
    }

    @Test
    void aDatabaseFailurePropagatesRatherThanBeingReadAsNoStanding() {

        when(memberships.activeCommunitiesOf("acme", "gabriel"))
                .thenThrow(new DataAccessResourceFailureException("connection lost"));

        assertThatThrownBy(() -> adapter.standingIn("guild")).isInstanceOf(DataAccessResourceFailureException.class);
    }

    private static Jwt.Builder jwt() {

        return Jwt.withTokenValue("token").header("alg", "none").subject("gabriel");
    }

    private static void authenticate(Jwt token) {

        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(token));
    }
}
