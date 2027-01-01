package dev.axonia.hub.application;

import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.access.api.AccessSeeding;
import dev.axonia.access.api.FoundingRoles;
import dev.axonia.access.api.OwnerBinding;
import dev.axonia.community.api.CommunityKindDefaults;
import dev.axonia.community.api.CommunityProvisioning;
import dev.axonia.community.api.ProvisionCommunityRequest;
import dev.axonia.departure.api.Departures;
import dev.axonia.events.api.DefaultSectionTypes;
import dev.axonia.hub.application.port.out.CommunityInviteStore;
import dev.axonia.hub.application.port.out.HubCards;
import dev.axonia.hub.domain.HubCard;
import dev.axonia.knowledge.api.DefaultArtifactTypes;
import dev.axonia.organization.api.OrganizationKind;
import dev.axonia.organization.api.OrganizationRegistry;
import dev.axonia.shared.api.error.ConflictException;
import dev.axonia.shared.api.error.NotFoundException;
import dev.axonia.shared.api.metrics.UsageCounters;
import dev.axonia.shared.api.personaldata.OrganizationDataPurger;
import dev.axonia.shared.api.tenancy.OrganizationScope;
import lombok.RequiredArgsConstructor;

/**
 * The atomic DB half of the hub lifecycle. Each public method opens ONE transaction. The provisioning methods
 * ({@code provisionHub}, {@code joinHub}, {@code acceptInvite}) must be invoked through {@link OrganizationScope#runAs}
 * so the transaction's connection is RLS-scoped to the hub. Keycloak has already confirmed organization and membership
 * before {@code provisionHub} runs, so if that rolls back, no registry state exists and a retry starts clean against an
 * idempotent Keycloak state. The two joins run before Keycloak hears of them, because they may refuse: they take the
 * Organization's membership lock first, then decide on what they read under it. {@code provisionHub} closes by
 * provisioning the hub's single community via {@link CommunityProvisioning#provisionInitial}, which joins this same
 * transaction (default propagation): the hub, its access, its vocabulary, and its one community all commit or roll back
 * together. {@code joinHub} and {@code acceptInvite} both bind the org Member role AND enroll the joiner into the hub's
 * single community in the same transaction (the 1:1 invariant: joining the hub IS joining the community); {@code
 * acceptInvite} additionally consumes one invite use last, so a member never needs one, and a racing last-use accept
 * resolves in the database and takes the join back with the rest of the transaction. {@code purgeHub} is the exception:
 * it runs under the caller's own org-scoped authentication (the caller's token org IS the hub being deleted), so no
 * scope swap is needed.
 */
@Component
@RequiredArgsConstructor
public class HubProvisioner {

    private final HubRegistry hubRegistry;
    private final HubCards hubCards;
    private final AccessSeeding accessSeeder;
    private final CommunityKindDefaults communityKindDefaults;
    private final DefaultArtifactTypes artifactTypeDefaults;
    private final DefaultSectionTypes sectionTypeDefaults;
    private final CommunityProvisioning communityProvisioning;
    private final CommunityInviteStore inviteStore;
    private final List<OrganizationDataPurger> purgers;
    private final UsageCounters usageCounters;
    private final OrganizationRegistry organizations;
    private final Departures departures;

