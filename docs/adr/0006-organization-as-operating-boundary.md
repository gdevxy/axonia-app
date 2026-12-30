# ADR-0006: Organization as the operating boundary

- **Status:** Superseded by ADR-0011
- **Date:** 2026-06-17
- **Scope:** Repository-wide (the `axonia` monorepo)
- **Relationship:** Extends [[docs/adr/0003-multi-tenancy-stance.md]] (ADR-0003 stays
  Accepted; this ADR splits one of its conflated concepts).

## Decision

We separate the single "tenant" concept of ADR-0003 into **two distinct boundaries**:

- **Tenant — the identity envelope.** One tenant = one corporate identity source
  (one Azure Entra directory / one Keycloak realm). It answers *"who authenticated
  you and from which company directory."* It is an authentication boundary, supplied
  by the validated JWT `tenant` claim, and owns nothing the end-user curates.
- **Organization — the operating boundary.** One organization = one operating unit
  inside a tenant (a company, or a sister company). It answers *"which workspace owns
  this data and governs access to it."* **Communities, Community Kinds, Library
  Types, memberships, and all future user-curated data belong to an organization, not
  directly to a tenant.**

A tenant has **one or more** organizations. The common case is **1:1** (one company,
one organization); the multi-organization case is a parent company whose sister
companies share a single corporate IdP (one tenant) but operate as separate
workspaces inside axonia.

### Data model

- A new **`organization`** table: `(id, tenant_id, name, slug, created_at, …)`,
  `UNIQUE (tenant_id, slug)`.
- Every table that today carries only `tenant_id` for *operating* data gains
  **`organization_id NOT NULL`** (community, community_kind, artifact_type,
  membership, and every later operating table). `tenant_id` is **retained** alongside
  it for fast tenant-scoping and a mechanical future RLS rollout (per ADR-0003); the
  pair is mildly denormalized and we accept that, consistent with ADR-0003's stance.
- **Uniqueness moves to the organization.** Natural keys that were
  `UNIQUE (tenant_id, slug)` become `UNIQUE (organization_id, slug)`, so the same
  community slug can exist in two organizations of one tenant.

### Access is per-organization

A user belongs to a tenant (via SSO) but does **not** automatically see every
organization in it. **Which organizations a user may enter is governed by the access
model in [[docs/adr/0007-permission-based-rbac.md]]** — a user can enter an
organization iff they hold at least one role assignment scoped to it (or a
tenant-wide assignment). There is no separate "org access" table.

### The seam

Mirroring ADR-0003's `TenantContext` / `CurrentUser` seams, a new
**`OrganizationContext` port** supplies the *current* organization for a request.
A user with access to several organizations selects one (the frontend org switcher);
the choice rides along requests and resolves through this port. Domain, services, and
queries depend on the port, not on how the current organization is chosen.

### Migration

Because the app is effectively single-tenant and single-organization today, the
migration is mechanical and safe:

1. Create one **default organization per existing tenant** (`slug = "default"`).
2. Backfill `organization_id` on every operating table to that default organization.
3. Swap tenant-scoped unique constraints to organization-scoped.

No data is lost and no behaviour changes for existing single-organization
deployments — they simply gain an organization named for the company.

## Context

ADR-0003 fixed the *forward-compatible shape* of multi-tenancy but deliberately
conflated two ideas under one `tenant_id`: the identity boundary and the operating
boundary. That was the right economy at the time — with one company and one
workspace, the two are indistinguishable, and ADR-0003 explicitly anticipated that
"a fuller multi-tenancy ADR may supersede or extend this one when epic 0006 is
designed."

Epic 0006 (enterprise foundation) is now being designed, and a concrete requirement
forces the split: a parent company with sister companies authenticates through **one**
corporate directory (one tenant) but needs **separate** workspaces inside axonia, with
access to each workspace gated independently. A single `tenant_id` cannot express
"same login, different governed workspace." The operating boundary has to become a
first-class concept the product can create, name, scope data to, and grant access to.

Doing this now — while there is one organization per tenant and the backfill is a
one-liner — follows the same asymmetric-cost logic ADR-0003 used for `tenant_id`
itself: the structure is cheap to add before data accumulates and expensive to
retrofit after.

## Consequences

- The product gains a real operating boundary it can create and govern, unblocking
  per-organization administration, scoped RBAC (ADR-0007), and the sister-company use
  case.
- Every operating table and query becomes organization-aware, just as ADR-0003 made
  them tenant-aware. The `OrganizationContext` seam keeps this honest: code is written
  against the port from this slice forward.
- `tenant_id` narrows to its true meaning — the identity/SSO envelope — and stops
  doubling as the data-ownership key.
- The default-organization backfill means existing deployments are unaffected; the
  multi-organization capability is dormant until a tenant creates a second
  organization.
- ADR-0003's deferred items (RLS, SCIM, SSO) are unchanged; RLS, when it lands, keys
  on `tenant_id` exactly as ADR-0003 specifies — the retained `tenant_id` column is
  what keeps that rollout mechanical.

## Trade-offs

- **Two scoping columns.** Operating tables now carry both `tenant_id` and
  `organization_id`. The redundancy is deliberate: `organization_id` is the ownership
  key, `tenant_id` keeps tenant-level queries and the future RLS backstop simple.
  Accepted under the same reasoning ADR-0003 used for child-table denormalization.
- **A migration touches every existing operating table.** It is mechanical (add
  column, backfill one value, swap a unique constraint) and low-risk while there is a
  single organization, but it is repo-wide and must land as one coordinated change —
  which is precisely why it is done now rather than after more tables exist.
- **A new always-present concept.** Even single-company deployments now have an
  "organization." We mitigate the conceptual tax by auto-creating the default
  organization and not surfacing organization management until a tenant needs a
  second one.
