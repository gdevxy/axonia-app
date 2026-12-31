package dev.axonia.hub.domain;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;

import dev.axonia.access.api.OwnerBinding;
import dev.axonia.access.api.Permission;
import dev.axonia.access.application.ApplicablePermissions;
import dev.axonia.access.application.GroupBindingApplicability;
import dev.axonia.access.application.KnownPermissions;
import dev.axonia.broker.adapter.out.access.SsoPermissions;
import dev.axonia.community.application.CommunityCountRule;
import dev.axonia.founding.api.FoundingRequest;
import dev.axonia.founding.api.OrganizationFounder;
import dev.axonia.hub.application.HubProvisioner;
import dev.axonia.hub.application.ProvisionHubRequest;
import dev.axonia.organization.application.MemberTally;
import dev.axonia.privacy.application.ExportLabels;
import dev.axonia.privacy.application.MemberDataRights;
import dev.axonia.roundup.application.RoundupAvailability;
import dev.axonia.shared.api.tenancy.OrganizationScope;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The Hub rules reach the open modules through the real context: each open module asks its policy port, the hub module
 * answers for a Community Hub, and an enterprise Organization gets the open module's own default. The unit tests on
 * either side prove each half with the other one stubbed; only a booted context proves the two are joined.
 */
@SpringBootTest
@ActiveProfiles("DEV")
@Sql(scripts = {"/sql/cloud-cleanup.sql", "/sql/cleanup.sql"}, executionPhase = Sql.ExecutionPhase.AFTER_TEST_CLASS)
class HubRulesWiringTest {

    @Autowired
    private HubProvisioner provisioner;

    @Autowired
    private OrganizationFounder founder;

    @Autowired
    private ApplicablePermissions applicablePermissions;

    @Autowired
    private KnownPermissions knownPermissions;

    @Autowired
    private GroupBindingApplicability groupBindingApplicability;

    @Autowired
    private CommunityCountRule communityCountRule;

    @Autowired
    private RoundupAvailability roundupAvailability;

    @Autowired
    private MemberDataRights memberDataRights;

    @Autowired
    private MemberTally memberTally;

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @Autowired
    private ExportLabels exportLabels;

    @Test
    void aHubIsNotOfferedTheEnterpriseOnlyPermissions() {

        var hub = hub("wiring-permissions-hub");
        var enterprise = enterprise("wiring-permissions-enterprise");

        assertThat(OrganizationScope.runAs(hub, () -> applicablePermissions.in(hub)))
                .doesNotContain(SsoPermissions.WRITE).contains(Permission.ROLE_WRITE);
        assertThat(OrganizationScope.runAs(enterprise, () -> applicablePermissions.in(enterprise)))
                .isEqualTo(knownPermissions.all()).contains(SsoPermissions.WRITE);
    }

    @Test
    void aHubHasNoDirectoryGroupsToBind() {

        var hub = hub("wiring-groups-hub");
        var enterprise = enterprise("wiring-groups-enterprise");

        assertThat(OrganizationScope.runAs(hub, () -> groupBindingApplicability.applyIn(hub))).isFalse();
        assertThat(OrganizationScope.runAs(enterprise, () -> groupBindingApplicability.applyIn(enterprise))).isTrue();
    }

    @Test
    void aHubsCommunitiesAreFixedAtItsFounding() {

        var hub = hub("wiring-communities-hub");
        var enterprise = enterprise("wiring-communities-enterprise");

        assertThat(OrganizationScope.runAs(hub, () -> communityCountRule.countFixedAtFounding(hub))).isTrue();
        assertThat(OrganizationScope.runAs(enterprise, () -> communityCountRule.countFixedAtFounding(enterprise)))
                .isFalse();
    }

    @Test
    void aHubIsOfferedNoRoundup() {

        var hub = hub("wiring-roundup-hub");
        var enterprise = enterprise("wiring-roundup-enterprise");

        assertThat(OrganizationScope.runAs(hub, () -> roundupAvailability.in(hub))).isFalse();
        assertThat(OrganizationScope.runAs(enterprise, () -> roundupAvailability.in(enterprise))).isTrue();
    }

    @Test
    void aHubsMembersExerciseTheirOwnDataRights() {

        var hub = hub("wiring-rights-hub");
        var enterprise = enterprise("wiring-rights-enterprise");

        assertThat(OrganizationScope.runAs(hub, () -> memberDataRights.of("anybody").exercisedIn(hub))).isTrue();
        assertThat(OrganizationScope.runAs(hub, () -> memberDataRights.exportedByTheOrganization(hub))).isFalse();
        assertThat(OrganizationScope.runAs(enterprise, () -> memberDataRights.exportedByTheOrganization(enterprise)))
                .isTrue();
    }

    @Test
    void aHubIsCountedByItsJoinsAndAnEnterpriseByItsDirectory() {

        var hub = hub("wiring-tally-hub");
        var enterprise = enterprise("wiring-tally-enterprise");
        OrganizationScope.runAs(hub, () -> provisioner.joinHub(hub, "joiner-" + hub, "Joiner"));
        OrganizationScope.runAs(enterprise, () -> jdbc.update("""
                INSERT INTO identity_user (organization_id, user_id, display_name, email, scim_id, arrival, created_at,
                    updated_at, version)
                VALUES (:org, 'wiring-directory-user', 'Directory User', 'directory@example.test', 'scim-wiring',
                    'SYNCED', now(), now(), 0)
                """, Map.of("org", enterprise)));

        // The hub's directory holds nobody and the enterprise has no counter, so each count can only be its own
        assertThat(OrganizationScope.runAs(hub, () -> memberTally.of(hub))).isEqualTo(2L);
        assertThat(OrganizationScope.runAs(enterprise, () -> memberTally.of(enterprise))).isEqualTo(1L);
    }

    @Test
    void aHubsExportsAreLabelledByItsPublicAddress() {

        var hub = hub("wiring-label-hub", "wiring-label-address");
        var enterprise = enterprise("wiring-label-enterprise");

        assertThat(OrganizationScope.runAs(hub, () -> exportLabels.of(hub))).contains("wiring-label-address");
        assertThat(OrganizationScope.runAs(enterprise, () -> exportLabels.of(enterprise))).isEmpty();
    }

    private String hub(String id) {

        return hub(id, null);
    }

    private String hub(String id, String publicAddress) {

        OrganizationScope.runAs(id,
                () -> provisioner.provisionHub(ProvisionHubRequest.builder().organizationId(id).name("Wiring Hub")
                        .visibility(HubVisibility.PUBLIC).tagline("Hub rules wiring fixture")
                        .publicAddress(publicAddress).creatorSubject("owner-" + id).creatorLabel("Owner").build()));
        return id;
    }

    private String enterprise(String id) {

        OrganizationScope.runAs(id, () -> founder
                .found(new FoundingRequest(id, "Wiring Enterprise", new OwnerBinding.User("owner-" + id, "Owner"))));
        return id;
    }
}
