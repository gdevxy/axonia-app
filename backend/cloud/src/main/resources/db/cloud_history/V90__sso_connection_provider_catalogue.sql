-- The provider catalogue (login methods revamp, slice 3).
--
-- KEYCLOAK never named a provider. It meant "not Entra", which is a description of what a connection is
-- not, and it is why the console could offer no preset to anybody. It splits by protocol into the two
-- generic entries, which is exactly what it already meant, so no connection changes behaviour.
--
-- OKTA and GOOGLE are new and no row can carry them yet.

UPDATE public.sso_connection SET provider = 'GENERIC_OIDC' WHERE provider = 'KEYCLOAK' AND protocol = 'OIDC';
UPDATE public.sso_connection SET provider = 'GENERIC_SAML' WHERE provider = 'KEYCLOAK' AND protocol = 'SAML';
