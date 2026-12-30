# Roadmap: Skill and expertise inventory

- **Status:** Shipped
- **Follows:** [[docs/roadmap/0007-expertise-graph]] · [[docs/roadmap/0030-attribution-and-subject]]
- **Stakeholders:** Member (primary) · Community Organizer (secondary)
- **Theme:** Discoverability
- **Date:** 2026-09-12
- **Decision:** [[docs/adr/0043-a-declaration-is-not-evidence]]

## Problem / Opportunity

The expertise graph is honest about demonstrated practice, and that makes it wrong about people in three ways.

A newcomer with real experience has no signal in the community yet, so "who knows X?" never names them.
The onboarding member path even ends on a step promising to declare one's own expertise, on a page with no way to do it.

Credit can sit with the wrong person for good.
An organizer who files somebody else's recording through the library form is credited with it, and a contributor can never be corrected afterwards.

And a resource detached from a talk reappears on it without a detach icon, because its origin still names the session.

## Why it matters

Expertise is a community's operating asset only if it points at the right people.
A map that hides newcomers and credits whoever did the filing sends a member to the wrong person, which is worse than sending them nowhere.

## Shape

**Detach means detach.** Removing an artifact from a talk also clears its origin in that session, and every row that can be removed shows the control.

**Credit the right person.** A new *Credit contributions* management axis, organizers-only by default, lets its holder name the contributor when capturing in the library and correct it afterwards with an explicit action.
Everything that reads the contributor follows.

**Open to questions.** A member declares, per community, the areas they are open to being asked about.
A declaration is its own tier, ranked below every evidence tier, shown only where people are looked up, and giving way to evidence as soon as it exists.

## What this item originally proposed, and why it changed

The first draft proposed asserted skills, roster search by skill, a "seek expertise" request with auto-suggested matches, and micro-credentials for completed matches.

- **Asserted skills** are kept in a narrower form: a declaration claims willingness to be asked, not a level, so there is nothing to inflate, and it never becomes evidence.
- **Roster search by skill** already ships as "who knows X?" search and suggested practitioners on a requested topic.
- **"Seek expertise"** is deferred rather than refused: a one-to-one help request is its own surface with its own consent and notification questions, and fixing the cold start does not need it.
- **Micro-credentials** are the badges [[docs/product/participation-and-recognition]] excludes by deliberate choice, per [[docs/adr/0034-a-reaction-is-not-appreciation]].

Attribution and detach were added while shaping the item, the first because a declaration is worthless beside evidence that credits the wrong person, the second as a production bug in the same resource flow.

## Follow-ups

- Naming another proposer on the topic form, held back by 0030 until a member picker existed; one now does.
- A one-to-one "can somebody help me with X" request, if the cold-start fix proves insufficient.

## Open questions

None outstanding.
Every question this item raised is answered in the design.
