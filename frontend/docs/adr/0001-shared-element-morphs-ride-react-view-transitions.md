# ADR-0001: Shared-element morphs ride React view transitions

- **Status:** Accepted
- **Date:** 2026-10-16
- **Scope:** Frontend

## Decision

Shared-element morphs between a card and its page use React's `<ViewTransition>` and transition types, not a hand-driven browser API.
A navigation that should morph runs inside `startTransition` with the `morph` type added, and every `MorphPart` pairs only with the part of the same name through `share={{ morph: <class> }}`.
A plain navigation carries no type, so it starts no view transition at all.

The app renders `unstable_HistoryRouter` over `createMorphHistory`, a thin wrapper of react-router's browser history, instead of `<BrowserRouter>`.
The wrapper passes PUSH, REPLACE and every unrecorded POP straight through.
A POP between two entries that a forward morph connected is re-delivered one task later, inside `startTransition`, with the `morph` type (plus `morph-back` when returning to the source), so back replays the morph.
The record of connected entries is a capped list of history keys in `sessionStorage`.

## Context

react-router deprecated its `viewTransition` prop in favour of React's `<ViewTransition>`, so the library's own route into view transitions is a path it no longer recommends.
The app uses `<BrowserRouter>`, which is not a data router, so the router-owned option would also need a migration.
React flushes a transition that starts inside a `popstate` event eagerly and synchronously, and runs no view transition for it.
Without a deferred update, back would swap the page plainly while forward morphed.
A microtask is not enough, because it still runs inside the event and the type it adds leaks into the next navigation, which then morphs unasked.

## Consequences

- A plain navigation is untouched, and only navigations through `useMorphNavigate`, `MorphLink` or `useMorphLinkProps` can morph.
- Back replays the morph that forward played; a second click or back during a running morph is handled by React and the browser, while `morphTo` itself drops a call made during a pending `ready` that a newer call or a navigation superseded, or made from a page a morph already left.
- Browsers without view transitions or without view transition types, and users who prefer reduced motion, get plain navigation.
- The ceremony keeps sole ownership of the hero because morph parts are not rendered while a ceremony is active or pending.

## Trade-offs

- `unstable_HistoryRouter` is an unstable API, so react-router is a pinned dependency risk and this decision is revisited on any react-router major.
- The replay record and the one-task deferral are app code that mirrors behaviour React could one day provide natively.

### Alternatives rejected

- **Migrating to a data router and using react-router's own `viewTransition`.** It follows the deprecated prop and costs a router migration for a feature that touches four call sites.
- **Hand-wrapped `document.startViewTransition` with `flushSync`.** It bypasses React's scheduling, fights Suspense and transitions, and still needs the POP handling.
- **A WAAPI FLIP animation.** It reimplements pairing and snapshotting that the browser already provides, and needs its own rectangle handoff across the shell swap and on back for the same result.
