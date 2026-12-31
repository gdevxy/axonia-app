package dev.axonia.broker.adapter.out.access;

import java.util.List;

import org.springframework.stereotype.Component;

import dev.axonia.access.api.spi.ClaimedGroupsPolicy;
import dev.axonia.broker.application.OrganizationAliases;
import lombok.RequiredArgsConstructor;

/**
 * A group counts only in the Organization whose connection asserted it.
 *
 * <p>
 * axonia's Keycloak extension writes each group as {@code alias:group}, after the identity provider it was imported
 * through. An alias never contains the separator, so the first one ends it and a group may contain others.
 */
@Component
@RequiredArgsConstructor
class ConnectionGroupsPolicy implements ClaimedGroupsPolicy {

    private static final char SEPARATOR = ':';

    private final OrganizationAliases organizationAliases;

    @Override
    public List<String> counting(String organizationId, List<String> claimed) {

        if (claimed.isEmpty()) {
            return List.of();
        }
        var aliases = organizationAliases.of(organizationId);
        return claimed.stream().filter(group -> aliases.contains(aliasOf(group)))
                .map(group -> group.substring(group.indexOf(SEPARATOR) + 1)).distinct().toList();
    }

    /** Blank for a group naming no provider, which is nobody's alias. */
    private static String aliasOf(String group) {
        return group.substring(0, Math.max(0, group.indexOf(SEPARATOR)));
    }
}
