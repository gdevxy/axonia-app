package dev.axonia;

import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import dev.axonia.access.api.Permission;
import dev.axonia.access.application.KnownPermissions;
import dev.axonia.broker.adapter.out.access.SsoPermissions;
import dev.axonia.hub.adapter.out.access.InvitePermissions;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A permission is stored in {@code role_permission} by its code, and a stored code nothing declares grants nothing. A
 * code renamed on both sides of the wire would agree with every mirror test and silently take the permission from every
 * role that holds it, so the Cloud's codes are written down here as the strings its roles hold.
 */
@SpringBootTest
@ActiveProfiles("DEV")
class CloudPermissionCodesTest {

    @Autowired
    private KnownPermissions knownPermissions;

    @Test
    void theCloudsOwnCodesAreStoredInRolesSoTheyNeverChange() {

        // when
        var actual = Stream.of(SsoPermissions.READ, SsoPermissions.WRITE, InvitePermissions.WRITE).map(Permission::code)
                .toList();

        // then
        assertThat(actual).containsExactly("sso:read", "sso:write", "invite:write");
    }

    @Test
    void theCloudKnowsExactlyTheTwentyFivePermissionsItsRolesAreStoredWith() {

        // when
        var actual = knownPermissions.all();

        // then
        assertThat(actual).extracting(Permission::code).containsExactlyInAnyOrder("organization:write",
                "organization:delete", "ownership:transfer", "member:read", "member:write", "role:read", "role:assign",
                "role:write", "scim:read", "scim:write", "community_kind:read", "community_kind:write",
                "library_type:read", "library_type:write", "section_type:read", "section_type:write",
                "community:create", "organization:export", "communication:write", "reaction:read", "reaction:write",
                "health:read", "sso:read", "sso:write", "invite:write");
    }
}
