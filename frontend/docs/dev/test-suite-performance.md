# Test suite performance

Why the frontend gate costs what it does, what has been done about it, and what is left.

## The measurement

Taken 2026-08-30: 725 test files, 4,544 cases, 88k lines of test code.
The whole `pnpm run verify` chain, timed step by step on a 10-core Apple Silicon machine with warm caches:

| Step           | What it runs                        | Local |
| -------------- | ----------------------------------- | ----: |
| `test:cov`     | vitest, 725 files, v8 coverage      |  252s |
| `lint`         | eslint, type-aware, single-threaded |  103s |
| `typecheck`    | `tsc -b`                            |   24s |
| `build`        | `tsc` + 2 vite builds + prerender   |   22s |
| `format:check` | prettier                            |   11s |
| `knip`         | unused exports                      |    8s |
| `dup`          | jscpd                               |    2s |
| **total**      | all seven, in series                |  422s |

On CI that job ran 26m54s, of which roughly 21 minutes was the test step.

The decisive number is vitest's own breakdown, in worker CPU-seconds summed across nine forks:

```
environment 878.8s | import 589.7s | setup 299.9s | tests 194.7s | transform 22.2s
```

Per test file that is 1,212 ms building a jsdom document, 813 ms importing the module graph and
414 ms running `src/test/setup.ts`, against **269 ms of actual assertions**.
Vitest defaults to `isolate: true`, so every file pays all of it.

**The unit of cost in this suite is the file, not the assertion.**
That is the fact every item below follows from.

It is also why the cost compounds: the suite went from 281 files (30 June) to 451 (30 July) to 725
(30 August).
Fitting a line through the frontend (725 files, 26m54s) and the back office (158 files, 6m16s) gives
roughly **2.2 seconds of CI per test file**, which is almost exactly the per-file overhead vitest
reports internally.
Two independent measurements agreeing is the strongest evidence here.
At the current rate the suite adds about 270 files a month, or about ten minutes of CI.

## What already landed

- **user-event no longer waits on a real timer between events.**
  Every instance is now `userEvent.setup({ delay: null })`, and the 190 files still on the legacy
  direct API (`userEvent.click(el)`, which builds a fresh instance and a fresh input-device state on
  every single call) were moved onto one instance per test.
  **The saving is real but small, and it is not the one that was predicted here.**
  Measured back to back on the same machine: in-test worker time 188.8s to 177.1s, with the step's
  wall clock unchanged at 202s.
  The delay is a `setTimeout(0)` yield, so on a machine running nine forks another worker simply
  fills the gap; only a shard pinned to one worker can turn that CPU back into wall clock, and a
  quarter of 12s is not worth chasing.
  It is still the right shape, because it is what the library recommends and it takes a real-timer
  dependency out of 250 files, but nobody should re-open it expecting a minute of CI.
  Two things fell out of it and are worth knowing before touching a test that types:
  `setup()` installs a **getter-only** `navigator.clipboard` stub, so `Object.assign(navigator, …)`
  now throws and the six tests that swap the clipboard go through `stubClipboard()` in
  `src/test/clipboard.ts`; and `SlotRow.capture-attribution.test.tsx` deliberately keeps the default
  delay, because it drives the real gateway and react-stately refuses to open a `Select` whose
  collection has not arrived, so that file needs the event-loop yield the delay provides.

- **The gate is five parallel jobs** rather than one serial one: `frontend-static`,
  `frontend-compile`, `frontend-test` (a four-way `--shard` matrix), `frontend-coverage` and
  `frontend-e2e`.
  Shards collect coverage with the thresholds forced to zero and emit a blob report; the coverage
  job replays all four with `--merge-reports` and applies the real thresholds to the union.
  This matters more than it looks: `ubuntu-latest` was **2 vCPU** when this was measured, on a private repository, and vitest sets
  `maxWorkers` to `availableParallelism() - 1`, so the whole suite was running in a single fork.
  Four shard jobs are four runners.
- **Two vitest projects, split by whether the code can see a browser** (`vite.config.ts`).
  The domain and adapter suites run under `environment: "node"`, because ADR-0002 keeps them
  framework-free; everything that renders keeps jsdom.
  Measured on the 133 files that moved: 39.2s to 9.7s, and the `environment` line from 203s of
  worker time to 11ms.
  The full suite went from 211.6s to 175.0s locally.
  The three genuine exceptions declare `@vitest-environment jsdom` in their own header.
