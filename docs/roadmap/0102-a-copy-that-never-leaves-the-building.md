# Roadmap: A copy that never leaves the building

- **Status:** Shipped
- **Stakeholders:** Leadership / Sponsor, and the governance and security reviewers acting for them (primary) · the CoP Leader who wants axonia at a company that refuses the SaaS (secondary) · the axonia maintainer, who must keep one product evolving as two editions (secondary)
- **Theme:** Enterprise / platform, distribution
- **Date:** 2026-09-26
- **Decisions:** [[docs/adr/0050-axonia-is-open-core-and-the-cloud-edition-is-built-on-it]] · [[docs/adr/0051-the-self-hosted-edition-signs-in-against-the-companys-own-identity-provider]] · [[docs/adr/0068-axonia-is-one-public-repository-under-apache-2-0]]
- **Related:** [[docs/roadmap/0006-enterprise-foundation]]

## Problem / Opportunity

A company that wants axonia can still be unable to use it, because its governance accepts no new processor for employee data outside its own infrastructure.
No feature of the SaaS answers that.
Before the Self-hosted edition, the only way to use axonia was `axonia.dev`, so every company with that policy, a common one in regulated or large organisations, was out of reach.

## Why it matters

A company that keeps its data at home can run axonia itself, for free, with no contract to sign.
That also brings in communities the Cloud edition cannot reach, and their feedback with them.
The Cloud edition stays the easy path for everyone else.

## Where it stands

The Self-hosted edition is released: container images, a Compose file, a Helm chart and an operator's guide in `docs/selfhosted/`.
It is one Enterprise Organization that a company hosts itself and signs into with its own identity provider, with no Hubs, Keycloak or Cloudflare.
The Cloud edition is the same shared code plus the modules only a hosted, multi-tenant service needs.
Both live in one public repository under the Apache License, Version 2.0, and CI builds and tests the Self-hosted edition from a checkout without the Cloud's files.
Releases before 0.9.0 were published from a separate repository under FSL-1.1-ALv2 and keep that licence.

## Open questions

- **How much of the in-product documentation and copy assumes the hosted service?** "Get help", privacy notices and legal pages are the operator's in the Self-hosted edition, and the company has its own.
- **What upgrade promise is honest?** For example, every release upgrades from the previous minor, with migrations forward-only.
- **Does anyone care?** The public repository is an experiment in that too, and its stars and issues are the only signal.

## Success signal

A company's governance review approves the Self-hosted edition, a first community there holds a real session on it, and an upgrade from one release to the next goes through with no help from the maintainer.
