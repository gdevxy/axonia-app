package dev.axonia.privacy.application;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;

import dev.axonia.broker.api.IdentityOrganizations;
import dev.axonia.hub.application.CreateHubRequest;
import dev.axonia.hub.application.HubService;
import dev.axonia.hub.domain.HubVisibility;
import dev.axonia.identity.api.spi.IdentityAccounts;
import dev.axonia.identity.api.spi.OrganizationMembershipSource;
import dev.axonia.identity.api.spi.OrganizationMembershipSource.OrganizationMembership;
import dev.axonia.shared.api.personaldata.ExportScope;
import tools.jackson.databind.json.JsonMapper;

import static dev.axonia.privacy.application.ErasureSweepFixtures.authenticateAs;
import static dev.axonia.privacy.application.ErasureSweepFixtures.authenticateAsInOrg;
import static dev.axonia.privacy.application.ExportLeakFixtures.NEIGHBOUR;
import static dev.axonia.privacy.application.ExportLeakFixtures.NEIGHBOUR_EMAIL;
import static dev.axonia.privacy.application.ExportLeakFixtures.NEIGHBOUR_NAME;
import static dev.axonia.privacy.application.ExportLeakFixtures.NEIGHBOUR_SCIM_ID;
import static dev.axonia.privacy.application.ExportLeakFixtures.TARGET;
import static dev.axonia.privacy.application.ExportLeakFixtures.TARGET_EMAIL;
import static dev.axonia.privacy.application.ExportLeakFixtures.TARGET_NAME;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * {@link ExportLeakTest}'s assertions over a Hub-founded fixture, plus the identity tables the broker contributes.
 */
@SpringBootTest
@ActiveProfiles("DEV")
@Sql(scripts = {"/sql/cloud-cleanup.sql", "/sql/cleanup.sql"}, executionPhase = Sql.ExecutionPhase.AFTER_TEST_CLASS)
class CloudExportLeakTest {

    private static final String OWNER = "leak-owner";

    private static final JsonMapper JSON = JsonMapper.builder().build();

    /**
     * Per fixture rather than per class: this test commits its data and each test seeds its own hub, and
     * {@code personal_access_token.token_hash} is globally unique, so a shared literal makes the second test collide
     * with the first one's leftovers.
     */
    private String patHash;

    @Autowired
    private HubService hubService;

    @Autowired
    private DataExport dataExport;

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @MockitoBean
    private OrganizationMembershipSource memberships;

    @MockitoBean
    private IdentityOrganizations identityOrganizations;

    @MockitoBean
    private IdentityAccounts identityAccounts;

    private ExportLeakFixtures fixtures;

