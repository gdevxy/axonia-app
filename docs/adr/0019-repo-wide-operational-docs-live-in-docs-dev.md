# ADR-0019: Repo-wide operational docs live in `docs/dev/`

- **Status:** Accepted
- **Date:** 2026-07-30
- **Scope:** Repository-wide (the `axonia` monorepo)
- **Amends:** [[docs/adr/0001-documentation-structure.md]]

## Decision

The root `docs/` tier gains a fourth folder, `dev/`, for **operational and contributor documentation whose subject spans more than one deployable unit**.

```
docs/
├── adr/          repo-wide / cross-app decisions
├── dev/          repo-wide operations: runbooks, procedures, cross-app how-to
├── roadmap/      forward-looking
└── product/      current state of every bounded context
```

[[docs/adr/0001-documentation-structure.md]]'s routing table gains one row.

| Document is about…                                        | Goes in     |
| --------------------------------------------------------- | ----------- |
| Running or operating something that spans several apps    | `docs/dev/` |

The per-application rule is unchanged: anything scoped to one app still belongs in that app's `docs/dev/`.
The test is the document's subject, not its tone.
A procedure that touches only the backend goes in `backend/docs/dev/` however operational it is.

`docs/product/enterprise-onboarding-runbook.md` moves to `docs/dev/enterprise-onboarding-runbook.md` in this change, because it is the existing document the new row describes.

This ADR **amends** ADR-0001 rather than superseding it.
ADR-0001 is `Accepted` and immutable by its own rule, so its layout section is now read together with this one; everything else it decides still stands, including the numbering convention, the section order, and the immutability rule that makes this a separate document in the first place.

## Context

ADR-0001 was written on 2026-05-31, when the repository held two deployable applications and every operational document was scoped to one of them.
Its root tier enumerates three folders and its routing table sends "how to run / build / contribute" only to `backend/docs/dev/` and `frontend/docs/dev/`.
There is no row for a repo-wide operational document, and no folder for one.

Two things have drifted since.

The repository now holds **five** deployable units: `backend`, `frontend`, `backoffice`, `edge`, and `bo-edge`.
Three of them have no `docs/` folder at all, so "put it next to the app it describes" has nowhere to point for a document about the edge.

And the enumeration is already descriptively stale in a second way: `docs/superpowers/` sits at the same tier and is named nowhere in ADR-0001.
Updating the layout once, here, is better than letting unnamed folders accumulate until the ADR describes a directory nobody has.

The immediate trigger is the edge gate runbook, written alongside [[docs/adr/0018-the-origin-is-reachable-only-through-our-edge.md]].
It covers the backend's gate properties, both Workers' secret bindings, the Vite proxy that stands in for a Worker locally, and `.github/workflows/deploy.yml`.
No per-app folder fits it.

`docs/product/` was the other candidate, and precedent pointed there: `enterprise-onboarding-runbook.md` has lived in `product/` since 2026-07-20.
That was the wrong call and this ADR corrects it rather than extending it.
ADR-0001 defines `product/` as "a living representation of every bounded context at its CURRENT status", and a rotation procedure or a customer onboarding walkthrough is not the state of a bounded context.
Leaving runbooks there erodes the one property `product/` is supposed to have, which is that everything in it answers "what does the product do today".

## Consequences

- A repo-wide runbook has an obvious home, and its location says what it is without being opened.
- `product/` goes back to holding only bounded-context state, which is the invariant ADR-0001 asked for and did not get.
- One judgement call is added to placement: does this document's subject span apps, or not.
  The answer is usually obvious, and when it is not, the default from ADR-0001's trade-offs still applies: put it where its primary impact lands and cross-reference from the other side.
- Moving `enterprise-onboarding-runbook.md` breaks its path in documents that reference it.
  The one live navigational link, in [[docs/roadmap/0019-enterprise-go-live-production-keycloak-and-live-entra.md]], and the two pointers in `docs/superpowers/walk-log.md` are updated with the move.
  References inside frozen plans under `docs/superpowers/plans/` are deliberately left alone: they record the file operations those plans specified at the time, and rewriting them would make the record of what was planned untrue.
- This ADR does not authorise a `dev/` folder anywhere else, and it does not change any per-application layout.
