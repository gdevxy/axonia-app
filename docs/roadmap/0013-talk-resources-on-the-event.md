# Roadmap: A talk's resources, surfaced on the event

- **Status:** Shipped
- **Stakeholders:** Member (the contributor is a Member too); secondary CoP Leader
- **Theme:** Discoverability (composed across Events × Knowledge capture)
- **Date:** 2026-06-14

## Problem / Opportunity

Saving a resource from a held session's slot is already easy — the event page's
capture surface pushes it into the Library in one move. But the moment it lands
there, the knowledge goes dark from the event's point of view: capture records
**provenance** (a snapshot back-link, artifact → session), yet that link only
points one way. Standing on the held session, a Member sees the talk but not the
slides, PDF, or recording tied to it. To find a given talk's resources they must
leave the event and scan the whole Library — exactly the "junk drawer" the
Knowledge context exists to avoid. The push works; the trip back doesn't exist.

## Why it matters

The community already does the costly part — someone bothers to capture the
artifact. The value of that effort is wasted if the resource can't be found again
*in the place people look for it*: on the talk it belongs to. Closing the loop
turns each held event into a self-describing record — "here's the talk, here are
its resources" — without anyone re-curating. This is an experience and
re-findability win (a leading indicator of knowledge actually getting reused), not
a hard-dollar ROI claim; but it's the difference between capture-and-forget and a
repertoire that compounds.

## Sketch

On a held session's event page, each slot (talk) surfaces the artifacts captured
against it, alongside the existing "save to library" affordance — capture and
recall in the same place. It's a **read-only reverse lookup over provenance**
(library artifacts whose snapshot points at this session/segment), composed at the
surface, so the two contexts stay independent and Events still owns no artifact.
Deliberately open: how tightly resources bind to a *slot* vs the *session*, and how
much artifact detail to show inline vs. linking out to the Library.

## Open questions

- Provenance is documented as *"a snapshot, not a tether"* — a point-in-time
  back-link, not a live tie. Is a snapshot-based reverse lookup faithful enough,
  or does surfacing resources *on* the event imply a liveness the current model
  intentionally doesn't promise (e.g. an artifact later archived or re-typed)?
- Granularity: provenance snapshots the session **and segment** — is per-slot
  resolution reliable enough to attach resources to the exact talk, or do we fall
  back to session-level grouping when the segment is ambiguous?
- Does this stay a pure read-composition, or does it pull Events toward needing a
  query seam into the Library it doesn't have today?
- What about artifacts a Member captured *not* from the event (provenance empty)?
  Out of scope, or is there a lightweight "attach existing artifact to this talk"?
- Archived artifacts: hidden here too (consistent with the Library), or shown as
  historical context on the event that produced them?

## Success signal

A Member arriving at a past talk finds its slides/PDF/recording on that talk's
slot without ever opening the Library search — and the share of captured artifacts
that are re-opened *through an event page* (rather than a cold Library search)
rises, showing the resource was found in context.
