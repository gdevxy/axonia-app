-- axonia's Azure app registration is multi-tenant and globally consented, so the Graph client credential identifies
-- axonia rather than a customer. That makes aad_tenant_id a capability on its own: whichever tenant a row names is
-- the directory every Microsoft Graph call for that Organization reads. Row-level security cannot police this, because
-- a row claiming another customer's tenant still legitimately belongs to the Organization that created it - only the
-- value names somebody else. A partial unique index makes the claim exclusive at the database, so a tenant already
-- connected by one Organization can never be claimed by a second.
--
-- The index is deliberately global rather than scoped to organization_id: scoping it per Organization would permit the
-- exact cross-tenant collision it exists to prevent. It is partial because the null tenant every non-Entra connection
-- carries must stay unconstrained.
CREATE UNIQUE INDEX uq_sso_connection_aad_tenant_id
    ON sso_connection (aad_tenant_id)
    WHERE aad_tenant_id IS NOT NULL;
