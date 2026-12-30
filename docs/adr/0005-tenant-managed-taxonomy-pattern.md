# ADR-0005: Tenant-managed taxonomy as a reusable pattern

- **Status:** Accepted
- **Date:** 2026-06-06
- **Scope:** Repository-wide (the `axonia` monorepo)

> **Terminology note (2026-07-16).** This ADR predates
> [[docs/adr/0011-organization-as-the-single-tenancy-boundary]], which collapsed the
> `tenant` → `organization` two-level model into a single boundary. Read every "tenant"
> below as **Organization**, and `tenant_id` / `UNIQUE (tenant_id, label)` as
> `organization_id` / `UNIQUE (organization_id, label)`. The pattern itself is unchanged and
> still in force. One instance has also been renamed since: the Events vocabulary is
> `event_section_type` (`SectionType`), not `event_format` (`Format`), and its conflict codes
> are `SECTION_TYPE_*`. The default sets each Organization is seeded with have since been
> trimmed and live in the Java `*Defaults` services, which remain the single source of truth.

## Decision

The tenant-managed controlled vocabulary first decided for community **kind** in
[[docs/adr/0004-community-kind-as-tenant-managed-taxonomy.md]] is hereby
generalised into a **named, reusable pattern** that any bounded context may apply
when it needs a classifier that is *homogeneous within a tenant and heterogeneous
across tenants*. This ADR also formally records the pattern's **third application**,
the Knowledge context's **artifact type**, and acknowledges its **second** —
the Events context's **format** — which was introduced without its own ADR.

A taxonomy following this pattern always has the same shape:

- A per-context table holding the vocabulary, **tenant-scoped per ADR-0003**:
  a `tenant_id` discriminator, a human-readable `label`, and uniqueness on
  `UNIQUE (tenant_id, label)`.
- Each tenant is **seeded with a small, deliberately domain-coherent default set**
  at provisioning; the seed is a starting point, not a fixed set.
- A tenant **curates its own list** (add / remove); the vocabulary is per-tenant,
  never global.
- Referencing rows hold a **foreign key** into their tenant's vocabulary, not a
  free-text string; selection is from the list.
- **Removing a term that is in use forces reassignment** — the term cannot be
  deleted while rows reference it; the removal atomically moves every referencing
  row onto another of the tenant's terms in the same operation, so no row is ever
  left dangling. Conflict codes are `<THING>_IN_USE` and `INVALID_REASSIGNMENT`
  (and `<THING>_EXISTS` on duplicate-label creation).
- The taxonomy **lives inside the bounded context that uses it**. There is no
  tenant-administration context yet (deferred to Enterprise foundation, roadmap
  0006), and each vocabulary is intrinsically about its own context, so it is
  owned where it is used. If a dedicated tenant-settings context later emerges,
  ownership can move with it.

Concretely, the three instances are:

| Context | Vocabulary | Table | Conflict codes |
|---|---|---|---|
| Communities & membership | `Kind` | `community_kind` | `KIND_EXISTS` / `KIND_IN_USE` / `INVALID_REASSIGNMENT` |
| Events | `Format` | `event_format` | `FORMAT_EXISTS` / `FORMAT_IN_USE` / `INVALID_REASSIGNMENT` |
| Knowledge capture & discovery | `ArtifactType` | `artifact_type` | `ARTIFACT_TYPE_EXISTS` / `ARTIFACT_TYPE_IN_USE` / `INVALID_REASSIGNMENT` |

`ArtifactType` is seeded with **Recording, Slides, RFC, ADR, Notes, Article, Repo**
— the kinds of knowledge a software CoP actually accumulates — and gives the
artifact library a clean classification facet without admitting free-text drift
("slides" / "deck" / "presentation").

## Context

ADR-0004 solved one instance (community kind) but the same modelling question has
now recurred twice. The Events redesign needed a contribution classifier and
correctly rejected a hard-coded `SeriesType` enum in favour of a tenant-managed
`Format`, explicitly noting that "a short ADR extending ADR-0004's pattern to
`Format` should be written" — which never happened. The Knowledge context now
needs an `ArtifactType` for discovery facets and faces the identical choice.

Three independent contexts reaching for the same structure is the signal that this
is no longer a one-off decision about `kind` but a **pattern** worth naming once,
so future contexts apply it deliberately rather than re-deriving it (or, worse,
reaching for an enum and contradicting the precedent as the first `SeriesType`
draft did). The driving shape is unchanged from ADR-0004: a classifier that is
**stable and small within a tenant** but **differs across tenants** maps naturally
onto a per-tenant vocabulary, and ADR-0003 already gives every table a `tenant_id`
discriminator, so this is convention rather than new infrastructure.

## Consequences

- New contexts have a **ready-made, decided answer** for "should this classifier be
  an enum or free text?" — neither: it is a tenant-managed taxonomy with the shape
  above. This removes a recurring design discussion and keeps the codebase
  consistent (the three taxonomies are near-identical in code and contract).
- `Format` is now **retroactively covered** by a recorded decision; no separate
  Events ADR is needed.
- Each such context gains a small list/add/remove curation surface ahead of the
  broader tenant-admin work in epic 0006, scoped to that context — and, today,
  ungated (any authenticated user may curate), consistent with ADR-0003's deferral
  of real tenancy enforcement.
- Referential integrity replaces validation-by-string everywhere the pattern is
  used; the force-reassignment rule guarantees the foreign key always resolves.
- The pattern is a **default, not a mandate**: a classifier that is genuinely
  global and fixed (the same for every tenant, never curated) may still be an enum.
  The pattern applies specifically when the vocabulary is per-tenant and editable.

## Trade-offs

- **More moving parts than a string column or an enum.** A table, seeding, and a
  curation surface per taxonomy is more than `@NotBlank` or `enum`. Accepted for
  the same reason as ADR-0004: the structure is what makes the classifier usable
  (filter, group, count, rename-once), and three contexts now benefit from the same
  small cost.
- **Force-reassignment is heavier than blocking or soft-deleting** a term. Accepted
  so a tenant can genuinely retire a term without being stuck behind referencing
  rows, and without leaving any row invalid — uniformly across all three contexts.
- **Seed defaults are a judgement call** per vocabulary (kinds of community, formats
  of contribution, types of artifact). Each seed is kept small and domain-coherent
  and is fully tenant-editable, so it only has to be a reasonable starting point.
- **Per-context duplication over a shared module.** Rather than extract a generic
  "taxonomy" library, each context owns its own near-identical table, entity, and
  service. We accept the duplication because it keeps bounded contexts independent
  (no shared kernel to couple them) and the code is small; a shared abstraction can
  be extracted later if the cost ever outweighs the coupling it would introduce.
