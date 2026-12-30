# Roadmap: Expertise graph

- **Status:** Shipped
- **Stakeholders:** Member (primary), CoP Leader (secondary)
- **Theme:** Discoverability (+ a new *Community intelligence* theme)
- **Date:** 2026-06-06

## Problem / Opportunity

A community accumulates a living answer to "who knows what" — but it lives only in
people's heads. A Member with an OpenTelemetry problem has no way to find the two
engineers who have actually run it; a Leader looking for the next speaker is
guessing. Self-declared skill lists rot and flatter; what's missing is a map of
*demonstrated* practice — who hosted the Kafka dojo, who keeps offering and
answering on observability — that a Member can search and a Leader can lean on.

## Why it matters

This is the first piece of the "community intelligence layer" the product is aiming
at, and it directly serves Distributed Community Ownership: a visible expertise map
spreads the load off the usual few by making *other* practitioners findable, and
gives the Leader a non-arbitrary way to invite new speakers. The honest value is
faster expert-finding and a wider speaker pool (a leading indicator), not a precise
competence score — inferred expertise is a *suggestion to a human*, never a verdict.

## Sketch

Infer a lightweight "who knows what" map from the **consented in-app activity the
product already generates** — topics offered, slots hosted, votes, attendance,
artifacts contributed — and let Members search it ("who knows Kafka?") and Leaders
read it when planning sessions. Crucially this is **in-app signal only**: deriving
expertise from Teams/Slack chat is a separate, deferred bet (see Open questions),
not part of this seed. Practitioner-by-activity, not expert-by-self-assessment.

## Open questions

- In-app activity is sparse early — is the graph useful before the community has
  months of events, or does it need the deferred chat-signal source to feel alive?
- How do we avoid it reading as a ranking/leaderboard of people (the recognition
  risk from [[docs/roadmap/0004-participation-and-recognition]])?
- Can a Member correct or opt out of how they're represented — and should expertise
  be self-affirmed before it's shown to others?
- What's the minimum signal that makes "who knows X" trustworthy rather than noisy?
- Where exactly is the boundary with the future chat signal-extraction bet, and what
  does that bet have to prove (signal quality, false-positive rate, trust) first?

## Success signal

A Member finds and reaches the right practitioner without asking a human, and a
Leader sources at least some speakers from the graph rather than the same short list
— with the people surfaced feeling fairly represented, not scored.
