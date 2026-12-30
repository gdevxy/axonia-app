# ADR-0003: Multi-tenancy stance

- **Status:** Superseded by ADR-0011
- **Date:** 2026-05-31
- **Scope:** Repository-wide (the `axonia` monorepo)

## Decision

axonia is a **single deployment serving many companies** (tenants) — not a
separate instance per customer. We adopt the **shared-schema, tenant-discriminator
model**: every tenant-owned table carries a `tenant_id` column, and every query is
scoped by it.

Concretely:

- **`tenant_id VARCHAR(255) NOT NULL`** is the first business column on every
  table that holds tenant-owned data.
- **Uniqueness is tenant-scoped.** Natural keys are unique *within* a tenant, not
  globally — e.g. `UNIQUE (tenant_id, slug)`, so "frontend-guild" can exist
  independently in two companies.
- **Every repository query filters `WHERE tenant_id = ?`.** This uniformity is a
  hard rule, not a case-by-case choice — it is what makes future database-level
  isolation a drop-in.
- The current tenant is supplied by a **`TenantContext` port (seam)**, mirroring
  the `CurrentUser` identity seam. Today its adapter returns a fixed `"default"`
  tenant. When SSO lands (see below), the tenant is read from a **validated JWT
  claim**, and *only the seam adapter changes* — domain, services, tables, and
  queries are already tenant-aware.

### Deferred to the Enterprise foundation epic (roadmap 0006)

These are deliberately **not** built now; they are expensive to build and cheap to
defer, and the seam makes deferral safe:

- Real authentication / SSO / SAML, JWT parsing, and SCIM provisioning.
- Tenant onboarding, tenant administration, and tenant lifecycle.
- **Defense-in-depth isolation** via PostgreSQL Row-Level Security (RLS) — the
  database refusing cross-tenant reads even if a query forgets its filter.

A fuller multi-tenancy ADR may supersede or extend this one when epic 0006 is
designed; this ADR fixes only the *forward-compatible shape* every table adopts in
the meantime.

## Context

This decision is forced by the first real bounded context (Communities &
membership, the first table-creating feature). Whatever shape its migration takes
becomes the template every later table copies, so the tenancy question cannot be
postponed without committing the whole repo to a costly retrofit.

The retrofit cost is asymmetric. Adding a `NOT NULL` discriminator and
tenant-scoped uniqueness on **day one** costs almost nothing. Adding them **after**
tables hold production data means a coordinated backfill plus constraint changes
across every table at once, and re-touching the canonical template feature. The
parts that are genuinely expensive — SSO, provisioning, RLS — are also the parts
that gain nothing from being built before there is a second tenant. So the
economical split is: bake in the cheap, forward-compatible structure now; defer the
expensive enforcement to the epic that owns identity.

The seam pattern (`CurrentUser`, `TenantContext`) is what makes this honest rather
than wishful: the application is written against tenant- and user-aware ports from
the first feature, so "turning on" real multi-tenancy later is an adapter swap, not
a rewrite.

## Consequences

- Every tenant-owned table and every query is tenant-aware from the first feature;
  there is no future repo-wide tenancy migration.
- The application is coded against `TenantContext` and `CurrentUser` ports from day
  one; epic 0006 wires real SSO by replacing two stub adapters.
- Natural keys (slugs, etc.) are designed tenant-scoped from the start, avoiding a
  correctness bug when the second tenant appears.
- A uniform "filter by tenant_id" rule keeps queries simple and makes a later RLS
  rollout mechanical.

## Trade-offs

- **Latent isolation risk while enforcement is deferred.** With app-level scoping
  only, a single query that forgets `WHERE tenant_id = ?` would leak data across
  tenants. This risk is dormant while there is one tenant; it must be closed by RLS
  (epic 0006) before a second tenant is onboarded. Until then it is mitigated by
  the uniform scoping rule and the seam being the single source of the tenant id.
- **Minor denormalisation.** Some child tables (e.g. memberships) carry a
  `tenant_id` derivable from their parent. We accept the duplication for a uniform
  scoping rule and simpler future RLS.
- **Discipline dependency.** The model is only as safe as the consistency with
  which queries are scoped — which is precisely why the eventual RLS backstop is
  recorded here as required, not optional.
