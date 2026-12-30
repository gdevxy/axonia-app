package dev.axonia.departure.adapter.in.web;

import java.sql.SQLException;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import dev.axonia.departure.application.DepartureTestSupport;
import dev.axonia.departure.application.MemberRemovals;
import dev.axonia.identity.api.pat.MintPersonalAccessToken;
import dev.axonia.identity.api.pat.PersonalAccessTokens;
import dev.axonia.shared.api.security.CurrentToken;
import dev.axonia.shared.api.tenancy.OrganizationScope;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

/** Every credential of somebody who was removed, through the real servlet chain. */
class DepartedMemberFilterTest extends DepartureTestSupport {

    private static final String MEMBERSHIP_ENDED = "membership_ended";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private MemberRemovals removals;

    @Autowired
    private PersonalAccessTokens personalAccessTokens;

    private String company;

    @BeforeEach
    void aCompanyWithAlice() throws SQLException {

        company = company();
        member(company, ALICE);
    }

    @Test
    void aValidTokenIsRefusedOnTheNextRequest() {

        // given
        mvc.get().uri("/axonia/me").with(tokenOf(ALICE)).assertThat().hasStatus(200);

        // when
        removeAlice();

        // then
        mvc.get().uri("/axonia/me").with(tokenOf(ALICE)).assertThat().hasStatus(403).bodyJson().extractingPath("$.code")
                .isEqualTo(MEMBERSHIP_ENDED);
    }

    /** Refused even where a directory has turned the profile on again, which is what an agent's token asks about. */
    @Test
    void anAgentTokenIsRefused() throws SQLException {

        // given
        var agentToken = OrganizationScope.runAs(company, () -> personalAccessTokens
                .mint(new MintPersonalAccessToken(ALICE, company, "agent", Set.of("read"), null)));

        // when
        removeAlice();
        asOwner("UPDATE identity_user SET active = true WHERE organization_id = '%s' AND user_id = '%s'"
                .formatted(company, ALICE));

        // then
        mvc.post().uri("/mcp").header("Authorization", "Bearer " + agentToken).contentType(MediaType.APPLICATION_JSON)
                .content("{}").assertThat().hasStatus(403).bodyJson().extractingPath("$.code")
                .isEqualTo(MEMBERSHIP_ENDED);
    }

    @Test
    void nothingIsProvisionedForADepartedMember() throws SQLException {

        // given
        removeAlice();
        asOwner("DELETE FROM identity_user WHERE organization_id = '%s' AND user_id = '%s'".formatted(company, ALICE));

        // when
        mvc.get().uri("/axonia/me").with(tokenOf(ALICE)).assertThat().hasStatus(403);

        // then
        assertThat(rows("identity_user", "user_id", company, ALICE)).isZero();
    }

    @Test
    void aPublicPathAnswers() {

        // given
        removeAlice();

        // when / then
        mvc.get().uri("/public/hubs").with(tokenOf(ALICE)).assertThat().hasStatus(200);
    }

    @Test
    void somebodyNotSignedInIsLeftToAuthentication() {

        // when / then
        mvc.get().uri("/axonia/me").assertThat().hasStatus(401);
        mvc.get().uri("/public/hubs").assertThat().hasStatus(200);
    }

    @Test
    void aTokenWithoutAnOrganizationPasses() {

        // given
        removeAlice();
        CurrentToken.setAllowDefaultFallback(false);

        // when / then
        mvc.get().uri("/axonia/me/organizations")
                .with(jwt().jwt(
                        token -> token.subject(ALICE).claim("name", ALICE).claim("email", ALICE + "@example.test")))
                .assertThat().hasStatus(200);
    }

    @Test
    void aFirstVisitPasses() throws SQLException {

        // given
        var newcomer = "departure-newcomer-" + UUID.randomUUID();

        // when
        mvc.get().uri("/axonia/me").with(tokenOf(newcomer)).assertThat().hasStatus(200);

        // then
        assertThat(rows("identity_user", "user_id", company, newcomer)).isOne();
    }

    @AfterEach
    void allowTheDefaultOrganizationAgain() {

        CurrentToken.setAllowDefaultFallback(true);
    }

    private void removeAlice() {

        signInTo(company, OLIVIA);
        removals.remove(ALICE, false);
        SecurityContextHolder.clearContext();
    }

    private RequestPostProcessor tokenOf(String subject) {

        return jwt().jwt(token -> token.subject(subject).claim("org", company).claim("name", subject).claim("email",
                subject + "@example.test"));
    }
}
