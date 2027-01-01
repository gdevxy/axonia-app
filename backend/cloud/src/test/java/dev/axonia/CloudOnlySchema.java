package dev.axonia;

import java.util.Map;
import java.util.Set;

/**
 * What the Cloud's schema holds beyond the open core's that no closed module's footprint names. Its tables come from
 * the closed footprints; this is the rest, written down so {@link SchemaParityTest} can tell "the Cloud adds this on
 * purpose" from "the two editions have drifted". An entry here is a decision: the object is one the Self-hosted edition
 * runs without.
 */
final class CloudOnlySchema {

    /** Set aside in every facet, so a view's grants and options are the Cloud's too. */
    static final Set<String> VIEWS = Set.of("enterprise_identity_without_hub", "enterprise_only_membership",
            "owned_space");

    /** {@code table.policy}: a policy on an open table that reads a closed one. */
    static final Set<String> POLICIES_ON_OPEN_TABLES = Set.of("organization.organization_public_hub_card_directory");

    /** {@code table.trigger}: a trigger on an open table that only the Cloud runs. */
    static final Set<String> TRIGGERS_ON_OPEN_TABLES = Set.of();

    /** Functions, by name, that only the Cloud runs. */
    static final Set<String> FUNCTIONS = Set.of();

    /** Enum, domain and range types that only the Cloud has. */
    static final Set<String> TYPES = Set.of();

    /** Each registry of one kind of object, under the facet that holds that kind. */
    static final Map<String, Set<String>> BY_FACET = Map.of(SchemaCatalog.VIEWS, VIEWS, SchemaCatalog.POLICIES,
            POLICIES_ON_OPEN_TABLES, SchemaCatalog.TRIGGERS, TRIGGERS_ON_OPEN_TABLES, SchemaCatalog.FUNCTIONS,
            FUNCTIONS, SchemaCatalog.TYPES, TYPES);

    private static final Set<String> ON_A_TABLE = Set.of(SchemaCatalog.POLICIES, SchemaCatalog.TRIGGERS);

    private CloudOnlySchema() {
    }

    /** How a registry names a fact: {@code table.name} for what lives on a table, the object's own name otherwise. */
    static String keyOf(String facet, SchemaFact fact) {

        return ON_A_TABLE.contains(facet) ? fact.owner() + "." + fact.name() : fact.owner();
    }
}
