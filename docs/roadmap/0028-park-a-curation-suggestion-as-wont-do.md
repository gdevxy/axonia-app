# Roadmap: Park a curation suggestion as "won't do"

- **Status:** Shipped
- **Stakeholders:** CoP Leader (primary); any member granted `canCurateTags` (secondary)
- **Theme:** CoP operations
- **Date:** 2026-07-10
- **Origin:** Refines the curation surface from [[docs/roadmap/0007-expertise-graph]]
  and [[docs/roadmap/0016-delegable-curation-and-health]] - those gave the curator
  merge/split over look-alike tag pairs; this adds the missing third verdict.

## Problem / Opportunity

The expertise curation surface shows the curator look-alike tag pairs it thinks might be
the same area (string-similarity suggestions, e.g. `apache-kafka` ≈ `kafka`). The curator
can **merge** the pair or leave it, but there is no way to say "I've looked, these are
legitimately different." Genuinely distinct pairs like **Spring vs Spring Boot** therefore
re-surface every time the projection rebuilds, and the "needs attention" list only grows.
The curator faces the same false-positive again and again, and over time a pile of already-
judged suggestions drowns out the ones that actually deserve a decision.

## Why it matters

Curation is only worth doing if the attention list stays trustworthy. A list that keeps
re-raising settled non-issues trains the curator to ignore it, which quietly kills the
whole feature. Letting the curator retire a suggestion turns the list from an ever-growing
backlog into a shrinking queue that converges toward empty - the leading signal that the
tag vocabulary is actually being tended, not abandoned.

## Sketch

Add a third action alongside merge/split on a look-alike pair: **park it as "won't do."**
A parked pair is dropped from the attention list and is not re-suggested. The decision is
permanent by design - there is no re-raise machinery to define, and the escape hatch is the
curation tools that already exist: if the curator later changes their mind, they can still
merge the two tags manually. Parked pairs should stay visible somewhere (a small "dismissed"
view) so the judgement is inspectable rather than a black hole.

## Open questions

- Is the parked verdict on the **pair** (this A-vs-B suggestion), or does parking A against
  B also imply A shouldn't be suggested against near-variants of B? Start with the pair; note
  the cluster case.
- Where do parked pairs live and how are they undone - a dedicated "dismissed" list with an
  un-park control, or purely "just merge them manually if you were wrong"?
- Should a parked verdict be per-community (the natural scope of curation) and travel with the
  same `canCurateTags` gate that merge/split already respect? Almost certainly yes - confirm.
- Does parking need any audit trail (who parked it, when), or is it low-stakes enough to skip,
  like the reversible-merge undo model?

## Success signal

The curation attention list trends **downward** as a community is tended - repeat false-
positives stop reappearing, and the count of unresolved suggestions converges toward zero
rather than climbing with every projection rebuild.
