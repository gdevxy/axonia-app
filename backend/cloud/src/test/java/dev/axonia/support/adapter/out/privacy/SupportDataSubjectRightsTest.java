package dev.axonia.support.adapter.out.privacy;

import java.util.HashMap;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import dev.axonia.CloudFootprintTestSupport;
import dev.axonia.shared.api.personaldata.Classification;
import dev.axonia.shared.api.personaldata.Disposition;
import dev.axonia.shared.api.personaldata.ExportScope;
import dev.axonia.shared.api.personaldata.MemberErasure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

class SupportDataSubjectRightsTest extends CloudFootprintTestSupport {

    private static final String ORG = "default";
    private static final String MEMBER = "member-filing";
    private static final String NEIGHBOUR = "member-not-filing";
    private static final String OPERATOR = "axonia-operator";

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @Autowired
    private SupportPersonalDataFootprint footprint;

    @Autowired
    private SupportPersonalDataExporter exporter;

    @Autowired
    private SupportMemberDataEraser eraser;

    private void seedReceipt(String reference, String subject, String filedBy) {

        var params = new HashMap<String, Object>();
        params.put("ref", reference);
        params.put("subject", subject);
        params.put("org", ORG);
        params.put("filedBy", filedBy);
        jdbc.update("INSERT INTO support_report_receipt (reference, subject_id, organization_id, category, blocking, "
                + "delivery, filed_by_subject_id, created_at) VALUES (:ref, :subject, :org, 'INCIDENT', 'CRITICAL', "
                + "'ACCEPTED', :filedBy, now())", params);
    }

    @Test
    void declaresTheOperatorColumnAsRetainedSoNoExportCarriesIt() {

        var table = footprint.table("support_report_receipt");

        assertThat(table.personal()).extracting(column -> column.column(), column -> column.disposition())
                .containsExactlyInAnyOrder(tuple("subject_id", Disposition.DELETE_ROW),
                        tuple("filed_by_subject_id", Disposition.RETAIN));
        assertThat(table.exportedColumns()).doesNotContain("filed_by_subject_id");
        assertThat(table.personal()).allMatch(column -> column.classification() == Classification.SUBJECT);
    }

    @Test
    void exportsTheMembersOwnReceiptsAndNobodyElses() {

        seedReceipt("AX-AAAAAA", MEMBER, null);
        seedReceipt("AX-BBBBBB", NEIGHBOUR, null);

        var fragment = exporter.export(new ExportScope.OneMember(ORG, MEMBER));

        assertThat(rowsOf(fragment, "support_report_receipt")).hasSize(1);
        assertThat(json(fragment)).contains("AX-AAAAAA").doesNotContain("AX-BBBBBB");
    }

    /**
     * The operator's identity must not reach a member's export even on a row the member does own: an older row may have
     * been filed by somebody else, and Art. 15(4) is explicit that answering one person's access request must not hand
     * over another identified person's data.
     */
    @Test
    void withholdsTheOperatorFromTheMembersOwnExportedRow() {

        seedReceipt("AX-CCCCCC", MEMBER, OPERATOR);

        var fragment = exporter.export(new ExportScope.OneMember(ORG, MEMBER));

        assertThat(json(fragment)).contains("AX-CCCCCC").doesNotContain(OPERATOR);
    }

    @Test
    void erasureDeletesTheMembersReceiptsAndLeavesTheNeighboursStanding() {

        seedReceipt("AX-DDDDDD", MEMBER, null);
        seedReceipt("AX-EEEEEE", NEIGHBOUR, null);

        var counts = eraser.erase(MemberErasure.builder().organizationId(ORG).userId(MEMBER).surrogateId("surrogate-1")
                .erasedAt(java.time.Instant.parse("2026-07-30T10:00:00Z")).build());

        assertThat(counts.deleted()).isEqualTo(1);
        assertThat(references()).containsExactly("AX-EEEEEE");
    }

    /**
     * {@code filed_by_subject_id} names an axonia operator, not the member: an operator is not a data subject of this
     * regime, so being named on somebody else's receipt as the one who filed it on their behalf is not a reason to
     * delete that receipt. This guards against a future widening of the eraser's {@code WHERE} clause to also match
     * {@code filed_by_subject_id}, which would pass every other test here while silently deleting an operator's own
     * traceability row.
     */
    @Test
    void erasureLeavesUntouchedARowWhereTheMemberIsOnlyTheFilingOperator() {

        seedReceipt("AX-HHHHHH", NEIGHBOUR, MEMBER);

        var counts = eraser.erase(MemberErasure.builder().organizationId(ORG).userId(MEMBER).surrogateId("surrogate-1")
                .erasedAt(java.time.Instant.parse("2026-07-30T10:00:00Z")).build());

        assertThat(counts.deleted()).isZero();
        assertThat(references()).containsExactly("AX-HHHHHH");
    }

    private List<String> references() {

        return jdbc.queryForList("SELECT reference FROM support_report_receipt ORDER BY reference", java.util.Map.of(),
                String.class);
    }
}
