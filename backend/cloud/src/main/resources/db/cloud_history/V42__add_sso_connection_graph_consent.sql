-- Admin consent to axonia's Graph app is a property of the customer's tenant, not of the
-- broker connection, so it is recorded beside health rather than inside it: absent consent
-- degrades group discovery and avatar sync while sign-in keeps working.
ALTER TABLE sso_connection
    ADD COLUMN graph_consent            TEXT,
    ADD COLUMN graph_consent_detail     TEXT,
    ADD COLUMN graph_consent_checked_at TIMESTAMPTZ;

-- No backfill: a null graph_consent reads as UNKNOWN, which is exactly true of every existing row.
