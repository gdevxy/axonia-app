package dev.axonia.retired.adapter.out.privacy;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import dev.axonia.CloudFootprintTestSupport;
import dev.axonia.shared.api.personaldata.ExportScope;

import static org.assertj.core.api.Assertions.assertThat;

class RetiredPaymentPersonalDataExporterTest extends CloudFootprintTestSupport {

    private static final String ORG = "default";
    private static final String TARGET = "export-target";
    private static final String NEIGHBOUR = "export-neighbour";
    private static final Instant SEEDED_AT = Instant.parse("2026-08-17T00:00:00Z");

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @Autowired
    private RetiredPaymentPersonalDataExporter exporter;

    @Test
    void carriesTheStandingTheCardAndThePersonsOwnCharges() {

        seedStanding(TARGET);
        seedCard(TARGET);
        seedCharge(TARGET);
        seedStanding(NEIGHBOUR);
        seedCharge(NEIGHBOUR);

        var fragment = exporter.export(new ExportScope.OneMember(ORG, TARGET));

        assertThat(fragment.fileName()).isEqualTo("standing.json");
        assertThat(rowsOf(fragment, "standing")).singleElement().satisfies(row -> assertThat(row)
                .containsEntry("subject", TARGET).containsEntry("ring", "GOLD").containsEntry("currency", "EUR"));
        assertThat(rowsOf(fragment, "standing_card")).singleElement()
                .satisfies(row -> assertThat(row).containsEntry("brand", "visa").containsEntry("last_four", "4242"));
        assertThat(rowsOf(fragment, "standing_charge")).singleElement().satisfies(row -> assertThat(row)
                .containsEntry("subject", TARGET).containsEntry("amount_minor", 499L).containsEntry("state", "PAID"));
    }

    /**
     * What a person was charged is theirs, not the tenant's: a standing carries no {@code organization_id} at all and
     * outlives any one hub, so a whole-Organization export must answer with nothing rather than hand an administrator
     * somebody else's purchase.
     */
    @Test
    void anOrganizationScopedExportCarriesNoStandingAtAll() {

        seedStanding(TARGET);
        seedCard(TARGET);
        seedCharge(TARGET);

        var fragment = exporter.export(new ExportScope.WholeOrganization(ORG));

        assertThat(rowsOf(fragment, "standing")).isEmpty();
        assertThat(rowsOf(fragment, "standing_card")).isEmpty();
        assertThat(rowsOf(fragment, "standing_charge")).isEmpty();
    }

    /**
     * The projection is named from the footprint, so a column nobody decided belonged in an export is absent by
     * construction rather than by anybody remembering. The provider's own identifiers on the card, the charge and the
     * adjustment are the clearest of them: they are the plumbing that lets axonia charge the card and reconcile with
     * Paddle, not anything the person asked for - the amount, currency, state and date already say what they paid.
     * {@code idempotency_key} is present rather than withheld - it is a personal column, derived from the person's own
     * subject, and layer 3 requires every one of those to reach the fragment. {@code discount_event_id} is absent from
     * both {@code standing_charge} and {@code standing_rate} for a different reason: it is not withheld, it is replaced
     * by the {@code discount} label {@link #chargeAndRateCarryTheDiscountEventsLabelInstead} covers.
     */
    @Test
    void theProjectionWithholdsWhatTheFootprintNeverOptedIn() {

        seedCharge(TARGET);
        seedCard(TARGET);
        seedAdjustment(TARGET);
        seedRate(TARGET);

        var fragment = exporter.export(new ExportScope.OneMember(ORG, TARGET));

        assertThat(rowsOf(fragment, "standing_charge").getFirst())
                .describedAs("idempotency_key is built out of the subject itself, so it is a key wearing a "
                        + "column's name rather than a fact about the charge")
                .doesNotContainKeys("id", "updated_at", "provider_transaction_id", "discount_event_id",
                        "idempotency_key");
        assertThat(json(fragment)).doesNotContain(TARGET + "-2026-09-17");
        assertThat(rowsOf(fragment, "standing_card").getFirst()).doesNotContainKeys("provider_customer_id",
                "provider_subscription_id");
        assertThat(rowsOf(fragment, "standing_adjustment").getFirst()).doesNotContainKeys("provider_adjustment_id",
                "provider_transaction_id");
        assertThat(rowsOf(fragment, "standing_rate").getFirst()).doesNotContainKeys("discount_event_id");
    }

