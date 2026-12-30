-- A provider customer belongs to exactly one Organization.
--
-- The rule cannot be enforced by a query. When a billing-details save adopts the customer the
-- provider already holds for an email, the connection doing the adopting runs under Row-Level
-- Security scoped to its own organization, so a SELECT for that provider_customer_id answers
-- "nobody holds it" even when another organization does. The adopting save would then patch that
-- other account's name and email onto the customer its invoices are issued against.
--
-- A unique index is enforced by the index, not by what the reader is allowed to see, so the claim
-- an adopting save makes before it writes anything either succeeds or finds the customer taken.

CREATE UNIQUE INDEX billing_customer_provider_customer_id_key
    ON public.billing_customer (provider_customer_id);
