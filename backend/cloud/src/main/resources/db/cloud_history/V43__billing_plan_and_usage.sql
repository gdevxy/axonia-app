-- What an enterprise account is priced at, and what it has consumed. Roadmap 0052.
--
-- Nothing here caps anything: usage-based billing means the account is always allowed and the
-- bill follows, so there is no allowance and no enforcement. These two tables exist to be
-- summed, not checked.
--
-- Community Hubs have no plan row at all. A hub holds exactly one community by construction,
-- so the per-community metric is constant for one, and the free tier is deliberately unbounded.
-- The sweep excludes a hub by its kind, never by the absence of a plan row: a hub happens to
-- have no plan, but that absence is not what the sweep tests. See the backfill note below for
-- why that distinction is load-bearing.

CREATE TABLE public.organization_plan (
    organization_id       character varying(255) PRIMARY KEY,
    currency              character(3)   NOT NULL,
    base_fee_minor        bigint         NOT NULL,
    included_communities  integer        NOT NULL,
    community_rate_minor  bigint         NOT NULL,
    created_at            timestamp with time zone NOT NULL,
    updated_at            timestamp with time zone NOT NULL,
    CONSTRAINT organization_plan_amounts_non_negative
        CHECK (base_fee_minor >= 0 AND community_rate_minor >= 0 AND included_communities >= 0)
);

ALTER TABLE public.organization_plan ENABLE ROW LEVEL SECURITY;

CREATE POLICY organization_isolation ON public.organization_plan
    USING (((organization_id)::text = current_setting('app.current_org'::text, true)))
    WITH CHECK (((organization_id)::text = current_setting('app.current_org'::text, true)));

GRANT SELECT ON public.organization_plan TO axonia_backoffice_read;
CREATE POLICY backoffice_read ON public.organization_plan FOR SELECT TO axonia_backoffice_read USING (true);

-- One immutable reading per organization per day. The priced terms are stamped onto the row
-- rather than joined from organization_plan at bill time: a renegotiated rate must apply from
-- the day it is agreed and never backwards over days already quoted. That makes a bill a pure
-- sum over rows nothing can retroactively change.
CREATE TABLE public.organization_usage_day (
    organization_id       character varying(255) NOT NULL,
    usage_date            date           NOT NULL,
    active_communities    integer        NOT NULL,
    currency              character(3)   NOT NULL,
    base_fee_minor        bigint         NOT NULL,
    included_communities  integer        NOT NULL,
    community_rate_minor  bigint         NOT NULL,
    recorded_at           timestamp with time zone NOT NULL,
    PRIMARY KEY (organization_id, usage_date)
);

ALTER TABLE public.organization_usage_day ENABLE ROW LEVEL SECURITY;

CREATE POLICY organization_isolation ON public.organization_usage_day
    USING (((organization_id)::text = current_setting('app.current_org'::text, true)))
    WITH CHECK (((organization_id)::text = current_setting('app.current_org'::text, true)));

GRANT SELECT ON public.organization_usage_day TO axonia_backoffice_read;
CREATE POLICY backoffice_read ON public.organization_usage_day FOR SELECT TO axonia_backoffice_read USING (true);

-- Backfill: an enterprise organization always has a plan (spec Decision 7), so the state
-- "enterprise account with no plan" never exists and nothing downstream needs an opinion
-- about it.
--
-- Priced at ZERO, not at list. Production holds two enterprise organizations today:
-- axonia-prod, which is axonia's own account, and axonia-trial, a closed tombstone. Backfilling
-- the live one at CHF 249 would put a real accruing balance on an internal tenant, and every
-- reading from that day forward would carry the wrong terms permanently, because a reading's
-- terms are immutable once written. Zero is the only value true of every account this backfill
-- can reach. A genuine customer is priced at the moment it is provisioned, which is the only
-- moment anybody knows what the deal was, so no paying account is ever touched here.
--
-- Only ACTIVE organizations are backfilled: this statement touches the smallest set it can, and
-- production holds nothing but ACTIVE and CLOSED today, so it reaches exactly axonia-prod. A
-- CLOSED tombstone is an identity and a closure record with every other row erased; giving it
-- current commercial terms would describe a live account that no longer exists.
--
-- The narrow predicate is safe because the sweep keys on kind rather than on plan absence: an
-- ENTERPRISE organization with no plan is logged as an anomaly, not silently skipped as though
-- it were a hub. See BillingSweep.
--
-- Timestamps are literals rather than now(): this is a one-shot migration, and the repo's rule
-- is that the application drives time.
INSERT INTO public.organization_plan
    (organization_id, currency, base_fee_minor, included_communities, community_rate_minor, created_at, updated_at)
SELECT id, 'CHF', 0, 1, 0, TIMESTAMPTZ '2026-08-09 00:00:00+00', TIMESTAMPTZ '2026-08-09 00:00:00+00'
FROM public.organization
WHERE kind = 'ENTERPRISE' AND lifecycle_state = 'ACTIVE';
