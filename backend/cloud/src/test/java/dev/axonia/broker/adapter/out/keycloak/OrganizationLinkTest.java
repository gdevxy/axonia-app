package dev.axonia.broker.adapter.out.keycloak;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Only the link provisioning writes counts as managed: {@code MANAGED} with auto-membership. Keycloak 26.8 defaults a
 * link created through the admin API to {@code UNMANAGED}, so anything short of both settings is a link nobody wrote.
 */
class OrganizationLinkTest {

    @Test
    void readsEveryLinkOnTheProvider() {

        // given
        var provider = Map.<String, Object>of("organizationLinks",
                List.of(Map.of("organizationId", "org-1", "autoMembership", true, "membershipType", "MANAGED"),
                        Map.of("organizationId", "org-2", "autoMembership", false, "membershipType", "UNMANAGED")));

        // when
        var links = OrganizationLink.of(provider);

        // then
        assertThat(links).containsExactly(new OrganizationLink("org-1", true, "MANAGED"),
                new OrganizationLink("org-2", false, "UNMANAGED"));
    }

    @Test
    void aProviderWithoutALinksListHasNoLinks() {

        assertThat(OrganizationLink.of(Map.of())).isEmpty();
        assertThat(OrganizationLink.of(Map.of("organizationLinks", "org-1"))).isEmpty();
    }

    @Test
    void anEntryThatIsNotAnObjectIsSkipped() {

        // when
        var links = OrganizationLink
                .of(Map.of("organizationLinks", List.of("org-1", Map.of("organizationId", "org-1"))));

        // then - the missing settings read as no auto-membership and no membership type at all
        assertThat(links).singleElement().satisfies(link -> {
            assertThat(link.organizationId()).isEqualTo("org-1");
            assertThat(link.autoMembership()).isFalse();
            assertThat(link.isManaged()).isFalse();
        });
    }

    @Test
    void isManagedOnlyWithBothSettingsProvisioningWrites() {

        assertThat(new OrganizationLink("org-1", true, "MANAGED").isManaged()).isTrue();
        assertThat(new OrganizationLink("org-1", false, "MANAGED").isManaged()).isFalse();
        assertThat(new OrganizationLink("org-1", true, "UNMANAGED").isManaged()).isFalse();
    }

    @Test
    void theSettingsProvisioningWritesAreTheOnesThatCountAsManaged() {

        // when
        var written = new OrganizationLink("org-1",
                Boolean.TRUE.equals(OrganizationLink.MANAGED_SETTINGS.get("autoMembership")),
                (String) OrganizationLink.MANAGED_SETTINGS.get("membershipType"));

        // then
        assertThat(written.isManaged()).isTrue();
    }
}
