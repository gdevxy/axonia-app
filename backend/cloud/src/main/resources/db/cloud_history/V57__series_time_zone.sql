--- A series' preferred_time is a wall-clock time, and a wall-clock time without a zone cannot be
--- projected across a daylight-saving boundary. Every occurrence instant was previously composed at
--- UTC, so an organizer who typed 18:00 got 18:00Z regardless of where the community actually meets.
---
--- Existing rows are backfilled 'UTC' rather than guessed at. It is the only value that is not an
--- invention, and it preserves the current projection byte for byte, so this migration changes no
--- session anybody can already see. Organizers correct their own series, and the series form's live
--- reading is what makes a wrong one visible.

ALTER TABLE public.event_series
    ADD COLUMN time_zone character varying(64);

UPDATE public.event_series SET time_zone = 'UTC' WHERE time_zone IS NULL;

ALTER TABLE public.event_series
    ALTER COLUMN time_zone SET NOT NULL;
