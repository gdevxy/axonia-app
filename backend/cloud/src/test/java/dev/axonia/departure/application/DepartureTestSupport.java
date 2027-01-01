package dev.axonia.departure.application;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import dev.axonia.RoleConnectedTestSupport;
import dev.axonia.access.api.AccessSeeding;
import dev.axonia.access.api.OwnerBinding;
import dev.axonia.broker.api.IdentityOrganizations;
import dev.axonia.broker.application.port.out.ClosingOrganizationAdmin;
import dev.axonia.broker.application.port.out.MemberIdentityLinks;
import dev.axonia.broker.application.port.out.PasswordCredentials;
import dev.axonia.community.api.CommunityKindDefaults;
import dev.axonia.community.api.CommunityProvisioning;
import dev.axonia.community.api.ProvisionCommunityRequest;
import dev.axonia.hub.application.CreateHubRequest;
import dev.axonia.hub.application.HubService;
import dev.axonia.hub.domain.HubVisibility;
import dev.axonia.identity.api.spi.IdentityAccounts;
import dev.axonia.identity.api.spi.OrganizationMembershipSource;
import dev.axonia.identity.application.scim.ScimTokens;
import dev.axonia.shared.api.tenancy.OrganizationScope;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * Companies and hubs with people in them, on the real modules, connected as {@code axonia_app} so that every write is
 * proven under row security. Only the identity provider is a stand-in.
 */
@SpringBootTest
@AutoConfigureMockMvc
public abstract class DepartureTestSupport extends RoleConnectedTestSupport {

    protected static final String OLIVIA = "departure-olivia";
    protected static final String ALICE = "departure-alice";
    protected static final String BOB = "departure-bob";

    @Autowired
    protected NamedParameterJdbcTemplate jdbc;

    @Autowired
    protected HubService hubService;

    @Autowired
    private ScimTokens scimTokens;

    @Autowired
    private AccessSeeding accessSeeding;

    @Autowired
    private CommunityKindDefaults communityKindDefaults;

    @Autowired
    private CommunityProvisioning communityProvisioning;

    @MockitoBean
    protected IdentityOrganizations identityOrganizations;

    @MockitoBean
    protected OrganizationMembershipSource membershipSource;

    @MockitoBean
    protected IdentityAccounts identityAccounts;

    @MockitoBean
    protected MemberIdentityLinks identityLinks;

    @MockitoBean
    protected PasswordCredentials passwords;

    @MockitoBean
    protected ClosingOrganizationAdmin closingOrganizations;

    @BeforeEach
    void theIdentityProviderAnswers() {

        when(identityOrganizations.createFreshHubOrganization(any(), any())).thenReturn("kc-org");
        when(identityOrganizations.ensureHubOrganization(any(), any())).thenReturn("kc-org");
    }

    @BeforeEach
    void oliviaOwnsNothingYet() throws SQLException {

        asOwner("DELETE FROM role_binding WHERE subject_id = '" + OLIVIA + "'");
    }

    @AfterEach
    void signOut() {

        SecurityContextHolder.clearContext();
    }

    /** A company as provisioning makes it, with one community Olivia founded. */
    protected String company() throws SQLException {

        var id = "company-" + UUID.randomUUID();
        asOwner("INSERT INTO organization (id, name, kind, created_at, updated_at) VALUES ('%s', 'Northwind', "
                .formatted(id) + "'ENTERPRISE', now(), now())");
        OrganizationScope.runAs(id, () -> {
            accessSeeding.seedEnterpriseAccess(id, new OwnerBinding.User(OLIVIA, "Olivia"));
            communityKindDefaults.seedFor(id);
            communityProvisioning.provisionInitial(ProvisionCommunityRequest.builder().organizationId(id).slug(id)
                    .name("Backend Guild").creatorUserId(OLIVIA).build());
        });
        profile(id, OLIVIA);
        return id;
    }

    protected String hub(HubVisibility visibility) throws SQLException {

        signInTo(null, OLIVIA);
        var id = hubService.create(new CreateHubRequest("Departure Hub " + UUID.randomUUID(), "Tagline", visibility))
                .id();
        profile(id, OLIVIA);
        return id;
    }

