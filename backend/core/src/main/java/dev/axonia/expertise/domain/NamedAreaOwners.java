package dev.axonia.expertise.domain;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Which named area each canonical tag belongs to, once stored tags are folded through the community's aliases. When a
 * fold makes two named areas claim one canonical, the one holding it under its own name keeps it, else the lowest id
 * does.
 */
final class NamedAreaOwners {

    private NamedAreaOwners() {
    }

    static Map<String, Long> byCanonicalTag(List<NamedArea> stored, Map<String, String> aliasMap) {

        var ownRows = new HashMap<String, Long>();
        var foldedRows = new HashMap<String, Long>();
        for (var namedArea : stored) {
            for (var tag : namedArea.tags()) {
                var canonical = AliasResolver.canonicalOf(tag, aliasMap);
                var claims = canonical.equals(tag) ? ownRows : foldedRows;
                claims.merge(canonical, namedArea.id(), Math::min);
            }
        }
        var owners = new HashMap<>(foldedRows);
        owners.putAll(ownRows);
        return owners;
    }
}
