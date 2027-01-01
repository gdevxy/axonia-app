package dev.axonia.media.adapter.out.privacy;

import java.util.Map;

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import dev.axonia.media.api.StoredMediaRemoval;
import dev.axonia.shared.api.personaldata.OrganizationDataPurger;
import lombok.RequiredArgsConstructor;

/** Removes a closed tenant's composed hero thumbnails, each with its stored image. */
@Component
@RequiredArgsConstructor
public class HeroThumbnailPurger implements OrganizationDataPurger {

    private final NamedParameterJdbcTemplate jdbc;
    private final StoredMediaRemoval storedMedia;

    @Override
    public void purge(String organizationId) {

        var params = Map.of("org", organizationId);
        storedMedia.remove(organizationId, jdbc.queryForList(
                "SELECT media_key FROM hero_thumbnail WHERE organization_id = :org", params, String.class));
        jdbc.update("DELETE FROM hero_thumbnail WHERE organization_id = :org", params);
    }
}
