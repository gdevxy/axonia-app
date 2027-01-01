package dev.axonia.recognition.adapter.out.privacy;

import java.util.Map;

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import dev.axonia.media.api.StoredMediaRemoval;
import dev.axonia.shared.api.personaldata.OrganizationDataPurger;
import lombok.RequiredArgsConstructor;

/**
 * Removes every recognition row for one organization — hub tenant deletion's recognition slice.
 * {@code contribution_love} cascades from {@code recognized_contribution}, but is also deleted directly as a defensive
 * measure. {@code contribution_reaction} has an {@code ON DELETE CASCADE} into it from {@code reaction_definition}, but
 * is likewise deleted directly first, ahead of its parent, rather than relying on the cascade - the same defensive
 * choice the rest of this purger already makes.
 * <p>
 * The image keys are read before their rows go, and the images follow through {@link StoredMediaRemoval}.
 */
@Component
@RequiredArgsConstructor
public class RecognitionDataPurger implements OrganizationDataPurger {

    private final NamedParameterJdbcTemplate jdbc;
    private final StoredMediaRemoval storedMedia;

    @Override
    public void purge(String organizationId) {

        var params = Map.of("org", organizationId);
        jdbc.update("DELETE FROM recognized_contribution WHERE organization_id = :org", params); // love cascades
        jdbc.update("DELETE FROM contribution_love WHERE organization_id = :org", params);

        var imageKeys = jdbc.queryForList("SELECT image_key FROM reaction_definition WHERE organization_id = :org",
                params, String.class);
        jdbc.update("DELETE FROM contribution_reaction WHERE organization_id = :org", params); // definition cascades
        jdbc.update("DELETE FROM reaction_definition WHERE organization_id = :org", params);
        jdbc.update("DELETE FROM impact_visit WHERE organization_id = :org", params);
        storedMedia.remove(organizationId, imageKeys);
    }
}
