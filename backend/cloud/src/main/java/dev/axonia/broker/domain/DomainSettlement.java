package dev.axonia.broker.domain;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import lombok.Builder;

/**
 * What the claims and routes of an Organization say about the domains it holds at the identity provider.
 *
 * @param due
 *            the domains to bring in line. Every other one stays as it is
 * @param claimed
 *            every domain the Organization has a claim on, proven or not
 * @param aliasByDomain
 *            the proven domains a connection routes, and the provider that serves each
 * @param leftovers
 *            the providers that a write to a connection may have created before it failed, and that no connection uses.
 *            No other provider is removed
 */
@Builder
public record DomainSettlement(Set<String> due, Set<String> claimed, List<ProvedDomain> proved,
        Map<String, String> aliasByDomain, Set<String> leftovers) {

    public DomainSettlement {
        due = Set.copyOf(due);
        claimed = Set.copyOf(claimed);
        proved = List.copyOf(proved);
        aliasByDomain = Map.copyOf(aliasByDomain);
        leftovers = Set.copyOf(leftovers);
    }

    /** The same, routing only to the providers the Organization has: the identity provider refuses any other. */
    public DomainSettlement servedBy(Set<String> aliases) {

        var served = aliasByDomain.entrySet().stream().filter(route -> aliases.contains(route.getValue()))
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        return new DomainSettlement(due, claimed, proved, served, leftovers);
    }

    /** The domains the Organization should hold, given the ones it holds now. */
    public List<OrganizationDomain> applyTo(String organizationId, List<OrganizationDomain> held) {

        var settled = new LinkedHashMap<String, OrganizationDomain>();
        held.forEach(domain -> settled.put(domain.name(), domain));
        due.forEach(name -> desired(name, settled.get(name)).ifPresentOrElse(domain -> settled.put(name, domain),
                () -> settled.remove(name)));
        return settled.isEmpty()
                ? List.of(OrganizationDomain.placeholderOf(organizationId))
                : List.copyOf(settled.values());
    }

    /** What the Organization holds although it never claimed it: somebody put it there by hand. */
    public List<String> unclaimedAmong(List<OrganizationDomain> held) {

        return held.stream().filter(domain -> !OrganizationDomain.isPlaceholder(domain)).map(OrganizationDomain::name)
                .filter(name -> !claimed.contains(name) && !due.contains(name)).toList();
    }

    private Optional<OrganizationDomain> desired(String name, OrganizationDomain held) {

        return proved.stream().filter(domain -> domain.name().equals(name)).findFirst()
                .flatMap(domain -> Optional.ofNullable(placeOf(name, domain.isProvedByRecord(), held)));
    }

    private OrganizationDomain placeOf(String name, boolean verified, OrganizationDomain held) {

        var alias = aliasByDomain.get(name);
        var place = OrganizationDomain.unrouted(name, verified);
        if (alias == null) {
            return held == null ? null : place;
        }
        return place.routedTo(alias);
    }
}
