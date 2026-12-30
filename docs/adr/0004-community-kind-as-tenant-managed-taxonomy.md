# ADR-0004: Community kind as a tenant-managed taxonomy

- **Status:** Accepted
- **Date:** 2026-06-02
- **Scope:** Repository-wide (the `axonia` monorepo)

## Decision

A community's **kind** is no longer free text owned by the individual community.
It becomes a **tenant-scoped controlled vocabulary**: each tenant owns a managed
list of kinds, and a community references one of its tenant's kinds rather than
storing an arbitrary string.

Concretely:

- A **`community_kind`** table holds the vocabulary, tenant-scoped per ADR-0003:
  `tenant_id` discriminator, a human-readable `label` (e.g. "Guild", "Tribe"),
  and uniqueness on `UNIQUE (tenant_id, label)` so the same name can exist
  independently in two companies.
- Each tenant is **seeded with a small, deliberately CoP-coherent default set**
  when provisioned — **Guild, Chapter, Community of Practice**. The seed is a
  starting point, not a fixed set.
- A tenant **curates its own list**: it may add new kinds and remove seeded
  defaults it doesn't use. The vocabulary is per-tenant, never global.
- A community **must reference exactly one** of its tenant's kinds. Selection is
  mandatory at creation (preserving today's non-empty rule) and is chosen from
  the list, not typed.
- **Removing a kind that is in use forces reassignment.** A kind cannot be
  deleted while communities reference it; the removal action moves every affected
  community onto another of the tenant's kinds in the same operation. A community
  is therefore never left without a valid kind.
- The taxonomy lives **inside the Communities & membership bounded context** for
  now. There is no tenant-administration context yet (that is deferred to the
  Enterprise foundation epic — roadmap 0006), and the kind vocabulary is
  intrinsically about communities, so it is owned where it is used. If a
  dedicated tenant-settings context later emerges, ownership can move with it.

This revises the previous modelling of kind as "free text owned by the community,
not an enum", recorded in `docs/product/communities-and-membership.md`. That
choice was never an ADR, so there is nothing to supersede; this ADR is the first
formal decision on the field.

## Context

`kind` was introduced as free text so each organisation could use its own term
for a Community of Practice. In practice that conflates a *classifier* with a
*display label*: organisations would encode the type inside the name ("Backend
Guild"), leaving the system unable to reason about the type at all — it cannot
filter the directory by kind, group or count by it, render it as a badge, or let
an organisation rename its taxonomy in one move. Free text also admits drift
("Guild" / "guild" / "Backend Practitioners") that defeats any later structured
use.

At the same time, the type is largely **homogeneous within one organisation** and
**heterogeneous across organisations** — one company may run only Guilds while
another, following the Spotify model, runs Guilds and Chapters side by side. That
shape is exactly a per-tenant vocabulary: stable and small within a tenant,
different between tenants. ADR-0003 already gives every table a `tenant_id`
discriminator and tenant-scoped uniqueness, so a tenant-owned list of kinds is a
natural fit rather than new infrastructure.

Modelling kind as a tenant-managed taxonomy keeps the original intent — each
organisation's own vocabulary — while making the type a first-class value the
system can act on, and removing the redundancy of re-typing the same word on
every community.

## Consequences

- Kind is a structured value the system can use: the directory can filter and
  group by kind, counts per kind become possible, and a kind can be renamed once
  for the whole tenant instead of edited community by community.
- Community creation and editing present a **selection** from the tenant's kinds
  rather than a free-text input; the frontend slice and the create/update
  contracts change accordingly.
- Tenants get a small administration surface — list, add, and remove kinds — even
  ahead of the broader tenant-admin work in epic 0006, scoped to this context.
- The existing free-text values must be **migrated**: seed each tenant's defaults
  and map the distinct kind strings currently stored onto kinds for the existing
  `"default"` tenant, so no community loses its kind. This is cheap today because
  there is a single tenant and little data.
- Referential integrity replaces validation-by-string: a community's kind is a
  foreign key into its tenant's vocabulary, and the force-reassignment rule
  guarantees that key always resolves.

## Trade-offs

- **More moving parts than a string column.** A new table, seeding at tenant
  provisioning, and a curation surface are more than `@NotBlank`. We accept this
  because the structure is what makes kind usable; the cost is small and the
  retrofit-after-data cost would not be.
- **Force-reassignment is heavier than blocking or soft-deleting.** Deleting an
  in-use kind must atomically move affected communities, which is more work than
  refusing the delete or hiding the kind. We chose it so an organisation can
  genuinely retire a kind without being stuck behind communities that still use
  it, and without leaving any community in an invalid state.
- **Seed defaults are a judgement call.** The set is kept small and is filtered
  to terms that name *learning communities* (Guild, Chapter, Community of
  Practice), deliberately excluding delivery/organisational structures such as
  Squad, Tribe, and Working Group — those are teams or task forces, not
  Communities of Practice, and seeding them would blur the product's core
  concept. It still will not suit every organisation; mitigated by making the
  list fully tenant-editable, so the seed only has to be a reasonable default.
- **Cross-tenant kind administration is deferred.** Until epic 0006 there is no
  real tenant boundary or tenant admin, so curation runs against the single
  `"default"` tenant via the existing seam — consistent with ADR-0003's deferral
  of real tenancy enforcement.
