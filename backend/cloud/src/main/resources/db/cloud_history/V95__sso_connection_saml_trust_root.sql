-- Which keys Keycloak validates this SAML connection's assertions against, recorded when axonia hands it
-- the configuration: DESCRIPTOR_URL when Keycloak downloads them itself from the federation-metadata
-- address axonia derived, PASTED_CERTIFICATE when the administrator supplied them inside metadata XML.
--
-- Deliberately NOT derived from metadata_confirmed_at. That column is moved by the daily sweep without
-- Keycloak being told anything, so an ENABLED connection whose first fetch failed keeps the pasted
-- certificate in Keycloak while the row later reports its URL confirmed. This column is the one fact a
-- tenant proof over SAML may rest on: an assertion validated against a key the administrator chose
-- proves nothing, whatever tenant id it carries. See EntraTenantProof.
--
-- No backfill. An existing Entra SAML connection earns a value the next time it is saved, which is also
-- when it picks up the entra-tid-importer broker mapper; until then it is treated as resting on a pasted
-- certificate, which refuses the proof rather than granting one on an unknown key. Null on OIDC and on
-- a DRAFT: a DRAFT save hands Keycloak nothing and therefore changes no keys, so the row stops claiming
-- a root rather than asserting one that save did not put there.
ALTER TABLE sso_connection
    ADD COLUMN saml_trust_root VARCHAR(32)
        CONSTRAINT sso_connection_saml_trust_root_check
        CHECK (saml_trust_root IS NULL OR saml_trust_root IN ('DESCRIPTOR_URL', 'PASTED_CERTIFICATE'));
