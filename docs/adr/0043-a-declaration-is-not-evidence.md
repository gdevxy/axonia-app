# ADR-0043: A declaration is not evidence

- **Status:** Accepted
- **Date:** 2026-09-16
- **Scope:** Repository-wide (the `expertise` bounded context)
- **Amended by:** [[docs/adr/0044-a-declaration-is-part-of-the-vocabulary.md]] · [[docs/adr/0045-the-map-draws-a-declaration-but-never-measures-it.md]] · [[docs/adr/0059-willingness-is-shown-and-never-ranked-as-evidence.md]]
- **References:** [[docs/adr/0034-a-reaction-is-not-appreciation.md]] · [[docs/adr/0017-personal-data-footprint-is-a-hard-gate.md]]

## Decision

**A member may say, in one community, that they are open to questions on an area, and that statement never becomes evidence.**
It claims willingness to be asked, not a level, so there is nothing in it to inflate.

**A declaration lives in its own table, `expertise_declaration`, never in `expertise_signal`.**
Suggestions, the expertise map and area aggregates read `expertise_signal` alone, so they cannot see a declaration by construction, not by a filter somebody has to remember.
A new reader of the expertise graph that should see declarations joins the table on purpose.

**It is its own tier, *Open to questions*, ranked below every evidence tier, and it gives way to evidence.**
It shows on two surfaces.
"Who knows X?" search lists it as that lowest tier, below every evidence tier.
My expertise shows it as its own declared lane, and a member with evidence in the same area keeps their evidence tier there and carries the declaration as a marker beside it.

**The same privacy choices apply to it as to evidence.**
An opted-out member and a hidden area are absent from search whether the match is a signal or a declaration, and a curator's rename carries a hidden area across for a member whose only tie to the tag is a declaration.

**It belongs to the community it was made in.**
Leaving that community deletes it; a curator's rename or delete there reaches it and reaches no other community.
It is personal data under ADR-0017: exported, erased and purged with its owner.

**Only the member makes or removes their own.**
Nobody declares for anybody else, and an impersonated session cannot declare or remove either.
At most 20 per community.

## Context

Expertise was demonstrated practice only, which made "who knows X?" blind to a newcomer with real experience and no activity in the community yet.
The first proposal for this gap was asserted skills with levels, beside the evidence.
A level typed by its owner is a number nobody checked, and once it sits in the same table as evidence every reader of that table has to be taught to discount it, forever.
The narrower claim, "ask me", needs no checking because it promises nothing about depth, and keeping it in a separate table makes the evidence-only readers correct without being taught anything.

A declared-only tag is not on the curation page, because the vocabulary is built from the tags content carries.
It becomes curatable the moment content carries it, and from then on its declarations move with it.
The add field suggests a community's existing areas first to keep the gap small.

## Consequences

- A new consumer of expertise data decides explicitly whether declarations belong in it; the default is that they do not.
- `CommunityMemberLeft` carries the community id, which the expertise module needs to delete the declarations in the community that was left.
- The tier enum gains a value that no evidence roll-up can return, which every exhaustive switch over `Tier` must handle.

## Trade-offs

- **Nobody checks a declaration.**
  A member can say they are open to questions on an area they barely know.
  That is accepted because the claim is only willingness to be asked: it carries no level, ranks below every evidence tier and is shown as declared, never as evidence.
- **A declared-only tag cannot be curated.**
  A misspelled or duplicate declaration stays until its owner removes it or content starts carrying the tag, because the curation page is built from content tags.
- **Leaving is final for declarations.**
  Rejoining a community does not restore what was declared there; the member declares again.
- **The two write paths are inconsistent under impersonation.**
  `ImpersonationWriteGuard` refuses the declaration writes, because a member is asserting something about themselves that an operator must not assert on their behalf.
  It does not refuse the older expertise preference writes (opt-out, hide and unhide an area, dismiss a signal), which predate this guard's list.
  Closing that gap is left for its own change.
