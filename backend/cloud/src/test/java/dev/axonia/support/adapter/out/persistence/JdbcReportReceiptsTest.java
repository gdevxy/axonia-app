package dev.axonia.support.adapter.out.persistence;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.test.context.jdbc.Sql;

import dev.axonia.CloudFootprintTestSupport;
import dev.axonia.support.application.ReportContext;
import dev.axonia.support.domain.Blocking;
import dev.axonia.support.domain.ReportCategory;
import dev.axonia.support.domain.ReportReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Extends CloudFootprintTestSupport rather than declaring its own @Import set. Many distinct import sets each add a
 * Spring context, and enough of them exhaust the shared Testcontainers Postgres with a HikariPool timeout that only
 * shows up in the full gate.
 *
 * <p>
 * Cleans up after itself even though it is a {@code @DataJdbcTest}: the subject writes with
 * {@code Propagation.REQUIRES_NEW}, which opens its own transaction and commits it past the slice's rollback. Without
 * this the receipts stay in the shared Postgres for the rest of the run, and every later class reading
 * {@code support_report_receipt} passes or fails on class ordering alone.
 */
@Sql(scripts = {"/sql/cloud-cleanup.sql", "/sql/cleanup.sql"}, executionPhase = Sql.ExecutionPhase.AFTER_TEST_CLASS)
class JdbcReportReceiptsTest extends CloudFootprintTestSupport {

    private static final String ORG = "default";

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @Autowired
    private JdbcReportReceipts receipts;

    private static ReportContext context() {

        return ReportContext.builder().organizationId(ORG).reporterSubject("sub-1").reporterName("Ada Lovelace")
                .reporterEmail("ada@acme.example").permissions(List.of()).page("/events/482").browser("Chrome")
                .buildId("dev").build();
    }

    @Test
    void insertsPendingThenSettlesToAccepted() {

        var reference = ReportReference.of("AX-AAAAAA");

        receipts.recordPending(reference, context(), ReportCategory.INCIDENT, Blocking.CRITICAL);
        assertThat(deliveryOf("AX-AAAAAA")).isEqualTo("PENDING");

        receipts.settle(reference, true);
        assertThat(deliveryOf("AX-AAAAAA")).isEqualTo("ACCEPTED");
    }

    @Test
    void settlesToFailedWhenTheTransportRefused() {

        var reference = ReportReference.of("AX-BBBBBB");

        receipts.recordPending(reference, context(), ReportCategory.INCIDENT, Blocking.MINOR);
        receipts.settle(reference, false);

        assertThat(deliveryOf("AX-BBBBBB")).isEqualTo("FAILED");
    }

    /** The unique constraint is what makes a random reference safe without a read-before-insert. */
    @Test
    void refusesASecondReceiptWithTheSameReference() {

        var reference = ReportReference.of("AX-DDDDDD");
        receipts.recordPending(reference, context(), ReportCategory.INCIDENT, Blocking.CRITICAL);

        assertThatThrownBy(
                () -> receipts.recordPending(reference, context(), ReportCategory.INCIDENT, Blocking.CRITICAL))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }

    /**
     * Settling a reference nothing ever recorded is a no-op, not a failure: the reporter's answer does not hinge on it.
     */
    @Test
    void settleIsANoOpForAReferenceThatWasNeverRecorded() {

        assertThatCode(() -> receipts.settle(ReportReference.of("AX-ZZZZZZ"), true)).doesNotThrowAnyException();
    }

    private String deliveryOf(String reference) {

        return jdbc.queryForObject("SELECT delivery FROM support_report_receipt WHERE reference = :ref",
                Map.of("ref", reference), String.class);
    }
}
