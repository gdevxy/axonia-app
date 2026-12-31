# ADR-0046: The map draws contributions, and a face belongs to the contribution

- **Status:** Accepted
- **Date:** 2026-09-21
- **Scope:** Repository-wide (the `expertise` bounded context)
- **Amends:** [[docs/adr/0045-the-map-draws-a-declaration-but-never-measures-it.md]]
- **Amended by:** [[docs/adr/0069-the-map-is-a-ball-of-threads-and-contributions-lie-over-time.md]], which draws tags as knots, keeps contributions on the picture over time and withdraws the face

## Decision

**The unit the map draws is a contribution, not an area.**
One mark is one surviving `expertise_signal` row: a real record with an author, a date, a title and a page to open.
Areas do not disappear; they become the regions contributions land in, so the shape of the practice is still the shape of what sits next to what.

Because the unit is a record rather than an aggregate, the map may show a title, a date and an author.
Coverage readings and speaker suggestions stay aggregate and evidence-only, exactly as ADR-0044 and ADR-0045 leave them.
The three surfaces now differ in what they are allowed to say, and this is the line: the map describes single events, the readings measure sets, and a suggestion puts a person in front of a room.

**A face is a property of the contribution, never of the person.**
A mark may carry the author's face, and that face is attached to one event on one date, the way a byline is.
There is no mark for a person, no size that grows with a person's output, and no ordering of people.
A prolific member appears as many small separate marks scattered across the areas they work in, which is a weaker signal of prominence than the readings panel already gives with *top holder*.

**A face is gated on the contribution's reach, and never on the person's record.**
It appears only on a presented slot whose attendance is above zero and at or above the seventy-fifth percentile of attendance among the presented contributions in the same payload that have any.
The threshold is a percentile of the community's own attendance rather than a fixed headcount, so a twelve-person guild is not ruled out in advance of ever showing a byline.

The floor at zero is part of the rule, not an implementation detail.
Attendance is read as a count, so a talk nobody attended is a measured zero rather than an unknown, and a community that has never tracked attendance sends zero for every talk it has ever held.
A percentile of zeroes is zero, every talk clears it, and the map becomes exactly the gallery this decision forbids.
With the floor, a community with no attendance recorded anywhere shows no faces at all, and the map is correct without them.

**What this forbids.**
Any change that attaches a face to a person rather than to an event, sizes anything by a person's output, or orders people, is the thing [[docs/roadmap/0066-the-shape-of-what-a-community-knows.md]] rules out, whatever it is called.

**An offer is drawn as a region's halo rather than as a property of a node.**
This is the amendment to ADR-0045.
That ADR's rule is unchanged in substance: an area carried only by declarations is still visible, and a declaration is still drawn and never measured.
What changes is the shape it takes, because there are no longer nodes to carry a mark.
An offer is a dashed outline over its area's region, and an area carried only by declarations is an outline on open water, which is exactly what it is.
A declaration is never a mark, because nothing happened at a time and there is nothing to open.

## Context

The map drew twenty-three circles and the lines between them, and it was shallow for a structural reason rather than a cosmetic one.
An area is already an aggregate.
A community has a few dozen of them however much it has done, so the picture can never be dense, and density is what makes a map read as a territory rather than a slide.
Nothing on it could be opened, because an area has no page.
Nothing on it had a date, an author or a title, because the aggregate threw all three away before the map was drawn.

The page around it was not shallow: the readings carry every fact, the search finds a practitioner, the evidence trail names the talk and links to the session.
The map was the one surface showing the least while occupying the most space, and no amount of restyling could change that, because the shortage was in what it drew.

A community with twenty-three areas has thousands of contributions, and they were already in the database.

The reason this needs an ADR rather than only a design is the face.
Drawing a person on a community surface looks, at a glance, exactly like the people-leaderboard roadmap 0066 forbids, and the distinction that makes it acceptable is not visible in the code that draws it.
It has to be written down, because the next person to touch it will otherwise reach the obvious conclusion that if some contributions show a face, more of them should.

## Alternatives considered

**A face on every person-led contribution.**
Tried in the prototype.
It put a face on 36% of marks and the picture immediately became a picture of who appears most often, which is the leaderboard the expertise model rules out.
Gating on the contribution's reach brings that to under 12%, measured on a realistic distribution, and a test holds it under 15%.

**A fixed attendance threshold.**
Rejected because it decides in advance that a small community never has a talk worth a byline.
A percentile of the community's own attendance asks the same question of every community without assuming its size.

**No faces at all.**
This would have been the safe reading of 0066, and it was the starting position.
It was rejected because a contribution genuinely has an author, the product already shows that author everywhere else the contribution appears, and hiding it on the map alone would make the map disagree with the evidence list rather than protect anyone.

## Consequences

- The map costs a second, much larger read. It is capped at 5,000 contributions and fetched only when the map is the view on screen, and no number the page states comes from that payload, so the cap never changes a fact.
- The cap is newest-first, so past it the map is a window on recent history rather than a thinner picture of all of it. Two things follow for a community large enough to reach it. The stream's axis begins at the cap boundary, so an old subject's arrival is not merely faint, it is outside the frame. And an area whose activity is entirely older than the boundary draws as a region with no marks and no elevation, which is what this ADR otherwise reserves for an area carried only by declarations, while the readings panel beside it correctly reports its practitioners and its last activity. The map therefore says where it stops, rather than letting a reader take the window for the whole record.
- A contribution on the wire carries an `EvidenceItem`, so the map resolves titles, deep links and type badges through the code the evidence list is already correct with, and the two cannot drift.
- Reach is a new cross-module read: `expertise` declares the port and `events` answers it from `session_attendance`, batched, with a miss as a value.
- A member's opt-out, hidden area or dismissed signal removes their contributions from the map through exactly the predicate the practitioner search uses, and nothing records that anything was removed. The absence is indistinguishable from never having contributed, which is the property the opt-out has to have.
- The map draws four glyphs, one per source type, and falls back to four merely-distinguishable shapes below seven pixels. A tenant-managed section type's own icon is not drawn on the map; it appears in the detail strip, where there is room to read it.
- WebGL2 is now required to see the map at all. A browser without it gets the readings panel alone, which is the same outcome as a phone and is complete on its own.

## Trade-offs

- **The map can now be wrong about a person in a way it could not before.**
  A face names somebody on a community surface, so a stale display name or a stale photo is now visible there too.
  Accepted because both come from the same directory the rest of the product renders, so the map is no more wrong than the member list beside it.
- **The percentile is relative, so the same talk earns a face in one community and not in another.**
  Accepted deliberately: the alternative absolute rule is wrong for every community that is not the size it was tuned for.
- **The globe permanently hides a hemisphere.**
  The flat reading exists partly for that reason, and the toggle between them is not a preference, it is the answer to the limitation.
- **Two readings of one dataset must agree forever.**
  The terrain and the stream are built from one placement and one set of contributions, which is what keeps them honest, and it means a change to placement changes both.
