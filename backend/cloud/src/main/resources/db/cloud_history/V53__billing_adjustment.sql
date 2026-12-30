-- What became of money already collected. Roadmap 0057.
--
-- Paddle is the merchant of record, so refunds and chargebacks happen in its dashboard and, for
-- chargebacks, without anyone at axonia being asked. Before this table, billing_transaction knew
-- only PENDING, PAID and FAILED, so a refunded period went on reporting itself as paid in full.
--
-- One row per Paddle adjustment, keyed by Paddle's own id. The amount and the action are immutable;
-- the status converges, exactly as billing_transaction's own state does - Paddle moves a refund from
-- pending_approval to approved or rejected, and marks a chargeback reversed once it contests one
-- successfully.
--
-- No foreign key to (organization_id, period_start), deliberately. The link is provider_transaction_id
-- and the period is resolved by join. A foreign key would make the write order-dependent on a webhook
-- stream that guarantees no ordering, and an adjustment arriving before its transaction row carries a
-- provider id would be rejected outright rather than simply linking later.
--
-- Holds no personal column: an action, a status, an amount, a currency and Paddle's own reason string.
-- See BillingPersonalDataFootprint, which claims it under ACCESS_AND_SECURITY for the same reason the
-- transaction and the plan are claimed there.

CREATE TABLE public.billing_adjustment (
    provider_adjustment_id   character varying(255) PRIMARY KEY,
    organization_id          character varying(255) NOT NULL,
    provider_transaction_id  character varying(255) NOT NULL,
    action                   character varying(32)  NOT NULL,
    status                   character varying(24)  NOT NULL,
    amount_minor             bigint                 NOT NULL,
    currency                 character(3)           NOT NULL,
    reason                   character varying(255),
    created_at               timestamp with time zone NOT NULL,
    updated_at               timestamp with time zone NOT NULL,
    CONSTRAINT billing_adjustment_amount_non_negative CHECK (amount_minor >= 0),
    CONSTRAINT billing_adjustment_action_known CHECK (action IN (
        'refund', 'credit', 'chargeback', 'chargeback_reverse',
        'chargeback_warning', 'chargeback_warning_reverse', 'credit_reverse')),
    CONSTRAINT billing_adjustment_status_known CHECK (status IN (
        'pending_approval', 'approved', 'rejected', 'reversed'))
);

-- The read is always "every adjustment for this organization's transactions", so the organization
-- leads and the transaction follows.
CREATE INDEX billing_adjustment_by_transaction_idx
    ON public.billing_adjustment (organization_id, provider_transaction_id);

ALTER TABLE public.billing_adjustment ENABLE ROW LEVEL SECURITY;

CREATE POLICY organization_isolation ON public.billing_adjustment
    USING (((organization_id)::text = current_setting('app.current_org'::text, true)))
    WITH CHECK (((organization_id)::text = current_setting('app.current_org'::text, true)));

GRANT SELECT ON public.billing_adjustment TO axonia_backoffice_read;
CREATE POLICY backoffice_read ON public.billing_adjustment FOR SELECT TO axonia_backoffice_read USING (true);

-- The adjustment names a transaction by Paddle's id, and the join back to a period runs on it.
-- Without this index that join is a sequential scan of every transaction the organization has.
CREATE INDEX billing_transaction_provider_id_idx
    ON public.billing_transaction (provider_transaction_id)
    WHERE provider_transaction_id IS NOT NULL;
