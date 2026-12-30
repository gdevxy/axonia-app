-- How an enterprise account pays, and whether each closed period was collected. Roadmap 0053.
--
-- Neither table holds a personal column. The payment method is a brand, a last four, an expiry
-- and two opaque provider identifiers; the transaction is a period, an amount, a state and a
-- provider identifier. No cardholder name is stored, deliberately: it is the only field that
-- would have made these tables personal data, and dropping it means member erasure never has to
-- reach billing at all. See BillingPersonalDataFootprint.

CREATE TABLE public.billing_payment_method (
    organization_id       character varying(255) PRIMARY KEY,
    provider_customer_id  character varying(255) NOT NULL,
    provider_method_id    character varying(255) NOT NULL,
    brand                 character varying(40)  NOT NULL,
    last_four             character(4)           NOT NULL,
    expiry_month          integer                NOT NULL,
    expiry_year           integer                NOT NULL,
    created_at            timestamp with time zone NOT NULL,
    updated_at            timestamp with time zone NOT NULL,
    CONSTRAINT billing_payment_method_expiry_sane
        CHECK (expiry_month BETWEEN 1 AND 12 AND expiry_year BETWEEN 2000 AND 2100)
);

ALTER TABLE public.billing_payment_method ENABLE ROW LEVEL SECURITY;

CREATE POLICY organization_isolation ON public.billing_payment_method
    USING (((organization_id)::text = current_setting('app.current_org'::text, true)))
    WITH CHECK (((organization_id)::text = current_setting('app.current_org'::text, true)));

GRANT SELECT ON public.billing_payment_method TO axonia_backoffice_read;
CREATE POLICY backoffice_read ON public.billing_payment_method FOR SELECT TO axonia_backoffice_read USING (true);

-- One row per organization per period. The amount is immutable once written: it is what the
-- meter said the period cost, and a retry must never quietly collect a different number than
-- the one already attempted. A retry reuses this row and overwrites provider_transaction_id.
--
-- period_start is the first day of the billed month, so the natural key is a date rather than a
-- (year, month) pair and ordering is free.
CREATE TABLE public.billing_transaction (
    organization_id          character varying(255) NOT NULL,
    period_start             date                   NOT NULL,
    amount_minor             bigint                 NOT NULL,
    currency                 character(3)           NOT NULL,
    state                    character varying(16)  NOT NULL,
    idempotency_key          character varying(64)  NOT NULL,
    provider_transaction_id  character varying(255),
    failure_reason           character varying(255),
    created_at               timestamp with time zone NOT NULL,
    updated_at               timestamp with time zone NOT NULL,
    PRIMARY KEY (organization_id, period_start),
    CONSTRAINT billing_transaction_amount_non_negative CHECK (amount_minor >= 0),
    CONSTRAINT billing_transaction_state_known CHECK (state IN ('PENDING', 'PAID', 'FAILED'))
);

CREATE INDEX billing_transaction_open_idx
    ON public.billing_transaction (state) WHERE state <> 'PAID';

ALTER TABLE public.billing_transaction ENABLE ROW LEVEL SECURITY;

CREATE POLICY organization_isolation ON public.billing_transaction
    USING (((organization_id)::text = current_setting('app.current_org'::text, true)))
    WITH CHECK (((organization_id)::text = current_setting('app.current_org'::text, true)));

GRANT SELECT ON public.billing_transaction TO axonia_backoffice_read;
CREATE POLICY backoffice_read ON public.billing_transaction FOR SELECT TO axonia_backoffice_read USING (true);

-- The webhook dedup ledger. Deliberately NOT organization-scoped and deliberately NOT
-- RLS-enabled: a webhook arrives before any organization is resolved, so there is no
-- app.current_org to key a policy on. It holds nothing but a provider event id and when we
-- first saw it.
CREATE TABLE public.billing_webhook_event (
    event_id      character varying(255) PRIMARY KEY,
    processed_at  timestamp with time zone NOT NULL
);