    /** A member with a profile, the Member role and a place in the community. */
    protected void member(String organizationId, String subject) throws SQLException {

        OrganizationScope.runAs(organizationId, () -> {
            accessSeeding.bindMemberIfAbsent(organizationId, subject, subject);
            communityProvisioning.enrollJoiner(organizationId, subject);
        });
        profile(organizationId, subject);
    }

    protected static void profile(String organizationId, String subject) throws SQLException {

        asOwner("INSERT INTO identity_user (organization_id, user_id, display_name, email, scim_id, arrival, "
                + "created_at, updated_at, version) VALUES ('%1$s', '%2$s', '%2$s', '%2$s@example.test', "
                        .formatted(organizationId, subject)
                + "'%s', 'FIRST_SIGN_IN', now(), now(), 0)".formatted(UUID.randomUUID()));
    }

    /** Gives an Organization's directory the key it writes with. */
    protected String directoryKey(String organizationId) {

        return OrganizationScope.runAs(organizationId, () -> scimTokens.generate(organizationId, "directory", null));
    }

    /** A second Owner, bound as granting the role in the product binds one. */
    protected static void owner(String organizationId, String subject) throws SQLException {

        asOwner("INSERT INTO role_binding (organization_id, subject_type, subject_id, role_id, created_at, "
                + "updated_at, version) SELECT organization_id, 'USER', '%s', id, now(), now(), 0 FROM role ".formatted(
                        subject)
                + "WHERE organization_id = '%s' AND name = 'Owner'".formatted(organizationId));
    }

    protected static void signInTo(String organizationId, String subject) {

        var jwt = Jwt.withTokenValue("token-" + subject).header("alg", "none").subject(subject);
        if (organizationId != null) {
            jwt.claim("org", organizationId);
        }
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt.build()));
    }

    protected static long rows(String table, String subjectColumn, String organizationId, String subject)
            throws SQLException {

        return countAsOwner("SELECT count(*) FROM %s WHERE organization_id = '%s' AND %s = '%s'".formatted(table,
                organizationId, subjectColumn, subject));
    }

    protected static long bindings(String organizationId, String subject) throws SQLException {

        return rows("role_binding", "subject_id", organizationId, subject);
    }

    protected static long communities(String organizationId, String subject) throws SQLException {

        return rows("memberships", "user_id", organizationId, subject);
    }

    protected static long departures(String organizationId, String subject, String reason) throws SQLException {

        return countAsOwner(
                "SELECT count(*) FROM organization_departure WHERE organization_id = '%s' ".formatted(organizationId)
                        + "AND subject = '%s' AND reason = '%s'".formatted(subject, reason));
    }

    protected static boolean active(String organizationId, String subject) throws SQLException {

        return countAsOwner("SELECT count(*) FROM identity_user WHERE organization_id = '%s' AND user_id = '%s' "
                .formatted(organizationId, subject) + "AND active") == 1;
    }

    protected long memberCount(String hubId) {

        return OrganizationScope.runAs(hubId,
                () -> jdbc.queryForObject("SELECT member_count FROM hub_card WHERE organization_id = :org",
                        Map.of("org", hubId), Long.class));
    }

    protected static List<String> ownersOf(String organizationId, String... candidates) {

        return List.of(candidates).stream().filter(candidate -> isOwner(organizationId, candidate)).toList();
    }

    private static boolean isOwner(String organizationId, String subject) {

        try {
            return countAsOwner("SELECT count(*) FROM role_binding b JOIN role r ON r.id = b.role_id "
                    + "WHERE b.organization_id = '%s' AND b.subject_id = '%s' AND r.name = 'Owner'"
                            .formatted(organizationId, subject)) > 0;
        } catch (SQLException ex) {
            throw new IllegalStateException(ex);
        }
    }

    protected String hubWithAlice(HubVisibility visibility) throws SQLException {

        var hub = hub(visibility);
        member(hub, ALICE);
        asOwner("UPDATE hub_card SET member_count = 2 WHERE organization_id = '%s'".formatted(hub));
        return hub;
    }
}
