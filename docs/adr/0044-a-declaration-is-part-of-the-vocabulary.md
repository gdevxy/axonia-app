# ADR-0044: A declaration is part of the vocabulary, and the proof is shown per person

- **Status:** Accepted
- **Date:** 2026-09-17
- **Scope:** Repository-wide (the `expertise` bounded context)
- **Amends:** [[docs/adr/0043-a-declaration-is-not-evidence.md]]
- **Amended by:** [[docs/adr/0045-the-map-draws-a-declaration-but-never-measures-it.md]]

## Decision

This ADR **amends** ADR-0043 rather than superseding it.
Its core rule stands: a declaration claims willingness to be asked, never a level, and it never becomes evidence.
What changes is where a declaration is visible and what a curator may do with it.

**A community's areas are one list, and an area carried only by declarations is in it.**
The list is the community's expertise, not its activity log, so an area a member offered to answer on belongs there beside the areas people have practised.

**An area is measured by how many people can be asked about it.**
That is the number the search would list for it with no filter: members with a signal and members who declared it, counted once each, after every privacy choice.
The previous count was practitioners only, which cannot represent an area nobody has practised yet.

**The search returns both by default, and the filter is about what people did.**
The reader no longer decides before searching whether to include willingness; they ask a question and get everyone who can answer it, proven people first.
One filter on the result narrows to members with activity in this community, which is a statement about people, not a tier switch.

**A declared tag is part of the community's curated vocabulary.**
A curator can merge, split, rename or delete it like any other tag, and a delete names the declarations it removes alongside the content it strips.

## Context

ADR-0043 kept declarations out of every aggregate by construction: area aggregates read `expertise_signal` alone, and the curation vocabulary is built from the tags content carries.
Shipped, that produced a feature nobody could find.
A member declared an area, and it appeared in no list on the community's Expertise page, so no reader could guess the word to search for; the people who declared it were then hidden behind a switch that is off by default.
A declared-only tag was also uncurable, so a misspelling stayed until content happened to carry it.

The narrow fix was another band, another marker and a legend, which puts the product's internal distinction in front of a reader who only wants somebody to ask.
The reader's two questions are what does this community know, and who do I ask.
Proof answers the second one, so it belongs on the person, where it already reads as evidence with its sources.

## Consequences

- The areas read joins `expertise_declaration` on purpose, and the same read is what sizes the list, so ADR-0043's "evidence-only by construction" now holds for the topic map, the coverage readings and the speaker suggestions, not for area aggregates.
  Those three remain evidence-only, and that is now a rule a reader must know rather than a property of the table they query.
- A count in this context means people, not signals, which is what the accessible names and hints say.
- `TAG_NOT_IN_COMMUNITY` accepts a tag whose only carrier is a declaration, so curation writes reach declarations in more cases than before.
- ADR-0043's trade-off "a declared-only tag cannot be curated" is resolved and no longer applies.
- The vocabulary a curator works on is the words the community produced, unfiltered by anyone's privacy choice, as it already was for the tags content carries.
  So a word declared only by a member who opted out, or who hid that area, is a name a curator can merge or rename, while the member stays absent from every list.
  Curating a name is not reading a person, and the alternative hides a misspelling from the only people who can fix it.
- Because the areas list now counts people, it can no longer be what the curation page draws: the two answer different questions, so curation reads the vocabulary and the community's page reads the people.
  A name whose every carrier is hidden has a card to curate and no place in the list a reader searches.
  Sharing one read between them would either strand that name with no card, or put an area nobody can be asked about in front of a reader.

## Trade-offs

- **The size of an area no longer means practice alone.**
  An area with five declarers and no activity looks as large as one with five practitioners.
  Accepted: the page claims who can be asked, and the result spells out each person's claim with its evidence.
- **A declaration is found by default.**
  A member who declares an area is now surfaced without the reader opting in, which is the point, and the "Open to questions" label with its date is what keeps that honest.
- **Curating reaches people's declarations more often.**
  Deleting a tag that only members declared removes those declarations, so the confirmation names them.
