package dev.axonia.retired.adapter.out.privacy;

import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;

import dev.axonia.IsolationProbe;
import dev.axonia.PersonRowsRoleConnectedTestSupport;
import dev.axonia.shared.api.personaldata.ErasureCounts;
import dev.axonia.shared.api.personaldata.ExportScope;
import dev.axonia.shared.api.personaldata.PersonErasure;
import dev.axonia.shared.api.tenancy.OrganizationScope;
import dev.axonia.shared.api.tenancy.SubjectScope;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The retired payment tables as {@code axonia_app}, the role their row security binds. */
class RetiredPaymentRlsTest extends PersonRowsRoleConnectedTestSupport {

    private static final String ALICE = "retired-alice";

    private static final String BOB = "retired-bob";

    private static final String SURROGATE = "erased:retired-alice";

    private static final String COMPANY = "retired-company";

    private static final String NEIGHBOUR = "retired-neighbour";

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @Autowired
    private RetiredPaymentPersonDataEraser eraser;

    @Autowired
    private RetiredPaymentPersonalDataExporter exporter;

    @Autowired
    private RetiredPaymentDataPurger purger;

    @BeforeEach
    void seedOnePayingPersonAndTwoPayingCompanies() throws SQLException {

        SecurityContextHolder.clearContext();
        asOwner("INSERT INTO standing (subject, ring, paid_through, renewing, currency, started_at, created_at, "
                + "updated_at) VALUES ('" + ALICE + "', 'GOLD', DATE '2026-09-17', true, 'EUR', now(), now(), now())");
        asOwner("INSERT INTO standing_card (subject, brand, last_four, expiry_month, expiry_year, "
                + "provider_customer_id, created_at, updated_at) VALUES ('" + ALICE
                + "', 'visa', '4242', 12, 2030, 'ctm', now(), now())");
        asOwner("INSERT INTO standing_rate (subject, amount_minor, currency, origin, created_at, updated_at) VALUES ('"
                + ALICE + "', 199, 'EUR', 'OVERRIDE', now(), now())");
        asOwner("INSERT INTO standing_charge (subject, amount_minor, currency, state, idempotency_key, "
                + "provider_transaction_id, term_start, created_at, updated_at) VALUES ('" + ALICE
                + "', 499, 'EUR', 'PAID', '" + ALICE + "-2026-09-17', 'txn', DATE '2026-09-17', now(), now())");
        asOwner("INSERT INTO standing_adjustment (provider_adjustment_id, subject, provider_transaction_id, action, "
                + "status, amount_minor, currency, created_at, updated_at) VALUES ('adj', '" + ALICE
                + "', 'txn', 'refund', 'approved', 299, 'EUR', now(), now())");
        for (var organization : List.of(COMPANY, NEIGHBOUR)) {
            seedPayingCompany(organization);
        }
    }

    @AfterEach
    void removeTheCompanies() throws SQLException {

        SecurityContextHolder.clearContext();
        for (var table : List.of("organization_plan", "organization_usage_day", "billing_payment_method",
                "billing_customer", "billing_transaction")) {
            asOwner("DELETE FROM " + table + " WHERE organization_id IN ('" + COMPANY + "', '" + NEIGHBOUR + "')");
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"standing_charge", "standing_card", "standing_adjustment", "standing_rate"})
    @IsolationProbe("standing_charge")
    @IsolationProbe("standing_card")
    @IsolationProbe("standing_adjustment")
    @IsolationProbe("standing_rate")
    void onePersonsPaymentRowsAreInvisibleToAnother(String table) {

        assertThat(SubjectScope.runAs(ALICE, () -> count(table, "subject", ALICE))).isOne();
        assertThat(SubjectScope.runAs(BOB, () -> count(table, "subject", ALICE))).isZero();
    }

    @Test
    @IsolationProbe("standing")
    void nobodyWritesSomebodyElsesStanding() {

        assertThat(SubjectScope.runAs(BOB, () -> jdbc.update("DELETE FROM standing", Map.of()))).isZero();
        assertThatThrownBy(() -> SubjectScope.runAs(BOB,
                () -> jdbc.update("INSERT INTO standing (subject, ring, paid_through, renewing, currency, "
                        + "started_at, created_at, updated_at) VALUES ('retired-carol', 'GOLD', DATE '2026-09-17', "
                        + "true, 'EUR', now(), now(), now())", Map.of())))
                .hasStackTraceContaining("row-level security");
    }

    @ParameterizedTest
    @ValueSource(strings = {"organization_plan", "organization_usage_day", "billing_payment_method", "billing_customer",
            "billing_transaction"})
    @IsolationProbe("organization_plan")
    @IsolationProbe("organization_usage_day")
    @IsolationProbe("billing_payment_method")
    @IsolationProbe("billing_customer")
    @IsolationProbe("billing_transaction")
    void oneCompanysPaymentRowsAreInvisibleToAnother(String table) {

        assertThat(OrganizationScope.runAs(COMPANY, () -> count(table, "organization_id", COMPANY))).isOne();
        assertThat(OrganizationScope.runAs(NEIGHBOUR, () -> count(table, "organization_id", COMPANY))).isZero();
    }

