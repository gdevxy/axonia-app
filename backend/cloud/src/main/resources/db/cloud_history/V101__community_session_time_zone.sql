-- A one-off belongs to no series, so until now it had no clock at all: ScheduledAt.zone composed its
-- instant and was then discarded. Every message about it therefore had nothing to render an hour in but
-- UTC, which is correct and which nobody reads.
--
-- Null for a session of a series, which reads its series' zone as it always has: one occurrence must
-- never disagree with the rhythm it belongs to about what time it is. Null for every one-off created
-- before this too, which keeps the UTC fallback it already had.
ALTER TABLE community_session
    ADD COLUMN time_zone character varying(64);