    @BeforeEach
    void fixtures() {
        fixtures = new ExportLeakFixtures(jdbc, dataExport);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void aMemberExportCarriesNoOtherMembersSubjectNameOrEmail() {

        // given
        var hubId = seedTwoMembersSharingEverything("Leak Hub");
        var neighbourNeedles = List.of(NEIGHBOUR_NAME, NEIGHBOUR_EMAIL);

        var neighboursOwnPackage = fixtures.packageFor(new ExportScope.OneMember(hubId, NEIGHBOUR));
        assertThat(neighbourNeedles).allSatisfy(needle -> assertThat(neighboursOwnPackage)
                .describedAs("the fixture must plant '%s' before the target's package can prove anything", needle)
                .contains(needle));

        // when
        var targetsPackage = fixtures.packageFor(new ExportScope.OneMember(hubId, TARGET));

        // then
        assertThat(targetsPackage)
                .describedAs("the member's own data must still be there - this withholds, it does not gut the package")
                .contains(TARGET_NAME, TARGET_EMAIL);
        assertThat(neighbourNeedles).allSatisfy(needle -> assertThat(targetsPackage)
                .describedAs("a member's export must carry no other member's identity").doesNotContain(needle));
    }

    /**
     * The assertion that actually holds the line, because it reads the bytes the person downloads rather than what a
     * module declares. A hub id, a Keycloak subject and a SCIM id are all keys into axonia's own systems, and the one
     * file guaranteed to leave the building is the worst place for them. It also carries what
     * {@link #aMemberExportCarriesNoOtherMembersSubjectNameOrEmail} gave up: that test could only assert the
     * neighbour's subject was absent from the target's package while it was present in the neighbour's own, and it is
     * now in neither.
     */
    @Test
    void noExportPackageCarriesATenantIdASubjectOrADirectoryIdentifier() {

        // given
        var hubId = seedTwoMembersSharingEverything("Key Hub");

        // when
        var membersPackage = fixtures.packageFor(new ExportScope.OneMember(hubId, TARGET));
        var organizationsPackage = fixtures.packageFor(new ExportScope.WholeOrganization(hubId));

        // then
        assertThat(membersPackage).doesNotContain(hubId, TARGET, NEIGHBOUR, NEIGHBOUR_SCIM_ID, "directory-id-1a04");
        assertThat(organizationsPackage).doesNotContain(hubId, TARGET, NEIGHBOUR, NEIGHBOUR_SCIM_ID,
                "directory-id-1a04");
    }

    @Test
    void noExportPackageCarriesACredentialDigest() {

        // given
        var hubId = seedTwoMembersSharingEverything("Digest Hub");

        // when
        var membersPackage = fixtures.packageFor(new ExportScope.OneMember(hubId, TARGET));
        var organizationsPackage = fixtures.packageFor(new ExportScope.WholeOrganization(hubId));

        // then
        assertThat(membersPackage).doesNotContain(patHash);
        assertThat(organizationsPackage).doesNotContain(patHash);
    }

    /**
     * A person's identity is held by two modules and still ships as one {@code identity.json}, with the tables it has
     * always carried: the member's and the Organization's carry every identity table, the account included, and a
     * person's own carries the account alone.
     */
    @Test
    void identityJsonCarriesTheSameTablesAtEveryScope() {

        // given
        var hubId = seedTwoMembersSharingEverything("Identity File Hub");
        var everyTable = List.of("identity_user", "personal_access_token", "agent_connection", "directory_group_member",
                "sso_succession_link", "platform_account");

        // when
        var membersTables = identityTablesFor(new ExportScope.OneMember(hubId, TARGET));
        var organizationsTables = identityTablesFor(new ExportScope.WholeOrganization(hubId));
        var personsTables = identityTablesFor(new ExportScope.Person(TARGET));

        // then
        assertThat(membersTables).containsExactlyInAnyOrderElementsOf(everyTable);
        assertThat(organizationsTables).containsExactlyInAnyOrderElementsOf(everyTable);
        assertThat(personsTables).containsExactly("platform_account");
    }

    private List<String> identityTablesFor(ExportScope scope) {

        var identity = fixtures.entriesFor(scope).entrySet().stream()
                .filter(entry -> entry.getKey().endsWith("/identity.json")).map(Map.Entry::getValue).findFirst()
                .orElseThrow(() -> new AssertionError("no identity.json in the " + scope + " export"));
        return JSON.readValue(identity, LinkedHashMap.class).keySet().stream().map(String::valueOf).toList();
    }

    /**
     * Two members of one hub, co-named on the rows where a leak is possible at all: a bookmark whose author is the
     * other one, and action items where proposer and assignee are different people. Plus the target's own credential.
     */
    private String seedTwoMembersSharingEverything(String hubName) {

        when(identityOrganizations.createFreshHubOrganization(any(), any())).thenReturn("kc-org");
        when(identityOrganizations.ensureHubOrganization(any(), any())).thenReturn("kc-org");

        patHash = "leak-pat-digest-" + hubName;

        authenticateAs(OWNER);
        var hubId = hubService.create(new CreateHubRequest(hubName, "Leak fixture", HubVisibility.PUBLIC)).id();
        joinAs(TARGET, hubId, hubName);
        joinAs(NEIGHBOUR, hubId, hubName);
        authenticateAsInOrg(TARGET, hubId);

        fixtures.seedTwoMembers(hubId, patHash);
        return hubId;
    }

    private void joinAs(String userId, String hubId, String hubName) {

        authenticateAs(userId);
        hubService.join(hubId);
        when(memberships.membershipsFor(userId)).thenReturn(List.of(new OrganizationMembership(hubId, hubName)));
    }
}