    /**
     * A raw {@code discount_event_id} means nothing to the person reading their own export, so both tables that carry
     * one join across to the offer that set it and carry its human-readable {@code public_label} in its place, under
     * the {@code discount} label the footprint declares. The join is a {@code LEFT JOIN}, proven by
     * {@link #theProjectionWithholdsWhatTheFootprintNeverOptedIn} carrying a charge and a rate with no event at all.
     */
    @Test
    void chargeAndRateCarryTheDiscountEventsLabelInstead() {

        var eventId = seedDiscountEvent("Launch Week");
        seedChargeWithDiscount(TARGET, eventId);
        seedRateWithDiscount(TARGET, eventId);

        var fragment = exporter.export(new ExportScope.OneMember(ORG, TARGET));

        assertThat(rowsOf(fragment, "standing_charge")).singleElement().satisfies(
                row -> assertThat(row).containsEntry("discount", "Launch Week").doesNotContainKey("discount_event_id"));
        assertThat(rowsOf(fragment, "standing_rate")).singleElement().satisfies(
                row -> assertThat(row).containsEntry("discount", "Launch Week").doesNotContainKey("discount_event_id"));
    }

    private void seedStanding(String subject) {

        jdbc.update("""
                INSERT INTO standing (subject, ring, paid_through, renewing, currency, started_at, created_at,
                                      updated_at)
                VALUES (:subject, 'GOLD', :through, true, 'EUR', :now, :now, :now)
                """,
                Map.of("subject", subject, "through", LocalDate.of(2026, 9, 17), "now", Timestamp.from(SEEDED_AT)));
    }

    private void seedCard(String subject) {

        jdbc.update("""
                INSERT INTO standing_card (subject, brand, last_four, expiry_month, expiry_year,
                                           provider_customer_id, created_at, updated_at)
                VALUES (:subject, 'visa', '4242', 12, 2030, :customer, :now, :now)
                """, Map.of("subject", subject, "customer", "ctm-" + subject, "now", Timestamp.from(SEEDED_AT)));
    }

    private void seedCharge(String subject) {

        jdbc.update("""
                INSERT INTO standing_charge (subject, amount_minor, currency, state, idempotency_key,
                                             provider_transaction_id, term_start, created_at, updated_at)
                VALUES (:subject, 499, 'EUR', 'PAID', :key, :txn, :termStart, :now, :now)
                """, Map.of("subject", subject, "key", subject + "-2026-09-17", "txn", "txn-" + subject, "termStart",
                LocalDate.of(2026, 9, 17), "now", Timestamp.from(SEEDED_AT)));
    }

    private void seedChargeWithDiscount(String subject, long discountEventId) {

        jdbc.update("""
                INSERT INTO standing_charge (subject, amount_minor, currency, state, idempotency_key,
                                             term_start, discount_event_id, created_at, updated_at)
                VALUES (:subject, 249, 'EUR', 'PAID', :key, :termStart, :event, :now, :now)
                """, Map.of("subject", subject, "key", subject + "-2026-09-24", "termStart", LocalDate.of(2026, 9, 24),
                "event", discountEventId, "now", Timestamp.from(SEEDED_AT)));
    }

    private void seedAdjustment(String subject) {

        jdbc.update("""
                INSERT INTO standing_adjustment (provider_adjustment_id, subject, provider_transaction_id, action,
                                                 status, amount_minor, currency, reason, created_at, updated_at)
                VALUES (:id, :subject, :txn, 'refund', 'approved', 499, 'EUR', 'requested', :now, :now)
                """, Map.of("id", "adj-" + subject, "subject", subject, "txn", "txn-" + subject, "now",
                Timestamp.from(SEEDED_AT)));
    }

    private void seedRate(String subject) {

        jdbc.update("""
                INSERT INTO standing_rate (subject, amount_minor, currency, origin, created_at, updated_at)
                VALUES (:subject, 199, 'EUR', 'OVERRIDE', :now, :now)
                """, Map.of("subject", subject, "now", Timestamp.from(SEEDED_AT)));
    }

    private void seedRateWithDiscount(String subject, long discountEventId) {

        jdbc.update("""
                INSERT INTO standing_rate (subject, amount_minor, currency, origin, discount_event_id, created_at,
                                           updated_at)
                VALUES (:subject, 249, 'EUR', 'EVENT', :event, :now, :now)
                """, Map.of("subject", subject, "event", discountEventId, "now", Timestamp.from(SEEDED_AT)));
    }

    private long seedDiscountEvent(String publicLabel) {

        return jdbc.queryForObject("""
                INSERT INTO standing_discount_event (name, public_label, starts_on, ends_on, created_by, created_at,
                                                      updated_at)
                VALUES (:name, :label, :starts, :ends, 'operator', :now, :now)
                RETURNING id
                """, Map.of("name", "launch-week", "label", publicLabel, "starts", LocalDate.of(2026, 9, 1), "ends",
                LocalDate.of(2026, 9, 30), "now", Timestamp.from(SEEDED_AT)), Long.class);
    }
}
