package dev.axonia.departure.application;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import dev.axonia.identity.api.spi.OrganizationMembershipSource.OrganizationMembership;
import dev.axonia.shared.api.error.ConflictException;
import dev.axonia.shared.api.tenancy.OrganizationScope;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

/** A company whose directory pushes people over SCIM, as a directory does, and Alice among those it manages. */
abstract class DirectoryTestSupport extends DepartureTestSupport {

    @Autowired
    protected MockMvcTester mvc;

    @Autowired
    protected MemberRemovals removals;

    protected String company;

    private String directoryToken;

    @BeforeEach
    void aCompanyWhoseDirectoryManagesAlice() throws SQLException {

        company = company();
        member(company, ALICE);
        managed(ALICE);
        connectDirectory();
        when(membershipSource.membershipsFor(ALICE))
                .thenReturn(List.of(new OrganizationMembership(company, "Northwind")));
    }

    protected void connectDirectory() throws SQLException {

        directoryToken = directoryKey(company);
    }

    protected static void assertRefused(ThrowingCallable action) {

        assertThatThrownBy(action).isInstanceOf(ConflictException.class).extracting("code")
                .isEqualTo("managed_by_directory");
    }

    protected MvcTestResult switched(String subject, boolean active) throws SQLException {

        return scim(HttpMethod.PATCH, "/" + scimIdOf(subject), """
                {"schemas":["urn:ietf:params:scim:api:messages:2.0:PatchOp"],
                 "Operations":[{"op":"replace","path":"active","value":%s}]}
                """.formatted(active));
    }

    /** The directory signs in with its own token, so no person of the test may stay signed in. */
    protected MvcTestResult scim(HttpMethod method, String path, String body) {

        SecurityContextHolder.clearContext();
        var request = mvc.method(method).uri("/scim/v2/Users" + path).header("Authorization",
                "Bearer " + directoryToken);
        return body == null
                ? request.exchange()
                : request.contentType("application/scim+json").content(body).exchange();
    }

    protected MvcTestResult me(String subject) {

        SecurityContextHolder.clearContext();
        return mvc.get().uri("/axonia/me").with(jwt().jwt(token -> token.subject(subject).claim("org", company)
                .claim("name", subject).claim("email", subject + "@example.test"))).exchange();
    }

    protected String scimIdOf(String subject) {

        return OrganizationScope.runAs(company,
                () -> jdbc.queryForObject(
                        "SELECT scim_id FROM identity_user WHERE organization_id = :org AND user_id = :subject",
                        Map.of("org", company, "subject", subject), String.class));
    }

    protected void managed(String subject) throws SQLException {

        asOwner("UPDATE identity_user SET external_id = 'directory-%s' WHERE organization_id = '%s' AND user_id = '%s'"
                .formatted(subject, company, subject));
    }

    protected void off(String subject) throws SQLException {

        asOwner("UPDATE identity_user SET active = false WHERE organization_id = '%s' AND user_id = '%s'"
                .formatted(company, subject));
    }
}
