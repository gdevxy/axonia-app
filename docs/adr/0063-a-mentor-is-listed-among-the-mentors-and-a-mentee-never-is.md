# ADR-0063: A mentor is listed among the mentors, and a mentee never is

- **Status:** Accepted
- **Date:** 2026-11-24
- **Scope:** Repository-wide (the `mentoring` bounded context, and the `privacy` context for the notice and the footprint)
- **Amends:** [[docs/adr/0062-an-ongoing-pairing-is-seen-by-its-community]]: its "ended pairings are not shown" applies to pairings and mentees; the mentor of an ended pairing that was Shown is listed by default, and the mentor of an ended, never-shown, non-Private pairing is listed only on their own yes
- **References:** [[docs/adr/0062-an-ongoing-pairing-is-seen-by-its-community]] · [[docs/adr/0059-willingness-is-shown-and-never-ranked-as-evidence]] · [[docs/adr/0017-personal-data-footprint-is-a-hard-gate]]

## Decision

**The members of a mentoring community see its mentors, current and past, and never a mentee, a pairing, a date or a count.**

### Who is listed

A mentor is listed in a community when a pairing of theirs there counts and their own switch allows it.
The switch, **Listed among the mentors**, is per member and community, and has three states: **Default** (never touched), **On** and **Off**.

| Pairing of the mentor | Default | On | Off |
| --- | --- | --- | --- |
| Shown, ongoing or ended | Listed | Listed | Not listed |
| Ended without ever being Shown, not Private | Not listed | Listed | Not listed |
| Private, or ongoing and Asking | Not listed | Not listed | Not listed |

- A mentor with an ongoing counting pairing reads **Mentoring now**; otherwise **Mentored here**.
- A side cleared by erasure never counts, and a member who left or was deactivated is not listed.
- Order is Mentoring now first, then by name, then user id: a state, never a quantity, per ADR-0059.

### Telling and asking

- A mentor whose only reason to be listed is an ended, never-shown pairing, and whose switch is Default, is asked once per community, by panel and mail: **Show** sets On, **Keep private** sets Off.
- Every mentor listed while the switch is Default is told once, in the panel, that they are listed and where to switch it off.
- A proposal sent after this also says it in the dialog and the letter, before anyone accepts.

### Where it shows

Inside the Taking mentees door on the Find tab, as **Other mentors here**: five overlapping faces with the shared hover card, a remainder, and **See all**, a paginated list.
The viewer is never listed to themselves.
The audience is the Mentoring page's: members in their own sign-in.

## Context

A member who mentors, or is about to, wants to ask other mentors how they do it.
The product forgets a mentor the moment their pairing ends, so the people who know cannot be found.
ADR-0062 promised that ended pairings show nowhere, which is a promise about pairings and their mentees.
It was never a promise that a mentor of a Shown pairing, who agreed to be seen mentoring, disappears from view.

## Approaches

| Approach | Outcome |
| --- | --- |
| 1. Opt in: a mentor ticks a box to be listed | Rejected |
| 2. A full history of pairings, with their mentees | Rejected |
| 3. Mentors only, listed by default, with a switch to step out | Chosen |

- Approach 1 leaves the list empty, because nobody ticks a box nobody asked for.
  Even a question on a journal card is easily left unanswered.
- Approach 2 breaks the promise of ADR-0062 and exposes mentees, who agreed to nothing beyond the pairing.
- Approach 3 lists only the person who already agreed to be seen mentoring, gives them a visible way out, and never touches the mentee.

## Consequences

- This amends ADR-0062 as stated above; everything else in it stands, the journal included.
- The switch and the two once-only markers (asked, told) are personal data in the existing Mentoring category: exported with their owner, erased and purged with them, and registered in the footprint gate.
- The Cloud privacy notice says members also see the community's mentors, current and past, never a mentee, and that a mentor can switch it off; its effective date moves with it.
- The list is derived on read from pairings, showing and the switch, so ending, leaving, erasure and the switch show on the next read with nothing to keep in sync.
- A pairing that ended unshown never lists its mentor without their own yes.

## Trade-offs

- A mentor of a Shown pairing is listed after it ends without being asked again; the protection is the one-time told notice and the switch.
- A mentor who never answers the ask is never listed through an unshown pairing, so the list can be smaller than the community's true history.
- Being listed says someone mentored here, and the order puts Mentoring now first; no count or date is shown to soften that.
