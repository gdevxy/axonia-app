-- Each routed domain carries its own proved-sign-in state (roadmap 0079; design in
-- docs/superpowers/specs/2026-09-09-connect-card-routes-design.md).
--
-- Roadmap 0035 gave every routable domain its own identity provider, and every provider consumes assertions
-- at its own endpoint. A sign-in test through the base alias therefore proves nothing about a second domain's
-- route: the identity provider may still refuse that route's reply URL. Measured locally on 2026-09-09: the
-- second domain of a connection whose row read "Routing sign-in" was answered with AADSTS50011. These three
-- columns mirror V88's on sso_connection and mean the same thing about one route rather than the connection:
-- what the last sign-in test through THIS alias found.
--
-- The base alias's proof stays on sso_connection. A route carrying the base alias reads the connection's
-- columns, never its own, so a test that passed before the first domain existed still proves that domain's
-- route. Only a derived alias is ever stamped here (SsoConnectionDomainRepository.stampRouteTestResult).
--
-- V94's table-level GRANT SELECT to axonia_backoffice_read covers new columns. V86's column-level grant to
-- axonia_communication_read names the three columns DuplicateAliasGuard reads and needs none of these.
ALTER TABLE public.sso_connection_domain
    ADD COLUMN last_test_outcome character varying(16),
    ADD COLUMN last_test_detail text,
    ADD COLUMN last_test_at timestamp with time zone;

-- A ticket authorises one verdict about one ROUTE now, not only about one connection: the alias it was minted
-- for is where the verdict lands and the alias the token has to name. Backfilled from the connection's base
-- alias, which is what every ticket minted before this column existed was implicitly for. Tickets live
-- fifteen minutes, so the column is effectively fresh from the first deploy. No now(): the migration writes
-- no timestamp.
ALTER TABLE public.sso_connection_test_ticket
    ADD COLUMN keycloak_idp_alias character varying(255);

UPDATE public.sso_connection_test_ticket t
SET keycloak_idp_alias = c.keycloak_idp_alias
FROM public.sso_connection c
WHERE c.id = t.sso_connection_id;

ALTER TABLE public.sso_connection_test_ticket
    ALTER COLUMN keycloak_idp_alias SET NOT NULL;
