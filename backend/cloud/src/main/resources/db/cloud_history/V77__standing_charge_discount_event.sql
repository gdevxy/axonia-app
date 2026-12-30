-- StandingRateLocking#lock re-asked DiscountEvents#running(charge.getTermStart()) at settlement, trusting
-- "which event is running" to still mean what it meant when the charge was raised. V75's own ended_at
-- filter broke that: an event explicitly ended between raise and settle stops being found running for ANY
-- date, including the day the charge was actually raised, so a purchase priced at the offer amount would
-- settle finding no event, lock nothing, and leave its buyer with no founding rate at all - charged list
-- price the following month for money paid at the offer price.
--
-- discount_event_id is StandingCapture#raise's own pricing decision, stored on the charge exactly as
-- purchased (V76) is: what StandingRateLocking#amountFor resolved this charge against, read back unchanged
-- at settlement rather than re-asked from state that has since moved. NULL when the charge was priced
-- against an operator's own rate or against the configured list price; set to the event's id when it was
-- priced against a running discount event, and it is that stored id - never a fresh lookup - that
-- StandingRateLocking#lock now writes onto standing_rate.
--
-- RESTRICT rather than CASCADE or SET NULL, the same choice V74 made for standing_rate.discount_event_id
-- and for the same reason: a charge naming an event is the record of what was actually collected, and
-- deleting the event that priced it must never be able to take that record down with it.

ALTER TABLE public.standing_charge
    ADD COLUMN discount_event_id bigint
        REFERENCES public.standing_discount_event (id) ON DELETE RESTRICT;
