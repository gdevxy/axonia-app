ALTER TABLE sso_connection
    ADD COLUMN provider VARCHAR(16) NOT NULL DEFAULT 'KEYCLOAK',
    ADD COLUMN aad_tenant_id VARCHAR(64);

-- scim_token.provider is free text with no CHECK constraint, so it can hold anything the admin API was given.
-- Only values the IdpProvider enum knew at this migration's time are copied, upper-cased; anything else keeps the
-- 'KEYCLOAK' default. The literals are frozen on purpose: a past migration must not follow a future enum.
UPDATE sso_connection c
SET provider = t.provider
FROM (SELECT DISTINCT ON (organization_id) organization_id, upper(provider) AS provider
      FROM scim_token
      WHERE revoked_at IS NULL
        AND upper(provider) IN ('KEYCLOAK', 'ENTRA')
      ORDER BY organization_id, created_at DESC, id DESC) t
WHERE t.organization_id = c.organization_id;

ALTER TABLE sso_connection
    ALTER COLUMN provider DROP DEFAULT;
