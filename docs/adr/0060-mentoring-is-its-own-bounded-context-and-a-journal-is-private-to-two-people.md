# ADR-0060: Mentoring is its own bounded context, and a journal is private to exactly two people

- **Status:** Accepted (who sees a pairing superseded by [[docs/adr/0062-an-ongoing-pairing-is-seen-by-its-community]]; the journal stays private to two)
- **Date:** 2026-11-16
- **Scope:** Repository-wide (the new `mentoring` bounded context, and the `community`, `learning`, `expertise`, `recognition`, `communication` and `privacy` contexts it touches)
- **Roadmap:** [[docs/roadmap/0104-a-mentor-who-stays]]
- **References:** [[docs/adr/0043-a-declaration-is-not-evidence]] · [[docs/adr/0048-learning-is-its-own-bounded-context]] · [[docs/adr/0059-willingness-is-shown-and-never-ranked-as-evidence]] · [[docs/adr/0034-a-reaction-is-not-appreciation]] · [[docs/adr/0017-personal-data-footprint-is-a-hard-gate]] · [[docs/adr/0002-hexagonal-architecture-with-ddd]]

## Decision

**Mentoring lives in its own bounded context, the open-core module `dev.axonia.mentoring`, and a pairing with its journal is visible in the product to exactly two people.**

### One context, read-only toward its neighbours

- `mentoring` owns availability, proposals, pairings, journals and words.
- It reads `learning`, `expertise`, `community`, `identity`, `events` and `knowledge` only through the APIs they publish.
- Nothing reads `mentoring` back.
- The one exception in the product is My impact, which shows words by composing mentoring's own read in the frontend.
- The backend of `recognition` neither stores nor reads words.

### The programme is a guild with mentoring switched on

An organizer switches mentoring on for one community.
Its members are the programme, its vocabulary holds the topics, and pairings belong to it.
Joining the guild is the consent to be listed, and availability stays off until the member sets it.

Three approaches were considered:

| Approach | Outcome |
| --- | --- |
| A. A guild can be a mentoring guild | Chosen |
| B. Mentoring across the whole organization, outside any guild | Rejected |
| C. Stretch learning and expertise in every community | Rejected |

### A pairing belongs to its two people

- A pairing outlives the archiving of the guild and the switch being turned off.
- Only new proposals are refused in those cases.
- A person who leaves the guild ends their pairings there, and the other person is told.
- Both people still read the frozen journal of an ended pairing.
- A member who is deactivated in the organization has their pairings ended, and the other person is told.

### Only the two people see a pairing

- Anyone else gets a 404, organizers and owners included.
- A delegated or impersonated session reads and writes nothing of mentoring.
- The organization's legal export still includes pairings, journals and words, because the employer is the data controller.
- The journal says so in one line where the pair writes.

### Words reach only the mentor

- Words from a mentee reach only the mentor.
- They are never counted, summarised or ranked, and they feed no health reading and no expertise tier.
- My impact shows them in a section of their own, beside appreciation and outside its replay of new loves.

### Deliberately rejected

- **AI summaries** of a person's strengths or areas to improve.
- **Mentor levels**, and any ordering of mentors by how much they mentor.
- **Public mentoring history**, in any form: who is mentored, by whom, how many times, since when.

## Context

A senior engineer already mentors people in her company and ran a guild as a workaround.
Axonia could say who wants to learn an area ([[docs/adr/0048-learning-is-its-own-bounded-context]]) and who is open to questions on it, but both stop at a name.
Mentoring is the same two people meeting for months, so it needs a relationship with a start, an end and a shared record.

Approach B would be the first feature tied to no community.
Being listed would need its own opt-in, nobody would lead it, and the guild she built would sit beside the feature instead of being its home.
Approach C stays split by guild, which is the problem she hit, and it puts soft skills into every guild's expertise map.

The product already holds a rule that a declaration is not evidence ([[docs/adr/0043-a-declaration-is-not-evidence]]) and that willingness is shown and never ranked ([[docs/adr/0059-willingness-is-shown-and-never-ranked-as-evidence]]).
It also holds that recognition is felt, not scored ([[docs/adr/0034-a-reaction-is-not-appreciation]]).
Mentoring would break all three the moment a mentee's words became a number or a mentor got a level.

A journal is also the first personal data meant to be private to exactly two people.
A manager or an organizer reading it would make both people write for an audience, and the journal would stop being useful.

## Consequences

- Membership, roles, vocabulary, leaving and erasure carry over from the guild at no extra cost.
- A mentee joins the guild to take part, and a journal topic can link only to the guild's own vocabulary, though a pointer to content in another guild works.
- The pairing survives the guild, so ending it is the choice of the pair, not a side effect of community administration.
- The curator's merge or rename of an area reaches linked topics through the existing tag seam, and deleting an area unlinks the topic and keeps its words.
- `learning` and `expertise` each gain one read to serve the mentoring page, and stay unaware of mentoring.
- Three new personal data categories (availability, pairings with journals, words) enter the footprint gate, per [[docs/adr/0017-personal-data-footprint-is-a-hard-gate]].
- Erasing one person deletes what they wrote, and the other keeps the pairing, with the erased person shown as a deleted member.
- A journal is bounded rather than paged: 30 topics and 200 notes per pairing, and 10 pointers per topic or note.
- A pointer reaches a session or an artifact by id, and `events` and `knowledge` say which community it lives in, so its link follows the target and not the pasted address.

## Trade-offs

- A journal that even an owner cannot read cannot be used to check on a programme.
  That is the point, but a company that wants reporting will not get it from this feature.
- The legal export includes the journal.
  The two people are told so where they write, but it is a real limit on their privacy, accepted because the employer is the data controller.
- A pairing that continues after the guild is archived or has mentoring switched off is a rule an organizer may not expect.
  The alternative cuts a pair off mid-way for a reason that has nothing to do with them.
- Showing words by frontend composition means My impact makes a second call, in exchange for leaving the backend of `recognition` untouched.
- A delegated or impersonated session sees nothing of mentoring, reads included, not only writes.
- When one side is erased, the partner sees the pairing ended with the erased person shown as "Deleted member", and receives no notice.
