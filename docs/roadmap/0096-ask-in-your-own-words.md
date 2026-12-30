# Roadmap: Ask in your own words

- **Status:** Idea
- **Stakeholders:** Member (primary) · CoP Leader (secondary)
- **Theme:** Discoverability
- **Date:** 2026-09-24
- **Origin:** comparison with other mentoring and community tools (2026-09-24)
- **Follows:** [[docs/roadmap/0007-expertise-graph]] · [[docs/roadmap/0003-knowledge-capture-and-discovery]]

## Problem / Opportunity

"Who knows X?" and the library search both need the member to guess the community's word.
Someone looking for "event streaming" does not find the kafka practitioners, and "observability" does not find the talk tagged `opentelemetry`.
Curators fix this one alias at a time, which only works for the pairs somebody already noticed.
A member who searches, finds nothing, and concludes nobody knows is the worst outcome, because the answer was there.

## Why it matters

Search that understands what was meant makes the expertise graph and the library useful to people who do not speak the vocabulary yet, which is exactly the newcomers and the peripheral members.
It also makes the agent surface better at answering questions in natural language.
Curation stays the human-owned truth about what is the same thing; meaning-based search only widens what a question can find.

## Sketch

A search that finds nothing exact, or finds little, also offers the areas and artifacts closest in meaning, labelled as related rather than as matches.
Merges and aliases a curator made still decide what counts as the same area.
Related-term suggestions could also feed the curator's look-alike list, so the vocabulary improves from what members actually search for.

## Open questions

- Related results mixed with exact ones, or shown after them? Mixing risks naming someone for a thing they never did.
- Does it cover languages other than English from the start, for the German-speaking market?
- Where are embeddings computed and stored, and can a customer require it never leaves the EU?
- Should unanswered searches be visible to leaders as demand?

## Success signal

Fewer searches end with no result, and members reach practitioners through related areas they would not have typed.
