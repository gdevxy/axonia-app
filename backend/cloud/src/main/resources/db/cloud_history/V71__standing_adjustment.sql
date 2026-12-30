-- What became of an Axonian's money after it was collected (roadmap 0068, Plan A).
--
-- billing_adjustment (V53) does exactly this on the Organization axis and CANNOT be shared. It is
-- organization_id NOT NULL under a policy keyed on app.current_org, and a standing has no
-- Organization at all. Sharing it would need either a sentinel organization id or a policy spanning
-- both axes, and ADR-0032 and ADR-0033 exist precisely to keep those axes from fusing. Adding a
-- subject column to a billing_* table would also put a person inside billing, reversing the one
-- property docs/product/billing still claims - that nothing personal is stored there at all - which
-- BillingPersonalDataFootprint asserts today.
--
-- Everything above the table IS shared: PaymentProvider.listAdjustments is by customer and
-- standing_card stores provider_customer_id, and billing's Adjustment / AdjustmentAction /
-- AdjustmentStatus records parse the wire shape once for both axes.
--
-- The action and status CHECK constraints are V53's, verbatim. An action or status this version does
-- not recognise is dropped upstream by ofWire before it ever reaches a row, so a constraint violation
-- here means a mapping bug rather than a new Paddle value.
--
-- No foreign key to standing_charge, deliberately, exactly as V53 declares none to billing_transaction:
-- the link is provider_transaction_id, resolved by join. A foreign key would make the write
-- order-dependent on a stream that guarantees no ordering, and an adjustment arriving before its charge
-- carries a provider id would be rejected outright rather than simply linking later.

CREATE TABLE public.standing_adjustment (
    provider_adjustment_id   character varying(255) PRIMARY KEY,
    subject                  character varying(255) NOT NULL,
    provider_transaction_id  character varying(255) NOT NULL,
    action                   character varying(32)  NOT NULL,
    status                   character varying(24)  NOT NULL,
    amount_minor             bigint                 NOT NULL,
    currency                 character(3)           NOT NULL,
    reason                   character varying(255),
    created_at               timestamp with time zone NOT NULL,
    updated_at               timestamp with time zone NOT NULL,
    CONSTRAINT standing_adjustment_amount_non_negative CHECK (amount_minor >= 0),
    CONSTRAINT standing_adjustment_action_known CHECK (action IN (
        'refund', 'credit', 'chargeback', 'chargeback_reverse',
        'chargeback_warning', 'chargeback_warning_reverse', 'credit_reverse')),
    CONSTRAINT standing_adjustment_status_known CHECK (status IN (
        'pending_approval', 'approved', 'rejected', 'reversed'))
);

CREATE INDEX standing_adjustment_by_transaction_idx
    ON public.standing_adjustment (subject, provider_transaction_id);

ALTER TABLE public.standing_adjustment ENABLE ROW LEVEL SECURITY;

-- Subject-scoped for reads as well as writes, like standing_charge and unlike standing itself: what
-- came back to somebody is theirs alone to read, for the same reason what they paid is.
CREATE POLICY standing_adjustment_subject_isolation ON public.standing_adjustment
    USING (((subject)::text = current_setting('app.current_subject'::text, true)))
    WITH CHECK (((subject)::text = current_setting('app.current_subject'::text, true)));

GRANT SELECT ON public.standing_adjustment TO axonia_backoffice_read;
CREATE POLICY backoffice_read ON public.standing_adjustment
    FOR SELECT TO axonia_backoffice_read USING (true);

-- The mirror asks the provider about every person who has a card, before any one person's scope
-- exists. axonia_app carries no app.current_subject at that point and standing_card's policy fails
-- closed for it, so the sweep would return zero rows every time while every owner-connected test
-- stayed green - the exact shape in which this module's reconciliation once shipped dead (see V65).
--
-- Column-level, matching V30/V45/V48/V54/V65: exactly what StandingCardCustomers selects, and nothing
-- else. It can see who has a provider customer and it cannot see the brand, the last four or the
-- expiry.
GRANT SELECT (subject, provider_customer_id)
    ON public.standing_card TO axonia_communication_read;

CREATE POLICY communication_read ON public.standing_card
    FOR SELECT TO axonia_communication_read USING (true);
