-- Ending a discount event has to stop it taking effect immediately, not merely at midnight.
--
-- V74's ends_on is a calendar date, inclusive at both ends, and endToday clamps it to
-- GREATEST(today, starts_on). That is correct for an event lapsing on its own schedule, but an
-- operator who explicitly ends a running event mid-morning still reads as "running" for the rest
-- of that same calendar day: the date column has no way to say "ended, but not until 09:05".
--
-- ended_at is that missing instant. Nullable: an event that has never been explicitly ended (it
-- is still running its own schedule, or it lapsed naturally at ends_on) carries no ended_at at
-- all, and findRunningId's own instant check treats a null exactly like "not ended". Once an
-- operator calls endToday, ended_at is stamped with the Clock's own instant of that call, and from
-- that instant on - however far short of midnight - the event is no longer the one an operator's
-- publish quotes, a purchase prices against, or a settling charge locks a rate against. Rows
-- already locked before that instant are untouched: this column governs only whether an event is
-- still found running, never anything already written to standing_rate.

ALTER TABLE public.standing_discount_event
    ADD COLUMN ended_at timestamp with time zone;
