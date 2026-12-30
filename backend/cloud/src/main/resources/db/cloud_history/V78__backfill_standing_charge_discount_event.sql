-- V77 added standing_charge.discount_event_id with no backfill. Any charge already PENDING when V77
-- ran, priced against a running discount event before this column existed, has no way to say which
-- event that was from its own row alone. Left unlocked, such a charge settles with a null
-- discount_event_id, StandingRateLocking#lock locks nothing, and its buyer - charged the offer price
-- - renews at list the following month: the very bug V77 exists to prevent, bounded to charges raised
-- before V77's own deploy. V77 could not have backfilled this itself: it is the migration that first
-- gives a charge anywhere to record the event against, so there was nothing yet to read back at the
-- moment it ran.
--
-- What can be recovered: standing_discount_event and standing_discount_price are permanent reference
-- data, never deleted, so the amount and the date range each event priced at is still on file. A
-- PENDING, purchased charge whose term_start falls inside exactly one event's date range - V74's
-- EXCLUDE constraint guarantees at most one - and whose amount_minor matches that event's own price
-- for its currency can only have been priced by StandingRateLocking#amountFor reading that event: no
-- other path in this module produces that exact number for that exact term. A PAID or FAILED charge
-- is left untouched: a PAID one already ran through the pre-V77 code path that re-asked
-- DiscountEvents#running at settlement and is settled either way, and a FAILED one never reaches
-- StandingRateLocking#lock regardless of this column.
--
-- A charge with no matching event - an ordinary renewal, list price, or an operator's own rate - is
-- left alone; NULL remains the correct answer for it, exactly as V77 already writes for every charge
-- raised after it deployed.

UPDATE public.standing_charge charge
SET discount_event_id = matched.event_id
FROM (
    SELECT sc.id AS charge_id, sde.id AS event_id
    FROM public.standing_charge sc
    JOIN public.standing_discount_event sde
        ON sc.term_start BETWEEN sde.starts_on AND sde.ends_on
    JOIN public.standing_discount_price sdp
        ON sdp.discount_event_id = sde.id
       AND sdp.currency = sc.currency
       AND sdp.amount_minor = sc.amount_minor
    WHERE sc.state = 'PENDING'
      AND sc.purchased = true
      AND sc.discount_event_id IS NULL
) matched
WHERE charge.id = matched.charge_id;
