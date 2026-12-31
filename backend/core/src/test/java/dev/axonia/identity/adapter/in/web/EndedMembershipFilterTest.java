package dev.axonia.identity.adapter.in.web;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import dev.axonia.CoreSpringBootTest;
import dev.axonia.identity.application.scim.ScimTokens;
import dev.axonia.organization.adapter.in.web.OrganizationLifecycleFilter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

/** Somebody whose profile is off, through the real servlet chain of every edition. */
@CoreSpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("DEV")
@Sql(scripts = "/sql/cleanup.sql")
@Sql(scripts = "/sql/cleanup.sql", executionPhase = Sql.ExecutionPhase.AFTER_TEST_CLASS)
class EndedMembershipFilterTest {

    private static final String ORG = "ended-membership-org";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @Autowired
    private ScimTokens scimTokens;

    @Autowired
    private FilterRegistrationBean<OrganizationLifecycleFilter> lifecycle;

    @Autowired
    private FilterRegistrationBean<EndedMembershipFilter> membership;

    @Autowired
    private FilterRegistrationBean<UserProvisioningFilter> provisioning;

    @BeforeEach
    void anOrganization() {

        jdbc.update("INSERT INTO organization (id, name, kind, created_at, updated_at) VALUES (:org, 'Northwind', "
                + "'ENTERPRISE', now(), now()) ON CONFLICT (id) DO NOTHING", Map.of("org", ORG));
    }

    @Test
    void somebodyWhoseProfileIsOffIsRefused() {

        // given
        assertThat(me("ann")).hasStatus(200);
        jdbc.update("UPDATE identity_user SET active = false WHERE organization_id = :org AND user_id = 'ann'",
                Map.of("org", ORG));

        // when
        var actual = me("ann");

        // then
        assertThat(actual).hasStatus(403).hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON).bodyJson()
                .extractingPath("$.code").isEqualTo("membership_ended");
        assertThat(actual).bodyJson().extractingPath("$.detail").isEqualTo("This membership has ended.");
    }

    @Test
    void somebodySwitchedOffBeforeTheirFirstSignInIsRefusedFromTheFirstRequestOn() {

        // given
        jdbc.update("INSERT INTO identity_user (organization_id, external_id, display_name, email, scim_id, arrival, "
                + "active, created_at, updated_at, version) VALUES (:org, 'ext-bea', 'Bea', 'Bea@example.test', "
                + "'scim-bea', 'SYNCED', false, now(), now(), 0)", Map.of("org", ORG));

        // when / then
        assertThat(me("bea")).hasStatus(403);
        assertThat(me("bea")).hasStatus(403);
        assertThat(jdbc.queryForList(
                "SELECT scim_id || '/' || user_id || '/' || active FROM identity_user "
                        + "WHERE organization_id = :org AND lower(email) = 'bea@example.test'",
                Map.of("org", ORG), String.class)).containsExactly("scim-bea/bea/false");
    }

    @Test
    void aPublicPathAnswers() {

        // given
        me("cat");
        jdbc.update("UPDATE identity_user SET active = false WHERE organization_id = :org AND user_id = 'cat'",
                Map.of("org", ORG));

        // when / then
        assertThat(
                mvc.get().uri("/public/nothing-here").with(jwt().jwt(token -> token.subject("cat").claim("org", ORG))))
                .hasStatus(404);
    }

    @Test
    void aDirectoryPassesAsItIsNoPerson() {

        // given
        var token = scimTokens.generate(ORG, "directory", null);

        // when / then
        assertThat(mvc.get().uri("/scim/v2/Users").header("Authorization", "Bearer " + token)).hasStatus(200);
    }

    @Test
    void itRunsAfterTheLifecycleAndBeforeProvisioning() {

        assertThat(membership.getOrder()).isGreaterThan(lifecycle.getOrder()).isLessThan(provisioning.getOrder());
    }

    private MvcTestResult me(String subject) {

        return mvc.get().uri("/axonia/me").with(jwt().jwt(token -> token.subject(subject).claim("org", ORG)
                .claim("name", subject).claim("email", subject + "@example.test"))).exchange();
    }
}
