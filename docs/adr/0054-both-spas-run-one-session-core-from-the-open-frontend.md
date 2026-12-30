# ADR-0054: Both SPAs run one session core, kept in the open frontend

- **Status:** Superseded by ADR-0067 (the session core stays where it is, with one app compiling it)
- **Date:** 2026-10-03
- **Scope:** Repository-wide (`frontend/`, `backoffice/`, CI, the pre-push hook and the deploy filter)
- **References:** [[docs/adr/0002-hexagonal-architecture-with-ddd]] · [[docs/adr/0036-the-edge-is-the-oauth-client]] · [[docs/adr/0050-axonia-is-open-core-and-the-cloud-edition-is-built-on-it]]

## Decision

**The browser's session lives once, in `frontend/src/auth/core/`, and the back office compiles it from there.**

| Concern | Decision |
| --- | --- |
| What the core holds | The renewal client (`renewSession`, `renewOnce` with the lock name as a parameter, `startLogin`, `endSession`), the renewal timing (`renewal-delays.ts`), the `AuthProvider` state machine and `useAuth`, the held refusals (`useHeldRefusals`), the guard's shared half (`useSessionGuard`), the record of when this tab last left for a sign-in (`recent-sign-in.ts`), the JWT claim reader, and their tests |
| What each app keeps | Its `AuthGuard` shell, its copy, its outage notice and its refused-session screen, its token seam (`token.ts`), and a `session.tsx` that runs the core's provider under the app's own names |
| Where the core lives | In open code, beside the customer app that owns it, because closed code may depend on open code and never the reverse (ADR-0050). Phase 7 exports it with the frontend, and nothing in it is Cloud-only |
| How the core stays app-neutral | It imports only its own modules, `react` and `@tanstack/react-query`, the packages the back office resolves from its own `node_modules`. What it needs from an app arrives as a parameter: the names (`SessionNames`: the `BroadcastChannel`, the Web Lock, the sessionStorage key of the last sign-in), and the app's API seam (`RefusalSeam`: the 401 slot and how to tell a refused read). The frontend's oxlint allows only those imports in `src/auth/core/**` outside its tests and refuses every other one, so a new dependency fails locally rather than only in CI's back office build |
| How the back office reaches it | The alias `@session-core/*` in `backoffice/vite.config.ts` and `backoffice/tsconfig.app.json`, the same way `bo-edge` and `selfhosted-edge` compile `edge/src` from source rather than from a package |
| One React, one TanStack Query | `backoffice/vite.config.ts` dedupes `react`, `react-dom` and `@tanstack/react-query`, and `tsconfig.app.json` maps the same names to the back office's own copies, so the core's imports resolve from `backoffice/node_modules` and never from `frontend/node_modules`. `backoffice/src/auth/session-wiring.test.tsx` fails without it ("Invalid hook call") |
| Who runs which gate | The core's tests run once, in the frontend's suite and coverage. The back office runs its shell's tests, its wiring tests against the real core, and a zero-threshold duplication check between its own `src` and the core (`pnpm run dup:core`, part of `verify`), so any copy of the core made back into the back office fails |
| What triggers what | A change under `frontend/src/auth/core/` runs the back office's CI job and pre-push gate as well as the frontend's, and redeploys `bo-edge` as well as the edge |

## Context

Both SPAs gave up the OIDC client for the edge's sealed cookie (ADR-0036), and each grew its own copy of what replaced it: a renewal client, a provider that renews across tabs and through an identity provider outage, and a hook that holds a 401 while a renewal decides.
Phase 5 added about 3,300 lines to the two `auth/` folders, almost all of it the same change made twice, and every review round fixed, red-tested and mutation-tested each finding once per app.
The copies had already drifted: the back office's login came back to the path and query but not the fragment, and the next fix to the renewal back-off or to when a 401 ends a session would have been made in one app and not the other.
This is security-relevant code, since it decides when a token is dropped and when a 401 ends a session, and `jscpd` runs per app, so no gate could see the duplication.

The edges already solved the same problem: `bo-edge/src/auth-routes.ts` and `selfhosted-edge/src/shared.ts` compile `edge/src/auth.ts` from source.
The SPAs add one trap the edges do not have.
A TSX module imported across a package boundary resolves `react` from the nearest `node_modules` above it, so a back office build would load the core against the frontend's React, a second instance whose hooks find no dispatcher, or, in CI, where no `frontend/node_modules` is installed beside the back office, not resolve at all.

## Consequences

- A fix to the session is made, tested and mutation-tested once, and reaches both apps.
- The back office's login now comes back to the whole address, fragment included, as the customer app's does.
- The frontend's suite and coverage carry the core; the back office's suite carries only what is the back office's.
- The back office depends on a path inside the frontend. Moving `frontend/src/auth/core` means changing the alias in two files, the CI filter, the pre-push hook and the deploy filter.
- A new dependency of the core must be one the back office also lists, must be added to the oxlint allow-list, and must be added to the dedupe and the TypeScript paths if it holds React state or context.
- The back office's knip sees only its own `src`, and the frontend's sees the core, so a core export used only by the back office fails the frontend's knip.

## Trade-offs

- A root package (`web-session/`) was the alternative. It would need its own `package.json`, install, CI job and Phase 7 export entry, and would still need the same dedupe in both apps, since it would hold no React of its own at runtime. Living in the frontend gives the core the frontend's gates for free and keeps the open/closed direction obvious.
- The core's tests run only in the frontend, so a back office regression in how it wires the core shows only in the back office's own wiring tests. Those mock nothing between the core's provider and the back office's guard, which is where such a regression would show.
