-- Separate the Paddle customer from the Paddle subscription. Roadmap 0053, review fix.
--
-- V46 named the column provider_customer_id, but what was written into it is the id of the
-- container subscription the card lives on (ADR-0030: Paddle has no payment_method_id on a
-- standalone transaction, so the stored card hangs off a subscription that exists only as a
-- container). One column holding two concepts is not cosmetic here. The double-charge guard
-- looks a period's idempotency stamp up before charging, and it looked it up on that one
-- subscription: replacing a card minted a second Paddle customer AND a second subscription, the
-- column was overwritten with the new one, and the guard then searched a subscription that had
-- never carried the stamp. A period left PENDING with no provider transaction id - exactly what
-- a failed post-charge lookup produces - would have been collected a second time.
--
-- After this migration each column means what it says: provider_customer_id is the Paddle
-- customer, provider_subscription_id the container subscription. The guard searches the
-- CUSTOMER's transactions, which is what makes it survive a card replacement.
--
-- The backfill copies the old value into its true home. Any pre-existing row therefore ends up
-- with a subscription id in both columns; that is honest rather than tidy, because the true
-- customer id was never stored and cannot be invented. No such row exists today: Paddle has
-- never been enabled in any environment, so no card can have been stored.
--
-- If one ever did exist, it would NOT self-correct on the next subscription.* event. Adding a new
-- card goes through PaddleClient#startCardCapture, which reads provider_customer_id and sends it
-- to Paddle as customer_id; a subscription id there is not a valid customer id, so Paddle refuses
-- it and the capture fails with a 503, before any subscription.* event is ever emitted to rewrite
-- the row. Money stays safe regardless: the double-charge guard looks the bogus customer id up
-- before charging, that lookup fails, and the period is left PENDING rather than charged. But
-- fixing the row itself would need an operator to clear the payment method by hand.

ALTER TABLE public.billing_payment_method
    ADD COLUMN provider_subscription_id character varying(255);

UPDATE public.billing_payment_method
SET provider_subscription_id = provider_customer_id
WHERE provider_subscription_id IS NULL;

ALTER TABLE public.billing_payment_method
    ALTER COLUMN provider_subscription_id SET NOT NULL;
