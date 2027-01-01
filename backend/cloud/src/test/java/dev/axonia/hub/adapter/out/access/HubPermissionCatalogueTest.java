package dev.axonia.hub.adapter.out.access;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;

import dev.axonia.access.api.CloudFrontendPermissionCatalog;
import dev.axonia.access.api.Permission;
import dev.axonia.broker.adapter.out.access.SsoPermissions;
import dev.axonia.hub.application.HubKind;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;

@MockitoSettings
class HubPermissionCatalogueTest {

    @Mock
    private HubKind hubKind;

    @InjectMocks
    private HubPermissionCatalogue sut;

    @BeforeEach
    void setUp() {

        lenient().when(hubKind.isHub("rust-hub")).thenReturn(true);
    }

    @Test
    void aHubHoldsTheFifteenPermissionsThatApplyOutsideAnEnterprise() {

        var applicable = sut.applicableTo("rust-hub").orElseThrow();

        assertThat(applicable).doesNotContain(SsoPermissions.READ, SsoPermissions.WRITE, Permission.SCIM_READ,
                Permission.SCIM_WRITE, Permission.COMMUNITY_KIND_READ, Permission.COMMUNITY_KIND_WRITE,
                Permission.ORGANIZATION_EXPORT, Permission.COMMUNITY_CREATE, Permission.HEALTH_READ,
                InvitePermissions.WRITE);
        assertThat(applicable).contains(Permission.ROLE_WRITE, Permission.MEMBER_READ, Permission.LIBRARY_TYPE_READ,
                Permission.SECTION_TYPE_READ, Permission.ORGANIZATION_DELETE, Permission.OWNERSHIP_TRANSFER);
        assertThat(applicable).hasSize(15);
    }

    /**
     * The roundup switch it also governs is enterprise-only, but the organization-wide mail kill switch it absorbs
     * governs hub mail too. Inside a hub this permission simply has one thing to govern instead of two, which is more
     * honest than a second organization-level communication permission a hub could never hold.
     */
    @Test
    void aHubHoldsCommunicationWriteForTheKillSwitchAlone() {

        assertThat(sut.applicableTo("rust-hub").orElseThrow()).contains(Permission.COMMUNICATION_WRITE);
    }

    @Test
    void aHubCuratesItsOwnReactionVocabulary() {

        assertThat(sut.applicableTo("rust-hub").orElseThrow()).contains(Permission.REACTION_READ,
                Permission.REACTION_WRITE);
    }

    @Test
    void anOrganizationThatIsNotAHubIsNotTheHubsToAnswer() {

        assertThat(sut.applicableTo("acme")).isEmpty();
    }

    @Test
    void theFrontendCatalogAgreesOnWhichPermissionsAreEnterpriseOnly() {

        var hub = sut.applicableTo("rust-hub").orElseThrow();

        assertThat(CloudFrontendPermissionCatalog.entries()).allSatisfy(entry -> assertThat(entry.enterpriseOnly()).as(
                "The Cloud's roles matrix and the hub's permission catalogue disagree on whether '%s' is "
                        + "enterprise-only. A hub would be offered a permission it can never hold, or denied one it can",
                entry.code()).isEqualTo(!hub.contains(new Permission(entry.code()))));
    }
}
