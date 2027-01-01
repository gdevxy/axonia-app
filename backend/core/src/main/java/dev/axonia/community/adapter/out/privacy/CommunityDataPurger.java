package dev.axonia.community.adapter.out.privacy;

import java.util.Map;

import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import dev.axonia.media.api.StoredMediaRemoval;
import dev.axonia.shared.api.personaldata.OrganizationDataPurger;
import lombok.RequiredArgsConstructor;

/**
 * Removes every community row for one organization — hub tenant deletion's community slice. Runs after the events
 * purger ({@code @Order}) because events tables hold FKs into {@code communities}. Stored look-and-feel media (badge,
 * hero) is deleted best-effort: a storage failure is logged, never fatal — orphaned blobs are acceptable residue,
 * missing tenant rows are not.
 */
@Component
@Order(CommunityDataPurger.PURGE_ORDER)
@RequiredArgsConstructor
public class CommunityDataPurger implements OrganizationDataPurger {

    public static final int PURGE_ORDER = 20;

    private final NamedParameterJdbcTemplate jdbc;
    private final StoredMediaRemoval storedMedia;

    @Override
    public void purge(String organizationId) {

        var params = Map.of("org", organizationId);
        deleteStoredMedia(params);
        jdbc.update("DELETE FROM community_chat_destination WHERE organization_id = :org", params);
        jdbc.update("DELETE FROM memberships WHERE organization_id = :org", params);
        jdbc.update("DELETE FROM communities WHERE organization_id = :org", params);
        jdbc.update("DELETE FROM community_kind WHERE organization_id = :org", params);
    }

    private void deleteStoredMedia(Map<String, String> params) {

        storedMedia.afterCommit(jdbc.queryForList("""
                SELECT badge_key FROM communities WHERE organization_id = :org AND badge_key IS NOT NULL
                UNION ALL
                SELECT hero_key FROM communities WHERE organization_id = :org AND hero_key IS NOT NULL
                """, params, String.class));
    }
}
