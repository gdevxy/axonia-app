package dev.axonia.hub.adapter.out.access;

import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Component;

import dev.axonia.access.api.Permission;
import dev.axonia.access.api.spi.PermissionCatalogue;
import dev.axonia.hub.application.HubKind;
import lombok.RequiredArgsConstructor;

/**
 * A hub's permissions: the ones that make sense outside an enterprise tenant, named one by one. Any other permission,
 * open or contributed by a closed module, is never seeded on, offered to, or accepted for a hub, so a new permission is
 * enterprise-only until it is added here.
 *
 * <p>
 * Left out are the SSO/SCIM identity wiring, the community-kind catalog (a hub's community is implicitly always a CoP),
 * starting a community (a hub's one community is born with it, and {@code HubCommunityCountPolicy} refuses another),
 * and the whole-Organization data export (a hub's Owner already gets everything by leaving).
 *
 * <p>
 * {@code communication:write} deliberately applies in a hub even though the roundup half of what it governs does not:
 * the other half is the organization-wide mail kill switch, which governs hub mail too. The reaction permissions apply
 * too: a hub curates its own reaction vocabulary exactly as an enterprise tenant does.
 */
@Component
@RequiredArgsConstructor
class HubPermissionCatalogue implements PermissionCatalogue {

    private static final Set<Permission> IN_A_HUB = Set.of(Permission.ORGANIZATION_WRITE,
            Permission.ORGANIZATION_DELETE, Permission.OWNERSHIP_TRANSFER, Permission.MEMBER_READ,
            Permission.MEMBER_WRITE, Permission.ROLE_READ, Permission.ROLE_ASSIGN, Permission.ROLE_WRITE,
            Permission.LIBRARY_TYPE_READ, Permission.LIBRARY_TYPE_WRITE, Permission.SECTION_TYPE_READ,
            Permission.SECTION_TYPE_WRITE, Permission.COMMUNICATION_WRITE, Permission.REACTION_READ,
            Permission.REACTION_WRITE);

    private final HubKind hubKind;

    @Override
    public Optional<Set<Permission>> applicableTo(String organizationId) {

        return hubKind.isHub(organizationId) ? Optional.of(IN_A_HUB) : Optional.empty();
    }
}
