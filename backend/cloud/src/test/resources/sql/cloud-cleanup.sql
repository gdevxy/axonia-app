-- The Cloud half of the post-class cleanup: the tables only the Cloud edition has.
-- A Cloud test runs this first and /sql/cleanup.sql second:
--
--   @Sql(scripts = {"/sql/cloud-cleanup.sql", "/sql/cleanup.sql"}, executionPhase = Sql.ExecutionPhase.AFTER_TEST_CLASS)
--
-- Every table only the Cloud has is named here, once, and no open table is: CloudCleanupScriptCoverageTest fails
-- until a new Cloud table is added to the list below.
TRUNCATE TABLE
    billing_adjustment,
    billing_customer,
    billing_payment_method,
    billing_transaction,
    billing_webhook_event,
    community_invite,
    company_space,
    company_space_notice,
    email_domain_settlement,
    hub_card,
    identity_organization_removal,
    organization_departure,
    organization_plan,
    organization_return,
    organization_usage_day,
    person_ring,
    platform_account,
    platform_account_backfill,
    sso_connection,
    sso_connection_domain,
    sso_connection_test_ticket,
    sso_email_domain_claim,
    sso_succession_link,
    standing,
    standing_adjustment,
    standing_card,
    standing_charge,
    standing_discount_event,
    standing_discount_price,
    standing_rate,
    support_report_receipt
    RESTART IDENTITY CASCADE;
