--- A series may leave its preferred_time unset, and OccurrenceInstant then substitutes midnight.
--- That midnight was being read back three different ways: the timeline suppressed it by testing
--- for midnight UTC, the session card rendered it as a real hour in the viewer's zone, and the
--- calendar feed published it as a real DTSTART. Whether anybody chose an hour is now a fact the
--- row carries rather than a shape a reader has to infer from the instant.
---
--- The backfill reproduces today's rendering rather than inventing anything: false where the
--- instant is midnight in the owning series' zone, true everywhere else. Every existing series
--- carries time_zone = 'UTC' (V57 backfilled all of them, and the zone picker only shipped with
--- 0058), so for existing data this is precisely the test timeline.ts performs today. A session
--- genuinely scheduled at midnight is therefore backfilled untimed, which is already what the
--- timeline shows for it.
---
--- scheduled_at is a timestamptz, so AT TIME ZONE turns the stored instant into the wall clock of
--- the series' own zone, and ::time reads the hour an organizer would have seen there. Midnight
--- Paris is 22:00Z, and it is the Paris reading that decides.
---
--- A one-off has no series and always has a time: its form has always required one.

ALTER TABLE public.community_session
    ADD COLUMN has_time boolean NOT NULL DEFAULT true;

UPDATE public.community_session s
SET has_time = false
FROM public.event_series e
WHERE s.series_id = e.id
  AND (s.scheduled_at AT TIME ZONE e.time_zone)::time = TIME '00:00:00';

--- Dropped so the fact must be stated on every future write rather than defaulted into.
ALTER TABLE public.community_session
    ALTER COLUMN has_time DROP DEFAULT;
