# ADR-0002: Cross-Organization identity and token-scoped switching

- **Status:** Accepted, amended by [[docs/adr/0072-anybody-can-open-a-company]]: the name a person reads is the registry's, and `OrganizationMembership` carries the id alone
- **Date:** 2026-06-25
- **Scope:** `dev.axonia.identity` (backend) — and the Keycloak realm it federates through
- **Supersedes the switching half of:** the removed in-tenant `organization` sub-unit + `X-Axonia-Organization` header

## Context

Phase 1 collapsed the old two-level `tenant` → `organization` model into a single hard
**Organization** boundary: the signed `org` claim is the RLS key (`app.current_org`), and a
request with no `org` claim is refused. That made axonia's isolation model match Confluent
Cloud's **Organization** (the hard root), but left the genuinely new capability unbuilt: one
human belonging to **several** Organizations and **switching** between them.

This ADR records how switching works, and — importantly — which parts are backend code
(built and gate-tested here) versus Keycloak realm configuration and frontend OIDC flow
(captured here but not expressible as backend code).

## Decision

### Membership is owned by Keycloak; the backend reads it

A person is **one Keycloak user (one `sub`)** who is a member of **N Keycloak
Organizations** within the single realm. Keycloak is the source of truth for membership.
The backend adds a read-only port `OrganizationMembershipSource` (package
`dev.axonia.identity.api.spi`), implemented by `KeycloakOrganizationMembershipAdapter`, which calls
the Keycloak Admin API `GET /admin/realms/{realm}/users/{userId}/organizations` (KC 26+) and
maps each returned org to `OrganizationMembership(id, displayName)`.

### `GET /me/organizations` — a deliberately non-RLS read

`UserController` exposes `GET /${app}/me/organizations` → the list of Organizations the
caller can switch into. This endpoint:

- authorizes on **`sub` only** (`CurrentToken.subject()`);
- **never** calls `CurrentToken.organization()` and **never** touches an RLS-scoped table,
  so an Org-scoped token can still enumerate its peer Orgs, and a token that carries no `org`
  claim at all still gets a 200 (regression-tested);
- sources its data from Keycloak, sidestepping the `app.current_org` GUC entirely.

The active Organization stays a single **signed `org` claim**; this endpoint only lists the
*candidates* a frontend switcher renders.

### The switch itself is a Keycloak realm config + frontend OIDC re-scope (NOT backend code)

Equivalent to Confluent's `login --organization`, made invisible:

- **Login:** Keycloak authenticates one `sub`, then issues a token **scoped to one Org** via
  a Keycloak **organization** scope/protocol-mapper that emits the `org` claim. Pick order:
  last-used Org (a Keycloak user attribute) → else first by name.
- **Switch:** the frontend performs a **silent OIDC re-scope** (`prompt=none`, requesting the
  target Org's scope). The Keycloak session already exists, so there is no full re-login;
  Keycloak issues a fresh token with the new signed `org` claim — **only if the user is a
  member** (membership enforced at issuance). The frontend swaps tokens; subsequent requests
  key RLS on the new Org.

The backend's role in switching is purely to **validate** the signed `org` claim it already
trusts (Phase 1 RLS) and to **list** candidates (`/me/organizations`). It mints no tokens.

### Same-authentication-type constraint

A human spanning multiple Organizations must resolve to the **same** Keycloak user (`sub`).
No cross-IdP account-linking by email. This is the realm-config invariant that makes a stable
`sub` (and therefore switching) possible.

## Open questions — require a spike against a live Keycloak (Phase 2/4 verification)

1. ~~**`org`-claim source value.**~~ **Resolved (2026-07-19).** An axonia Organization id is a
   Keycloak Organization's **`alias`**, never its `name`. `alias` is what Keycloak enforces
   uniqueness on, and a KC org's `name` is a free-form display name that may differ from it
   (the enterprise provisioner produces name `Default` with alias `default`).
   `KeycloakIdentityBrokerAdapter` now sets `alias` explicitly at creation, so the two cannot
   diverge for an org axonia creates, and matches on `alias` when reusing an existing one;
   `KeycloakOrganizationMembershipAdapter.toMembership(...)` reads `alias` for the id and
   `name` for the display name only. The `alias`-else-`name` fallback is gone: Keycloak
   persists an alias for every organization, defaulting it to the name when a create omits
   one, so an element without an alias would be a Keycloak contract break and is rejected with
   an `IllegalStateException` rather than allowed to become a null RLS key.
   `KeycloakHubOrganizationsAdapter` - the self-serve hub side of the same realm - already held
   this invariant: it looks organizations up by `alias` and sets `alias` explicitly at creation,
   with the KC org `name` carrying the human display name. All three adapters therefore agree
   that the KC org `alias` is the axonia Organization id. A further Keycloak 26.3 constraint the
   alias lookups depend on: `?exact=true` is not honored reliably, so the alias filter is applied
   client-side and `?search=` only narrows the response. Verified against Testcontainers Keycloak
   26.3 in `SsoBrokerIntegrationTest`; confirmation that the realm's `org` claim mapper emits
   `alias` against a live tenant is carried in the decision 3 plan.
2. **Scope/param name** Keycloak uses to request an Org-scoped token and to drive the silent
   re-scope. Confirm against the realm's organization-scope configuration.
3. **Per-Org `groups` claim.** Confirm Keycloak emits the groups relevant to the active Org
   (the access gate resolves permissions from the `groups` claim within the active Org's RLS
   scope). If not, groups must be resolved server-side within the active Org.

## Consequences

- The switcher needs no new RLS table and no new write path; it is a live read against
  Keycloak. Newly-granted memberships appear immediately (no cache).
- The endpoint is safe for tokens without an `org` claim — important for a just-logged-in
  user who has not yet been scoped to an Organization.
- Service-account prerequisite: the admin client (`axonia.idp.keycloak.client-id/secret`)
  needs `view-users` plus organization-read on `realm-management` to call
  `/users/{id}/organizations`. See `backend/docs/dev/keycloak_org_switching.md`.
- JIT org-registry + per-Org profile provisioning is unchanged (it already runs in
  `UserProvisioningFilter` from Phase 1); switching does not alter it.
