--- A recurring guild reuses one room for years, so the room stands on the series and every session
--- inherits it without anybody acting. A one-off, or the week the usual room is booked, sets its own.
---
--- Both columns are nullable, unlike community_session.recording_url which is NOT NULL DEFAULT ''.
--- The calendar feed branches on whether a room exists, and "no room" and "the empty string" must not
--- be the same fact for a column something reads that way.

ALTER TABLE public.event_series
    ADD COLUMN meeting_url character varying(2048);

ALTER TABLE public.community_session
    ADD COLUMN meeting_url character varying(2048);
