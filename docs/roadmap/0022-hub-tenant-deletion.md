# Roadmap: Hub tenant deletion: an exit path for the self-served owner

- **Status:** Shipped
- **Stakeholders:** Self-serve community Owner (a CoP Leader); secondary: Members of
  the hub (their belonging and contributions are affected), and the product's growth
  funnel itself
- **Theme:** CoP operations (lifecycle)
- **Date:** 2026-07-06

## Problem / Opportunity

A self-served community today is immortal and inescapable for the person who created
it. The strict 1:1 hub invariant deliberately refuses archiving the only community
(`HUB_ARCHIVE_FORBIDDEN`: a hub cannot outlive its community), tenant deletion was
deliberately deferred, and the last-organizer guard means the sole Owner cannot even
leave. Anyone who spins up a hub to try the product (exactly the behaviour the
self-serve growth surface invites) is permanently attached to a tenant they can
never end. The exit path the archive action provides in an enterprise organization
simply has no equivalent in a hub.

## Why it matters

Trust and hygiene, not revenue. People hesitate to *create* when creation is
irreversible; an exit path removes a real (if quiet) brake on the growth funnel's
"try it" gesture. It also keeps the shared surfaces honest: without deletion, dead
trial hubs accumulate forever and public ones pollute Discover. Both are leading
indicators (willingness to create, gallery quality), not a hard business outcome,
but the support/ops cost of "please delete my community" requests with no product
answer is real and grows with adoption.

## Sketch

Let the Owner end the whole hub in one deliberate, hard-confirmed act: the
organization, its only community, memberships, and the identity-provider record go
together: the same strict 1:1 invariant that forbids archiving, applied in reverse
(the community's end *is* the hub's end). Enterprise organizations are untouched;
their lifecycle remains archive-per-community.

## Open questions

- Hard delete vs a grace period / soft state: is an irreversible one-click end
  acceptable, or does regret (and accidental deletion) demand a recovery window,
  and doesn't a "deleted-but-recoverable" hub reintroduce the soft-locked state the
  1:1 invariant exists to prevent?
- What duty does the Owner owe the other members? May the Owner of a 50-member
  public community unilaterally erase it, or should size, notice, or a hand-over
  offer gate the act?
- Does the address (the one URL-safe string that is org id, slug, and public
  address) become reusable after deletion, or stay burned? Reuse invites
  impersonation of a formerly-trusted address; burning leaks namespace forever.
- What happens on the identity side: the Keycloak organization, and people whose
  *only* membership was this hub (back to the welcome screen, or account cleanup)?
- Is deletion sufficient as *the* exit path, or one of a trio with ownership
  transfer and owner-leave (both also flagged as deliberately-not-built)? Deletion
  alone answers "I'm done with this experiment", not "I'm done, but the community
  should live on".
- Data retention: does deletion purge members' contributed knowledge outright, or
  do exports/aggregates survive, and what do privacy expectations require?

## Success signal

A self-serve owner who is done with a hub can end it themselves, without a support
request, and abandoned trial hubs stop accumulating as immortal tenants (visible as
deletions actually happening, and Discover staying free of dead public communities).
The hub product doc's "deliberately not built" flag for tenant deletion is
retired.
