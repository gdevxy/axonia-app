package dev.axonia.hub.application;

import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.access.api.AccessSeeding;
import dev.axonia.access.api.OrganizationOwners;
import dev.axonia.community.api.Communities;
import dev.axonia.departure.api.Departures;
import dev.axonia.departure.api.Removal;
import dev.axonia.hub.application.port.out.CommunityInviteStore;
import dev.axonia.hub.application.port.out.CompanySpaces;
import dev.axonia.hub.application.port.out.HubCards;
import dev.axonia.hub.domain.CompanySpace;
import dev.axonia.hub.domain.HubCard;
import dev.axonia.organization.api.OrganizationKind;
import dev.axonia.organization.api.OrganizationRegistry;
import dev.axonia.shared.api.error.ForbiddenException;
import dev.axonia.shared.api.error.NotFoundException;
import lombok.Builder;
import lombok.RequiredArgsConstructor;

/**
 * The local half of a conversion, all of it or nothing. The membership lock comes first and everything is read under
 * it, so whoever joins, leaves or deletes at the same time has either finished before or finds a company. Nothing in
 * here waits for the identity provider, and the community's own row is never written: a rename holds that row while it
 * waits for this lock.
 */
@Component
@RequiredArgsConstructor
class ConversionTransaction {

    private final OrganizationRegistry organizations;
    private final OrganizationOwners owners;
    private final CommunityRoster roster;
    private final Communities communities;
    private final Departures departures;
    private final HubCards hubCards;
    private final HubRegistry hubRegistry;
    private final CommunityInviteStore invites;
    private final AccessSeeding access;
    private final CompanySpaces companySpaces;
    private final CompanyNotices notices;

    @Transactional(readOnly = true)
    public ConversionPreview preview(String community) {

        var visibility = hubCards.card(community).map(HubCard::visibility).orElseThrow(() -> notFound(community));
        return new ConversionPreview(communities.getBySlug(community).name(), visibility, roster.of(community));
    }

    @Transactional
    public Converted convert(Conversion conversion) {

        var id = conversion.community();
        organizations.lockMembershipIfPresent(id).filter(held -> held.kind() == OrganizationKind.HUB)
                .orElseThrow(() -> notFound(id));
        if (!owners.callerHoldsOwnerRole(id)) {
            throw new ForbiddenException("Only an Owner can turn a community into a company.");
        }
        var members = requireAllSeen(conversion);
        var out = endMemberships(conversion, members);
        var community = communities.getBySlug(id);
        invites.deleteAll(id);
        hubRegistry.becomeCompany(id, conversion.name());
        access.completeEnterpriseAccess(id);
        companySpaces.add(id, CompanySpace.OPENED_BY_A_PERSON);
        notices.announce(id,
                members.stream().filter(
                        Predicate.not(conversion.removed()::contains).and(Predicate.not(conversion.caller()::equals)))
                        .toList(),
                community.name());
        return new Converted(new OpenedCompany(id, conversion.name(), community.slug()), out);
    }

    /** Somebody who left since does not matter: nobody comes along whom the Owner had not seen. */
    private Set<String> requireAllSeen(Conversion conversion) {

        var members = roster.of(conversion.community());
        var subjects = members.stream().map(CommunityMember::userId).collect(Collectors.toUnmodifiableSet());
        if (!subjects.stream()
                .allMatch(subject -> conversion.seen().contains(subject) || conversion.caller().equals(subject))) {
            throw new MembersChangedException(members);
        }
        return subjects;
    }

    /**
     * Ends the memberships of whoever was marked, also when they have left by themselves since, and of whoever only the
     * identity provider still lists. Nothing is recorded about an id that never belonged here. One after another in a
     * fixed order, as everybody does who holds locks of several people at once.
     */
    private List<String> endMemberships(Conversion conversion, Set<String> members) {

        var id = conversion.community();
        var removed = conversion.removed().stream()
                .filter(subject -> members.contains(subject) || departures.isOut(id, subject)).sorted().toList();
        removed.forEach(subject -> departures.removeUntold(Removal.builder().organizationId(id).subject(subject)
                .removedBy(conversion.caller()).resetInvites(false).build()));
        var leftOver = conversion
                .knownToIdentityProvider().stream().filter(subject -> !members.contains(subject)
                        && !removed.contains(subject) && !conversion.caller().equals(subject))
                .distinct().sorted().toList();
        leftOver.forEach(subject -> departures.leaveUntold(id, subject));
        return Stream.concat(removed.stream(), leftOver.stream()).toList();
    }

    private static NotFoundException notFound(String community) {

        return new NotFoundException("Community not found: " + community);
    }

    /** {@code knownToIdentityProvider} was read before the lock, and decides about nobody who is a member by now. */
    @Builder
    record Conversion(String community, String name, String caller, Set<String> seen, Set<String> removed,
            List<String> knownToIdentityProvider) {
    }

    /** {@code out} is whoever the identity provider has to hear about. */
    record Converted(OpenedCompany company, List<String> out) {
    }
}
