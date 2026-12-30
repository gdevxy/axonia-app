# Roadmap: The promise the room hears back

- **Status:** Shipped
- **Stakeholders:** CoP Leader (primary); Member as the assignee who owes the answer (secondary)
- **Theme:** Meetings & cadence (follow-up and rhythm)
- **Date:** 2026-09-19
- **Revisits:** [[docs/roadmap/0036-operational-work-items-tasks-a-community-tracks-to-done]]

> **Shipped.** The action item is now its own aggregate, bound to a checkpoint session it owes
> an answer at, and a session's follow-up carries a done/carry/drop pass over everything pinned
> to it.
> The old `TopicKind.ACTION` path is fully retired.

## Shipped

Extracted **action item** out of `Topic` into its own aggregate: it never occupies a slot and never touches a session's schedule.
It carries a title, an optional description and tags, an optional assignee (resolved against the community's roster, refused rather than guessed on an ambiguous or missing reference), an optional due date, an immutable **origin session** when raised from a held session's discussion, and a **checkpoint** - the session it is answered at.
A checkpoint is either **pinned** (an organizer named a specific session) or **late-bound** (unpinned, floating to the community's soonest upcoming session, or to none when none is scheduled).
The moment a session is confirmed held, every open, unpinned item already waiting on it pins to it, giving that session's follow-up pass a fixed list; cancelling or skipping a session that held pins clears them so those items float on.
Capture shrank to a title, an assignee and the checkpoint session, with description and due date behind "More".
Recording a session's follow-up now also presents every item pinned to it a three-way outcome - done, carried, or dropped - defaulted to carry: done closes and credits the assignee through the same route an explicit close uses, carried unpins the item and bumps a visible **carry count** ("Carried once", "Carried N times"), dropped settles it with no credit.
The session that owes an answer surfaces those items under "To verify" ahead of its own agenda.
The backlog's kind filter dropped to requests and offers only; action items moved to their own **Action items** tab, grouped by checkpoint session, soonest first, with settled ones under **Past** beside the topics whose session already happened.
Each row carries its own edit, drop and delete, so an item can be corrected or retargeted without waiting for a session, and every checkpoint date is read on the clock that governs its session rather than the reader's.

## Deferred (open for a product decision)

- **Carry does not retarget.** A carried item always floats to whichever session comes next; there is no way to carry it forward to a specific, chosen session instead of the soonest one.
- **Nothing escalates on repeated carries.** A high carry count is a visible chip, not an escalation: no nudge, reassignment, or organizer alert fires because a promise keeps being carried.
- **The overdue nudge still keys on the due date**, not on the checkpoint being reported. A session whose checkpoint answer is overdue reports no more loudly than one whose work is merely late.
- **Promotion to a talk was not built.** An action item discussed at length still cannot become a slot; the two remain entirely separate paths.

## Problem / Opportunity

An action point raised in a session is a promise made to the room, and the room is where it is answered.
Today the product models it as a deadline instead.
Capture asks for a title, a description, an assignee and a due date before anything exists, which is heavy for the commonest case ("close that Jira ticket").
Worse, following it up is welded to the talk-shaped path: holding the session releases the item into the undifferentiated backlog, so getting it looked at again costs a manual re-pull into a section and a slot, dressing a two-minute check as an agenda block.
Roadmap 0036 decoupled an action item's *completion* from the meeting, which was right, but left its *follow-up* inside the agenda machinery.
The result is a Leader who must remember, off-product, which promises are outstanding and re-stage each one by hand, and a point that quietly goes overdue with nobody prompted to look at it.

## Why it matters

A community of practice has no authority to enforce work; its only real mechanism is that someone stands up next time and says whether it landed.
Making that accountability loop cheap is the difference between a guild that decides things and a guild that discusses them.
Be honest about the value: this is a better-fit experience and a credible follow-through ritual, not a hard-dollar outcome, and the risk of drifting toward a worse task tracker is the same one 0036 named.
The bet is that binding a promise to the next gathering rather than to a calendar date is what makes it community-native instead of Jira-shaped.

## Sketch

An action point names the **session it is answered at**, not just a date, and appears on that session as a carry-over checkpoint rather than as a section or a slot, so it consumes no agenda time.
The two notions of "when" stay distinct and must read distinctly: an optional **due date** is when the work is meant to land and may fall well before the meeting, while the **checkpoint session** is when the owner reports back, and every action point owes one.
Wrapping up a session presents its open points and each takes an outcome in the room: done, carried to the next session, or dropped, so a carry-over becomes visible and a point on its fourth carry reads as a problem rather than as silence.
Capture shrinks accordingly, toward a title, an owner and the session it is answered at, with everything else progressive.

## Open questions

- **Is the checkpoint mandatory?** Every action point owing a session is what makes the ritual work, but it forces a binding at capture time and raises what happens when a community has no next session scheduled.
- **Two "whens" without confusion.** How do an optional due date and a required checkpoint read side by side without members treating them as rivals, and what does "overdue" mean when the work slipped but the report is still owed?
- **Is this the same concept or a new one?** Does the existing action item absorb the checkpoint, or does an in-the-room commitment deserve its own lighter concept next to planned operational work? Settling this decides whether 0036's `TopicKind.ACTION` stretches or forks.
- **What does the carry-over cost?** If wrapping up now requires an outcome per open point, does that make holding a session heavier for the Leader than the re-pull it replaces?
- **Does the backlog still hold them?** An action point bound to a session may no longer belong in a wanted-list ordered by votes, which was built for talk proposals.
- **Credit.** 0036 credits the assignee on close; a point that is dropped or carried indefinitely earns nothing, and whether carry-over history should be visible on a member's surfaces is untouched.

## Success signal

A community runs a full loop without leaving the product: a point is captured in one gesture during a session, is answered at the next one, and its outcome is recorded there.
Leading indicator: open action points are resolved or explicitly carried at the following session rather than aging out, and the share of points that go unreported falls.
