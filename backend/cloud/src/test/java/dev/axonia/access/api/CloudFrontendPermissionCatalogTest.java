package dev.axonia.access.api;

import org.junit.jupiter.api.Test;

import dev.axonia.access.api.spi.ClasspathPermissions;
import dev.axonia.broker.adapter.out.access.SsoPermissions;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The Cloud's roles matrix is the open catalog plus the permission group each closed slice contributes, and it must
 * mirror every permission the Cloud's backend knows: the open ones and those its closed modules contribute. The open
 * half alone is held by {@code FrontendPermissionCatalogTest}, against the open edition.
 */
class CloudFrontendPermissionCatalogTest {

    @Test
    void theCloudsRolesMatrixMirrorsEveryPermissionTheCloudKnows() {

        FrontendPermissionCatalog.assertMirrors(CloudFrontendPermissionCatalog.entries(), ClasspathPermissions.known(),
                "the Cloud's roles matrix (" + FrontendPermissionCatalog.CATALOG + " and "
                        + CloudFrontendPermissionCatalog.contributionFiles() + ")");
    }

    @Test
    void theCloudKnowsTheOpenPermissionsAndWhatItsModulesContribute() {

        assertThat(ClasspathPermissions.known()).containsAll(Permission.OPEN)
                .contains(SsoPermissions.READ, SsoPermissions.WRITE).hasSize(Permission.OPEN.size() + 2);
    }

    @Test
    void readsTheGroupOfEverySliceThatContributesOne() {

        assertThat(CloudFrontendPermissionCatalog.contributionFiles())
                .containsExactly("frontend/src/cloud/features/sso/permission-group.ts");
    }
}