    @Test
    void anErasedPersonsRowsGoAndTheMoneyStaysUnnamed() throws SQLException {

        // when
        var counts = SubjectScope.runAs(ALICE, () -> eraser.erase(erasureTo(SURROGATE)));

        // then
        assertThat(counts).isEqualTo(new ErasureCounts(3, 0, 2, 0));
        for (var table : List.of("standing", "standing_card", "standing_rate", "standing_charge",
                "standing_adjustment")) {
            assertThat(countAsOwner("SELECT count(*) FROM " + table + " WHERE subject = '" + ALICE + "'")).isZero();
        }
        assertThat(countAsOwner("SELECT count(*) FROM standing_charge WHERE subject = '" + SURROGATE
                + "' AND amount_minor = 499 AND idempotency_key = '" + SURROGATE + "-2026-09-17'")).isOne();
        assertThat(countAsOwner(
                "SELECT count(*) FROM standing_adjustment WHERE subject = '" + SURROGATE + "' AND amount_minor = 299"))
                .isOne();
    }

    /** V66 lets the anonymising write name an erasure surrogate only, so it can forget a payer and never swap one. */
    @Test
    void aChargeCannotBeReassignedToAnotherPerson() {

        assertThatThrownBy(() -> SubjectScope.runAs(ALICE, () -> eraser.erase(erasureTo("mallory"))))
                .hasStackTraceContaining("row-level security");
    }

    @Test
    void thePersonsExportCarriesTheirRowsInsideAnOrganizationsScope() {

        // when
        var actual = OrganizationScope.runAs(COMPANY, () -> exporter.export(new ExportScope.OneMember(COMPANY, ALICE)));

        // then
        assertThat(actual.payload()).hasSize(5)
                .allSatisfy((table, rows) -> assertThat((List<?>) rows).as(table).hasSize(1));
    }

    @Test
    void aClosedCompanyLosesItsPlanCardAndCustomerAndKeepsWhatWasEarned() throws SQLException {

        // when
        OrganizationScope.runAs(COMPANY, () -> purger.purge(COMPANY));

        // then
        assertThat(rowsOf("organization_plan", COMPANY)).isZero();
        assertThat(rowsOf("billing_payment_method", COMPANY)).isZero();
        assertThat(rowsOf("billing_customer", COMPANY)).isZero();
        assertThat(rowsOf("organization_usage_day", COMPANY)).isOne();
        assertThat(rowsOf("billing_transaction", COMPANY)).isOne();
        assertThat(rowsOf("organization_plan", NEIGHBOUR)).isOne();
    }

    private static PersonErasure erasureTo(String surrogate) {

        return PersonErasure.builder().subject(ALICE).surrogateId(surrogate)
                .erasedAt(Instant.parse("2026-08-18T09:00:00Z")).build();
    }

    private static long rowsOf(String table, String organization) throws SQLException {

        return countAsOwner("SELECT count(*) FROM " + table + " WHERE organization_id = '" + organization + "'");
    }

    private Integer count(String table, String column, String value) {

        return jdbc.queryForObject("SELECT count(*) FROM " + table + " WHERE " + column + " = :value",
                Map.of("value", value), Integer.class);
    }

    private static void seedPayingCompany(String organization) throws SQLException {

        asOwner("INSERT INTO organization_plan (organization_id, currency, base_fee_minor, included_communities, "
                + "community_rate_minor, created_at, updated_at) VALUES ('" + organization
                + "', 'CHF', 24900, 1, 9900, now(), now())");
        asOwner("INSERT INTO organization_usage_day (organization_id, usage_date, active_communities, currency, "
                + "base_fee_minor, included_communities, community_rate_minor, recorded_at) VALUES ('" + organization
                + "', DATE '2026-08-09', 1, 'CHF', 24900, 1, 9900, now())");
        asOwner("INSERT INTO billing_payment_method (organization_id, provider_method_id, provider_subscription_id, "
                + "brand, last_four, expiry_month, expiry_year, created_at, updated_at) VALUES ('" + organization
                + "', 'pm', 'sub', 'visa', '4242', 12, 2030, now(), now())");
        asOwner("INSERT INTO billing_customer (organization_id, provider_customer_id, created_at, updated_at) "
                + "VALUES ('" + organization + "', 'ctm-" + organization + "', now(), now())");
        asOwner("INSERT INTO billing_transaction (organization_id, period_start, amount_minor, currency, state, "
                + "idempotency_key, created_at, updated_at) VALUES ('" + organization
                + "', DATE '2026-07-01', 24900, 'CHF', 'PAID', '" + organization + "-2026-07', now(), now())");
    }
}
