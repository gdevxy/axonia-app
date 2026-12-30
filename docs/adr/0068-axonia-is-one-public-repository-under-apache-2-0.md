# ADR-0068: axonia is one public repository, under Apache-2.0

- **Status:** Accepted
- **Date:** 2026-12-30
- **Scope:** Repository-wide (the `axonia` monorepo)
- **Supersedes:** [[docs/adr/0052-the-open-core-is-licensed-fsl-not-apache]], and in [[docs/adr/0050-axonia-is-open-core-and-the-cloud-edition-is-built-on-it]] the private repository, the export and what stays closed
- **References:** [[docs/adr/0001-documentation-structure]] · [[docs/adr/0065-a-self-hosted-installation-asks-github-for-its-newer-releases]]

## Decision

**All of axonia, both editions, lives in one public repository, `gdevxy/axonia-app`, under the Apache License, Version 2.0.**

- **One repository.** The code of the hosted Cloud edition is public like the rest. There is no private source, no export and no import: a pull request is reviewed and merged where it is opened.
- **A clean start.** The repository begins with one commit holding the code as of the move. The earlier history stays in a private archive.
- **One licence.** `LICENSE` is the Apache License, Version 2.0, for everything axonia wrote. The few third-party works kept in the repository, two fonts and a list of emoji names, keep their own licences, which `NOTICE` names and `licenses/` holds. Section 5 of the Apache License covers contributions, so no contributor licence agreement is signed.
- **The name is kept.** "axonia" and its logo are trademarks that the licence does not grant, as `TRADEMARKS.md` says.
- **The editions stay apart.** Shared and Self-hosted code never depends on the Cloud's, a Self-hosted bundle or image holds none of it, and the Self-hosted edition builds and passes its tests without it.
- **Documents are public by purpose.** Product, decision, roadmap, setup and operator documents are in the repository. Work plans and the operation of the live service are not.
- **Releases move.** The Self-hosted edition is released from `gdevxy/axonia-app` from 0.9.0 on: `ghcr.io/gdevxy/axonia-backend`, `ghcr.io/gdevxy/axonia-edge`, `oci://ghcr.io/gdevxy/charts/axonia`, and the releases the update check of ADR-0065 reads. `axonia-dev/axonia` is archived and never deleted, so what it published stays available.

## Context

ADR-0050 kept the Cloud's code closed because it was what axonia would sell, and ADR-0052 chose a licence that forbids a competing service for the same reason.
axonia online is no longer sold: payments and the back office are gone ([[docs/adr/0066-axonia-online-is-free-and-collects-nothing]], [[docs/adr/0067-axonia-online-has-no-back-office]]), and both editions are free.
Nothing is left for the closed part or for the licence to protect.

What remained was the cost.
Every change crossed an export that had to be guarded: a list of open paths, a vocabulary of refused words, a history check, an import for outside pull requests and a licence agreement in front of them.
A contributor saw a mirror rather than the place where the work happens, and "source-available" had to be explained to every reader and every company's licence review.

Apache-2.0 is chosen over MIT for its explicit patent grant and its contribution clause, and over the AGPL because companies that would install axonia often refuse the AGPL by policy.

The boundary between the editions is kept although nothing is secret any more.
It is what keeps an installation small, free of Keycloak administration and of code it would never run, and it is what the compiler already enforces.

## Consequences

- The Self-hosted edition's CI gates run on a checkout from which `.github/scripts/without-cloud.sh` has deleted the Cloud's files. Its images are built from the whole repository, as a release builds them, and CI searches them for Cloud code.
- Copybara, its list, the refused vocabulary, the export and import workflows and the licence agreements are gone. Secret scanning stays, over the tree and every new commit.
- CI runs on pull requests from forks with a read-only token and no secret. Only a push to `main` of this repository deploys, after CI has passed on it; a release tag deploys nothing.
- Installations of 0.8 and earlier change the address of their images and chart once, as `docs/selfhosted/upgrading.md` describes. Their update check still asks the old address, which therefore gets one last notice.
- Releases before 0.9.0 keep the licence they were published under.
- Every commit is public when pushed, so a security fix is prepared in a private advisory and merged when it can be released.
- ADR-0001's layout has a public reader. A document that belongs to the running of the live service has no place in it.

## Trade-offs

- **Anyone may run a competing service, the Cloud edition included.** Accepted: the name is protected, and nothing is sold that such a service would take.
- **An attacker can read the hosted edition's code.** Its safety has to rest on its checks and its secrets, never on being unread.
- **The history is lost to the public.** `git blame` begins at the move, and the reasons are in the ADRs instead.
- **The choice cannot be undone for what is published.** A later version could carry another licence, a published one keeps this one.
