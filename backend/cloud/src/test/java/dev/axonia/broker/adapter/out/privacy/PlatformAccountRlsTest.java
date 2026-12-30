package dev.axonia.broker.adapter.out.privacy;

import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;

import jakarta.servlet.Filter;

import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import dev.axonia.IsolationProbe;
import dev.axonia.PersonRowsRoleConnectedTestSupport;
import dev.axonia.broker.adapter.out.persistence.EnterpriseOnlyMemberships;
import dev.axonia.broker.api.PlatformAccount;
import dev.axonia.broker.api.PlatformAccounts;
import dev.axonia.privacy.application.PersonPurge;
import dev.axonia.shared.api.personaldata.ExportScope;
import dev.axonia.shared.api.personaldata.PersonErasure;
import dev.axonia.shared.api.tenancy.OrganizationScope;
import dev.axonia.shared.api.tenancy.SubjectScope;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@code platform_account} through the real Spring stack as {@code axonia_app}, the role V109's policy actually binds.
 * The owner-connected slices bypass row-level security by ownership, so every write, read and delete below would pass
 * there whether or not the {@code SubjectScope} it depends on were in force.
 *
 * <p>
 * Extends the person-rooted base for its container and per-role wiring rather than declaring a third dedicated
 * Postgres: the configuration is identical, so the Spring context is the one the other person-rooted role tests cache.
 * That base truncates the person-rooted tables and {@code platform_account} before each test; this class still removes
 * the Organizations and profiles it seeds after each one.
 */
class PlatformAccountRlsTest extends PersonRowsRoleConnectedTestSupport {

    private static final String ORG = "rls-account-org";

    private static final String ENTERPRISE = "rls-account-enterprise";

    @Autowired
    @Qualifier("userProvisioningFilter")
    private FilterRegistrationBean<?> provisioningFilter;

    @Autowired
    private PlatformAccounts platformAccounts;

    @Autowired
    private PersonPurge personPurge;

    @Autowired
    private BrokerPersonalDataExporter exporter;

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @Autowired
    private EnterpriseOnlyMemberships enterpriseOnlyMemberships;

    @BeforeEach
    void registerAHubAndAnEnterprise() throws SQLException {

        asOwner("INSERT INTO organization (id, name, kind, created_at, updated_at) VALUES ('" + ORG
                + "', 'Hub', 'HUB', now(), now()), ('" + ENTERPRISE + "', 'Enterprise', 'ENTERPRISE', now(), now())");
    }

    @AfterEach
    void removeTheAccountsThisClassWrote() throws SQLException {

        SecurityContextHolder.clearContext();
        try (var connection = DriverManager.getConnection(PG.getJdbcUrl(), PG.getUsername(), PG.getPassword());
                var statement = connection.createStatement()) {
            statement.execute("DELETE FROM platform_account WHERE subject LIKE 'rls-account-%'");
            statement.execute(
                    "DELETE FROM identity_user WHERE organization_id IN ('" + ORG + "', '" + ENTERPRISE + "')");
            statement.execute("DELETE FROM organization WHERE id IN ('" + ORG + "', '" + ENTERPRISE + "')");
        }
    }

    @Test
    void aSignInIntoAHubRecordsTheProfileAndTheAccount() throws Exception {

        // given
        signIn(token("rls-account-member").claim("org", ORG).claim("email", "member@example.test").claim("name",
                "Member Person"));

        // when
        filter().doFilter(new MockHttpServletRequest(), new MockHttpServletResponse(), new MockFilterChain());

        // then
        assertThat(ownerRead("rls-account-member")).containsEntry("email", "member@example.test");
        assertThat(countAsOwner("SELECT count(*) FROM identity_user WHERE organization_id = '" + ORG
                + "' AND user_id = 'rls-account-member'")).isOne();
    }

    /** The kind is read as the request's own Organization scope sees it, the way the lifecycle gate reads it. */
    @Test
    void aSignInIntoAnEnterpriseRecordsTheProfileAndNoAccount() throws Exception {

        // given
        signIn(token("rls-account-employee").claim("org", ENTERPRISE).claim("email", "employee@acme.test").claim("name",
                "Employee Person"));

        // when
        filter().doFilter(new MockHttpServletRequest(), new MockHttpServletResponse(), new MockFilterChain());

        // then
        assertThat(countAsOwner("SELECT count(*) FROM platform_account WHERE subject = 'rls-account-employee'"))
                .isZero();
        assertThat(countAsOwner("SELECT count(*) FROM identity_user WHERE organization_id = '" + ENTERPRISE
                + "' AND user_id = 'rls-account-employee'")).isOne();
    }

    /**
     * Both views run with their owner's rights, so they read past identity_user's row-level security. The application
     * role must hold no read of either: V1's default privileges would otherwise hand every tenant a cross-tenant
     * roster.
     */
    @ParameterizedTest
    @ValueSource(strings = {"enterprise_only_membership", "enterprise_identity_without_hub"})
    void theApplicationRoleCannotReadAnEnterpriseBoundaryView(String view) {

        assertThatThrownBy(() -> {
            try (var connection = DriverManager.getConnection(PG.getJdbcUrl(), "axonia_app", "axonia_app");
                    var statement = connection.createStatement()) {
                statement.executeQuery("SELECT count(*) FROM " + view);
            }
        }).isInstanceOf(SQLException.class).hasMessageContaining("permission denied");
    }

