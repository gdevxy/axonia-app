-- The operator console's account page draws a connection the way the administrator console does: a readiness
-- verdict derived from what axonia actually checked, and each declared domain marked routing or not. Both rest
-- on the routed set - the connection's declared routes intersected with the domains its Organization has proved
-- - which lives in two tables the privileged read role could not reach.
--
-- SELECT only, and a permissive SELECT policy beside it, exactly as V14 did for sso_connection itself: these
-- tables carry organization_isolation policies with no TO clause, so they bind axonia_backoffice_read too and
-- would otherwise hide every row from a cross-org read whose app.current_org is never set.
--
-- jdbc:tc connects as the table owner, which bypasses row level security by ownership and so proves nothing
-- about either half of this. BackofficeReadGrantsTest asserts the grant through information_schema instead,
-- which is the only check that can fail here before production does.

GRANT SELECT ON public.sso_connection_domain, public.sso_email_domain_claim TO axonia_backoffice_read;

CREATE POLICY backoffice_read ON public.sso_connection_domain
    FOR SELECT TO axonia_backoffice_read USING (true);

CREATE POLICY backoffice_read ON public.sso_email_domain_claim
    FOR SELECT TO axonia_backoffice_read USING (true);
