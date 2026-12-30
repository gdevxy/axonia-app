-- Takes a database migrated by the Cloud history down to what the open core owns.
-- There is no CASCADE in this file, on purpose: an open object that depends on a closed one must fail the
-- generation here, not vanish from the baseline.

DROP VIEW public.enterprise_identity_without_hub, public.enterprise_only_membership;

-- The one policy on an open table that reads a closed one.
DROP POLICY organization_public_hub_card_directory ON public.organization;

DROP TABLE
    public.backoffice_audit_event,
    public.billing_adjustment,
    public.billing_customer,
    public.billing_payment_method,
    public.billing_transaction,
    public.billing_webhook_event,
    public.community_invite,
    public.hub_card,
    public.impersonation_session,
    public.organization_plan,
    public.organization_usage_day,
    public.platform_account,
    public.platform_account_backfill,
    public.sso_connection,
    public.sso_connection_domain,
    public.sso_connection_test_ticket,
    public.sso_email_domain_claim,
    public.sso_succession_link,
    public.standing,
    public.standing_adjustment,
    public.standing_card,
    public.standing_charge,
    public.standing_discount_event,
    public.standing_discount_price,
    public.standing_rate,
    public.support_report_receipt;

-- The back office's read role. DROP OWNED revokes its grants and removes its policies on the open tables;
-- DROP ROLE then succeeds only if nothing left in the database names it.
DROP OWNED BY axonia_backoffice_read;
DROP ROLE axonia_backoffice_read;

-- A schema-only dump would lose any row a migration wrote. Sequence state is carried over by the generator.
DO $check$
DECLARE
    open_table record;
    held bigint;
BEGIN
    FOR open_table IN SELECT tablename FROM pg_tables
                       WHERE schemaname = 'public' AND tablename <> 'flyway_schema_history' LOOP
        EXECUTE format('SELECT count(*) FROM public.%I', open_table.tablename) INTO held;
        IF held > 0 THEN
            RAISE EXCEPTION 'table % holds % rows the baseline would lose', open_table.tablename, held;
        END IF;
    END LOOP;
END
$check$;