    @Transactional
    public HubCard provisionHub(ProvisionHubRequest request) {
        var id = request.organizationId();
        var hub = hubRegistry
                .register(HubRegistration.builder().id(id).name(request.name()).visibility(request.visibility())
                        .tagline(request.tagline()).publicAddress(request.publicAddress()).build());
        accessSeeder.seedAccess(id, rolesOfAHub(request));
        communityKindDefaults.seedFor(id);
        artifactTypeDefaults.seedFor(id);
        sectionTypeDefaults.seedFor(id);
        communityProvisioning.provisionInitial(ProvisionCommunityRequest.builder().organizationId(id).slug(id)
                .name(request.name()).tagline(request.tagline()).creatorUserId(request.creatorSubject()).build());
        // A hub is an Organization, so it counts on the same series as an enterprise one, with no tag separating
        // them: the metric is named for what was provisioned, not for which of the two paths provisioned it, and a
        // kind tag would be a cardinality decision nobody has yet needed. The community this method just provisioned
        // is deliberately NOT counted as community-created (see CommunityProvisioning): it is 1:1 with the hub, so
        // counting both would make two panels on the business row move in lockstep forever. Deferred, because this
        // method is the transaction.
        usageCounters.recordAfterCommit(UsageCounters.Event.ORGANIZATION_PROVISIONED);
        return hub;
    }

    /** A hub's Owner is the person who created it, and its roles are described as a hub's. */
    private static FoundingRoles rolesOfAHub(ProvisionHubRequest request) {
        return new FoundingRoles(new OwnerBinding.User(request.creatorSubject(), request.creatorLabel()),
                "Full control of this hub", "Baseline hub membership: browse and participate in communities");
    }

    @Transactional
    public HubCard joinHub(String slug, String subject, String subjectLabel) {
        requireOpenTo(slug, subject, hubCards::publicCard, () -> new NotFoundException("Hub not found: " + slug));
        return join(slug, subject, subjectLabel);
    }

    /**
     * Accept = the exact join, then consume one use. A member is answered ALREADY_MEMBER before a use is looked at. The
     * conditional UPDATE re-checks validity inside this transaction, so a racing last use resolves in the database and
     * the loser's join is rolled back.
     */
    @Transactional
    public HubCard acceptInvite(Long inviteId, String slug, String subject, String subjectLabel) {
        requireOpenTo(slug, subject, hubCards::card, LiveInvites::notFound);
        var joined = join(slug, subject, subjectLabel);
        if (!inviteStore.consumeUse(inviteId)) {
            throw LiveInvites.notFound();
        }
        return joined;
    }

    /** Asked again under the lock: since the caller looked, the hub or this person's place in it may have changed. */
    private void requireOpenTo(String slug, String subject, Function<String, Optional<HubCard>> card,
            Supplier<NotFoundException> notOpen) {
        var organization = organizations.lockMembershipIfPresent(slug).orElseThrow(notOpen);
        departures.requireNotRemoved(slug, subject);
        if (organization.kind() != OrganizationKind.HUB || card.apply(slug).isEmpty()) {
            throw notOpen.get();
        }
    }

    /**
     * Somebody who is back may hold a binding already: an instance that knows no departures lets them join without
     * ending theirs.
     */
    private HubCard join(String slug, String subject, String subjectLabel) {
        var isBack = departures.returned(slug, subject);
        if (!accessSeeder.bindMemberIfAbsent(slug, subject, subjectLabel) && !isBack) {
            throw new ConflictException(JoiningInTwoSteps.ALREADY_MEMBER, "Already a member of this hub");
        }
        if (communityProvisioning.enrollJoiner(slug, subject)) {
            hubRegistry.incrementMemberCount(slug);
        }
        return hubCards.card(slug).orElseThrow();
    }

    /**
     * Empties the hub's tenant in one transaction: every module's {@link OrganizationDataPurger} (events before
     * community, per {@code @Order}), then the organization registry row last. Runs under the caller's own org-scoped
     * authentication: the connection's RLS scope is the hub being deleted. A hub that became a company before the lock
     * was granted is not found: a company is deleted in its own way.
     */
    @Transactional
    public void purgeHub(String organizationId) {
        communityProvisioning.hold(organizationId);
        organizations.lockMembershipIfPresent(organizationId).filter(held -> held.kind() == OrganizationKind.HUB)
                .orElseThrow(() -> new NotFoundException("Hub not found: " + organizationId));
        purgers.forEach(purger -> purger.purge(organizationId));
        hubRegistry.delete(organizationId);
    }
}
