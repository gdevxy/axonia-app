# ADR-0050: axonia is open core, and the Cloud edition is built on it

- **Status:** Accepted (the private repository, its export and the licence superseded by [[docs/adr/0068-axonia-is-one-public-repository-under-apache-2-0]]; amended 2026-10-05, see Amendments)
- **Date:** 2026-09-26
- **Scope:** Repository-wide (the `axonia` monorepo: `backend/`, `frontend/`, `edge/`, CI, and a new public repository)
- **Roadmap:** [[docs/roadmap/0102-a-copy-that-never-leaves-the-building]]
- **References:** [[docs/adr/0002-hexagonal-architecture-with-ddd]] · [[docs/adr/0011-organization-as-the-single-tenancy-boundary]] · [[docs/adr/0012-enterprise-organizations-are-provisioned]] · [[docs/adr/0036-the-edge-is-the-oauth-client]] · [[docs/adr/0051-the-self-hosted-edition-signs-in-against-the-companys-own-identity-provider]]

## Decision

**axonia ships as two editions built from one codebase.**

The rows "Built from" and "Licence" below, and every mention of closed code, describe the decision as it was taken; since [[docs/adr/0068-axonia-is-one-public-repository-under-apache-2-0]] both editions are public under Apache-2.0.

| | Self-hosted edition | Cloud edition |
| --- | --- | --- |
| What it is | A self-hosted distribution a company runs on its own infrastructure | The SaaS at `axonia.dev` |
| Built from | The open core only | The open core plus closed modules |
| Licence | Apache-2.0 | Proprietary |
| Organizations | Exactly one Enterprise Organization, created at boot | Many, Enterprise and Hub |
| Identity | The company's own identity provider, directly ([[docs/adr/0051-the-self-hosted-edition-signs-in-against-the-companys-own-identity-provider]]) | Keycloak as broker |
| Edge | A Node container running the shared edge module | The Cloudflare Workers |
| Releases | Versioned, published container images | Continuous deploy on push to `main` |

**The open core is licensed Apache-2.0.**
Inbound contributions are accepted under the same licence with a Developer Certificate of Origin sign-off, and no contributor licence agreement is asked for.
The name "axonia" and its logo are not licensed by Apache-2.0 and are governed by a separate trademark policy in the public repository.

**What is closed.**
Everything that exists because axonia is operated as a multi-tenant business, and nothing else:

| Area | Backend | Frontend and edge |
| --- | --- | --- |
| Community Hubs | `hub` | `features/hubs`, the discover lobby, organization switching |
| Money | `billing`, `standing` | `features/billing`, `features/standing` |
| Operating the service | `backoffice`, `support`, operator impersonation | `backoffice/`, `bo-edge/`, `features/support`, impersonation UI |
| Brokered identity | The Keycloak adapters, SSO connections, domain proofs and platform accounts, extracted from `identity` into a closed module; `backend/keycloak/` | The login methods wizard, domain claims |
| Selling | | `features/marketing`, `features/legal`, prerendering, the landing and robots rules in the Worker |

Everything else is the open core: every bounded context a community uses, tenancy with row-level security, SCIM, personal access tokens, the MCP authorization server, privacy export and erasure, and the shared edge auth module.
The open core keeps multi-tenancy intact.
The Self-hosted edition is one Enterprise Organization inside the same model, not a different data model.

**Dependencies point from closed to open, never the reverse.**
The open core declares a port wherever it needs something only the Cloud edition provides, and ships an adapter of its own that is correct for a single self-hosted Organization.
Known seams at the time of writing: `billing.ActiveCommunities` implemented in `community`, `standing.PaidCapability` read by `agent` and `recognition`, the Keycloak account deletion in `privacy.AccountErasure`, the Hub rules branching on `OrganizationKind.HUB` in `access`, `community`, `privacy`, `roundup` and `identity`, and the Organization seeding that lives in `backoffice.EnterpriseSeeder`.
Each is inverted before the split lands, and a gate fails any open-core class that names a closed package.

**The separation is physical, not a flag.**
The backend becomes a Maven reactor with an open library, a Self-hosted application and a closed Cloud application.
The frontend keeps one Vite project with two entry points, and closed slices move under `frontend/src/cloud/`, which open code may not import.
Java packages do not move, so Spring Modulith still sees the same modules across jars.
No runtime edition flag exists anywhere: the Self-hosted edition does not contain the closed code at all.

**The schema is split at a cut-over version.**
Every migration written before the split moves to a Cloud-only history location unchanged, so the production database validates exactly as before.
The Self-hosted edition starts from one generated baseline, the open-core schema as of the cut-over version.
From then on, open-core migrations live in one location both editions run, closed migrations in a Cloud-only location, and both share one version sequence.
A gate migrates both editions from empty and fails if any open-core object differs between them.

**The private monorepo stays the single source of truth, and the open core is exported from it.**
An automated one-way export, driven by Copybara, publishes an allowlist of open paths to a public repository on every push to `main`.
The public repository starts with fresh history: its first commit is a single squashed snapshot, and every later commit mirrors one private commit touching open paths.
A pull request opened on the public repository is imported into the private repository, lands on `main` there, and is closed by the export that carries it back.
Private CI builds and tests the Self-hosted edition standalone, so a change that would break the public build fails before it is exported.

## Context

The SaaS is out of reach for a company whose governance accepts no new processor for employee data outside its own infrastructure, and no feature can change that.
Self-hosting answers it.
A public licence keeps the adoption light: the company takes up a public project the way it takes up any other, with nothing to buy and nothing to sign.
A commercial self-hosted licence and a dedicated single-tenant deployment were both weighed and rejected for that reason: each brings back a contract and a vendor review.

