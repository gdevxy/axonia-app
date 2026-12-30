package dev.axonia.support.adapter.out.privacy;

import java.util.Map;

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.shared.api.personaldata.ErasureCounts;
import dev.axonia.shared.api.personaldata.MemberDataEraser;
import dev.axonia.shared.api.personaldata.MemberErasure;
import lombok.RequiredArgsConstructor;

/**
 * A receipt exists only to describe one person's submission, so it goes with them outright rather than being
 * anonymised: nobody else's history depends on it and no aggregate counts it.
 *
 * <p>
 * Rows the member merely appears on as {@code filed_by_subject_id} are untouched. That column names an axonia operator,
 * not a member, and an operator is not a data subject of this regime.
 */
@Component
@RequiredArgsConstructor
public class SupportMemberDataEraser implements MemberDataEraser {

    private final NamedParameterJdbcTemplate jdbc;

    @Override
    @Transactional
    public ErasureCounts erase(MemberErasure erasure) {

        var deleted = jdbc.update(
                "DELETE FROM support_report_receipt WHERE organization_id = :org AND subject_id = :user",
                Map.of("org", erasure.organizationId(), "user", erasure.userId()));
        return new ErasureCounts(deleted, 0, 0, 0);
    }
}
