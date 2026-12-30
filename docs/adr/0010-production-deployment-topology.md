# ADR-0010: Production deployment topology, and the realm as code

- **Status:** Accepted (amended 2026-09-30, see Amendments)
- **Date:** 2026-07-13
- **Scope:** Repository-wide (the `axonia` monorepo)
- **Roadmap:** [[docs/roadmap/0031-production-deployment.md]]

## Decision

axonia deploys to **Railway EU-West (Amsterdam)**, with DNS, static hosting, and object storage on
**Cloudflare**.

| Service | What | Address |
|---|---|---|
| edge | Cloudflare Worker: serves the SPA's static assets, proxies API paths to the backend | `axonia.dev` |
| backend | Spring Boot container, `SPRING_PROFILES_ACTIVE=PROD` | Railway-generated hostname only, **no custom domain** (see below) |
| keycloak | Keycloak 26.8.3, production mode, `axonia` theme baked into the image | `login.axonia.dev` (Railway) |
| axonia-postgres | Application data. Flyway schema owner + RLS-bound `axonia_app` runtime role | Railway private network |
| keycloak-postgres | **A separate service.** Keycloak's Liquibase owns it | Railway private network |
| media | Object storage | Cloudflare R2, `cf.axonia.dev` |

**The application is served from a single origin.** `axonia.dev` serves the SPA and proxies
`/axonia/*`, `/public/*`, `/mcp/*`, and `/scim/*` to the backend. `login.axonia.dev` is separate,
which is safe because it is reached by browser redirect rather than by XHR.

**What "no public origin" honestly means.** A Cloudflare Worker runs outside Railway and therefore
cannot reach Railway's private network, so the Worker must call the backend over a public
Railway-generated hostname (`*.up.railway.app`). The backend is consequently reachable directly by
anyone who learns that hostname. This is acceptable and is not a hole: `/axonia/**` requires a Bearer
JWT regardless of which origin the request arrives on, and RLS enforces tenant isolation in the
database beneath it. What single-origin buys is that **the browser only ever talks to `axonia.dev`**,
which is what CORS and the MCP widget care about. We attach no custom domain to the backend and do
not advertise its hostname, but we do not pretend it is unreachable.

Keycloak is **self-hosted**, not bought as a managed service. Four rules make that safe:

- **The two databases are separate services, not two schemas in one.**
- **Point-in-time recovery is enabled on both from day one. High availability is deferred.**
- **The Keycloak realm is code.** Its structure is created from a committed realm JSON on first boot
  with a skip-if-exists import strategy, and every subsequent structural change is a committed,
  idempotent script run against the Admin API. The production console is read-only. Per-customer SSO
  connections are runtime data the product writes through the Admin API, never configuration in the
  committed JSON.
- **Go-live is gated on one rehearsed restore drill.**

## Context

Companies that federate their own directory commonly require that employee data stay on European
infrastructure. Serving them forced a decision that had been deferred indefinitely:
thirty roadmap items had shipped and **none of them were reachable**, because axonia had never been
deployed anywhere. There was no Dockerfile, no CI, no infrastructure definition, and no host.
[[docs/roadmap/0019-enterprise-go-live-production-keycloak-and-live-entra.md]] had assumed a running
production system and scoped itself to "productionizing Keycloak"; in truth the whole system needed
an address.

Railway was chosen over the alternatives for three reasons. Its Amsterdam region satisfies EU
residency. Its Postgres is genuinely production-grade: point-in-time recovery is first-party
(pgBackRest archiving every WAL segment, restoring to any second in roughly a four-week window), and
Patroni high availability is available when it is wanted. And `backend/compose.yaml` already runs
Railway's `postgres-ssl` image, so the database developed against is the database deployed onto.
Self-managed Kubernetes was rejected: for a solo operator, running a cluster
is a large, permanent cost with no customer-visible return.

The harder question was Keycloak, because Keycloak is the highest-blast-radius component in the
system and the one where axonia has no differentiation. Managed Keycloak (Cloud-IAM offers dedicated
EU instances) was seriously considered and is architecturally viable: axonia's design requires the
unrestricted Admin REST API, because `KeycloakIdentityBrokerAdapter` creates identity-provider
brokers at runtime, and it requires custom theme upload, and Cloud-IAM supports both.

