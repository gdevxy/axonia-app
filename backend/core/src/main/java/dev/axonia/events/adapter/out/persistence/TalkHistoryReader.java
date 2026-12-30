package dev.axonia.events.adapter.out.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.events.api.SessionTalks;
import dev.axonia.events.api.TalkHistory;
import lombok.RequiredArgsConstructor;

/**
 * Reads a community's whole history in one statement, one row per talk. The section, slot and tag tables carry no
 * organization and are reached only through the scoped session.
 */
@Component
@RequiredArgsConstructor
class TalkHistoryReader implements TalkHistory {

    private static final String SQL = """
            SELECT cs.id, NULLIF(btrim(cs.title), '') AS title, cs.scheduled_at, cs.status = 'HELD' AS held,
                   {over} AS over, talk.tags, series.time_zone AS series_time_zone
              FROM community_session cs
              LEFT JOIN event_series series ON series.id = cs.series_id
              LEFT JOIN LATERAL (
                  SELECT sl.id, ARRAY(SELECT tt.tag FROM topic_tag tt WHERE tt.topic_id = sl.topic_id
                                      UNION
                                      SELECT st.tag FROM event_slot_tag st WHERE st.slot_id = sl.id) AS tags
                    FROM event_section sec
                    JOIN event_slot sl ON sl.section_id = sec.id
                   WHERE sec.session_id = cs.id
                     AND (EXISTS (SELECT 1 FROM event_slot_presenter sp WHERE sp.slot_id = sl.id)
                          OR cs.status = 'HELD'
                             AND (sl.topic_id IS NOT NULL OR btrim(coalesce(sl.title, '')) <> ''))
              ) talk ON true
             WHERE cs.organization_id = :organizationId AND cs.community_id = :communityId
               AND cs.status IN ('HELD', 'SCHEDULED')
             ORDER BY cs.scheduled_at, cs.id, talk.id
            """.replace("{over}", SessionEndSql.OVER);

    private final NamedParameterJdbcTemplate jdbc;

    @Override
    @Transactional(readOnly = true)
    public List<SessionTalks> sessionsOf(String organizationId, long communityId, Instant now) {

        var params = new MapSqlParameterSource("organizationId", organizationId).addValue("communityId", communityId)
                .addValue("now", Timestamp.from(now));
        return jdbc.query(SQL, params, TalkHistoryReader::sessions);
    }

    private static List<SessionTalks> sessions(ResultSet rs) throws SQLException {

        var sessions = new ArrayList<SessionTalks>();
        var more = rs.next();
        while (more) {
            var id = rs.getLong("id");
            var title = rs.getString("title");
            var scheduledAt = rs.getTimestamp("scheduled_at").toInstant();
            var seriesTimeZone = rs.getString("series_time_zone");
            var held = rs.getBoolean("held");
            var over = rs.getBoolean("over");
            var talks = new ArrayList<Set<String>>();
            while (more && rs.getLong("id") == id) {
                var tags = rs.getArray("tags");
                if (tags != null) {
                    talks.add(Set.of((String[]) tags.getArray()));
                }
                more = rs.next();
            }
            sessions.add(new SessionTalks(id, title, scheduledAt, seriesTimeZone, held, over, talks));
        }
        return sessions;
    }
}
