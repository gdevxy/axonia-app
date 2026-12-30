-- Postgres does not index a foreign key automatically, and checks every parent DELETE or key
-- UPDATE by looking the child up on the FK column alone. Eleven of these columns already sit
-- inside an (organization_id, ...) index, which serves application reads - every one carries
-- organization_id, because RLS requires it - but cannot serve a constraint check, which has no
-- organization_id to offer. Seven had no index at all; two of those, event_section.section_type_id
-- and event_series_section_type.section_type_id, are read directly by
-- SectionTypeRepository.countSectionRefs and countStructureRefs and were sequential scans.

-- No index of any kind (AX-P07)
CREATE INDEX idx_event_slot_topic ON event_slot (topic_id);
CREATE INDEX idx_topic_origin_session ON topic (origin_session_id);
CREATE INDEX idx_event_section_section_type ON event_section (section_type_id);
CREATE INDEX idx_event_series_section_type_type ON event_series_section_type (section_type_id);
CREATE INDEX idx_standing_charge_discount_event ON standing_charge (discount_event_id);
CREATE INDEX idx_standing_rate_discount_event ON standing_rate (discount_event_id);
CREATE INDEX idx_communities_kind ON communities (kind_id);

-- Indexed only as a non-leading composite column, so covered for reads and not for deletes (AX-P08)
CREATE INDEX idx_memberships_community ON memberships (community_id);
CREATE INDEX idx_topic_community ON topic (community_id);
CREATE INDEX idx_topic_vote_topic ON topic_vote (topic_id);
CREATE INDEX idx_session_attendance_session ON session_attendance (session_id);
CREATE INDEX idx_contribution_love_contribution ON contribution_love (recognized_contribution_id);
CREATE INDEX idx_directory_group_member_group ON directory_group_member (group_id);
CREATE INDEX idx_artifact_opening_artifact ON artifact_opening (artifact_id);
CREATE INDEX idx_community_session_community ON community_session (community_id);
CREATE INDEX idx_community_session_series ON community_session (series_id);
CREATE INDEX idx_event_series_community ON event_series (community_id);
CREATE INDEX idx_role_binding_role ON role_binding (role_id);

-- The library's default page filters on status and orders by created_at, and
-- idx_artifact_organization_community carries neither, so every page sorted the whole
-- community's artifacts (AX-P09).
CREATE INDEX idx_artifact_library_page
    ON artifact (organization_id, community_id, status, created_at DESC);