    /** V110's and V112's views read as the tenant-discovery role, which holds no grant on identity_user itself. */
    @Test
    void theTenantDiscoveryRoleNamesTheEnterpriseWorkforce() throws Exception {

        // given
        asOwner("INSERT INTO identity_user (organization_id, user_id, display_name, active, scim_id, arrival, "
                + "created_at, updated_at, version) VALUES ('" + ENTERPRISE + "', 'rls-account-staff', 'Staff', true, "
                + "'scim-staff', 'SYNCED', now(), now(), 0), ('" + ENTERPRISE + "', 'rls-account-hubber', 'Hubber', "
                + "true, 'scim-hubber', 'SYNCED', now(), now(), 0), ('" + ORG + "', 'rls-account-hubber', 'Hubber', "
                + "true, 'scim-hubber', 'SYNCED', now(), now(), 0), ('" + ENTERPRISE + "', 'rls-account-leaver', "
                + "'Leaver', false, 'scim-leaver', 'SYNCED', now(), now(), 0)");

        // when
        var everWorkforce = enterpriseOnlyMemberships.subjectsWithAnyEnterpriseIdentity();

        // then
        assertThat(everWorkforce).contains("rls-account-staff", "rls-account-leaver")
                .doesNotContain("rls-account-hubber");
    }

    /** The backfill runs with nobody signed in at all, so its write passes only through the scope it enters itself. */
    @Test
    void aBackfilledAccountIsWrittenWithNobodySignedInAndOnlyOnce() throws Exception {

        // given
        var created = Instant.parse("2025-03-14T10:15:00Z");
        var account = new PlatformAccount("rls-account-known", "known@example.test", "Known Person", created);

        // when
        var first = platformAccounts.recordIfAbsent(account);
        var second = platformAccounts.recordIfAbsent(account);

        // then
        assertThat(first).isTrue();
        assertThat(second).isFalse();
        assertThat(ownerRead("rls-account-known")).containsEntry("email", "known@example.test");
    }

    /** What makes the tests above mean something: the policy is live for this role and refuses a stranger's write. */
    @Test
    @IsolationProbe("platform_account")
    void aSubjectCannotWriteAnotherSubjectsAccount() {

        signIn(token("rls-account-bob"));

        assertThatThrownBy(() -> jdbc.update("INSERT INTO platform_account (subject, email, display_name, "
                + "first_seen_at, last_seen_at) VALUES ('rls-account-alice', 'a@example.test', 'A', now(), now())",
                Map.of())).hasStackTraceContaining("row-level security");
    }

    @Test
    void erasingThePersonDeletesTheirAccount() throws Exception {

        // given
        platformAccounts.recordIfAbsent(
                new PlatformAccount("rls-account-erased", "erased@example.test", "Erased Person", Instant.now()));
        var erasure = PersonErasure.builder().subject("rls-account-erased").surrogateId("erased:rls-account")
                .erasedAt(Instant.now().truncatedTo(ChronoUnit.MILLIS)).build();

        // when - exactly as AccountErasure runs the person-rooted step
        var counts = SubjectScope.runAs("rls-account-erased", () -> personPurge.eraseFrom(erasure));

        // then
        assertThat(counts.deleted()).isGreaterThanOrEqualTo(1);
        assertThat(countAsOwner("SELECT count(*) FROM platform_account WHERE subject = 'rls-account-erased'")).isZero();
    }

    /** ExportPackageWriter runs every exporter inside the Organization's scope, which names no subject. */
    @Test
    void aMemberExportCarriesTheirOwnAccountAndAnOrganizationExportCarriesNone() {

        // given
        platformAccounts.recordIfAbsent(
                new PlatformAccount("rls-account-exported", "exported@example.test", "Exported Person", Instant.now()));

        // when
        var member = OrganizationScope.runAs(ORG,
                () -> exporter.export(new ExportScope.OneMember(ORG, "rls-account-exported")));
        var organization = OrganizationScope.runAs(ORG, () -> exporter.export(new ExportScope.WholeOrganization(ORG)));

        // then
        assertThat(member.payload().get("platform_account")).asInstanceOf(InstanceOfAssertFactories.list(Map.class))
                .singleElement().satisfies(row -> assertThat(row).containsEntry("email", "exported@example.test")
                        .containsEntry("display_name", "Exported Person"));
        assertThat(organization.payload().get("platform_account")).asInstanceOf(InstanceOfAssertFactories.LIST)
                .isEmpty();
    }

    private Filter filter() {

        return provisioningFilter.getFilter();
    }

    private static Jwt.Builder token(String subject) {

        return Jwt.withTokenValue("t").header("alg", "none").subject(subject);
    }

    private static void signIn(Jwt.Builder token) {

        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(token.build()));
    }

    private static Map<String, Object> ownerRead(String subject) throws SQLException {

        try (var connection = DriverManager.getConnection(PG.getJdbcUrl(), PG.getUsername(), PG.getPassword());
                var statement = connection
                        .prepareStatement("SELECT email, display_name FROM platform_account WHERE subject = ?")) {
            statement.setString(1, subject);
            try (var rows = statement.executeQuery()) {
                assertThat(rows.next()).as("an account for %s", subject).isTrue();
                return Map.of("email", rows.getString(1), "display_name", rows.getString(2));
            }
        }
    }
}
