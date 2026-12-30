package dev.axonia.hub.application;

import java.time.Instant;
import java.util.function.Supplier;

import org.springframework.stereotype.Service;

import dev.axonia.access.api.AuthorizationGate;
import dev.axonia.access.api.Permission;
import dev.axonia.broker.api.IdentityOrganizations;
import dev.axonia.hub.application.port.out.CommunityInviteStore;
import dev.axonia.hub.application.port.out.HubCards;
import dev.axonia.hub.domain.Hub;
import dev.axonia.hub.domain.HubCard;
import dev.axonia.hub.domain.HubVisibility;
import dev.axonia.identity.api.ClaimsReader;
import dev.axonia.organization.api.OrganizationIdGenerator;
import dev.axonia.organization.api.OrganizationKind;
import dev.axonia.organization.api.Organizations;
import dev.axonia.shared.api.error.ConflictException;
import dev.axonia.shared.api.error.NotFoundException;
import dev.axonia.shared.api.tenancy.OrganizationScope;
import dev.axonia.shared.api.text.Slugs;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Hub lifecycle. Create and join are org-agnostic: they authorize on identity alone (any authenticated caller, no org
 * claim required). Create asks Keycloak first and the DB second, so the registry row only exists once the IdP has
 * confirmed the org and the membership. Join is the reverse, because it may be refused. For delete the caller must
 * stand IN the hub (org-scoped token) holding {@link Permission#ORGANIZATION_DELETE}, and the DB purge commits first
 * with the IdP delete second, best-effort. Deliberately NOT @Transactional: the DB half runs in HubProvisioner's own
 * transaction.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class HubService {

    private final IdentityOrganizations identityOrganizations;
    private final HubRegistry hubRegistry;
    private final HubCards hubCards;
    private final HubProvisioner provisioner;
    private final ClaimsReader claimsReader;
    private final AuthorizationGate gate;
    private final Organizations organizations;
    private final CommunityInviteStore inviteStore;
    private final OrganizationIdGenerator idGenerator;

    public Hub create(CreateHubRequest request) {
        var claims = claimsReader.read();
        var id = idGenerator.newId();
        var address = publicAddressFor(request);
        var keycloakOrgId = identityOrganizations.createFreshHubOrganization(id, request.name());
        identityOrganizations.addMember(keycloakOrgId, claims.userId());
        var provision = ProvisionHubRequest.builder().organizationId(id).name(request.name())
                .visibility(request.visibility()).tagline(request.tagline()).publicAddress(address)
                .creatorSubject(claims.userId()).creatorLabel(claims.displayName()).build();
        return Hub.from(OrganizationScope.runAs(id, () -> provisioner.provisionHub(provision)));
    }

    /**
     * A public hub claims a vanity address (checked against public hubs only - RLS exposes them unscoped, so no
     * {@code runAs} is needed); a private hub has none, so two private hubs may share a name. On collision the
     * suggestion is the actual next-free address, not a fixed {@code -2}.
     */
    private String publicAddressFor(CreateHubRequest request) {
        if (request.visibility() != HubVisibility.PUBLIC) {
            return null;
        }
        var address = Slugs.slugify(request.name(), "hub");
        if (hubRegistry.publicAddressTaken(address)) {
            var suggestion = hubRegistry.nextFreePublicAddress(address);
            throw new ConflictException("HUB_ADDRESS_TAKEN",
                    "A community with the address '%s' already exists. Try '%s'.".formatted(address, suggestion));
        }
        return address;
    }

    public Hub join(String id) {
        var claims = claimsReader.read();
        // Unknown, private, and enterprise ids are all "not found" — a private hub's existence must not leak.
        var hub = hubCards.publicCard(id).orElseThrow(() -> new NotFoundException("Hub not found: " + id));
        return Hub.from(
                joined(hub, claims.userId(), () -> provisioner.joinHub(id, claims.userId(), claims.displayName())));
    }

    /**
     * Accept an invite: the org-agnostic mirror of join, but the code is the key, so it opens PRIVATE hubs too. The hub
     * is re-resolved through the CURRENT registry row: an invite minted before a delete-and-reclaim can never open the
     * new tenant (deletion purges invite rows; a non-hub reclaim resolves to nothing here).
     */
    public Hub acceptInvite(String code) {
        var claims = claimsReader.read();
        var invite = inviteStore.findByCode(code).filter(candidate -> candidate.isUsable(Instant.now()))
                .orElseThrow(() -> new NotFoundException("Invite not found"));
        var id = invite.organizationId();
        var hub = OrganizationScope.runAs(id, () -> hubCards.card(id))
                .orElseThrow(() -> new NotFoundException("Invite not found"));
        return Hub.from(joined(hub, claims.userId(),
                () -> provisioner.acceptInvite(invite.id(), id, claims.userId(), claims.displayName())));
    }

    /**
     * Joins locally first and tells the identity provider after, so that somebody refused never becomes a member there.
     * Should that second step fail, joining again repeats it although the local half answers {@code ALREADY_MEMBER}.
     */
    private HubCard joined(HubCard hub, String subject, Supplier<HubCard> localJoin) {
        HubCard card;
        try {
            card = OrganizationScope.runAs(hub.id(), localJoin);
        } catch (ConflictException alreadyMember) {
            addIdentityMember(hub, subject);
            throw alreadyMember;
        }
        addIdentityMember(hub, subject);
        return card;
    }

    private void addIdentityMember(HubCard hub, String subject) {
        identityOrganizations.addMember(identityOrganizations.ensureHubOrganization(hub.id(), hub.name()), subject);
    }

    /**
     * Ends the whole hub in one deliberate act — the 1:1 invariant applied in reverse: the community's end is the hub's
     * end. DB purge first (one transaction), identity provider second, so a failure can only leave the orphan shape
     * creation already tolerates (a Keycloak organization with no local state), never a half-dead local hub. An id that
     * is not the caller's own hub-kind organization is indistinguishable from absent.
     */
    public void delete(String id) {
        var current = organizations.current();
        if (!current.id().equals(id) || current.kind() != OrganizationKind.HUB) {
            throw new NotFoundException("Hub not found: " + id);
        }
        gate.requirePermission(Permission.ORGANIZATION_DELETE);
        provisioner.purgeHub(id);
        deleteIdentityOrganization(id);
    }

    private void deleteIdentityOrganization(String id) {
        try {
            identityOrganizations.deleteHubOrganization(id);
        } catch (RuntimeException ex) {
            log.error("Identity-provider delete failed for hub '{}' — the local purge is committed; "
                    + "the stale identity organization is replaced if the address is reclaimed", id, ex);
        }
    }
}
