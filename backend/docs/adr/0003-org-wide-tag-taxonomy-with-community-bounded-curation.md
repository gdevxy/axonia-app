# ADR-0003: Org-wide tag taxonomy with community-bounded curation

- **Status:** Superseded by [[backend/docs/adr/0006-community-scoped-tag-vocabulary]]
- **Date:** 2026-07-10
- **Scope:** `dev.axonia.expertise` (backend)
- **Relates to:** `security-review.md` Finding 3 · [[docs/product/expertise.md]]

## Decision

The expertise tag taxonomy stays organization-wide.
Aliases (merges) and dismissals (parks) are stored and read at organization scope, exactly as before.
Curation authorization stays delegated per community, through the existing `canCurateTags(communityId, userId)` axis.
What changes is that every curation write is now bounded to the tags that actually appear in the curating community's own vocabulary.
A community's vocabulary is its raw signal tags, the canonicals those tags currently resolve to, and every variant already aliased to those canonicals.
`ExpertiseCurationService.requireTagsInCommunityVocabulary` computes this set from `ExpertiseQueryRepository.allTags(org, communityId)` and `TagAliasRepository.aliasMap(org)`, and `mergeMany`, `split`, `dismiss`, and `undismiss` all call it before writing, rejecting any tag outside the set with `ValidationException("TAG_NOT_IN_COMMUNITY", ...)`.
A curator can still merge, split, or dismiss a tag pair that is genuinely shared with other communities, because a shared tag is by definition present in their own community's vocabulary too.
What a curator can no longer do is reach into a tag that their community has never produced a signal for, has never resolved to as a canonical, and has never seen as a variant.

## Context

Finding 3 in `security-review.md` observed a scope mismatch: `requireCurationAccess(slug)` authorizes per community, but `tagAliasRepository.addAlias` and `tagDismissalRepository.addDismissal` persist at organization scope only, with no community column.
Because `ExpertiseService.areas` and `whoKnows` both read `aliasMap(org)` without any community filter, a curator granted `canCurateTags` in a single, possibly low-trust community could merge, split, or dismiss tags that immediately reshape expertise canonicalization for every other community in the organization, including ones they have no relationship to.
The security review's own remediation options were to either scope the alias and dismissal data to the community that wrote it, or to make the underlying permission organization-level instead of per-community.
Neither option fits the product as designed.
`docs/product/expertise.md` documents merges and the "Not a match" park verdict as explicitly organization-wide: a merge is "visible" and a park "parks the pair as 'won't do' ... organization-wide like a merge, permanent, and reversible only through the undo toast."
Community-scoping the data would fragment a taxonomy the product intends to be shared, and an org-level permission would take curation away from the per-community delegation the product also intends.
The alignment recorded here keeps both product intents intact and instead narrows what a per-community grant can reach: not the whole org's tag space, only the part of it the curating community actually touches.

## Consequences

Tags that are genuinely shared across communities are still curated once, for the whole organization, matching the documented product behavior.
A curator whose grant comes from a single, possibly low-trust community can no longer reshape the canonicalization of a vocabulary their community has never produced a signal in.
The residual power a curator retains is bounded and intentional: they can still affect org-wide canonicalization of tags their own community genuinely shares with others, which is the product's documented intent rather than an oversight.
`suggestions` is unaffected because it already derives its candidate pairs from the calling community's own `allTags`, so it never offered a foreign tag to begin with.
The guard adds one repository read (`allTags`) and one alias-map read (already fetched for the alias-cycle checks in `mergeMany`) per curation write; both are small, per-community-scoped lookups with no new schema or migration required.
Because the guard is enforced in the service and not the database, any future write path that bypasses `ExpertiseCurationService` would need to reimplement it; there is no database-level invariant backing this boundary.
