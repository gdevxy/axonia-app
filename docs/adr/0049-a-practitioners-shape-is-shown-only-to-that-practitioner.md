# ADR-0049: A practitioner's shape is shown only to that practitioner

- **Status:** Accepted
- **Date:** 2026-09-25
- **Scope:** Repository-wide (the `expertise` bounded context)
- **Roadmap:** [[docs/roadmap/0091-the-shape-of-a-practitioner]]
- **References:** [[docs/adr/0043-a-declaration-is-not-evidence]] · [[docs/adr/0045-the-map-draws-a-declaration-but-never-measures-it]] · [[docs/adr/0048-learning-is-its-own-bounded-context]]

## Decision

**A practitioner's shape is drawn only for the member it belongs to.**
It sits on the member's own expertise page, in one community, private to the member as My impact is.
No read returns another member's shape, and no view puts two shapes side by side, so the shape can never become a comparison between people.

**A shape reaches the tier the community already reads, after the member's own privacy choices, and nothing more.**
An axis reaches Practitioner, Contributor, Interested or nothing, the tiers the map reads once a hidden area, a dismissed signal and an opt-out are excluded.
These are not the self view's own tiers, which deliberately count every recorded signal, so the self view carries each community's reach beside them.
No depth within a tier and no breadth within a group ever draws, because either is a count in all but name.

**A declaration and a learning intent are marks beside an axis's name, never part of the drawing's geometry.**
The polygon carries tiers earned through evidence alone.
ADR-0045's rule, that a declaration is drawn but never measured, holds again on the shape: a mark can sit beside a name and still never move a vertex.

**Showing a learning intent on the shape is a mark in the member's own view, not a new reading of it as evidence.**
ADR-0048 decided that nothing in expertise's evidence path reads an intent: no tier, no mark or ring on the map, no coverage reading, no speaker suggestion, no change to "who knows X?".
That still holds here, because no tier, map, reading, search or suggestion reads an intent to produce the shape.
The shape only calls learning's own public read, from the member's own private page, for a name to put a mark beside.

## Context

The roadmap item that proposed this shape left its audience as an open question: the member alone, like My impact, or everybody who can already read the member's evidence in search.
The two answers are not symmetric.
Expertise already shows one person's evidence to any reader of search, one line at a time, and that has never been a comparison, because a reader sees one candidate at a time and reads a tier per area.
A shape is different: it summarizes a whole community's worth of areas into one outline, sized to be read and remembered in a second, which is exactly what makes two of them side by side read as who is bigger, drawn without either member asking for the comparison.

A leader picking a speaker for a session is the roadmap's secondary stakeholder, and a shape that helped that choice was the reason the idea was worth building at all.
Weighed against it: nobody has asked for that comparison yet, the existing evidence lines already answer "who knows X" well enough to pick a speaker, and a comparative view, once shipped, is hard to walk back because people will have already used it to rank each other.
Self-only was chosen as the smaller, reversible step: it proves whether members read their own shape and come back to it, which the roadmap already names as the success signal, before any shared or comparative view is built on evidence that the demand exists.

A learning intent lives in its own bounded context under ADR-0048, precisely so that a claim of wanting can never be read as a claim of practising.
Putting its mark on the shape without checking that dependency again would have reopened the question ADR-0048 already settled, so this decision restates it for the one new surface that reads both contexts.

## Consequences

- No endpoint returns a shape for anyone but the caller; the self view and the map it is computed from already answer only for the caller and for the community in the caller's lens.
- The frontend, not the backend, assembles the shape from three existing reads: the caller's self view, the community's map, and the caller's own learning page, so no new backend read of another member's data is created to support it.
- A leader reading search results for a candidate speaker still reads evidence lines and declarations there, never a shape, until a future decision finds evidence that the comparison is wanted.
- The want-to-learn mark reaches the shape through learning's existing public read, the same one the `LearnersBridge` precedent already uses from expertise UI; no new reading of intents is added on the expertise side, and expertise's backend still never reads learning.
- A future reader who wants either mark to carry more meaning than a mark beside a name must add a new mark, not move a vertex, because the drawing's geometry stays evidence-only.

## Trade-offs

- **A leader choosing a speaker gets no shape.**
  The roadmap's secondary stakeholder sees nothing new from this feature.
  Accepted because the roadmap's own success signal is read first: members opening and returning to their own shape, before a leader-facing use is built on a want nobody has confirmed yet.
- **A shape visible to readers of search was rejected.**
  Two shapes side by side, even shown one at a time in sequence, is a comparison between people that the honest value of this feature, recognition without a score, does not license.
  Accepted because the cost of waiting for evidence is small, and the cost of shipping a leaderboard by another name and then withdrawing it is not.
- **An opt-in share was rejected.**
  A member choosing to show their shape to a leader or to a chosen peer was considered and set aside as more surface, in the API, the UI and the privacy notice, than the value proven for this iteration justifies.
  Accepted because self-only already answers the roadmap's problem statement, and a share mechanism can be designed later against real demand instead of a guess.
