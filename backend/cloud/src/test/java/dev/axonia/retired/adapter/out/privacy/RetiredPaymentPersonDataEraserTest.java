package dev.axonia.retired.adapter.out.privacy;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import dev.axonia.CloudFootprintTestSupport;
import dev.axonia.shared.api.personaldata.ErasureCounts;
import dev.axonia.shared.api.personaldata.PersonErasure;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The three dispositions the standing footprint declares, exercised against real tables. Connected as the
 * Testcontainers table owner, so this class proves the SQL and the counts and deliberately proves nothing about RLS -
 * an owner bypasses every policy by ownership. {@code RetiredPaymentRlsTest} is where the same eraser is run under
 * {@code axonia_app} with a subject scope actually in force.
 */
class RetiredPaymentPersonDataEraserTest extends CloudFootprintTestSupport {

    private static final String TARGET = "erasure-target";
    private static final String NEIGHBOUR = "erasure-neighbour";
    private static final String SURROGATE = "erased:test-surrogate";
    private static final Instant ERASED_AT = Instant.parse("2026-08-18T09:00:00Z");

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @Autowired
    private RetiredPaymentPersonDataEraser eraser;

    @Test
    void erasureEndsTheStandingAndTakesTheCard() {

        givenStanding(TARGET);
        givenCard(TARGET);

        var counts = eraser.erase(erasureOf(TARGET));

        assertThat(counts.deleted()).isEqualTo(2);
        assertThat(standingsOf(TARGET)).isEmpty();
        assertThat(cardsOf(TARGET)).isEmpty();
    }

    @Test
    void erasureKeepsTheMoneyAndForgetsWhoPaidIt() {

        givenPaidCharge(TARGET, 499L, "EUR");

        var counts = eraser.erase(erasureOf(TARGET));

        assertThat(counts.anonymised()).isEqualTo(1);
        var charge = allCharges().getFirst();
        assertThat(charge).containsEntry("subject", SURROGATE).containsEntry("amount_minor", 499L)
                .containsEntry("currency", "EUR").containsEntry("state", "PAID")
                .containsEntry("provider_transaction_id", "txn-" + TARGET);
        assertThat(charge.get("updated_at")).isEqualTo(Timestamp.from(ERASED_AT));
    }

    /**
     * The half of the anonymisation that reads as infrastructure and is not: the idempotency key is
     * {@code subject + "-" + termStart}, so replacing only the subject would leave the erased person spelled out in
     * full one column to the right, and {@code ErasureSweepTest}'s schema-wide substring sweep is what would find it.
     */
    @Test
    void erasureAlsoRebuildsTheIdempotencyKeyThatSpelledThePersonOut() {

        givenPaidCharge(TARGET, 499L, "EUR");

        eraser.erase(erasureOf(TARGET));

        // The seeded key is the shape StandingCapture actually writes, subject and term run together, so the
        // removal is real rather than a coincidence of a fixture that never named the person to begin with.
        assertThat(allCharges().getFirst()).containsEntry("idempotency_key", SURROGATE + "-2026-09-17");
        assertThat((String) allCharges().getFirst().get("idempotency_key")).doesNotContain(TARGET);
    }

    @Test
    void erasureKeepsTheAdjustmentAndForgetsWhoItBelongedTo() {

        seedStandingWithAdjustment("subject-a", "adj_1", 299);

        eraser.erase(erasureOf("subject-a"));

        var row = readAsOwner(
                "SELECT subject, amount_minor FROM standing_adjustment WHERE provider_adjustment_id = 'adj_1'");
        assertThat(row.get("subject")).isNotEqualTo("subject-a");
        assertThat(row.get("amount_minor")).isEqualTo(299L);
    }

    @Test
    void anotherPersonsStandingChargeAndCardAreLeftAlone() {

        givenStanding(NEIGHBOUR);
        givenCard(NEIGHBOUR);
        givenPaidCharge(NEIGHBOUR, 499L, "EUR");

        var counts = eraser.erase(erasureOf(TARGET));

        assertThat(counts).isEqualTo(ErasureCounts.NONE);
        assertThat(standingsOf(NEIGHBOUR)).hasSize(1);
        assertThat(cardsOf(NEIGHBOUR)).hasSize(1);
        assertThat(allCharges()).singleElement().extracting(row -> row.get("subject")).isEqualTo(NEIGHBOUR);
    }

    private static PersonErasure erasureOf(String subject) {

        return PersonErasure.builder().subject(subject).surrogateId(SURROGATE).erasedAt(ERASED_AT).build();
    }

    private void givenStanding(String subject) {

        jdbc.update("""
                INSERT INTO standing (subject, ring, paid_through, renewing, currency, started_at, created_at,
                                      updated_at)
                VALUES (:subject, 'GOLD', :through, true, 'EUR', :now, :now, :now)
                """, Map.of("subject", subject, "through", LocalDate.of(2026, 9, 17), "now",
                Timestamp.from(Instant.parse("2026-08-17T00:00:00Z"))));
    }

    private void givenCard(String subject) {

        jdbc.update("""
                INSERT INTO standing_card (subject, brand, last_four, expiry_month, expiry_year,
                                           provider_customer_id, created_at, updated_at)
                VALUES (:subject, 'visa', '4242', 12, 2030, :customer, :now, :now)
                """, Map.of("subject", subject, "customer", "ctm-" + subject, "now",
                Timestamp.from(Instant.parse("2026-08-17T00:00:00Z"))));
    }

    private void givenPaidCharge(String subject, long amountMinor, String currency) {

        jdbc.update("""
                INSERT INTO standing_charge (subject, amount_minor, currency, state, idempotency_key,
                                             provider_transaction_id, term_start, created_at, updated_at)
                VALUES (:subject, :amount, :currency, 'PAID', :key, :txn, :termStart, :now, :now)
                """,
                Map.of("subject", subject, "amount", amountMinor, "currency", currency, "key", subject + "-2026-09-17",
                        "txn", "txn-" + subject, "termStart", LocalDate.of(2026, 9, 17), "now",
                        Timestamp.from(Instant.parse("2026-08-17T00:00:00Z"))));
    }

    private List<Map<String, Object>> standingsOf(String subject) {

        return jdbc.queryForList("SELECT subject FROM standing WHERE subject = :subject", Map.of("subject", subject));
    }

    private List<Map<String, Object>> cardsOf(String subject) {

        return jdbc.queryForList("SELECT subject FROM standing_card WHERE subject = :subject",
                Map.of("subject", subject));
    }

    private List<Map<String, Object>> allCharges() {

        return jdbc.queryForList("SELECT * FROM standing_charge ORDER BY id", Map.of());
    }

    private void seedStandingWithAdjustment(String subject, String providerAdjustmentId, long amountMinor) {

        jdbc.update("""
                INSERT INTO standing_adjustment (provider_adjustment_id, subject, provider_transaction_id, action,
                                                 status, amount_minor, currency, created_at, updated_at)
                VALUES (:adjustmentId, :subject, :txn, 'refund', 'approved', :amount, 'EUR', :now, :now)
                """, Map.of("adjustmentId", providerAdjustmentId, "subject", subject, "txn", "txn-" + subject, "amount",
                amountMinor, "now", Timestamp.from(Instant.parse("2026-08-17T00:00:00Z"))));
    }

    /**
     * Connected as the Testcontainers table owner, exactly as {@link #jdbc} always is in this class - named separately
     * only so a call site reads as a deliberate RLS-bypassing read rather than an accident.
     */
    private Map<String, Object> readAsOwner(String sql) {

        return jdbc.queryForMap(sql, Map.of());
    }
}
