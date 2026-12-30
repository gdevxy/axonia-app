# Roadmap: The areas a leader can name

- **Status:** Shipped
- **Stakeholders:** CoP Leader (primary, tending the vocabulary); Member (secondary, reading the map)
- **Theme:** CoP operations
- **Date:** 2026-09-22
- **Follows:** [[docs/roadmap/0066-the-shape-of-what-a-community-knows]], which decided that a neighbourhood is derived and not owned, and [[docs/roadmap/0089-a-map-of-contributions]], which draws those neighbourhoods as terrain
- **Extends:** [[docs/roadmap/0016-delegable-curation-and-health]], whose `canCurateTags` capability already governs the surface this lands on

> **Shipped.** A curator names an area on the Curation page and places canonical tags in it, at most one named area per tag.
> The map draws named areas first, under the curator's own name and marked as a different kind of headline, and detection groups only the unclaimed remainder.
> The reading panel states the split, *4 named areas, 3 detected*.
> An empty panel offers to start from a detected neighbourhood; deleting a named area returns its tags to detection.
> A rename carries a tag's placement, a delete removes it, and a merge re-homes a variant's placement onto its canonical, so a stored placement is always a canonical tag.
> Nested named areas, a description, practitioner search and the public portfolio stay out, as the open questions below still stand.

## Problem / Opportunity

The map groups topics by label propagation over the link graph, and the link graph says one thing only: the same people practise both.
That produces neighbourhoods that are honest and sometimes wrong.
`postgres` sits beside `kafka` because one broad engineer carries both, and the two topics a leader would have put together sit in different areas because nobody happens to practise them at once yet.
The leader can see the mistake, knows the practice, and has no way to say so.

The only lever over the vocabulary today is **merge**, and it asserts sameness.
A leader who wants to say "these three belong together" has to make them one tag, which destroys the distinction and rewrites real content in knowledge artifacts and event slots to do it.
The absence of a grouping tool is very likely producing lossy merges, because merge is the only tool in the drawer.

## Why it matters

The map's job is orientation, and orientation fails at exactly the point where a reader new to the practice cannot tell an area apart.
A leader has the one input the graph structurally does not have, which is knowledge of what the words mean.
Letting them supply it costs the product nothing it currently claims, and it is the difference between a picture that is defensible and a picture that is useful.

It also gives merge back its meaning.
Grouping and aliasing become two different verbs with two different consequences, and a leader stops reaching for the destructive one.

## Sketch

A fourth verb on the existing Curation page, beside merge, rename and delete: **an area with a name, holding a set of canonical tags.**

- A leader creates an area, names it, and drops canonical tags into it.
- The map draws that area with the leader's name over it instead of `AROUND KAFKA`, in its own colour, with its members pulled together by the same cohesion the layout already applies.
- Tags in no named area are still grouped by detection, exactly as today.
- Deleting a named area returns its tags to detection. That is the whole of the revert.

The two systems run side by side rather than one replacing the other, which is what makes adoption incremental: a leader names the three areas they care about on a Tuesday and the rest of the map keeps working untouched.

## Decided: a named area is an object, a neighbourhood is not

[[docs/roadmap/0066-the-shape-of-what-a-community-knows]] declined a curator-named neighbourhood, and that decision stands unchanged.
A partition is recomputed on every load, its boundaries move as signals accrue, and a name attached to it would be a name attached to nothing.

What is proposed here is a different object and the objection does not transfer.
A named area is a stored row with its own identity, authored by a person, holding an explicit list of tags.
It does not move when the graph moves, because it was never derived from the graph.
Detection continues to do exactly what it does today over whatever the leader has not claimed.

The distinction is load-bearing and belongs in the language of the product:

| | Neighbourhood | Named area |
| --- | --- | --- |
| Where it comes from | label propagation over shared practitioners | a leader typed it |
| What it claims | these are practised by the same people | a person says these belong together |
| Its name | its anchor, `around kafka` | whatever the leader wrote |
| Lifetime | this render | until someone deletes it |
| Who owns it | nobody | the community, through `canCurateTags` |

## Decided: the map never blends the two claims

A leader's name and a derived anchor are different assertions about different evidence, and a reader who cannot tell them apart is being misled by the more confident-looking one.

So they are drawn differently and said differently.
A named area carries its own name.
A neighbourhood keeps `AROUND KAFKA` and its three lengths from 0066, including the long form that spells out what the claim actually is.
The reading panel states the split in the same reporting voice the coverage readings already use: `4 named areas, 3 detected`.

Nothing here claims a named area is better.
It is a different kind of statement, and the product's existing rule that it reports rather than judges applies to its own machinery too.

## Decided: at most one area per tag, and no obligation to cover the map

