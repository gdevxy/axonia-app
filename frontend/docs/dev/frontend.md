# Frontend Guide

This file provides guidance for working with the React frontend in this repository.

## Stack

Vite + React 19 + TypeScript (strict), managed with **pnpm**. Styling is **Tailwind v4**
with dark-first semantic tokens; UI primitives come from **React Aria Components**. Data
fetching uses **TanStack Query**, schema validation **Zod**, routing **React Router**.
Tests: **Vitest + React Testing Library** (unit), **Playwright** (E2E).

## Architecture: DDD + Hexagonal (Ports & Adapters)

Each bounded context is one **feature slice** under `src/features/{context}/`, mirroring the
backend's module-per-context rule. Inside a slice the **domain core is framework-free** - the
model, its Zod schema, and pure logic - and it declares a **port** (a typed gateway interface)
for the data it needs. **Adapters** plug into that port at the edges and depend inward: the
HTTP adapter implements the gateway via `@/lib/api-client`, and React components are the inbound
adapter that drive the feature.

```
src/features/community/
├── domain/
│   ├── community.ts             model + Zod schema - the contract (no React, no fetch)
│   └── community-gateway.ts     outbound PORT - interface the feature needs
├── adapters/
│   └── http-community-gateway.ts  driven adapter - implements the port via @/lib/api-client
├── api/
│   └── use-communities.ts       TanStack Query hooks wiring the gateway into React
└── ui/
    ├── CommunityList.tsx        inbound (driving) adapter - domain-aware React Aria components
    └── CommunityList.test.tsx
```

Dependency direction: `ui → api (hooks) → gateway (port) ← http adapter`. The `domain/` layer
imports neither React nor `fetch`, so it stays unit-testable in isolation and Zod validates at
the adapter boundary. `src/pages` compose feature slices into routes.

### Shareable UI - three tiers

Hexagonal slices the **domain**, not the **presentation**. Composable UI components are
domain-agnostic, so they live in a shared layer _beneath_ every feature's inbound adapter - not
inside a slice. This is what makes them reusable.

```
src/components/
├── ui/         TIER 1 - primitives: thin styled wrappers over React Aria
│               (Button, TextField, Dialog, Menu). Zero domain knowledge.
└── patterns/   TIER 2 - composites built from primitives (Card, DataTable, FormField,
                PageHeader, EmptyState, Pagination). Domain-agnostic, fully props-driven.

src/features/{context}/ui/   TIER 3 - domain-AWARE: composes tiers 1–2 and binds to the
                             feature's model + hooks.
```

Rules that keep tiers 1–2 shareable:

- **No domain coupling** - they never import from `features/` and never call a gateway or
  TanStack Query hook. Reusable across every feature and trivial to unit-test in isolation.
- **Inversion at the UI edge** - data and callbacks arrive via props; the feature (tier 3) does
  the fetching and passes results down, so one `DataTable` serves communities, members, articles.
- **Composition over configuration** - `children`, slots, compound components, an `asChild`/
  render escape hatch, and `variant` props (see `Button`). Styling via Tailwind semantic tokens
  - `cn()`.
- **Promotion path** - a component is born in a feature's `ui/`. When a second feature needs it:
  if domain-agnostic, promote it to `components/patterns/`; if domain-aware, share it through the
  owning feature's public API - never feature→feature imports.

Other cross-cutting primitives stay shared too: `src/lib` (`api-client`, `env`, `query-client`),
`src/theme`. Concrete component, query, and schema examples follow.

### Loading and failed reads

A gate or page decides that a read failed with `failedToLoad(query)` from `src/lib/failed-to-load.ts`, never with `isError`.
TanStack Query resets a query with no data to pending on every fetch, so a gate reading `isError` drops back to loading during a retry, and the subtree it remounts asks again on mount, forever.
The page keeps its own header and shows `PageLoadFailed`, or `LoadFailed inline` under a section that stays, and its "Try again" calls `refetch` on the observer that found the failure.
A failure branch never mounts a new hook of the failed query; when a screen failed on several reads, `retryOfFailed` gives it one "Try again" that asks again only for those.
Do not set `retryOnMount: false` to save a request: the failure then sticks until a reload.
A failed read is never shown as an empty list, a refusal or a redirect, and an action that would create something, such as a new token or connection, waits until its list has been read.

