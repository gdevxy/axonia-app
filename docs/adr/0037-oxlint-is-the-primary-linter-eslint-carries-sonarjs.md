# ADR-0037: oxlint is the primary linter, ESLint carries sonarjs

- **Status:** Accepted
- **Date:** 2026-08-31
- **Scope:** Repository-wide (both SPAs: `frontend/` and `backoffice/`)

## Decision

Both SPAs lint in two passes, wired as `lint: oxlint --type-aware && eslint .`:

| Pass | Carries | Configured in |
| --- | --- | --- |
| **oxlint** (`--type-aware`, via `oxlint-tsgolint`) | ESLint core, typescript-eslint including its type-checked set, react, react-hooks, jsx-a11y, import, and the `complexity` / `max-depth` / `max-params` / `max-lines` caps and the Faro `no-restricted-imports` gate | `.oxlintrc.json` |
| **ESLint** (flat config, `projectService` on) | sonarjs, security, simple-import-sort, and the no-em-dash `no-restricted-syntax` rule | `eslint.config.js` |

The `.oxlintrc.json` in each app lists all 154 migrated rules explicitly, generated one-for-one from what the previous ESLint config had enabled, rather than leaning on oxlint's category presets.
The gate is therefore a deliberate list that an oxlint upgrade cannot silently widen or narrow.

Three deviations from a pure mirror are recorded as comments in the config files.
`jsx_a11y/prefer-tag-over-role` is off because React Aria sets `role` on non-semantic elements by design, and jsx-a11y itself leaves that rule out of `recommended`.
`no-restricted-imports` is off for `src/telemetry/faro.ts` because oxlint, unlike ESLint, also inspects dynamic `import()`, which is exactly the pattern that file exists to contain.
`typescript/unbound-method` and `typescript/no-misused-spread` are off in tests, mirroring the relaxations the previous config already made there.

Suppression comments for rules that moved use oxlint's own directive, as in `// oxlint-disable-next-line react/exhaustive-deps`.
ESLint fails the build on a disable comment naming a rule it no longer knows, so the two syntaxes cannot be used interchangeably.

## Context

`eslint .` had grown to 67.8 seconds across the frontend's 1590 source files, and roughly half of that was the TypeScript type service backing `tseslint.configs.recommendedTypeChecked`.
`eslint --cache` is not an option here and was rejected previously: the cache is per-file and cannot see cross-file type dependencies, so a changed type leaves a now-broken consumer cached as clean.

oxlint runs the same work in Rust and, through `oxlint-tsgolint`, covers 59 of typescript-eslint's 61 type-aware rules.
Measured on the frontend, oxlint does the whole tree in 2.8 seconds against ESLint's 67.8, and it has a port for 154 of the 160 non-sonarjs rules the gate enabled.
The 6 it cannot take are inert here: `react/prop-types` in a TypeScript codebase, `react/jsx-uses-vars` (subsumed by oxlint's own `no-unused-vars`), `no-octal`, `react/no-deprecated`, and the two React Compiler config carriers.

Notably, `--type-aware` works on TypeScript 6 despite the documentation stating TypeScript 7 is required, because tsgolint bundles its own typescript-go rather than using the project's compiler.
That matters beyond speed: typescript-eslint is what pins this repo to TypeScript 6 and ESLint 9, and it is now load-bearing for less.

sonarjs is the reason ESLint survives at all.
It has no oxlint port, and it is not a style plugin: it performs dataflow analysis that an AST matcher structurally cannot do.
Probed head to head against oxlint with every category and plugin enabled, sonarjs uniquely caught dead stores, collections written but never read, conditions its flow analysis proves always true, discarded return values, catastrophically backtracking regexes, and byte-identical function bodies below jscpd's 50-token duplication floor.
oxlint reported none of those, only style noise.
That is a class of defect that survives code review, which is the argument for a machine looking for it.

sonarjs also needs the type service.
Run without it the pass costs 20 seconds instead of 46, but `sonarjs/no-ignored-return` and `sonarjs/different-types-comparison` stop firing, `sonarjs/no-redundant-optional` starts producing 50 false positives, and an unknowable subset of its other type-dependent rules goes quiet without saying so.
A gate that silently stops checking is worse than a slow one, so the type service stays.

## Consequences

- Frontend lint goes from 67.8s to 48.2s (oxlint 2.8s plus ESLint 45.4s).
  The win is modest because sonarjs, not the rules oxlint absorbed, is now the dominant cost.
- Coverage strictly increases.
  Nothing the gate enforced before was dropped, and oxlint's `correctness` category adds rules the old config never had.
  It immediately found three genuine defects: a `...init?.headers` spread in both apps' `api-client.ts` that would silently yield indices rather than headers for a `Headers` instance, and two unsafe optional chains in a gateway test that would have thrown `TypeError` rather than failing cleanly.
- Six ESLint plugins are gone from both apps: `@eslint/js`, `eslint-plugin-import`, `eslint-plugin-jsx-a11y`, `eslint-plugin-react`, `eslint-plugin-react-hooks`, and `globals`.
- A route off the TypeScript 6 and ESLint 9 pin opens, since typescript-eslint now only parses for sonarjs rather than supplying the whole type-aware rule set.
- Prettier stays.
  Biome was evaluated as a replacement and rejected: it processes zero `.md`, `.mdx` and `.yaml` files, and it cannot run `prettier-plugin-tailwindcss`, so Tailwind class order across roughly 986 `.tsx` files would either be abandoned or rewritten into a different, weaker order by a nursery rule that cannot read a Tailwind v4 theme.

## Trade-offs

Two linters is more surface than one.
There are now two config files per app, two rule vocabularies, and two disable-comment syntaxes, and a contributor has to know which tool owns a given rule before they can suppress or retune it.
The comments at the top of each `eslint.config.js` exist to answer that question.

The explicit 154-rule `.oxlintrc.json` is verbose and will drift from oxlint's own recommended sets over time.
That verbosity is deliberate: it is what makes the migration auditable and keeps an upgrade from moving the gate silently, which this repo has been bitten by before.

A 1.4x speedup is a thin return for that added complexity when judged on speed alone.
The decision rests on the coverage oxlint adds and the dependency pin it loosens, with the time saved as a secondary benefit.
Had sonarjs not needed the type service the result would have been 2.9x, and dropping sonarjs entirely would have reached 7x.
That option was considered and declined, because deleting the only layer doing dataflow analysis to win a benchmark is the wrong trade.
