# ADR-0059: Willingness is shown, and never ranked as evidence

- **Status:** Accepted
- **Date:** 2026-11-11
- **Scope:** Repository-wide (the `expertise` bounded context, and the `learning` and `communication` contexts it reaches)
- **Amends:** [[docs/adr/0043-a-declaration-is-not-evidence.md]]
- **References:** [[docs/adr/0044-a-declaration-is-part-of-the-vocabulary.md]] · [[docs/adr/0045-the-map-draws-a-declaration-but-never-measures-it.md]] · [[docs/adr/0048-learning-is-its-own-bounded-context.md]] · [[docs/adr/0017-personal-data-footprint-is-a-hard-gate.md]]

## Decision

This ADR **amends** ADR-0043 rather than superseding it.
Its core rule stands: a declaration claims willingness to be asked, never a level, it is its own tier ranked below every evidence tier, and it never becomes evidence.
What changes is how far that willingness is shown, how it orders people who already share a tier, and how a member steps back from it.

**Willingness is shown wherever a face answers a question about an area.**
A person open to questions on the area being shown wears the **open ring**, a dashed ring around their avatar, and a search card carries an *Ask about kafka* invitation.
The ring is dashed because a dashed line already means "declared, not proven" on the tier badge and on the map's outlines.
Three surfaces show it beyond search and the member's own page:

| Surface | What it shows | What it never does |
| --- | --- | --- |
| The *Open to questions* shelf on the Expertise page | One card per area someone is open on, with their faces, newest declaration first | List or order people; it orders areas |
| The member's own learning list ([[docs/product/learning]]) | For each area they want to learn, who else is open on it, or *Nobody open yet* | Recompute who is open; it reads expertise's answer |
| A one-time in-app notice to learners | That a member is now open to questions on an area the learner holds | Go out by mail, repeat, or go out for a declaration others cannot see |

**Inside a tier, people open on the area come first; across tiers, nothing moves.**
A practitioner who also declared the area is listed before a practitioner who did not, and a declaration-only person still ranks below every evidence tier.
Speaker suggestions keep the evidence-only order with no open-first step, because a suggestion puts somebody in front of a room and willingness alone does not earn that.
The coverage readings and the signals remain untouched by any declaration.
Search gains a third narrowing, *Open to questions*, beside *Anyone* and *Practised*, each showing its count before it is chosen.

**Pause is one rule, applied once, in the read every reader of declarations shares.**
A member can switch *Taking questions* off.
While paused, their declarations count as absent for every reader except the member's own expertise pages: search, the shelf, the learning list, the notice, the map's outlines and declared-only areas, the "can be asked" counts, curation's counts and the agent's reads alike.
Their declarations are kept and return unchanged when they switch back on.
The pause is the member's across every community of the organization, because it answers "I am busy this month", not "I am busy here".
**Curation keeps the tag.** A curator still sees a name only a paused declaration carries and can merge, rename or delete it, because the vocabulary is every name the community produced; only the count beside it treats the paused declarer as absent.

**The notice belongs to learning, and expertise only announces.**
Expertise announces a declaration others can see the moment it is made; a declaration made while paused, opted out or on a hidden area announces nothing, and is never announced later.
Learning decides who cares, the current members holding that area on their list other than the declarer, and hands the message to communication as an in-app entry only.
The notice is judged again at delivery by the same visibility read: a declarer who removed the area, hid it, opted out or paused before it went out tells nobody, and the dropped delivery is never retried.
It is told at most once per declarer, area and learner, ever: the outbox's own one-message-per-subject and one-delivery-per-recipient rule is the once-only record, and the expired-message record keeps it once-only after the content ages out.

**Every new fact is personal data under ADR-0017.**
The pause is exported, erased and purged with its owner.
Erasing a declarer deletes every notice about them, for every recipient, and the expired records whose subject names them.

## Context

ADR-0043 made a declaration safe by keeping it out of evidence, and in doing so made it nearly invisible.
It showed only as a dashed badge and one muted line on a search result, and only to somebody who had already typed the right word.
A member holding an area on their learning list was never shown who would welcome their question, so the declaration promised willingness and the product hid the promise.

Showing it everywhere raised the risk ADR-0043 exists to prevent: that willingness starts to pass for knowledge.
The line is drawn at the tier.
Inside a tier, two people have the same evidence by construction, so preferring the one who asked to be asked tells the reader something true and claims nothing about depth.
Across tiers, ordering by willingness would let a declaration outrank evidence, which is exactly what ADR-0043 forbids.

Pause had the same shape of problem as ADR-0043's own separate table.
Filtering paused people per surface would leave the next surface to remember the filter, and two numbers on one screen, such as the shelf's count and the search's, would disagree the day one surface forgot.
Putting the rule in the one read every surface shares makes every current and future reader correct without being taught anything, and leaves the member's own pages as the deliberate exception.

The notice could have lived in expertise, which knows the moment of declaring, but who wants to learn an area is learning's knowledge, and ADR-0048 keeps expertise from ever depending on learning.
An announcement from expertise that learning listens to keeps that direction, and learning already reads expertise's vocabulary the same way.

## Consequences

- A new reader of declarations sees paused members as absent by default; a reader that must see them, as the member's own pages and curation's vocabulary do, goes around the shared read on purpose.
- Expertise publishes two more things to its neighbours: who is open on each area of a community, and the announcement of a visible declaration.
  It still depends on nothing in learning.
- Learning becomes a sender in communication, owning one message type that is never mailed and has no mail preference to set.
- Communication gains two capabilities any sender can use: a message that only ever becomes an entry, and the erasure of every message, and every expired record, that exists to say something about the person being erased.
- The notice links to the search for the area narrowed to the people open on it, since no profile carries a contact channel; asking someone directly ([[docs/roadmap/0093-ask-someone-who-knows]]) will replace that link's destination.
- After a curator merges an area, a remove and redeclare notifies the same learners again, accepted because merges are rare and the notice stays one per area name.

## Trade-offs

- **Willingness edges out recency inside a tier.**
  A practitioner who declared is listed above a practitioner with more recent activity who did not.
  That is accepted because both have the same tier and the reader is looking for someone to ask.
- **The notice is told once, and only at the moment of declaring.**
  An unpause, a curator's merge or rename, or a learner adding the area later sends nothing, and a declaration held back by a pause, an opt-out or a hidden area is dropped for good rather than sent when the control lifts.
  The learning list already shows those people, and a delayed notice would reveal when a control was lifted.
- **The notice is enqueued inside the declaring request.**
  A failure to queue it fails the declaration, rather than leaving a declaration whose learners were silently never told.
- **A curator does not see a paused declarer in a tag's count.**
  The name stays curatable, but a tag only paused declarations carry reads as carried by nobody until the pause ends.
- **Pause is per organization, not per community.**
  A member busy in one guild and happy to help in another has to choose; the simpler answer was preferred for the question a pause actually answers.
