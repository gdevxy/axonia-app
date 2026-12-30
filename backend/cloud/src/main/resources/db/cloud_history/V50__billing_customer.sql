-- The provider customer for an Organization, and the only home for it. Roadmap 0053, follow-up.
--
-- V46 put provider_customer_id on billing_payment_method, a row that only exists once a card has
-- been captured AND the provider's webhook has landed. That made the identifier unreachable at
-- the one moment it is needed: startCardCapture sends customer_id so every capture lands on the
-- same customer, and before the first card there was no row to read it from.
--
-- The consequence was a duplicate customer, not a missing field. A customer who opened the card
-- form and abandoned it, then tried again, minted a SECOND provider customer - and the
-- double-charge guard searches one customer's transactions, so it would have been blind to
-- anything charged against the other. That is precisely the failure V49 fixed for the container
-- subscription, in the one case V49 did not cover.
--
-- The row is written when a capture STARTS rather than when it succeeds, which is what closes
-- that window, and it outlives every card the customer ever puts on file.
--
-- No personal column, and one in particular is absent on purpose: the receipt email is NOT
-- mirrored here. The provider is the merchant of record and holds the billing contact, which is
-- what keeps this module free of personal data and free of any subject-access obligation - see
-- BillingPersonalDataFootprint, which says so in prose. This table holds one opaque identifier.

CREATE TABLE public.billing_customer (
    organization_id       character varying(255) PRIMARY KEY,
    provider_customer_id  character varying(255) NOT NULL,
    created_at            timestamp with time zone NOT NULL,
    updated_at            timestamp with time zone NOT NULL
);

ALTER TABLE public.billing_customer ENABLE ROW LEVEL SECURITY;

CREATE POLICY organization_isolation ON public.billing_customer
    USING (((organization_id)::text = current_setting('app.current_org'::text, true)))
    WITH CHECK (((organization_id)::text = current_setting('app.current_org'::text, true)));

GRANT SELECT ON public.billing_customer TO axonia_backoffice_read;
CREATE POLICY backoffice_read ON public.billing_customer FOR SELECT TO axonia_backoffice_read USING (true);

-- Move what is already stored into its one home, then drop the copy, so the identifier has
-- exactly one place it can be read from and one place it can be wrong. The timestamps come from
-- the payment method rather than from the clock: that is when the customer was actually learned.
INSERT INTO public.billing_customer (organization_id, provider_customer_id, created_at, updated_at)
SELECT organization_id, provider_customer_id, created_at, updated_at
FROM public.billing_payment_method;

ALTER TABLE public.billing_payment_method DROP COLUMN provider_customer_id;
