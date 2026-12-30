# ADR-0006: Community-scoped tag vocabulary

- **Status:** Accepted
- **Date:** 2026-07-13
- **Scope:** Backend
- **Supersedes:** [[backend/docs/adr/0003-org-wide-tag-taxonomy-with-community-bounded-curation]]

## Decision

The expertise tag vocabulary belongs to the **community**, not to the organization.

`expertise_tag_alias` and `expertise_tag_dismissal` both gain a `community_id` column and carry it in their primary key:

| Table                     | Key before                                | Key after                                                |
| ------------------------- | ----------------------------------------- | -------------------------------------------------------- |
| `expertise_tag_alias`     | `(organization_id, variant_tag)`          | `(organization_id, community_id, variant_tag)`            |
| `expertise_tag_dismissal` | `(organization_id, tag_low, tag_high)`    | `(organization_id, community_id, tag_low, tag_high)`      |

Every read of the alias map and the dismissal set is filtered by the community being viewed, and every curation write - merge, split, park, un-park, and the new rename and delete - applies to the curating community alone.
A merge made in one community no longer canonicalizes tags for any other.

The community-bounded write guard introduced by ADR-0003 (`requireTagsInCommunityVocabulary`) is retained, but its job changes.
It is no longer the boundary - the schema is - and it now only stops a curator from writing rows about tags their community has never produced a signal for.

## Context

ADR-0003 recorded a deliberate mismatch: authority to curate is granted per community through the `canCurateTags` policy axis, while the data those grants write - aliases and dismissals - was stored per organization.
It accepted the resulting cross-community reach as "the product's documented intent rather than an oversight," on the reasoning that a tag shared by two communities ought to be curated once for everyone, and contained the reach with a service-level guard rather than with the schema.

Two things have made that untenable.

The first is a new capability.
A curator can now **rename** and **delete** a tag, and unlike merge and split those verbs are not a lens over the graph - they rewrite the tag on the content itself, in the library's artifacts and in the events context's topics and talk slots.
A guard that was adequate while every verb was reversible and non-destructive is not adequate for a verb that destroys data.
Delegating destructive power org-wide, on the strength of a grant made in a single community, is not a trade anyone would knowingly accept.

The second is that the original reasoning does not survive the enterprise case it was meant to serve.
An organization holds several communities, and two guilds may have entirely unrelated vocabularies.
Curating a shared tag once was framed as a convenience; in practice it means a curator in one guild reshapes the expertise graph of a guild they have no relationship with, using authority that guild never granted them.
`canCurateTags` is scoped to a community precisely because trust is scoped to a community.
The storage should say the same thing the permission says.

For a self-serve hub, where the organization *is* one community, the distinction collapses and nothing observable changes.

## Consequences

- A curator's reach is bounded by the schema rather than by a service rule, so any future write path that forgets the guard still cannot escape its community. ADR-0003 explicitly flagged the absence of such a database-level invariant as a residual risk; that risk is now closed.
- Destructive curation - rename and delete - can be delegated through the existing per-community `canCurateTags` axis without granting anyone power over content they do not steward.
- `ExpertiseService.areas`, `whoKnows`, the self-view and `ExpertiseCurationService.suggestions` all canonicalize through the vocabulary of the community being viewed, so the same raw tag can legitimately resolve differently in two communities. That is the intended meaning of a community-owned vocabulary, not a defect.
- Existing alias and dismissal rows are migrated by fanning each out to every community whose vocabulary contains the tags it names, so no curation work already done is lost. A row naming tags no community uses is dropped.

## Trade-offs

A tag genuinely shared by two guilds must now be curated in each of them.
Merging `kafka` into `apache-kafka` for the Data guild leaves the Backend guild's graph untouched, and its curator has to make the same call.

That duplication is the honest price of containment, and it is smaller than it looks: the "All tags" list a curator works from was already community-scoped, so no extra tags appear in front of them - only the effect of their decisions has been pulled back inside the boundary their permission was always drawn around.

The organization loses a single canonical taxonomy.
Nothing in the product reads expertise across communities today - search, areas and the self-view are all community-scoped - so there is no query this breaks.
Should a cross-organization view of expertise ever be wanted, it will have to reconcile several community vocabularies rather than read one, and that reconciliation is a real cost this decision accepts.
