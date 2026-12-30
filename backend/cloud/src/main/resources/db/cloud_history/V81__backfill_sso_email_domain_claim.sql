-- An UNVERIFIED claim row for every email domain already typed on an SSO connection (AX-11, part two).
--
-- V80 made a domain routable only once it is proved, and deliberately did not grandfather what was already
-- there: grandfathering would have left the finding open for exactly the squatted domains that are already in
-- the database. The cost of that decision is that it is invisible until it bites. Every tenant carrying email
-- domains starts with zero claims, so each of them loses email routing at its connection's next write -
-- including a write that only changes the display name - and the settings page would have shown them an empty
-- domain list while Keycloak was still routing from its existing configuration.
--
-- An unverified row changes no routing whatsoever: SsoConnectionService reconciles only rows carrying a
-- verified_at, and every row inserted here has none. What it changes is what the administrator is shown. The
-- panel stops being empty and becomes the exact list of TXT records they have to publish, each already
-- carrying the token to publish, before the next edit to that connection takes the domain out of Keycloak.
--
-- The token is a v4 UUID with its hyphens removed: 32 hex characters, the same shape the application mints,
-- from the same strong random source the server uses for gen_random_uuid(). It needs no extension.
--
-- The timestamps come from the connection the domain was typed on rather than from the clock, following V50:
-- that is when the domain was actually claimed, and a migration has no application Clock to ask.
--
-- Malformed values are left out, and "malformed" has to mean exactly what EmailDomainClaims means by it.
-- email_domains was free text until this workstream - CreateSsoConnectionRequest bounds it at 253 characters
-- and nothing else - so a row may hold something the application would now refuse. A claim it would refuse is
-- worse than no claim: it renders on the settings page, but Check DNS and Remove both run through
-- EmailDomainClaims.validated and answer 400, so the row can never be acted on or cleared.
--
-- Hence the per-label bound as well as the whole-name one. The application caps each DNS label at 63
-- characters; a run of 64 characters from the label alphabet cannot be anything but an over-long label,
-- because the only separator is a dot and a dot is not in that alphabet.

INSERT INTO public.sso_email_domain_claim (organization_id, domain, token, created_at, updated_at, version)
SELECT typed.organization_id,
       typed.domain,
       replace(gen_random_uuid()::text, '-', ''),
       typed.first_typed_at,
       typed.first_typed_at,
       0
FROM (
    SELECT c.organization_id AS organization_id,
           lower(btrim(d.value)) AS domain,
           min(c.created_at) AS first_typed_at
    FROM public.sso_connection c
    CROSS JOIN LATERAL unnest(string_to_array(c.email_domains, ',')) AS d(value)
    WHERE length(lower(btrim(d.value))) <= 253
      AND lower(btrim(d.value)) ~ '^[a-z0-9]([a-z0-9-]*[a-z0-9])?(\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)+$'
      AND lower(btrim(d.value)) !~ '[a-z0-9-]{64}'
    GROUP BY c.organization_id, lower(btrim(d.value))
) typed
WHERE NOT EXISTS (
    SELECT 1
    FROM public.sso_email_domain_claim existing
    WHERE existing.organization_id = typed.organization_id
      AND existing.domain = typed.domain
);
