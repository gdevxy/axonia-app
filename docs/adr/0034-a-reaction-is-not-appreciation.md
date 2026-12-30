# ADR-0034: A reaction is not appreciation

- **Status:** Accepted
- **Date:** 2026-08-21
- **Scope:** Repository-wide (the `axonia` monorepo)

## Decision

Love is the only gesture that counts.

A reaction creates no `recognized_contribution`, credits nobody, publishes no domain event, reaches
neither the health aggregate nor an expertise tier, and never appears on My impact.
`ReactionService` holds no collaborator that could reach appreciation - no `RecognizedContributionRepository`,
no `LoveSummary`, no health or expertise port - and `ReactionServiceTest.reactingWiresNoPathToAppreciation`
reflects over its declared fields to prove it, rather than asserting an unwired mock was never called, which
would pass whether or not the wiring existed.
The guard pins the exact set of collaborators rather than a list of forbidden ones, because a denylist
cannot see the way this regression actually arrives: a field typed `RecognitionService`, or a plain
`ApplicationEventPublisher`, carries the whole of appreciation behind a name that names none of it.
Adding a collaborator is therefore meant to fail the build, and the fix is to justify the new one here.

`recognition` shipped with one gesture and a written rule, "One gesture per thing", which existed to stop
appreciation splitting into competing counters the day a second gesture arrived.
Reactions are that second gesture, placed on the same targets a love already can be.
The rule survives in the form that mattered: one gesture credits, and it is the heart.

Two consequences follow directly, and both are things a future contributor would otherwise get wrong.

**A reaction may be placed on one's own contribution.**
There is no credit for it to flow to, so there is nothing self-appreciation would even mean.
A love on one's own contribution stays forbidden; a reaction on one's own contribution is not the same act
under a different name, and is allowed for exactly that reason.

**Any future surface that counts, ranks or aggregates reactions contradicts this record.**
A leaderboard of the most-reacted-to contribution, a "top reactor" badge, a reaction feeding an expertise
tier - each one turns a gesture back into a metric, which is the exact split this decision exists to prevent.
Building one is not an extension of this ADR; it supersedes it, and needs its own record saying so.

The decision permits a usage count on the administration surface, and nowhere else, so a destructive
removal there can be an informed one - a name and image about to be deleted, and how many placements
would go with it.
No aggregate, ranking or per-member breakdown of reactions may be computed or shown on any product
surface: who reacted the most, and with what, is not a fact the product may surface back to anybody.
The placement row necessarily records its own reactor, since that is what makes one-per-member and the
viewer's own state possible, and the ADR-0017 data export hands those identifiers to a tenant
administrator exactly as it already does for a love. Those two are the only places the identifier
legitimately exists.

## Context

`recognition` began with love: one member marking one contribution, counted once, feeding the contributor's
health aggregate and expertise tiers, and surfaced on their My impact.
"One gesture per thing" was never written down as a rule about love in isolation - it was written because a
contribution accepting a second kind of appreciation, counted separately, would have split one signal into
two competing ones, and left an open question of which one a tier or a ranking should trust.

Reactions were designed against that same worry from the opposite direction.
A hub wanting a wider vocabulary than a single heart - an emoji, a custom image the hub itself proposes and
approves - is a real want, and building it as a second form of appreciation was the design this ADR rejects.
The alternative, and the one that shipped, is a gesture that sits beside love without merging into it,
and carries no credit at all: `contribution_reaction` is keyed on the contribution directly, never on
`recognized_contribution`, and nothing downstream of `ReactionService` reads it.

Keying reactions on the contribution rather than on `recognized_contribution` was itself deliberate: that row
exists to snapshot what a contribution was when it first drew appreciation, and it is what My impact reads.
Creating one from a reaction would put un-appreciated contributions on a member's private profile with a zero
beside them, which is precisely the reading that profile was built to avoid.

## Consequences

- **The picker can grow without touching what a hub's health means.**
  A hub can propose and approve as many reaction words as `ReactionCatalogService.MAX_APPROVED` allows without
  any of them becoming a second currency competing with love.
- **A reaction is disposable in a way love never was.**
  Because nothing credits, removing an approved definition or a member's own placement is a housekeeping act,
  not an act that has to be reconciled against somebody's standing.
- **My impact keeps meaning one thing.**
  A member's profile still answers "what did this hub's love count me for", not "what did this hub feel about
  me", which stays a narrower and more defensible claim.
- **The next person to build a reactions leaderboard, or feed one into expertise, is not extending this
  design - they are reversing it**, and this record is what tells them so before the code does.

## Trade-offs

- **A hub cannot ask "which contribution got the most reactions" from the product.**
  The count that would answer that question is never computed, because computing it would be the first step
  toward the aggregation this decision forecloses.
  A hub that wants that view has to build it as a deliberate, superseding decision, not discover it already
  half-built.
- **Two gestures on the same target can read as one system when they are two.**
  A reaction and a love may sit on the same contribution, and only the absence of a credit tells them
  apart - which is legible in the code and in this record. Any surface that presents both together
  carries the obligation to keep that distinction legible on the screen too, not leave it to this record
  alone.
