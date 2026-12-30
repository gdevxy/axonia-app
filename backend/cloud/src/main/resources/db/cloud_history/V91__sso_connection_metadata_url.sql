-- Where a SAML connection's identity provider publishes its metadata, and how fresh axonia's last
-- confirmation of that URL is (credential lifecycle, slice 2:
-- docs/superpowers/specs/2026-09-06-sso-credential-lifecycle-design.md).
--
-- saml_metadata_url is handed to Keycloak as metadataDescriptorUrl with useMetadataDescriptorUrl on,
-- and Keycloak then downloads and caches the validating certificates from it and refreshes them on its
-- own schedule. That is a Keycloak feature measured against 26.7.3, not something axonia implements:
-- the Admin API accepts a SAML identity provider carrying those two keys and no signingCertificate at
-- all. So a customer's certificate rolls over with nobody touching axonia.
--
-- For an Entra connection the value is DERIVED from aad_tenant_id and the application id, never typed.
-- Keycloak makes this request, not axonia, from inside the private network, where PublicAddresses
-- cannot see it. Deriving it means there is no customer-supplied URL on that path to point anywhere.
-- A generic SAML connection still supplies one, admitted only by the same guard HttpOpenIdDiscovery
-- applies to a customer-chosen OIDC issuer.
--
-- It is stored rather than recomputed at each read, including on the derived path, and rewritten
-- whenever the directory or the application id changes - the same moment tenant_proved_at is already
-- cleared when a connection is repointed. One column that is total over both providers means the sweep
-- and the console read a field instead of branching on provider to decide whether the URL is data or a
-- formula.
--
-- The document itself is still NOT stored, and V89's reasoning is unchanged: a descriptor may carry
-- <ContactPerson> naming a real technical contact, which would make this table personal data and
-- IdentityPersonalDataFootprint's declaration of it false. Re-fetching by URL is what makes storing it
-- unnecessary rather than merely inconvenient.
--
-- metadata_reachable is nullable and null is not false, exactly as issuer_reachable is. Null is "never
-- asked"; false is "asked, and nothing usable answered". The distinction is what keeps a dead scheduler
-- distinguishable from a dead customer URL: if the sweep stops running, reachable stays as it was and
-- only metadata_confirmed_at ages, so the console never reports a customer's provider broken on the
-- strength of axonia's own silence.
--
-- Two timestamps rather than one. checked_at moves on every attempt and confirmed_at only on a success.
-- With one column the first failure would overwrite the last success, and "working, last confirmed six
-- days ago" - the whole state this slice exists to make visible - would be unsayable.
--
-- No backfill. Every existing SAML connection holds a pasted document and no URL, which is exactly
-- true of it, and it keeps working: the paste path still writes signingCertificate.
--
-- No new GRANT. axonia_backoffice_read holds a table-level SELECT (V14), which covers columns added
-- later. axonia_communication_read's grant is column-level (V79) and names only organization_id and
-- keycloak_idp_alias; nothing added here is read through that role.

-- provider_client_id lands here rather than in slice 4, which is the slice that displays it, because
-- this is the slice that first NEEDS it: an Entra metadata URL is derived from the directory id and the
-- application id, and in Entra those are two values on one app registration. One column covers both
-- uses honestly - it is the identifier of axonia's registration at the provider, which is the OIDC
-- client id for every OIDC provider and the same app registration's id on the Entra SAML path. It is
-- not a secret: it rides in every authorization URL and is on Entra's overview blade.

ALTER TABLE public.sso_connection
    ADD COLUMN saml_metadata_url character varying(2048),
    ADD COLUMN metadata_reachable boolean,
    ADD COLUMN metadata_checked_at timestamp with time zone,
    ADD COLUMN metadata_confirmed_at timestamp with time zone,
    ADD COLUMN provider_client_id character varying(512);
