# Contributing

Issues and pull requests are welcome.
For anything larger than a fix, open an issue first, so the approach can be agreed before the work.

## How a change lands

1. Fork the repository and branch from `main`.
2. Make the change, with its tests, and run the checks of every part it touches (below).
3. Open a pull request. CI runs every check a change can reach, on a fork's pull request too, with no access to any secret; a first contribution waits for the maintainer to let it run.
4. The maintainer reviews and merges it.

A merge to `main` is deployed to axonia.dev once CI is green, so `main` always has to work.
Dependabot's pull requests are the exception: a workflow merges one once its CI passed, and GitHub starts no workflow for a merge made that way, so it is neither tested again on `main` nor deployed until the next push.
The Self-hosted edition is released from `main` separately, when the maintainer publishes a version ([`docs/dev/releasing.md`](docs/dev/releasing.md)).

A contribution is licensed under the Apache License, Version 2.0, like the rest of the repository: section 5 of the [license](LICENSE) says so, and there is no agreement to sign.
Contribute only what is yours to give; work done for an employer may need the employer's consent.

## The two editions

The code of the hosted edition alone lives in `backend/cloud/`, `frontend/src/cloud/`, `edge/` and `backend/keycloak/`; the Self-hosted edition's own lives in `backend/selfhosted-app/`, `frontend/src/selfhosted/`, `selfhosted-edge/` and `deploy/`.
Everything else is shared, and shared or Self-hosted code never depends on the hosted edition's.
The compiler, architecture tests and lint rules enforce that, and CI builds and tests the Self-hosted edition on a checkout from which `.github/scripts/without-cloud.sh` has removed the hosted edition.
A new file outside the shared directories that the Self-hosted edition needs is named in that script.
The same run works on a throwaway clone:

```sh
git clone . /tmp/axonia && bash .github/scripts/without-cloud.sh /tmp/axonia
```

## Setup

Once per clone, from the repository's root:

```sh
git config core.hooksPath .githooks
(cd frontend && pnpm install)
(cd edge && pnpm install)
(cd selfhosted-edge && pnpm install)
```

To run the app:

- The Self-hosted edition: [`deploy/dev/README.md`](deploy/dev/README.md), with PostgreSQL, a stand-in identity provider and a mail catcher.
- The hosted edition: [`backend/docs/dev/local_idp.md`](backend/docs/dev/local_idp.md) for the backend and its Keycloak, and [`frontend/docs/dev/frontend.md`](frontend/docs/dev/frontend.md) for the frontend.

## Checks

Every check is a hard gate: formatting, lint, type checks, tests with coverage thresholds and duplication checks all fail the build.
Fix the violation rather than suppress it.

### Backend quality gates

`backend/` is a Maven reactor - parent `axonia-parent`, modules `core`, `cloud` (via the file-activated `cloud` profile) and `selfhosted-app`.
`cd backend && ./mvnw verify` builds every module in the reactor and fails on any violation:

- **Eclipse JDT formatter (Revelc) + impsort** - formatting (4-space, 120-col), import ordering, no unused imports.
- **PMD (narrow) + CPD** - complexity/size rules and copy-paste detection.
- **SpotBugs + FindSecBugs** - bug patterns and security issues (effort max, threshold medium).
- **JaCoCo** - 100% line / 90% branch coverage per module (excludes `AxoniaApplication`, a few commented wiring classes named in each pom, and Lombok-generated code).

The Self-hosted edition's images, `backend/selfhosted-app/Dockerfile` (context `backend/`) and `selfhosted-edge/Dockerfile` (context the repository root), are built by CI's `selfhosted-edition / e2e` job (`.github/workflows/selfhosted-edition.yml`) on every change to a path either reads or to `deploy/`, started with `deploy/compose.yaml` and the stand-ins of `deploy/compose.test.yaml`, and driven by `frontend/e2e/stack/`; no local hook builds them, and `deploy/compose.test.yaml` names the two commands that run the same locally.

#### Formatting manually

The `net.revelc` plugin prefixes aren't on Maven's default search path, so use the
fully-qualified goals (the pre-commit hook runs these for you):

```sh
cd backend && ./mvnw net.revelc.code.formatter:formatter-maven-plugin:format net.revelc.code:impsort-maven-plugin:sort
```

### Frontend quality gates

`frontend/` enforces an anti-slop gate. `cd frontend && pnpm verify` fails on any violation:

- **Prettier (+ tailwind class sort)** - deterministic formatting and class order.
- **oxlint** - the bulk of the lint gate, type-aware via tsgolint: typescript-eslint's
  type-checked set, react, react-hooks, jsx-a11y, import, plus the complexity/max-lines caps.
