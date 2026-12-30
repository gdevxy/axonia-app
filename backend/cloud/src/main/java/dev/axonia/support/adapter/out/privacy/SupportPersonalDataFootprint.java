package dev.axonia.support.adapter.out.privacy;

import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Component;

import dev.axonia.shared.api.personaldata.Classification;
import dev.axonia.shared.api.personaldata.ColumnFootprint;
import dev.axonia.shared.api.personaldata.DataCategory;
import dev.axonia.shared.api.personaldata.Disposition;
import dev.axonia.shared.api.personaldata.PersonalDataFootprint;
import dev.axonia.shared.api.personaldata.TableFootprint;

/**
 * Two subjects on one table, and they are not the same kind of person. {@code subject_id} is the member who filed the
 * report: their row, deleted with them. {@code filed_by_subject_id} is somebody at axonia who filed it for them, on
 * rows written before every report became the member's own. Nothing writes it any more; it is personal data outside the
 * member data-subject regime entirely, so it is RETAIN and never exported.
 *
 * <p>
 * The table deliberately holds no {@code PERSONAL_CONTENT} column: the report prose lives only in the mail and the
 * issue it becomes. That is a boundary of this gate rather than a gap in it, and it is recorded as such in the design.
 */
@Component
public class SupportPersonalDataFootprint implements PersonalDataFootprint {

    static final String TABLE = "support_report_receipt";

    @Override
    public List<TableFootprint> tables() {

        return List.of(TableFootprint.builder().table(TABLE).category(DataCategory.WHEN_YOU_CONTACT_US)
                .personal(List.of(new ColumnFootprint("subject_id", Classification.SUBJECT, Disposition.DELETE_ROW),
                        new ColumnFootprint("filed_by_subject_id", Classification.SUBJECT, Disposition.RETAIN)))
                .notPersonal(
                        Set.of("id", "reference", "organization_id", "category", "blocking", "delivery", "created_at"))
                .exportedContext(Set.of("reference", "category", "blocking", "delivery", "created_at")).build());
    }
}
