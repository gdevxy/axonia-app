-- Where the Organization's billing identity lives at the provider, beside the customer it hangs off.
--
-- Nullable because every row that exists before this migration was written by a capture, which only
-- ever knew the customer. The first save of billing details fills them in.
--
-- Held rather than looked up, for a documented reason: Paddle ALWAYS creates a new address for a
-- customer, even when a matching one already exists, because addresses are tied to payment methods.
-- Listing them back can therefore return several with nothing to say which one is current. The id is
-- the only way to read and patch the same address twice.
--
-- Still no personal column. These are opaque provider identifiers, exactly like provider_customer_id,
-- which is what keeps this module free of ADR-0029's export and erasure obligations.

ALTER TABLE public.billing_customer
    ADD COLUMN provider_address_id  character varying(255),
    ADD COLUMN provider_business_id character varying(255);
