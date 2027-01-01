package dev.axonia.media.adapter.out.privacy;

import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Component;

import dev.axonia.shared.api.personaldata.DataCategory;
import dev.axonia.shared.api.personaldata.PersonalDataFootprint;
import dev.axonia.shared.api.personaldata.TableFootprint;

/** {@code stored_media_removal} names stored images on their way out by key, and nobody. */
@Component
public class StoredMediaRemovalFootprint implements PersonalDataFootprint {

    @Override
    public List<TableFootprint> tables() {

        return List.of(TableFootprint.builder().table("stored_media_removal").category(DataCategory.ACCESS_AND_SECURITY)
                .personal(List.of()).notPersonal(Set.of("media_key", "organization_id", "requested_at")).build());
    }
}
