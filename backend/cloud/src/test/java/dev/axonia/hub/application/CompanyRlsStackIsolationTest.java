package dev.axonia.hub.application;

import java.sql.SQLException;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import dev.axonia.shared.api.tenancy.OrganizationScope;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;

/** What a company's link and its row reveal through the whole stack, connected as {@code axonia_app}. */
class CompanyRlsStackIsolationTest extends CompanyTestSupport {

    @Autowired
    private MockMvcTester mvc;

    @Test
    void aLinkReachesOnlyItsCompany() throws SQLException {

        // given
        var other = openedCompany();
        community(other, "secret-guild", "Secret Guild", "ACTIVE");
        var otherCode = invites.linkOrNew().code();
        var company = openedCompany();
        var code = invites.linkOrNew().code();
        SecurityContextHolder.clearContext();

        // when
        var preview = mvc.get().uri("/public/invites/{code}?community=secret-guild", code).with(anonymous());

        // then
        preview.assertThat().hasStatusOk().bodyJson().extractingPath("$.id").isEqualTo(company);
        preview.assertThat().bodyJson().extractingPath("$.communityName").isNull();
        assertThat(rowsSeenFrom(company, "company_space")).isOne();
        assertThat(rowsSeenFrom(company, "communities")).isOne();
        assertThat(otherCode).isNotEqualTo(code);
        assertThat(OrganizationScope.runAs(company,
                () -> jdbc.update("UPDATE community_invite SET revoked_at = now() WHERE code = :code",
                        Map.of("code", otherCode))))
                .isZero();
    }

    @Test
    void aCompanyNeverAppearsInThePublicDirectory() throws SQLException {

        // given
        var company = openedCompany();
        SecurityContextHolder.clearContext();

        // when
        var listed = mvc.get().uri("/public/hubs?q=Northwind").with(anonymous());
        var card = mvc.get().uri("/public/hubs/{id}", company).with(anonymous());

        // then
        listed.assertThat().hasStatusOk().bodyText().doesNotContain(company, "Northwind");
        card.assertThat().hasStatus(404);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM organization WHERE id = :id", Map.of("id", company),
                Long.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM company_space", Map.of(), Long.class)).isZero();
    }

    private Long rowsSeenFrom(String organizationId, String table) {
        return OrganizationScope.runAs(organizationId,
                () -> jdbc.queryForObject("SELECT count(*) FROM " + table, Map.of(), Long.class));
    }
}