**Why Apache-2.0 rather than AGPL or a source-available licence.**
AGPL is the usual open-core choice because it discourages a closed competing SaaS.
It was rejected on three counts.
Many corporate open source policies ban or escalate AGPL, and a company with such a policy would then reject the self-hosted edition too.
The Cloud edition links closed modules to the open core in one JVM, so every outside contribution under AGPL would need a contributor licence agreement before it could ship in the Cloud edition, and contributors often refuse those.
And the threat AGPL guards against, someone hosting axonia as a rival service, is remote for software this specialised.
The Functional Source License and the Business Source License were rejected because they are not approved open source licences, so a governance review is likely to classify them as proprietary, which is the outcome this decision exists to avoid.
Under Apache-2.0, a contribution flows into the Cloud edition with no agreement at all.
The Cloud edition's advantage was never the code: it is hosting, Hubs, billing, the multi-provider identity broker, operations and support.

**Why multi-tenancy stays in the open core.**
Removing it would fork every table, every query and every row-level security policy, and every later feature would then be written twice.
A single Organization is one row in a model that already handles many, and ADR-0011's isolation stays a defence the Self-hosted edition inherits for free.

**Why the private monorepo is the source of truth rather than the public repository.**
Upstream-first development, where the Cloud edition consumes published open-core artifacts, was the first recommendation and was rejected.
Almost every change to axonia touches open and closed code together.
Upstream-first turns each such change into a release of the open core, a version bump and a second change in the Cloud repository, and that tax lands on one maintainer shipping several features a week.
The export model keeps one atomic commit, one review and one set of gates, and still produces a public history in which every commit is real.
Its costs are named under Trade-offs.

**Why fresh history.**
The existing history and `docs/` hold material that was not written to be published, such as the runbooks of the live service.
Filtering that history file by file is error-prone, and one missed commit cannot be unpublished.

**Why the split is physical.**
A runtime or build flag leaves the closed code in the artifact, so the Self-hosted edition would ship code it is not licensed to ship, and nothing would stop open code from calling it.
Separate build units make the boundary something the compiler enforces rather than a convention.

## Consequences

- Every closed module that open code used to reach is reached through a port the open core declares, with a Self-hosted adapter behind it.
  The open core becomes a stricter hexagon than the monolith was, which ADR-0002 asked for all along.
- The backend gates run per build unit.
  JaCoCo's 100% line coverage applies to the open library on the open library's own tests, so a class covered only by a Cloud-side integration test fails the open build.
- Registration points that list tables, such as the personal data footprint, the purgers and the RLS isolation tests, become edition-aware: each build unit lists only the tables it owns.
- Organization seeding moves into the open core.
  The back office's provisioning and the Self-hosted edition's boot-time creation call the same seeding, so an Organization is born complete in both editions, as ADR-0012 requires.
- The shared edge module (`edge/src/auth.ts`) resolves endpoints through OIDC discovery instead of Keycloak's URL layout, because it now signs people in against identity providers other than Keycloak.
  It is compiled by one more target, the Self-hosted edition's Node edge.
- Private CI gains a Self-hosted-edition job: the open backend alone, the open frontend entry alone, the Node edge, the schema parity gate, and an end-to-end sign-in against a stand-in identity provider.
- Migrations become a public contract for the Self-hosted edition.
  An open-core migration, once released, is never edited, squashed or repaired, because databases the maintainer cannot see depend on its checksum.
- Security fixes to the open core become public when exported.
  The export can be paused for a coordinated disclosure, and the public repository publishes a security policy with a private reporting channel.
- `docs/` stays private.
  Operator documentation for the Self-hosted edition lives in a separate exported folder, `docs/selfhosted/`, and this ADR amends ADR-0001's layout by that one folder.

## Trade-offs

- **Nothing stops a rival from hosting the Self-hosted edition.**
  Accepted deliberately.
  The licence that would stop it would also stop the adoption this exists for.
- **The public repository is a mirror, not the workshop.**
  Commits arrive already reviewed, and an outside contributor's pull request is merged by import rather than by the merge button.
  This is a real cost to how open the project feels, and the usual price of open core maintained by a small team.
- **Commit messages become public.**
  A message that describes an open-path change is exported as written, so messages must be written on the assumption that anyone can read them.
  The export tooling can rewrite a message, but nothing can detect a sensitive one automatically.
- **Two release rhythms.**
  The Cloud edition deploys continuously while the Self-hosted edition is released in versions that run for months in places the maintainer cannot observe.
  Upgrade paths, release notes and backward-compatible migrations are new, permanent work.
- **The schema split leaves the Cloud edition with a long history and the Self-hosted edition with a baseline.**
  The two converge only through the parity gate, and a failure there is the first sign that an open-core migration assumed a closed object.
- **Hub rules leave the open core.**
  Today several open modules branch on `OrganizationKind.HUB` inline.
  Moving each rule behind a port the hub module implements is more code than leaving the branches in place, and is chosen because dead Hub branches in public code would be behaviour nobody can test in the edition that ships them.

## Amendments

- **Amended 2026-10-05, as the export was built.**
  The decision is unchanged; three of its sentences describe mechanics that were built differently.
  The export publishes on every push to `main` that passes CI, not on every push: `.github/workflows/export.yml` runs once CI has passed, and only while `EXPORT_PAUSED` is exactly `false`.
  A public pull request is shown as merged by the export that carries it back, not closed: the export makes the head the import checked a parent of the public commit.
  The export tooling can rewrite a message, refuses one naming a hard word of its private word list and warns on a listed soft one, but nothing can detect every sensitive one automatically.
