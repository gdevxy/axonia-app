package dev.axonia.support.adapter.out.persistence;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.Map;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.support.application.ReportContext;
import dev.axonia.support.application.port.out.ReportReceipts;
import dev.axonia.support.domain.Blocking;
import dev.axonia.support.domain.ReportCategory;
import dev.axonia.support.domain.ReportReference;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Both writes are {@code REQUIRES_NEW} so each commits on its own, whatever the caller is doing. That is what keeps the
 * pending row visible before the outbound call runs and the settlement durable after it, without either sharing a
 * transaction with a five second HTTP request.
 *
 * <p>
 * {@code created_at} is stamped by the application rather than a SQL default, per the repository convention: a
 * database-driven timestamp cannot be controlled from a test and makes any assertion about it a tautology.
 *
 * <p>
 * Public, unlike most adapters in this package: {@link dev.axonia.FootprintTestSupport} imports it by class literal to
 * share one Spring context across every data-subject-rights test, and a class reference used that way must be
 * accessible from outside the package it lives in.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JdbcReportReceipts implements ReportReceipts {

    private final NamedParameterJdbcTemplate jdbc;
    private final Clock clock;

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordPending(ReportReference reference, ReportContext context, ReportCategory category,
            Blocking blocking) {

        var params = new MapSqlParameterSource().addValue("ref", reference.value())
                .addValue("subject", context.reporterSubject()).addValue("org", context.organizationId())
                .addValue("category", category.name()).addValue("blocking", blocking == null ? null : blocking.name())
                .addValue("createdAt", Timestamp.from(clock.instant()));

        jdbc.update("INSERT INTO support_report_receipt (reference, subject_id, organization_id, category, blocking, "
                + "delivery, created_at) "
                + "VALUES (:ref, :subject, :org, :category, :blocking, 'PENDING', :createdAt)", params);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void settle(ReportReference reference, boolean accepted) {

        var updated = jdbc.update("UPDATE support_report_receipt SET delivery = :delivery WHERE reference = :ref",
                Map.of("delivery", accepted ? "ACCEPTED" : "FAILED", "ref", reference.value()));
        if (updated == 0) {
            log.warn("No receipt to settle for reference {}; the reporter's answer is unaffected", reference.value());
        }
    }
}