## Session

The browser holds an access token and nothing else; the edge holds the session in a sealed cookie (ADR-0036).
The code that keeps that token is the session core, `src/auth/core/`:

```
src/auth/
├── core/                 the session core, which knows nothing of the pages around it
│   ├── session-client.ts    the edge's /auth endpoints: renew, start a login, end the session
│   ├── renewal-delays.ts    when to renew, and the back-off while the identity provider is down
│   ├── session.tsx          AuthProvider and useAuth, named through SessionNames
│   ├── held-refusals.ts     what a 401 does: hold it, reload a stale read, report a refused sign-in, or drop the token
│   ├── recent-sign-in.ts    when this tab last left for a sign-in, so a refused sign-in does not loop
│   ├── session-guard.ts     the guard's shared half: held refusals and when to leave for a sign-in
│   └── jwt.ts               reading claims off a token, never verifying one
├── session.tsx           this app's AuthProvider (its names) and the useAuth every page reads
├── AuthGuard.tsx         this app's shell: the token seams, the sign-in's scope, the notice, the states
├── SessionRefused.tsx    the screen for a server that refuses the token a sign-in just brought back
└── token.ts              the seam api-client reads the token from and reports a 401 to
```

The core imports only its own modules, `react` and `@tanstack/react-query`, so the code that decides when a session ends can be read and tested on its own; oxlint refuses any other import in `src/auth/core/**` outside its tests.
What it needs from the app arrives as a parameter: the names its tabs share (`SessionNames`), and the app's 401 slot and refused-read test (`RefusalSeam`).
A 401 is judged against the token the session holds at that instant, not the one the page last rendered, so a refusal of a token a renewal has just replaced is stale even before the next render.
A 401 for the token in hand, within a minute of this tab leaving for a sign-in, keeps the token and shows the refused-session screen until "Sign in" is pressed, instead of leaving for another sign-in that would come back refused again; a 401 held for an identity provider outage or a renewal under way never shows it.
The sign-in start is kept in sessionStorage under the app's key; where sessionStorage is blocked, a refusal leaves for the sign-in as it did before the guard.

### Sessions through an identity provider outage

`POST /auth/refresh` answers 503 when the identity provider cannot be reached, and the edge keeps the session cookie.
The session then keeps the token in hand, sets `signinUnavailable`, and renews again: every fifteen seconds while the token works, then backing off from thirty seconds to five minutes with a fifth of jitter, never sooner than a Retry-After; a visible tab, a network back online or a sibling tab's renewal asks at once.
While `signinUnavailable` or a renewal under way holds, a 401 for the current token is held rather than ending the session, and a 401 for a token already replaced never ends it; reads refused with 401 load again once a fresh token arrives.
With no page to keep, the guard shows "Sign-in is unavailable. Retrying." with a Sign in action in place of "Signing in..."; with one, the notice sits beside it.

## Commands

Run from `frontend/`:

```sh
pnpm install          # one-time
pnpm dev              # dev server
pnpm verify           # full quality gate (typecheck, lint, format, coverage, dup, knip, build)
pnpm test:watch       # vitest in watch mode
pnpm vitest run path/to/file.test.ts   # single test file
pnpm test:e2e         # Playwright E2E
pnpm lint:fix         # autofix lint
pnpm format           # prettier write
pnpm dev:selfhosted    # dev server of the Self-hosted edition, from vite.selfhosted.config.ts, on 3200 against the Self-hosted backend on 8090 (deploy/dev/README.md)
pnpm verify:selfhosted   # the Self-hosted edition's gate (open code only, dist-selfhosted)
```

