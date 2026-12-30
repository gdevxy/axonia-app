-- A signal is dated by the activity behind it. A slot of a session nobody confirmed as held is dated by when it was
-- recorded, which had no column: the closest record is its first surviving signal, kept within its session's own dates.
ALTER TABLE event_slot ADD COLUMN IF NOT EXISTS recorded_at TIMESTAMP WITH TIME ZONE;

UPDATE event_slot sl
   SET recorded_at = LEAST(cs.updated_at, GREATEST(cs.created_at, (
           SELECT min(s.occurred_at) FROM expertise_signal s
            WHERE s.organization_id = cs.organization_id AND s.source_type = 'SLOT' AND s.source_id = sl.id)))
  FROM event_section se
  JOIN community_session cs ON cs.id = se.session_id
 WHERE se.id = sl.section_id
   AND sl.recorded_at IS NULL;

ALTER TABLE event_slot ALTER COLUMN recorded_at SET DEFAULT now();
ALTER TABLE event_slot ALTER COLUMN recorded_at SET NOT NULL;

UPDATE expertise_signal s
   SET occurred_at = CASE WHEN cs.status = 'HELD' THEN cs.scheduled_at ELSE sl.recorded_at END
  FROM event_slot sl
  JOIN event_section se ON se.id = sl.section_id
  JOIN community_session cs ON cs.id = se.session_id
 WHERE s.source_type = 'SLOT'
   AND s.source_id = sl.id
   AND s.organization_id = cs.organization_id
   AND s.occurred_at <> CASE WHEN cs.status = 'HELD' THEN cs.scheduled_at ELSE sl.recorded_at END;

WITH artifact_date AS (
    SELECT a.id, a.organization_id, LEAST(a.created_at, min(cs.scheduled_at)) AS contributed_at
      FROM artifact a
      LEFT JOIN artifact_attachment att ON att.artifact_id = a.id AND att.organization_id = a.organization_id
      LEFT JOIN community_session cs ON cs.id IN (att.session_id, a.provenance_session_id)
                                    AND cs.organization_id = a.organization_id
                                    AND cs.status = 'HELD'
     GROUP BY a.id, a.organization_id, a.created_at
)
UPDATE expertise_signal s
   SET occurred_at = d.contributed_at
  FROM artifact_date d
 WHERE s.source_type = 'ARTIFACT'
   AND s.source_id = d.id
   AND s.organization_id = d.organization_id
   AND s.occurred_at <> d.contributed_at;
