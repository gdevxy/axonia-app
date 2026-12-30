# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

`axonia` is a SaaS for Software Engineering Communities of Practice (CoPs). It's a
monorepo of two deployable apps that share one architectural rule: **Domain-Driven Design
with Hexagonal (Ports & Adapters) architecture — one feature = one bounded context.**

## Repository structure

```
axonia/
├── CLAUDE.md            ← you are here: router to the scoped docs below
├── README.md            for a visitor: what axonia is, install, build, licence
├── CONTRIBUTING.md      quality-gate reference for every part, setup, hooks
├── .githooks/           pre-commit (auto-format) + pre-push (gate of the changed app)
├── docs/                repo-wide & product docs: placement in ADR-0001 + ADR-0019
│   ├── adr/             repo-wide / cross-app architecture decisions
│   ├── selfhosted/      the Self-hosted edition's operator guide
│   ├── dev/             repo-wide operations a contributor needs
│   ├── roadmap/         forward-looking: features still to come
│   └── product/         current state of every bounded context
├── backend/             deployable app - Java 26 / Spring Boot / Maven (pkg dev.axonia)
│   ├── docs/{dev,adr}/  backend.md + conventions; backend-local decisions
│   ├── core/src/        shared modules, one Spring Modulith module per bounded context
│   ├── cloud/src/       AxoniaApplication + the Cloud's own modules
│   └── selfhosted-app/  the self-hosted edition's own launcher module
├── frontend/            deployable app - Vite + React 19 + TypeScript (pnpm)
│   ├── docs/{dev,adr}/  frontend.md; frontend-local decisions
│   └── src/             one feature slice per bounded context; cloud/ and selfhosted/ per edition
├── edge/                axonia.dev's Cloudflare Worker
├── selfhosted-edge/     the Self-hosted edition's Node edge
└── deploy/              its compose file and Helm chart
```

## Architecture: DDD + Hexagonal

Both apps share the same shape, recorded as a binding decision in
[[docs/adr/0002-hexagonal-architecture-with-ddd.md]]. The **domain core is pure and
framework-free**: it owns the model and business rules and declares **ports** (interfaces) for
everything it needs. Concrete **adapters** at the edges — HTTP controllers/UI, persistence,
external clients — implement or drive those ports. Dependencies always point **inward**, toward
the domain. Each bounded context is self-contained and integrates with others only through
explicit boundaries.

How this maps to each stack — module/folder layout, where ports vs. adapters live, and concrete
examples — is delegated:

- Backend (a Maven reactor of Spring Modulith modules, JDBC, Testcontainers) →
  [[backend/docs/dev/backend.md]] and its convention docs before writing implementation or tests.
- Frontend (feature slices, React Aria, TanStack Query, Zod) → [[frontend/docs/dev/frontend.md]].

## Where to put docs

A document's location encodes its **scope** (repo-wide vs. per-app) and **purpose** (decision /
roadmap / product / dev). Before placing or expecting any doc, read
[[docs/adr/0001-documentation-structure.md]] and its amendment
[[docs/adr/0019-repo-wide-operational-docs-live-in-docs-dev.md]].

## This repository is public

Both editions live here under Apache-2.0 ([[docs/adr/0068-axonia-is-one-public-repository-under-apache-2-0.md]]).
A push to `main` deploys axonia.dev.
Never commit a secret, personal data, a customer's or another company's name, or a private path; the same holds for commit messages.
Work plans and specs (`docs/superpowers/`, `.superpowers/`) stay local and are gitignored.

## Quality gates are hard gates

Each app fails its build on any violation, and the pre-push hook runs the gate of whichever app
changed. Don't try to merge around them - fix the violation. Gate contents → [[CONTRIBUTING.md]].
One-time per clone: `git config core.hooksPath .githooks` (enables auto-format pre-commit).
