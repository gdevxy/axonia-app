package dev.axonia;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.util.ClassUtils;

import dev.axonia.shared.api.personaldata.PersonalDataExporter;
import dev.axonia.shared.api.personaldata.PersonalDataFootprint;

import static dev.axonia.OpenSeed.ORG;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The data-subject-rights gate over the closed modules, and layer 1 over the union: the open and the closed modules
 * together claim every table in the schema exactly once.
 */
class CloudPersonalDataFootprintTest extends CloudFootprintTestSupport {

    /** Flyway's own bookkeeping. */
    private static final Set<String> UNCLAIMED = Set.of("flyway_schema_history");

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @Autowired
    private List<PersonalDataFootprint> footprints;

    @Autowired
    private List<PersonalDataExporter> exporters;

    @Test
    void everyTableIsClaimedByExactlyOneModule() {

        // given
        var union = new FootprintLayers(jdbc, footprints, exporters);

        // when
        var claimed = union.claimedTables();
        var live = union.liveTables(UNCLAIMED);

        // then
        assertThat(live).describedAs("tables in the schema that no module claims - declare them in that module's "
                + "PersonalDataFootprint, or add them to UNCLAIMED with a reason").isSubsetOf(claimed);
        assertThat(claimed).describedAs("declared tables that no longer exist in the schema").isSubsetOf(live);
        assertThat(union.tablesClaimedTwice()).describedAs("tables claimed by more than one module").isEmpty();
    }

    /**
     * The open layers run over the open support's imports, and the Cloud layers over the closed beans only, so an open
     * footprint or exporter registered here and not there would escape layers 2 and 3 in both halves.
     */
    @Test
    void theOpenFootprintsAndExportersHereAreExactlyTheOnesTheOpenSupportImports() {

        // given
        var openImports = Arrays
                .stream(AnnotationUtils.findAnnotation(FootprintTestSupport.class, Import.class).value())
                .filter(type -> PersonalDataFootprint.class.isAssignableFrom(type)
                        || PersonalDataExporter.class.isAssignableFrom(type))
                .map(Class::getName).collect(Collectors.toCollection(TreeSet::new));

        // when
        var openHere = Stream.concat(footprints.stream(), exporters.stream()).filter(bean -> !ClosedModules.owns(bean))
                .map(bean -> ClassUtils.getUserClass(bean).getName()).collect(Collectors.toCollection(TreeSet::new));

        // then
        assertThat(openHere)
                .as("open footprints and exporters in the Cloud context: register each in "
                        + "FootprintTestSupport, so the open layers see it")
                .containsExactlyInAnyOrderElementsOf(openImports);
    }

    @Test
    void noExportedContextOrLabelNamesAnIdentifier() {

        assertThat(closed().exportedIdentifiers()).describedAs(
                "an export carries facts, not keys - emit a readable label the module joins for, or drop the column")
                .isEmpty();
    }

    @Test
    void theWithheldColumnsAreExactlyTheReviewedOnes() {

        assertThat(closed().withheldColumns()).containsExactlyInAnyOrder("standing_charge.idempotency_key");
    }

    @Test
    void everyColumnOfEveryClaimedTableIsDeclared() {

        closed().assertEveryColumnIsDeclared();
    }

    @Test
    void everyPersonalColumnAppearsInItsModulesExportFragment() {

        seedOneRowPerPersonalTable();

        closed().assertEveryPersonalColumnIsExported();
    }

    @Test
    void noExportFragmentCarriesAColumnItsFootprintWithholds() {

        seedOneRowPerPersonalTable();

        closed().assertNoExportCarriesAWithheldColumn();
    }

    private FootprintLayers closed() {

        return new FootprintLayers(jdbc, footprints.stream().filter(ClosedModules::owns).toList(),
                exporters.stream().filter(ClosedModules::owns).toList());
    }

