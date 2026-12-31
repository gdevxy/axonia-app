# ADR-0045: The map draws a declaration, but never measures it

- **Status:** Accepted
- **Date:** 2026-09-18
- **Scope:** Repository-wide (the `expertise` bounded context)
- **Amends:** [[docs/adr/0043-a-declaration-is-not-evidence.md]] · [[docs/adr/0044-a-declaration-is-part-of-the-vocabulary.md]]
- **Amended by:** [[docs/adr/0046-the-map-draws-contributions-and-a-face-belongs-to-the-contribution.md]], which keeps this rule and changes only the shape an offer takes, because the map no longer has nodes to mark
- **Amended by:** [[docs/adr/0069-the-map-is-a-ball-of-threads-and-contributions-lie-over-time.md]], which draws an offer as a dashed ring round a tag's knot

## Decision

This ADR **amends** ADR-0043 and ADR-0044 rather than superseding either.
The core rule of ADR-0043 stands: a declaration claims willingness to be asked, never a level, and it never becomes evidence.
What changes is one of the three surfaces ADR-0044 left evidence-only.

**The topic map draws an area carried only by declarations, and marks every offer on every area.**
An area nobody has practised here appears as a node, and an area where people practise and others have also offered to answer carries both facts at once.
The map answers what a community knows, and what somebody offered to answer on is part of that.

**A declaration is drawn, never measured.**
A node's size stays the number of practitioners, so an offer can never inflate an area into looking practised.
An offer is a distinct mark, not a larger circle, and it uses the same visual language as the *Open to questions* tier badge so the map and the search agree about what a declaration looks like.

**A declaration links areas the way practice does.**
One person carrying two areas links them, whether they practise both or have offered to answer on both.
Without this a declared area would sit link-less at the margin, outside every neighbourhood, and a vocabulary with many of them would lose its neighbourhood structure altogether.

**Coverage readings and speaker suggestions stay evidence-only.**
A reading orders areas by something it measures, and "ask me" carries no measure to order by.
A suggestion puts a person in front of a room, which willingness alone does not earn.
Every reading therefore skips an area with no activity, and such an area draws its offer but never occupies a row or carries a reading badge.

**An offer count is never called an offer in code or in copy.**
`offeredCount` on the same read model already means OFFERED signals, a person who offered to present.
The phrase is *open to questions*, which the tier, the badge and the product doc already use.

## Context

ADR-0043 kept declarations out of every aggregate by construction, because a table that holds only evidence makes its readers correct without teaching them anything.
ADR-0044 then found the cost of that: shipped, it "produced a feature nobody could find".
A member declared an area, it appeared in no list on the community's page, and no reader could guess the word to search for.
So the areas list began joining declarations on purpose, and ADR-0044 recorded that the guarantee now held for three narrower surfaces as a rule a reader must know rather than a property of the table they query.

The map is the last of those three where the same cost is still being paid, and it is the surface a reader opens precisely to find out what a community knows without already having the word.
Shown only what the community has done, that reader sees no sign that anything was offered: an area three people practise and two more will answer on looks the same as one nobody volunteered for, and an area carried only by offers does not exist.
The more inviting half of the answer was missing from the view whose whole job is to show the shape of the whole.

Extending ADR-0044's reasoning to the map does not weaken ADR-0043, because the two remaining surfaces keep the rule for a reason that does not apply here.
Reading and suggesting both rank, and ranking is the act ADR-0043 was protecting: an unchecked claim must not order anything or earn anyone a stage.
Drawing a shape ranks nothing, so the map can carry a declaration without asserting anything about it.

The same change also removes two coverage readings whose ordering asserted more than the data supported, which is recorded in the design rather than here: that is a product judgement about which questions the readings answer, not a decision about what a declaration is.

## Consequences

- The topic map read joins `expertise_declaration`, using the call the areas read already makes, so no new query shape reaches the database.
- Two fields on the map's read model become nullable, because an area with no activity has no top holder and no last activity. Every consumer decides what to do with their absence.
- A reader of expertise data now has three rules rather than two: area aggregates and the topic map see declarations, readings and suggestions do not, and nothing sizes or ranks by them.
- Declarations count toward the vocabulary floor that turns the map on, so a community can reach a drawable map on declarations alone.
- A link on the map no longer means "the same person practises both", so the wording that claimed it changes wherever it appears.
- The visual language of *Open to questions* is now shared by the badge and the map, so it lives in one place and the two cannot drift.

## Trade-offs

- **The map is no longer purely a record of practice.**
  A reader who assumed every node was earned now has to read the mark to know.
  Accepted because the alternative is a map that quietly under-reports what the community can answer, and because the mark is distinct rather than a matter of degree.
- **A declared area can pull the shape around.**
  Declarations make links, so an unchecked claim can influence which neighbourhood an area sits in and which anchor names it.
  Accepted because the alternative, a drift of link-less nodes at the margin, degrades the neighbourhood structure for every area rather than one.
- **The guarantee is now entirely a rule.**
  ADR-0043's original strength was that a reader could not see a declaration even if they forgot it existed; after ADR-0044 that held for three surfaces, and after this one for two.
  What protects the remaining two is a filter somebody has to remember, so each of them carries a test that fails if a declaration ever reaches it.