**Single-origin is not a preference; it is what the code already requires.** An earlier draft of this
ADR put the backend on `api.axonia.dev`, and that would have broken the product on its first day.
`SecurityConfig` contains no CORS configuration at all, so every cross-origin API call would be
blocked by the browser. `src/features/agent/domain/mcp.ts` derives the MCP endpoint from
`window.location.origin`, so the connect widget from
[[docs/roadmap/0024-bring-your-own-agent.md]] would hand users a URL that 404s. And Vite's dev proxy
exists precisely to simulate a single origin, as its own comment states. The codebase was written
for a same-origin production, and the deployment conforms to the code rather than the reverse.

What settled the Keycloak question is that **the hosting choice matters far less than whether the
realm is reproducible**. Keycloak's upgrade story is a fixed cost nobody escapes: zero-downtime rolling
updates work only for patch releases within one `major.minor` stream and only with at least two
nodes, while minor and major upgrades require a full shutdown, a schema migration, and a restart.
No provider can sell us out of that, because it is a property of Keycloak. The real question is not
downtime but *who is awake when a schema migration fails*. That is a question worth deferring rather
than answering expensively today, and it can only be deferred if the answer stays cheap to change.

Hence the realm-as-code rule. It is what converts an irreversible-looking decision into a reversible
one, and it is the actual subject of this ADR.

## Consequences

- axonia has an address, and every enterprise capability already built becomes reachable.
- **CORS never becomes a concern**, because there is never a second origin to configure it for. A
  whole category of production failure is removed rather than managed. The MCP connect widget and
  invite links, which both build URLs from the window origin, keep working without modification.
- **Moving to managed Keycloak later is an afternoon**, not a migration: export the realm, import it
  at the provider, repoint `OIDC_ISSUER_URI` and `axonia.idp.keycloak.base-url` (both already
  environment variables), move DNS. The 3am schema migration can be bought away the moment it stops
  being theoretical, which is precisely when a second customer makes downtime expensive.
- Restoring Keycloak to a point before a bad realm change cannot roll application data back with it,
  and recovering the application database cannot revert the SSO connections customers configured
  since. Separate databases make every restore a single decision instead of a negotiation between
  two unrelated failures.
- Data loss is defended against from day one; downtime is not. This is deliberate, and it is
  restated under Trade-offs rather than hidden here.
- Continuous integration becomes real. The quality gate currently runs only in a local pre-push hook,
  which depends on every clone having configured `core.hooksPath`. CI runs the same gate, with no
  weaker variant.

## Trade-offs

**We accept downtime, and we should say so out loud.** No high availability means a Railway incident
or a Keycloak minor upgrade takes the product offline. The blast radius is smaller than it appears:
the backend is an OAuth2 resource server that validates JWT signatures against a cached JWKS and does
not call Keycloak on the request path, so while Keycloak restarts, users holding a valid access token
keep working and only new logins and token refreshes fail. For a few customers in one timezone, a
five-minute maintenance window is a non-event. For many it will not be, and that is the trigger to
revisit.

The asymmetry between PITR and HA is the core judgement call: **PITR protects against data loss,
which is unrecoverable and would end the product; HA protects against downtime, which is recoverable
and merely embarrassing.** High availability triples the node count of every database. It is bought
when downtime becomes expensive, not before.

**We accept operating Keycloak ourselves**, including its upgrades and their schema migrations. The
realm-as-code rule is what keeps that from becoming permanent, which means the rule is load-bearing
rather than hygienic: if structural realm changes are ever made by clicking in the production
console, the realm becomes an unreproducible pet, the escape hatch closes silently, and this ADR's
central claim stops being true. That failure would not announce itself.

**We accept an extra hop, and a Cloudflare Worker, on the API path.** Every API request is proxied
through the edge rather than hitting Railway directly. The latency is small and the Worker is a
pass-through, but it is one more component that can fail, and a misconfigured route there takes the
API down even though the backend is healthy. We take that in exchange for never writing a line of
CORS configuration and never debugging a preflight.

**We accept a US-incorporated vendor for EU-resident data.** Railway keeps EU-West data on European
infrastructure, which satisfies a residency requirement, but it does not make axonia sovereign
against a jurisdiction argument. A customer who demands EU jurisdiction rather than EU residency
would force this open again, and
Cloud-IAM (a French company, with EU-sovereign regions on Scaleway and Outscale) is the ready answer
for the identity half.

## Amendments

- **Amended 2026-09-30, by ADR-0053.**
  The media row of the service table above now reads: object storage, private, served by the backend at `/public/media` (ADR-0053), on Cloudflare R2.
  `cf.axonia.dev` stops serving images once the stored URL columns are dropped, and is then removed from the bucket.
