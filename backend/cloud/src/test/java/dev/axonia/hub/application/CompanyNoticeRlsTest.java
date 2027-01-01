package dev.axonia.hub.application;

import java.sql.SQLException;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import dev.axonia.hub.domain.HubVisibility;
import dev.axonia.shared.api.tenancy.OrganizationScope;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

/** A notice through the whole stack, connected as {@code axonia_app} under its row security and its grants. */
class CompanyNoticeRlsTest extends ConversionTestSupport {

    private static final String NOTICE = "/axonia/companies/current/notice";

    @Autowired
    private MockMvcTester mvc;

    @Test
    void nobodyReadsSomebodyElsesNotice() throws SQLException {

        // given
        var id = communityOfThree(HubVisibility.PRIVATE);
        var community = communityName(id);
        convert(id);
        var other = openedCompany();

        // when
        mvc.delete().uri(NOTICE).with(signedIn(id, ALICE)).assertThat().hasStatus(204);

        // then
        mvc.get().uri(NOTICE).with(signedIn(id, ALICE)).assertThat().hasStatusOk().bodyJson()
                .isStrictlyEqualTo("{\"notice\":null}");
        mvc.get().uri(NOTICE).with(signedIn(id, OLIVIA)).assertThat().hasStatusOk().bodyJson()
                .isStrictlyEqualTo("{\"notice\":null}");
        mvc.get().uri(NOTICE).with(signedIn(id, BOB)).assertThat().hasStatusOk().bodyJson().isStrictlyEqualTo(
                "{\"notice\":{\"communityName\":\"%s\",\"companyName\":\"Northwind\"}}".formatted(community));
        assertThat(noticesSeenFrom(id)).isOne();
        assertThat(noticesSeenFrom(other)).isZero();
    }

    private Long noticesSeenFrom(String organizationId) {

        return OrganizationScope.runAs(organizationId,
                () -> jdbc.queryForObject("SELECT count(*) FROM company_space_notice", Map.of(), Long.class));
    }

    private static RequestPostProcessor signedIn(String id, String subject) {

        return jwt().jwt(token -> token.subject(subject).claim("org", id));
    }
}