    private void seedOneRowPerPersonalTable() {

        new OpenSeed(jdbc).seedOpenTables();
        jdbc.update(
                "INSERT INTO community_invite (organization_id, code, created_by, use_count, created_at, "
                        + "updated_at, version) VALUES (:org, 'layer3-code', 'layer3-user', 0, now(), now(), 0)",
                Map.of("org", ORG));
        jdbc.update("INSERT INTO support_report_receipt (reference, subject_id, organization_id, category, "
                + "blocking, delivery, created_at) VALUES ('AX-LAYER3', 'layer3-user', :org, 'INCIDENT', "
                + "'CRITICAL', 'ACCEPTED', now())", Map.of("org", ORG));
        var ssoConnectionId = seedSsoConnection();
        jdbc.update(
                "INSERT INTO sso_succession_link (organization_id, sso_connection_id, user_id, matched_address, "
                        + "matched_by, linked_at, created_at, updated_at, version) VALUES (:org, :ssoConnectionId, "
                        + "'layer3-user', 'layer3-user@example.test', :matchedBy, now(), now(), now(), 0)",
                Map.of("org", ORG, "ssoConnectionId", ssoConnectionId, "matchedBy", "EXACT_ADDRESS"));
        jdbc.update("INSERT INTO platform_account (subject, email, display_name, first_seen_at, last_seen_at) VALUES "
                + "('layer3-user', 'layer3-user@example.test', 'Layer 3 User', now(), now())", Map.of());
        jdbc.update("INSERT INTO organization (id, name, kind, created_at, updated_at) VALUES (:org, 'Layer 3', "
                + "'ENTERPRISE', now(), now()) ON CONFLICT (id) DO NOTHING", Map.of("org", ORG));
        jdbc.update("INSERT INTO organization_departure (organization_id, subject, reason, departed_at) VALUES "
                + "(:org, 'layer3-user', 'LEFT', now())", Map.of("org", ORG));
        jdbc.update("INSERT INTO organization_return (organization_id, subject, returned_at) VALUES "
                + "(:org, 'layer3-user', now())", Map.of("org", ORG));
        jdbc.update("INSERT INTO company_space_notice (organization_id, subject, community_name, created_at) VALUES "
                + "(:org, 'layer3-user', 'Layer 3 Guild', now())", Map.of("org", ORG));
        jdbc.update("INSERT INTO person_ring (subject, ring, created_at, updated_at) VALUES ('layer3-user', 'GOLD', "
                + "now(), now())", Map.of());
        seedStanding();
    }

    /**
     * The person axis. These five tables carry no {@code organization_id} at all - a standing is rooted at a person and
     * outlives any one hub - so they are seeded on the same {@code layer3-user} the rest of the fixture uses and on
     * nothing else. This is ADR-0017's third registration point, the one the ADR does not name.
     */
    private void seedStanding() {

        jdbc.update("INSERT INTO standing (subject, ring, paid_through, renewing, currency, started_at, created_at, "
                + "updated_at) VALUES ('layer3-user', 'GOLD', DATE '2026-09-17', true, 'EUR', now(), now(), now())",
                Map.of());
        jdbc.update("INSERT INTO standing_charge (subject, amount_minor, currency, state, idempotency_key, "
                + "provider_transaction_id, failure_reason, term_start, created_at, updated_at) VALUES "
                + "('layer3-user', 499, 'EUR', 'PAID', 'layer3-user-2026-09-17', 'txn-layer3', NULL, "
                + "DATE '2026-09-17', now(), now())", Map.of());
        jdbc.update("INSERT INTO standing_card (subject, brand, last_four, expiry_month, expiry_year, "
                + "provider_customer_id, provider_subscription_id, created_at, updated_at) VALUES ('layer3-user', "
                + "'visa', '4242', 12, 2030, 'ctm-layer3', 'sub-layer3', now(), now())", Map.of());
        jdbc.update("INSERT INTO standing_adjustment (provider_adjustment_id, subject, provider_transaction_id, "
                + "action, status, amount_minor, currency, reason, created_at, updated_at) VALUES "
                + "('adj-layer3', 'layer3-user', 'txn-layer3', 'refund', 'approved', 499, 'EUR', "
                + "'layer3-reason', now(), now())", Map.of());
        jdbc.update(
                "INSERT INTO standing_rate (subject, amount_minor, currency, origin, note, created_at, "
                        + "updated_at) VALUES ('layer3-user', 199, 'EUR', 'OVERRIDE', 'layer3-note', now(), now())",
                Map.of());
    }

    private Long seedSsoConnection() {

        return jdbc.queryForObject(
                "INSERT INTO sso_connection (organization_id, protocol, display_name, status, email_domains, "
                        + "keycloak_idp_alias, provider, health, created_at, updated_at, version) VALUES (:org, "
                        + "'OIDC', 'Layer 3 Connection', 'ENABLED', 'example.test', 'layer3-connection', "
                        + "'GENERIC_OIDC', 'HEALTHY', now(), now(), 0) RETURNING id",
                Map.of("org", ORG), Long.class);
    }
}