A tag belongs to **at most one** named area.
The map paints a tag one colour and stands it on one piece of ground, so overlapping areas would force an arbitrary tiebreak between two things a human deliberately said, which is the worst of both.
Attempting to add a tag that another area already holds offers to move it, and names the area it would leave.

A leader is under **no obligation to place every tag**.
Coverage is not required, is not measured, and is not nagged about.
The remainder is not an error state, it is the default state, and the product must not learn to treat an uncurated community as an unfinished one.

**Declined:** nested areas, and areas of areas.
Nothing in the drawing can render a hierarchy, the terrain has one level of ground, and a structure the map cannot show is a structure nobody will maintain.
Revisit only if a community runs out of room at one level, which at the vocabulary sizes seen so far it does not.

## Decided: it groups, it does not invent practice

A named area changes **which tags are drawn together and what the group is called.**
It changes nothing else.

- Link weights stay the count of people who practise both. A leader cannot create an edge.
- The heightfield stays the contributions. A leader cannot raise ground.
- The coverage readings stay evidence. `Held by one` does not become `held by one, unless someone grouped it`.

This is the line that keeps the feature safe to ship.
Curation reorganises the picture; it never edits the facts the picture is drawn from.
If a leader wants `kafka` to look busier, the only way remains for the community to do something with Kafka.

## Decided: it lives on the Curation page, under the capability that is already there

The surface is `/communities/{slug}/expertise/curation`, gated by `canCurateTags`, which [[docs/roadmap/0016-delegable-curation-and-health]] already made delegable per community through the management policy.
No new capability, no new page, no new nav entry.

That is the right home on the merits and not only on convenience.
Curation is already the one place where a human's judgement is allowed to sit on top of the vocabulary, it already writes a leader-authored relation over canonical tags in `expertise_tag_alias`, and its read path already folds every tag through `AliasResolver`.
A named area is the second such relation and composes with the first for free: it holds *canonical* tags, so merging a variant into a canonical that sits in a named area needs no further thought, and renaming a canonical follows into the area the way it already follows into content.

The one interaction that needs a rule is **delete**.
Deleting a tag removes it from any named area it sat in, and an area emptied that way is kept rather than swept up, because it was named by a person and its disappearance should be a person's decision too.

## Decided: the revert is deleting the area, and there is no global switch

The obvious alternative is a community-level toggle, "use automatic grouping", which suspends every named area at once.

It is declined.
A switch is a second source of truth about what the map is showing, and it produces the support question nobody can answer from the screen: the leader's areas are there, they are correct, and the map is ignoring them for a reason that lives on a different page.
The remainder rule already gives a precise, local revert: remove one area and that region of the map returns to detection immediately, leaving everything else alone.
Deleting all of them is the global revert, and it is not a hidden state.

## Sketch: what it costs

Roughly, and to be confirmed by a plan rather than by this document:

- One migration. An `expertise_area` table keyed by `(organization_id, community_id)` with a name, and an `expertise_area_tag` table with a unique constraint on `(organization_id, community_id, canonical_tag)` which is what enforces "at most one area per tag" in the database rather than in a service.
- Both tables carry the org RLS policy every table in this schema carries, and both are pruned by the same orphan sweep the vocabulary tables already have.
- Endpoints beside the existing curation ones: create, rename, delete, add tag, remove tag.
- The map endpoint returns the named areas alongside `{topics, links}`, and `ExpertiseMapView` seeds its grouping from them before handing the remainder to `detectNeighbourhoods`, which keeps the clustering that already works untouched.
- One new panel on the Curation page, and the map's label layer learns a second label kind.

**Worth doing in the first cut:** seeding an area from a detected neighbourhood in one click, pre-filled with its members, so the leader starts from what the graph found rather than from an empty box. Adoption of a blank-page tool is close to zero, and the detected grouping is right often enough to be a good first draft.

## Open questions

- **Does a named area get a description?** A name is a handle; a sentence would let a leader say why these belong together, which is the one thing the map can never derive. It is also a field nobody fills in.
- **Should an area be able to hold a tag with no contributions?** Today an area with no marks has no ground, so a leader could name something into existence that the map refuses to draw. Either the drawing changes or the panel says so.
- **Does the public portfolio ([[docs/roadmap/0085-public-community-portfolio]]) show named areas?** A leader-authored name is far more presentable than `around kafka`, which makes this the first curation act with a visible outward consequence, and that deserves its own decision rather than falling out of this one.
- **Does a named area belong in search?** Filtering practitioners by an area the leader defined is an obvious next step and is deliberately out of scope here.

## Success signal

A leader names areas and then leaves them alone, which is the tell that the grouping matched the practice rather than needing constant tending.
Secondarily, merges drop: the destructive verb stops being used for a job it was never the right tool for.