The quality gate is a hard gate - `pnpm verify` (and the monorepo pre-push hook when
`frontend/**` changed) fails on any violation. Gate contents are listed in the repo `README.md`.

## Editions

The app is built twice from one tree, as ADR-0050 decides.
`src/` minus `src/cloud/` is the open core; `src/cloud/` is the Cloud edition and composes it.
Each entry hands `App` an `Edition` (`src/edition.ts`): `src/cloud/main.tsx` from `app.html` and `index.html`, `src/selfhosted/main.tsx` from `selfhosted.html`.
Open code reaches the Cloud only through the slots of `Edition`; oxlint refuses any import of `src/cloud` from outside it, `tsconfig.selfhosted.json` makes `@/cloud/*` unresolvable, and the Self-hosted build refuses to load a Cloud module.
Open code and the Cloud reach the Self-hosted edition the same way: oxlint refuses any import of `src/selfhosted` from outside it except in an open test, which may compose either edition.
`pnpm build` builds the Cloud from `vite.config.ts`; `pnpm build:selfhosted` builds `dist-selfhosted/` from the open core alone, with `vite.selfhosted.config.ts`.
Every unsuffixed script that needs a closed file (`dev`, `build`, `test`, `verify` and the rest) goes through `edition.mjs`, which runs its `:cloud` script where `src/cloud/` exists and its `:selfhosted` one where it does not, so the same names work without the Cloud's files.
What both share is `vite.shared.ts`, and the dev server's sign-in is `dev-auth-middleware.ts`, which runs `edge/src/auth.ts`; the Cloud's config adds the sign-in test and the telemetry beacon from `edge/`, which the Self-hosted edition does not use.
CI's five `selfhosted-edition / frontend-*` jobs (`.github/workflows/selfhosted-edition.yml`) each take the Cloud's files out of their checkout first (`.github/scripts/without-cloud.sh`) and split `pnpm verify:selfhosted` the way the Cloud's gate is split, plus the shared and open Playwright specs and `.github/scripts/check-selfhosted-bundle.sh`.
The roles matrix reads its permissions from the edition: `features/admin/domain/permission-catalog.ts` holds the open ones, a Cloud settings section adds the group that gates its pages through `SettingsSection.permissionGroup` (`src/cloud/features/sso/permission-group.ts`), and an edition's Notifications card adds the group it is gated on through `NotificationsCard.permissionGroup` (`src/selfhosted/features/mail-server/permission-group.ts`), so the Self-hosted matrix offers a Mail server group and no single sign-on toggle.
The backend's `FrontendPermissionCatalogTest`, `CloudFrontendPermissionCatalogTest` and `SelfHostedFrontendPermissionCatalogTest` hold each edition's catalog to the permissions its backend knows, so an edit to any of those files runs the backend gate too.
The privilege ceiling measures a role only over the codes its edition knows (`useCeiling`), which is the edition's whole catalog: the backend guards above leave no enforced permission out of the matrix.

## Motion

Reduced motion is read with `useMediaQuery("(prefers-reduced-motion: reduce)")`.
CSS motion sits in `@media (prefers-reduced-motion: no-preference)` or Tailwind `motion-safe:`.
A navigation morphs only through `useMorphNavigate`, `MorphLink` or `useMorphLinkProps` (`src/components/patterns/morph/`).
The shared elements are `MorphPart`s, and the `morphId` is passed only by the one live target, because two parts with one name abort the transition.
A text part is named only when the source's text is the destination's text, or the morph stretches one string into another.
A morph source makes its destination renderable in the same commit through `ready`, which seeds the cache or awaits the data within a 300 ms budget.
That includes every read the destination's shell gates on: a source outside the community shell also readies the community (`useReadyCommunity`), or the shell commits its loading frame first and React runs no transition.
`MorphPage` names `<main>` as its own boundary, because React cancels the root crossfade when nothing outside a boundary changed.
Back replays a morph because `createMorphHistory` re-delivers a recorded POP one task later.
React runs no view transition for an update flushed inside `popstate`, and a type added there leaks into the next navigation.
The ceremony owns the hero: no morph parts are rendered while a ceremony is active or pending.
The decision is recorded in [[frontend/docs/adr/0001-shared-element-morphs-ride-react-view-transitions.md]].

