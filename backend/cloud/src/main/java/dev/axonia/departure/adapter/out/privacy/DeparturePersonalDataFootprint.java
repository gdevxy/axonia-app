package dev.axonia.departure.adapter.out.privacy;

import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Component;

import dev.axonia.shared.api.personaldata.Classification;
import dev.axonia.shared.api.personaldata.ColumnFootprint;
import dev.axonia.shared.api.personaldata.DataCategory;
import dev.axonia.shared.api.personaldata.Disposition;
import dev.axonia.shared.api.personaldata.PersonalDataFootprint;
import dev.axonia.shared.api.personaldata.TableFootprint;

/** Who ended a membership is deliberately not recorded, so the row names the person who is out and nobody else. */
@Component
public class DeparturePersonalDataFootprint implements PersonalDataFootprint {

    static final String ORGANIZATION_DEPARTURE = "organization_departure";

    static final String ORGANIZATION_RETURN = "organization_return";

    static final String SUBJECT = "subject";

    @Override
    public List<TableFootprint> tables() {

        return List.of(
                TableFootprint.builder().table(ORGANIZATION_DEPARTURE).category(DataCategory.ACCESS_AND_SECURITY)
                        .personal(List.of(new ColumnFootprint(SUBJECT, Classification.SUBJECT, Disposition.DELETE_ROW)))
                        .notPersonal(
                                Set.of("organization_id", "reason", "departed_at", "identity_pending", "directory_off"))
                        .exportedContext(Set.of("reason", "departed_at", "directory_off")).build(),
                TableFootprint.builder().table(ORGANIZATION_RETURN).category(DataCategory.ACCESS_AND_SECURITY)
                        .personal(List.of(new ColumnFootprint(SUBJECT, Classification.SUBJECT, Disposition.DELETE_ROW)))
                        .notPersonal(Set.of("organization_id", "returned_at")).exportedContext(Set.of("returned_at"))
                        .build());
    }
}