- **The Playwright specs run in CI**, which they never did before.
  All four were broken: the session moved to the edge (ADR-0036) and `vite preview` has no
  `/auth/*` handler, so every spec redirected to `/auth/login`.
  `e2e/session.ts` answers the single `POST /auth/refresh` the browser makes, and `e2e/api.ts`
  answers the shell's own calls; the specs stay hermetic.
  `landing.spec.ts` had been `test.skip` for want of an anonymous session and is now live.

## What is left

Ordered by effort. Each item states its evidence, so none of it has to be re-measured.

### 1. Stop the lint rule from manufacturing test files

`max-lines: 300` applies to test files, so a subject that outgrows 300 lines is split in two, and
each half then pays a fresh process, a fresh jsdom and a fresh module graph.

- **Evidence.** 57 subjects hold more than one test file and **97 files exist only because of the
  split**: `App` over 8, `MonthCalendar` over 6, `http-expertise-gateway` over 5.
  39 more files sit within 20 lines of the ceiling.
- **The work.** Exempt `*.test.ts(x)` from `max-lines` in `eslint.config.js`, or raise it to 800 for
  tests, then merge the same-subject splits back.
- **Expected.** About 13% of the test step, and it stops the rule adding files for ever.
- **Care.** Merged files share a module registry, which is the same hazard that made `--no-isolate`
  fail, though confined to files that already exercise one subject.
  Run the suite in reverse file order afterwards to smoke out shared state.

### 2. Push assertions down the pyramid

This is the only item that changes what a new feature costs.

- **Evidence.** 524 of 725 files mount React to make an assertion.
  The 201 that do not are simultaneously the densest tests in the suite (6.6 cases per 100 lines
  against 4.0 for page tests) and about a hundred times cheaper to run.
  96 of the 203 page/route files mock their own `api/` hooks, which means they are
  page-composition tests rather than integration tests; `app-routes.settings.test.tsx` stands up 30
  mocks to assert 5 things.
- **The work.** Add a convention to `frontend.md`: **a rule is tested as a function; a render test
  proves the wiring once.**
  Which chip is shown, which role wins, how an occurrence lands in a timezone: those are pure
  functions with a table of cases.
  The component test that remains asserts that the component calls the function and displays what
  it returns.
  Start with `events` (165 files) and `admin` (74), a third of the suite between them.
- **Expected.** Compounding rather than one-off: every assertion moved down costs about 2ms of
  fixed setup instead of about 2s.

### 3. Re-author the events end-to-end journey

`events.spec.ts` used to drive "propose a topic, claim a slot, and signal going".
Only the topic half survives, and it is the one the spec asserts today.

- **Why it was cut.** The other half drove a **"Claim" button on the Upcoming view, and no such
  button exists anywhere in the app any more**.
  A session's talks are filled by adding presenters to a section's slots, which is a different
  interaction rather than a renamed one.
  The spec also still stubbed `/communities/:slug/events` and `POST /series/:id/events`, which are
  gone; sessions replaced events.
- **The work.** Decide which sessions journey is worth an end-to-end test at all, then write it
  against the current model (series, sessions, sections, slots, presenters, attendance).
  It is a new test, not a repair, and the design question comes first.
- **Care.** The point of an e2e spec here is the thing jsdom cannot check: that the real built
  bundle boots, routes and renders.
  Anything that is really a rule belongs in item 2, not in Playwright.

### 4. Confirm what `--maxWorkers` is worth on a shard

Each shard job still runs vitest with `maxWorkers` at 1, because the runner has 2 vCPU.
Whether a second fork helps depends on the main process contending for the same two cores, and that
cannot be measured on a developer machine with cores to spare: a 1-versus-2 comparison there
flatters it.

- **The work.** Add `--maxWorkers=2` to the shard step, push, and read the job time.
  Keep it if it helps.
  8 GB of runner memory is ample for two jsdom forks at 300-500 MB each.

## Do not re-run these

Benchmarked on this repo on 2026-08-01 and lost.
They are the obvious next ideas, which is exactly why they are written down.

- **`eslint --cache`** is unsafe here, not merely imperfect.
  113s to 13s warm, but the cache is per file and cannot see cross-file type dependencies, so
  changing a type leaves the now-broken consumer cached as clean and CI goes green on broken code.
  typescript-eslint recommends against it with `projectService`.
- **`--no-isolate` and `--pool=threads`** both fail the suite; state leaks across files.
  Threads finished in 242s against a 267-311s baseline, but red.
- **Larger GitHub runners** are billed from the first minute, on a public repository too.
- **Turborepo / Nx remote caching** does not fit: task-level hashing means any `src` change busts
  the `test` task anyway, and the app-skipping win is what the `changes` job in `ci.yml` already
  does for free.
