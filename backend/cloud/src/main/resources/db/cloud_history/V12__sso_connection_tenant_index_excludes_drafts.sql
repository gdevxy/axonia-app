-- A SAML connection is now saved as a DRAFT before its metadata XML exists, so it is never brokered and holds no
-- live claim on its Entra tenant. The tenant uniqueness rule must therefore ignore DRAFT rows: two admins may both
-- be mid-setup against the same tenant, and the exclusive claim is asserted only when a connection is activated
-- (its status leaves DRAFT). The predicate keeps V11's partial-on-non-null shape and adds the status exclusion.
DROP INDEX uq_sso_connection_aad_tenant_id;

CREATE UNIQUE INDEX uq_sso_connection_aad_tenant_id
    ON sso_connection (aad_tenant_id)
    WHERE aad_tenant_id IS NOT NULL AND status <> 'DRAFT';
