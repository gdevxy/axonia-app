package dev.axonia.ring.adapter.out.privacy;

import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Component;

import dev.axonia.shared.api.personaldata.Classification;
import dev.axonia.shared.api.personaldata.ColumnFootprint;
import dev.axonia.shared.api.personaldata.DataCategory;
import dev.axonia.shared.api.personaldata.Disposition;
import dev.axonia.shared.api.personaldata.PersonalDataFootprint;
import dev.axonia.shared.api.personaldata.TableFootprint;

/** A ring is rooted at a person and outlives any one Organization, so this module has no Organization purger. */
@Component
public class RingPersonalDataFootprint implements PersonalDataFootprint {

    static final String PERSON_RING = "person_ring";

    static final String SUBJECT = "subject";

    @Override
    public List<TableFootprint> tables() {

        return List.of(TableFootprint.builder().table(PERSON_RING).category(DataCategory.WHO_YOU_ARE)
                .personal(List.of(new ColumnFootprint(SUBJECT, Classification.SUBJECT, Disposition.DELETE_ROW)))
                .notPersonal(Set.of("ring", "created_at", "updated_at"))
                .exportedContext(Set.of("ring", "created_at", "updated_at")).build());
    }
}
