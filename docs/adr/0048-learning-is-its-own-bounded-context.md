# ADR-0048: Learning is its own bounded context, and an intent is neither evidence nor a request

- **Status:** Accepted
- **Date:** 2026-09-25
- **Scope:** Repository-wide (the new `learning` bounded context, and the `expertise`, `events`, `knowledge` and `agent` contexts it touches)
- **Roadmap:** [[docs/roadmap/0092-what-i-want-to-learn]]
- **References:** [[docs/adr/0043-a-declaration-is-not-evidence]] · [[docs/adr/0044-a-declaration-is-part-of-the-vocabulary]] · [[docs/adr/0017-personal-data-footprint-is-a-hard-gate]] · [[docs/adr/0002-hexagonal-architecture-with-ddd]]

## Decision

**A learning intent, a member's own statement that they want to learn an area in one community, lives in its own bounded context, `learning`.**
It is not a kind of declaration inside expertise, and it is not a persistent form of a topic request inside events.
The context owns the intents, the demand read from them, and the Learning page that shows both.

**Learning depends on expertise; expertise never depends on learning.**
Learning consumes the community's vocabulary through a narrow read API that expertise publishes for any context keeping records named in it: the community's areas (the alias map, to read a tag as its canonical area or list an area's spellings), the "can be asked" count per area, the rule for a writable name, and the vocabulary lock.
Curation reaches intents the same way it reaches topics, talks and artifacts, through the root `CommunityTagWriter` seam that every tag-carrying context implements, so expertise injects a list of writers and never names learning.

**An intent is neither evidence nor a request for a session.**
Nothing in expertise's evidence path reads it: no tier, no mark or ring on the map, no coverage reading, no speaker suggestion, no change to "who knows X?".
Nothing in events reads it either: no vote, no request, no backlog ordering, and no intent is inferred from a vote or a request.

**Demand is not a community health signal.**
It is read where learning is read, on the Learning page, in the bridge from an Expertise search result, and through the agent tools.
Community health gains nothing from it.

## Context

A learning intent has exactly the shape of a declaration: one member, one community, one tag stored as typed, a date, read through the community's merges and curated with its vocabulary.
So the question was where that shape should live, and three options were weighed.

**A. Inside expertise, in its own table.**
A table beside `expertise_declaration`, in the expertise module, sharing expertise's internal machinery for the locks, the visibility rules and the rename fold.
The evidence readers stay blind to it by construction, as ADR-0043 made them blind to declarations, because they read `expertise_signal` alone.
This was the recommended option: the least new surface, and nothing published that was internal before.
It was rejected because it puts a wish inside the context whose whole job is who can be asked.
Expertise is the evidence context, and ADR-0043 and ADR-0044 spent real effort keeping a claim of willingness from ever reading as proof; a claim of wanting would be a second thing it holds that is not expertise.
It would also couple the intent's future to expertise.
What an intent is for comes next: help requests ([[docs/roadmap/0093-ask-someone-who-knows]]) and introductions ([[docs/roadmap/0094-introductions-nobody-had-to-arrange]]) are built on demand, and inside expertise each of them would grow the evidence context further rather than a context of their own.

**B. One declaration table with a kind.**
The existing declaration table gains a column saying whether a row offers or wants an area.
It is the least code: one table, one repository, one curation path, one set of personal-data registrations.
It was rejected because every existing reader of declarations must then filter by kind, and each one that forgets is a silent defect: a learner listed as open to questions, a wish counted toward an area's size, drawn on the map, or offered as a speaker.
That is the trap ADR-0043 avoided by giving declarations their own table instead of a flag on signals, and a kind column would reopen it inside the declarations.

**C. A new bounded context.**
The intent gets its own module, and expertise publishes the narrow read it needs: the community's areas, the "can be asked" count, the rule for a writable name, and the vocabulary lock.
Curation reaches intents through `CommunityTagWriter`, as it reaches topics, talks and artifacts.
This was chosen over the recommendation.
It costs a published API that was internal before, and a second table of the same shape as declarations.
In return the dependency runs one way: learning needs the vocabulary, and expertise needs nothing from learning beyond what curation already asks of every tag-carrying context.
The evidence readers stay blind by construction exactly as under A, and what an intent later feeds grows in a context of its own.

Keeping intents apart from topic requests and votes, which stay in events untouched, is a separate decision of the design (its decision 2), not one of these options.
A request and a vote say a community wants a talk, once, and are spent when it is held; an intent is about a person and lasts until they withdraw it.

## Consequences

- `CommunityTagWriter` gains a method listing every tag a context's records carry in a community, and the curation vocabulary is the union of the signals, the declarations and every writer's tags.
  A tag carried only by learning intents is therefore a name a curator can merge, rename or delete, and a delete names the intents it removes.
  The same change makes a tag carried only by a backlog request visible and curatable, which it never was, because a request is not a signal and the expertise projection never learned it.
  That is accepted as a fix: a rename already rewrote those tags, so a curator could change a word they could not see.
- The vocabulary lock, which curation takes exclusively before a merge, split, rename or delete, is published so that a context writing tagged records takes it shared.
  Expertise's own declaration writes take that same lock, so there is one lock with one owner.
- Declarations and intents are both tables of (organization, community, member, tag, date) read through the community's merges.
  The SQL they share (the per-member lock, insert, delete, leaving, and a curator's rename with its fold and delete) lives once in expertise's `MemberTagTable` (`expertise.adapter.out.persistence`), which learning reaches through `expertise.api.MemberTagStores` for the closed set of tables in `MemberTagKind`, and each context keeps its own reads.
- A synchronous listener on a member leaving a community deletes their intents there, inside the leave, under the same locks as adding one.
- The agent catalog gains four tools and one scope, `learning:declare`, shared by adding and removing.
  Removing an intent is the second destructive tool on the agent surface.
  It shares the add scope deliberately, because it takes back only the member's own statement and never community work, which is the reason removing an artifact from a session needs its own.
- Intents are personal data under ADR-0017, under their own category, **What you want to learn**, so the privacy notice gains a section.
- The web writes are refused from an impersonated session, like declarations, because they are the member speaking about themselves.

## Trade-offs

- **A second table of the same shape as declarations.**
  Two contexts hold rows that look alike and are curated alike.
  The shared SQL keeps them from drifting mechanically; what cannot be shared is the meaning, which is the point of keeping them apart.
- **Learning reads expertise's number and never recomputes it.**
  "Can be asked" on the Learning page is expertise's count after every privacy choice.
  Learning cannot explain or adjust it, and a change to how expertise counts changes the Learning page without a change in learning.
- **A curator's vocabulary grows.**
  Every word a member types as something to learn, and every word only a request carried, is now on the curation page.
  Accepted, because a word nobody can see is a word nobody can correct, which is the argument ADR-0044 already made for declarations.
- **The destructive-tool rule gets a second member.**
  "Exactly one tool destroys anything" was a simple thing to say about the agent surface.
  It is now "two tools do, each fenced", and the reason the second shares its add scope has to be carried in the docs rather than being obvious from the scope list.
