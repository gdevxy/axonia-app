# ADR-0062: An ongoing pairing is seen by its community, and its journal stays private to two people

- **Status:** Accepted
- **Date:** 2026-11-18
- **Scope:** Repository-wide (the `mentoring` bounded context, and the `privacy` context for the notice and the footprint)
- **Supersedes:** the "Only the two people see a pairing" part and the rejected "Public mentoring history" of [[docs/adr/0060-mentoring-is-its-own-bounded-context-and-a-journal-is-private-to-two-people]]; everything else in ADR-0060 stands
- **References:** [[docs/adr/0060-mentoring-is-its-own-bounded-context-and-a-journal-is-private-to-two-people]] · [[docs/adr/0059-willingness-is-shown-and-never-ranked-as-evidence]] · [[docs/adr/0017-personal-data-footprint-is-a-hard-gate]]

## Decision

**The fact that two people are paired is visible to the members of their community while the pairing is ongoing and shown. Everything inside the pairing stays private to the two.**

### What the community sees

- The Mentoring page gains a section, "Who's helping whom", listing every ongoing, shown pairing of the community: mentor, mentee, and since when.
- Rows are in a neutral order by name, with no tally and no ranking, per ADR-0059.
- The journal, its topics, notes, plan, finale and words stay private to the two people.
- Ended pairings, any history and any count of pairings per person are not shown.
- The section appears only on the Mentoring page, to members in their own sign-in; a delegated or impersonated session still sees nothing of mentoring.

### Which pairings are shown

A pairing has one of three visibilities: **Shown**, **Asking** (not shown yet, each side has answered yes or not yet) and **Private** (not shown, for good).

| Approach | Outcome |
| --- | --- |
| 1. Every ongoing pairing at once | Rejected |
| 2. New pairings shown from the start; an older pairing once both people say yes | Chosen |
| 3. A per-pairing switch, on by default for new ones | Rejected |

- A pairing started from a proposal sent after this change is Shown from its first day, and the proposal dialog and letter say so before anyone accepts.
- Every pairing that existed when this shipped starts Asking, and so does a pairing started from a proposal sent before it, since its sender was promised privacy.
- While Asking, each person says Show it or Keep private, and a person who said yes can take it back while the other has not answered.
- Both yes makes it Shown; either Keep private makes it Private.
- Shown and Private are final.

### Where it shows

| Approach | Outcome |
| --- | --- |
| A. Its own section on the Mentoring page | Chosen |
| B. A line on each directory card | Rejected |
| C. Both | Rejected |

## Context

ADR-0060 made a pairing visible to exactly two people and rejected a public mentoring history.
The product owner then asked for the opposite of the visibility part: mentoring that is seen encourages more of it and shows newcomers who to ask.
The journal is where the privacy value lives, and it can stay private while the fact of the pairing is shown.

Existing pairings were formed, and proposals sent, under the promise that nobody else would know.
Showing them without asking would break that promise, so they need consent from both people, and either can refuse for good.

Approach 1 exposes people who paired under the old promise without asking.
Approach 3 adds a permanent setting to every pairing for little gain.
Approach B misses everyone not listed, such as a mentor who is full, and anything behind a closed list.
Approach C shows each pairing twice and gains nothing over A.

## Consequences

- This supersedes the parts of ADR-0060 that say only the two people see a pairing and that reject a public mentoring history; the rest of ADR-0060 stands, the journal included.
- Visibility and each side's answer are personal data in the existing Mentoring category, so they are exported with the pairing and registered in the footprint gate.
- The Cloud privacy notice says members of the community see who mentors whom while a pairing is ongoing and shown, and its effective date moves with it.
- A pairing with a side cleared by erasure is never listed, and an ended pairing leaves the section at once.
- Proposals record whether accepting them pairs Shown or Asking, a path that lasts as long as proposals sent before the change do.
- The proposal buttons say their direction: Ask for mentoring on a mentor's card, Offer mentoring on a mentee's.

## Trade-offs

- A pairing started from a new proposal is shown without a further question; the only protection is being told before accepting.
- An older pairing is shown only if both agree, so a single refusal hides it permanently, and the ask can leave pairings Asking forever.
- Nobody is told when a partner answers.
- A shown pairing cannot be hidden later.
  Showing is a one-way door, accepted to avoid a setting on every pairing.
