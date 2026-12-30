# Roadmap: Production deployment (axonia runs on the internet)

- **Status:** Shipped
- **Stakeholders:** All (nothing reaches a user until this lands) · DevOps (owner)
- **Theme:** Enterprise / platform
- **Date:** 2026-07-13
- **Origin:** Split out of [[docs/roadmap/0019-enterprise-go-live-production-keycloak-and-live-entra]],
  which assumed a running production system and scoped itself to "productionizing Keycloak".
  A readiness pass on 2026-07-13 found there is no production system at all: no Dockerfile,
  no CI, no infrastructure, and no host for the backend, the frontend, or the database.
  `0019` cannot start until this lands.

## Problem / Opportunity

Thirty roadmap items have shipped and **none of them are reachable by a user**.
axonia has never been deployed.
`backend/compose.yaml` is a development convenience, not a production system: Postgres and
Keycloak both run in dev mode with `admin`/`admin` credentials and no backups.
DNS confirms it - `axonia.dev`, `api.axonia.dev`, and `login.axonia.dev` resolve to nothing.

What exists is more than nothing, and it was built with production in mind.
`application-PROD.properties` already separates the Flyway schema owner from the least-privilege
`axonia_app` runtime role that RLS binds against, and it deliberately refuses to boot rather
than fall back to a default password.
The domain is owned and on Cloudflare, and media already serves from an R2 bucket at
`cf.axonia.dev`.
The gap is not architectural. It is that nobody has ever run this thing anywhere.

## Why it matters

Every other enterprise capability already built - SSO brokering, SCIM provisioning,
RLS tenant isolation - is unreachable until the application has an address.
This is the single item on the roadmap with no product value of its own and total blocking
power over everything else.

## Sketch

Deploy to **Railway EU-West (Amsterdam)**, with DNS and edge on Cloudflare, so that
data stays in the EU.

| Service | What | Address |
|---|---|---|
| edge | Cloudflare Worker: serves the SPA, proxies API paths to the backend | `axonia.dev` |
| backend | Spring Boot container, `SPRING_PROFILES_ACTIVE=PROD` | Railway-internal, no public domain |
| keycloak | Keycloak 26.6, production mode, `axonia` theme baked into the image | `login.axonia.dev` |
| axonia-postgres | Application data, Flyway owner + RLS-bound runtime role | private network |
| keycloak-postgres | Separate service. Keycloak's Liquibase owns it | private network |
| media | Cloudflare R2 | `cf.axonia.dev` (already live) |

Four rules carry most of the weight:

- **One origin.**
  The backend has no CORS configuration and the MCP connect widget builds its URL from
  `window.location.origin`, so a split API origin would break the app on day one.
  `axonia.dev` serves the SPA and proxies the API paths through to the backend.

- **Two separate databases, not two schemas.**
  Restoring Keycloak to last Tuesday must not roll application data back with it.
- **PITR from day one, HA deferred.**
  PITR protects against data loss, which is unrecoverable; HA protects against downtime, which
  is merely embarrassing.
  Buy HA when downtime becomes expensive.
- **The Keycloak realm is code.**
  Structure is created from a committed realm JSON and changed only by committed, idempotent
  Admin API scripts.
  The production console is read-only.
  Per-customer SSO connections are runtime data the product writes, never config in the JSON.

CI is new work too: the quality gate exists but runs only in a local pre-push hook.

## Open questions

- Does Cloudflare proxy (orange-cloud) `api` and `login`, or is DNS-only simpler given
  Keycloak's sensitivity to forwarded headers?
  Start DNS-only.
- Where do the Google and GitHub social IdP secrets for self-serve hub sign-up
  ([[docs/roadmap/0021-self-serve-social-signup-and-community-hubs]]) live, and does GitHub get enabled
  now that a live domain exists?
- What is the minimum observability that is honestly enough to start with?

## Success signal

A user opens `https://axonia.dev`, signs in, and uses the product.
A deliberate restore drill has been rehearsed against a real PITR snapshot, because a restore
nobody has ever performed is not a backup.
The whole stack redeploys from `main` through CI with no manual step.