- **ESLint flat config** - what oxlint has no port for: sonarjs (dataflow analysis), security,
  simple-import-sort, and the no-em-dash copy rule. Keeps the type service, which sonarjs needs.
- **jscpd** - copy-paste detection (1% threshold).
- **knip** - unused files, exports, and dependencies.
- **Vitest + React Testing Library** - 90% line / 80% branch coverage (excludes the two entries and type-only files), measured again over the shared code alone by `pnpm verify:selfhosted`.
- **Playwright** - the E2E specs of both editions (`pnpm test:e2e`), and the Self-hosted stack spec against a running `deploy/compose.test.yaml` (`pnpm exec playwright test --config playwright.stack.config.ts`).
- **TypeScript strict** - `tsc -b` as the type gate.
- **The Self-hosted edition** - `pnpm verify:selfhosted` runs the same gates over the shared and Self-hosted code (`src/` minus `src/cloud/`) and builds `dist-selfhosted/`.

Stack: Vite + React + TypeScript, pnpm, Tailwind v4 (dark-first semantic tokens), React Aria Components.

### Edge quality gates

`edge/` is the Cloudflare Worker that serves axonia.dev.
It enforces a lighter gate - `pnpm verify` fails on any violation:

- **TypeScript strict** - `tsc --noEmit` as the type gate.
- **Vitest** - unit tests.

`selfhosted-edge/` is the Self-hosted edition's edge, a Node 26 server that runs its TypeScript as written.
Its `pnpm verify` is the frontend's gate without ESLint:

- **TypeScript strict** - `tsc --noEmit`, held to the syntax Node's type stripping runs.
- **oxlint** - type-aware, with the frontend's complexity and length caps.
- **Prettier** - `prettier --check`.
- **Vitest** - unit tests and tests over real sockets, at 100% of lines, statements and functions and 90% of branches.
- **Knip** - no unused file, export or dependency.

### Self-hosted deployment gates

`deploy/helm/axonia/` is the Self-hosted edition's Helm chart.
`bash deploy/helm/check.sh` fails on any violation:

- **helm lint** - strict, over the chart and every example in `deploy/helm/examples/`.
- **kubeconform** - every example rendered and validated against Kubernetes 1.29.0 and 1.37.0, the oldest and newest the chart supports, with no unknown kind or field.
- **helm-unittest** - the chart's unit tests in `deploy/helm/axonia/tests/`.
- **configuration docs** - `bash deploy/check-configuration-docs.sh` fails when `docs/selfhosted/configuration.md` does not name a variable the backend, the edge, `deploy/compose.yaml` or the chart reads or sets.

The tools are pinned and checksummed in `deploy/helm/tools.sh`, and so is the commit of the Kubernetes schemas kubeconform validates against; both are downloaded once into `~/.cache/axonia-deploy-tools`.
CI's `selfhosted-edition / helm-install` job also installs the chart into a kind cluster with both images built from the commit: `deploy/helm/test/kind-install.sh` runs it locally, given the two images (see its header).

### Secrets

CI and the pre-push hook run gitleaks (`.github/scripts/gitleaks.sh`, configured in `.github/gitleaks.toml`) over the tree and every commit a change adds.
A test value it takes for a secret is replaced by one that does not look like one, or allowed in the one file that holds it.
A real secret that was pushed is revoked at once: removing the commit does not take it back.

## Git hooks

**pre-commit** formats staged Java (`formatter:format` and `impsort:sort`), runs `lint-staged` on staged `frontend/**` files and Prettier on staged `selfhosted-edge/**` files.
It formats and stages whole files again: after a `git add -p`, the rest of that file is staged too.

**pre-push** runs the gate of whichever part changed: `./mvnw verify`, `pnpm verify` in `frontend/`, `edge/` or `selfhosted-edge/`, and `deploy/helm/check.sh` with `deploy/check-configuration-docs.sh`.
It also runs the release scripts' tests and gitleaks over every pushed commit.

## Decisions and documents

An architectural decision is recorded as an ADR; [`docs/adr/0001-documentation-structure.md`](docs/adr/0001-documentation-structure.md) says where each kind of document goes.
A change to what the product does updates its page in `docs/product/`.

## Commit messages

[Conventional Commits](https://www.conventionalcommits.org): a type, an optional scope, and a lowercase subject that says what changes for whoever uses the software, for example `fix(frontend): the event page keeps its scroll position after a reply`.
Messages are public, so they name no customer, private person or internal system.

## Code of conduct and security

Everyone taking part follows the [Code of Conduct](CODE_OF_CONDUCT.md).
Report a vulnerability as [`SECURITY.md`](SECURITY.md) says, never in an issue or a pull request.
