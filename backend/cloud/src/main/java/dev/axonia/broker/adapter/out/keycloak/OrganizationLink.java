package dev.axonia.broker.adapter.out.keycloak;

import java.util.List;
import java.util.Map;

/**
 * The link between an identity provider and one Keycloak Organization, as the provider's {@code organizationLinks}
 * reports it.
 *
 * <p>
 * Keycloak 26.8 made the link many-to-many and gave it settings of its own, replacing the single {@code organizationId}
 * a provider used to carry. A link created through the admin API defaults to {@code UNMANAGED}, while 26.8's migration
 * records every link that existed before it as {@code MANAGED} with auto-membership - which is what every link was
 * before the setting existed. Provisioning therefore writes {@code MANAGED} explicitly, so a connection saved after the
 * upgrade treats its members exactly as one saved before it: a member arriving through it joins the Organization as a
 * managed member, and is sent back to that provider on their next sign-in.
 */
record OrganizationLink(String organizationId, boolean autoMembership, String membershipType) {

    static final String MANAGED = "MANAGED";

    /** The body that turns a link into the one provisioning writes. */
    static final Map<String, Object> MANAGED_SETTINGS = Map.of("autoMembership", true, "membershipType", MANAGED);

    boolean isManaged() {
        return autoMembership && MANAGED.equals(membershipType);
    }

    /** Every link on an identity provider representation. */
    static List<OrganizationLink> of(Map<String, Object> identityProvider) {
        if (!(identityProvider.get("organizationLinks") instanceof List<?> list)) {
            return List.of();
        }
        return list.stream().filter(Map.class::isInstance).map(Map.class::cast).map(OrganizationLink::parsed).toList();
    }

    private static OrganizationLink parsed(Map<?, ?> link) {
        return new OrganizationLink(String.valueOf(link.get("organizationId")),
                Boolean.TRUE.equals(link.get("autoMembership")), String.valueOf(link.get("membershipType")));
    }
}