## Testing conventions

Tests use **Vitest + React Testing Library** (unit/component) and **Playwright** (E2E). To keep
one shared vocabulary across the monorepo, the frontend follows the same **Gherkin** structure as
the backend (see [[backend/docs/dev/testing_conventions.md]]).

- **Gherkin structure** - every test body is split with `// given` / `// when` / `// then`
  comments, in that order. Omit a section only when it is genuinely empty (e.g. a pure render with
  no setup), and keep the remaining labels.
- **`actual` for the result under assertion** - name the value you assert on `actual`, so the
  thing being tested is distinct from setup/`given` variables. In component tests where the
  "result" is rendered output, the query in `// then` plays that role and no `actual` is needed.
- **One behaviour per test** - the `// when` is a single action (one call, one render, one
  interaction); branch each scenario into its own `it`.
- **Mock at the architectural seam** - domain tests need no mocks; adapter tests mock `fetch`;
  hook tests mock the gateway module; component tests mock the `api/` hook modules; page tests
  mock the feature's `ui/` components. Mock one layer below the unit under test, never deeper.
- **Two suites, split by environment** - `vite.shared.ts` runs `domain/` and `adapters/` tests
  under plain Node and everything else under jsdom, because ADR-0002 keeps the domain
  framework-free. A domain test that reaches for `document` fails; the rare file that legitimately
  needs the browser's own address says so with a `@vitest-environment jsdom` docblock.
- **Playwright is for the built bundle, not for rules** - the specs in `e2e/` are hermetic
  (`e2e/session.ts` answers the session call, `e2e/api.ts` the shell's). They exist to prove the
  real build boots, routes and renders. Anything that is a rule belongs in a unit test, which is
  roughly a hundred times cheaper: see [[test-suite-performance.md]].
  The specs at the root of `e2e/` run against both builds: `playwright.config.ts` runs them against the Cloud's, `playwright.selfhosted.config.ts` against the open one, together with the open edition's own under `e2e/selfhosted/`.
  `src/cloud/open-e2e-specs.test.ts` fails when a spec outside `e2e/cloud/` and `e2e/stack/` drops out of the open edition's project.
  The Cloud's own specs live under `e2e/cloud/`, and `e2e/cloud/selfhosted/` holds its checks of what the open build must not serve, call or offer.
  An endpoint only one edition's build calls is answered through its Playwright project's `metadata.shellAnswers`.
  The one exception is `e2e/stack/`, the Self-hosted edition end to end: it drives a whole
  installation that `deploy/compose.test.yaml` starts (commands in that file), with
  `pnpm exec playwright test --config playwright.stack.config.ts`, and CI runs it in
  `selfhosted-edition / e2e`.

```ts
it("returns parsed JSON on success", async () => {
  // given
  vi.spyOn(globalThis, "fetch").mockResolvedValue(
    new Response(JSON.stringify({ id: 1 }), {
      status: 200,
      headers: { "content-type": "application/json" },
    }),
  );

  // when
  const actual = await apiFetch<{ id: number }>("/communities");

  // then
  expect(actual).toEqual({ id: 1 });
});
```

For component tests the same shape applies - `given` mocks the hooks and renders, `when` performs
the interaction, `then` asserts on the screen:

```tsx
it("fires join when the user is not a member", async () => {
  // given
  const mutate = vi.fn();
  mockUseJoin.mockReturnValue({ mutate, isPending: false } as never);
  render(<MembershipActions slug="backend-guild" isMember={false} />);

  // when
  await userEvent.click(screen.getByRole("button", { name: /join/i }));

  // then
  expect(mutate).toHaveBeenCalledOnce();
});
```
