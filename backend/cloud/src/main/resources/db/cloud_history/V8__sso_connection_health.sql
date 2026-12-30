ALTER TABLE sso_connection
    ADD COLUMN health VARCHAR(16) NOT NULL DEFAULT 'UNKNOWN',
    ADD COLUMN health_detail TEXT,
    ADD COLUMN health_checked_at TIMESTAMPTZ;

ALTER TABLE sso_connection
    ALTER COLUMN health DROP DEFAULT;
