-- The two per-step facts the console's guided setup reads for its "Credentials" and "Connect" ticks
-- (login methods revamp, slice 2: docs/superpowers/specs/2026-09-05-login-methods-revamp-design.md).
--
-- Every tick in that walk means axonia checked something. Slice 1 gave the walk the facts behind three of
-- its five steps; these are the other two, and neither could be answered from anything already on the row.
--
-- oidc_issuer and saml_sso_url are the first pieces of provider configuration this table has ever held, and
-- the reason is that a check has to be RE-runnable. An administrator fixes something at their provider and
-- presses the button again; a verdict that could only ever be computed from the request body of the last
-- write is not a check, it is a memory of one. Both values are public by construction - the OIDC issuer is
-- where a customer's own users are redirected, the SAML SSO destination is where their browser POSTs - so
-- nothing that can authenticate anything moves into the database. The OIDC client secret and the SAML
-- signing keys stay exactly where they were: passed straight to Keycloak, never persisted.
--
-- saml_sso_url does double duty, deliberately. SamlMetadataParser refuses a document without an SSO
-- destination, an entity id and a signing certificate, and it is the only writer, so a non-null value here
-- witnesses that a real IdP metadata document was handed over and parsed. That is the SAML half of both
-- facts below.
--
-- The raw metadata XML is NOT stored, and that is a privacy decision rather than a size one. A SAML
-- descriptor may carry <ContactPerson> elements naming a real technical contact with an email address, which
-- would make this table personal data and IdentityPersonalDataFootprint's declaration of it false. Storing
-- the one field the check needs keeps the row IdP plumbing, which is what that declaration says it is.
--
-- issuer_reachable is nullable on purpose and null is not false. Null is "never asked"; false is "asked, and
-- nothing usable answered". A provider being down must never be able to leave a tick behind by looking like
-- a provider nobody has got round to checking yet - and, in the other direction, a write must never fail
-- because a customer's provider is unreachable, so a connection saves with issuer_reachable still null when
-- the lookup could not be made at all.
--
-- callback_acknowledged_at is the one fact in the walk that axonia does not verify. Whether the customer
-- registered our callback URL inside THEIR identity provider is not observable from here, so what is stamped
-- is that an administrator said they had done it. The sign-in test one step later is what proves it. It is
-- unused for SAML, whose equivalent really is checked: the metadata came back, and saml_sso_url records it.
--
-- No backfill for any of them. Every existing row is unchecked and unacknowledged, which is exactly true.
-- An existing OIDC connection carries no issuer here until it is next saved, and until then its check
-- reports "never asked" rather than inventing a verdict - see ConnectionIssuerCheck.Verdict.NOT_CHECKABLE.
--
-- No new GRANT. axonia_backoffice_read holds a table-level SELECT (V14), which covers columns added later;
-- axonia_communication_read's grant is column-level (V79) but names only organization_id and
-- keycloak_idp_alias, and no query added here reads through that role.

ALTER TABLE public.sso_connection
    ADD COLUMN oidc_issuer character varying(2048),
    ADD COLUMN saml_sso_url character varying(2048),
    ADD COLUMN issuer_reachable boolean,
    ADD COLUMN issuer_checked_at timestamp with time zone,
    ADD COLUMN callback_acknowledged_at timestamp with time zone;
