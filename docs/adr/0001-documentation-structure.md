# ADR-0001: Documentation structure

- **Status:** Accepted
- **Date:** 2026-05-31
- **Scope:** Repository-wide (the `axonia` monorepo)

## Decision

We adopt a three-tier documentation layout keyed on **scope** (repo-wide vs.
per-application) and **purpose** (decisions, operations, product).

### Repository root — `docs/`

Holds documentation that is **repo-wide** or **product-level**, i.e. not specific
to one application.

```
docs/
├── adr/        Architecture Decision Records that affect the repository as a
│               whole or cross both applications (this document lives here).
├── roadmap/    Forward-looking: features and work still to come.
└── product/    A living representation of every bounded context (feature) at its
                CURRENT status — the present state of the product, not historical
                or point-in-time snapshots.
```

Key distinction at this tier: **`roadmap/` looks forward** (what is coming),
while **`product/` describes the present** (what each bounded context is today).
`product/` is intentionally a *current-state* view — it is kept in sync with
reality and is not an append-only log of past states.

### Per-application — `backend/docs/` and `frontend/docs/`

Each application owns documentation scoped to itself, with an identical layout on
both sides:

```
<app>/docs/
├── adr/   Architecture Decision Records local to that application (decisions
│          that only affect the backend, or only the frontend).
└── dev/   Anything useful for working on the application: how to run it, build
           and tooling notes, code guidelines, conventions, and contributor docs.
```

### Where a given document belongs

| Document is about…                                   | Goes in                |
| ---------------------------------------------------- | ---------------------- |
| A decision affecting the whole repo / both apps      | `docs/adr/`            |
| A decision affecting only the backend                | `backend/docs/adr/`    |
| A decision affecting only the frontend               | `frontend/docs/adr/`   |
| Features still to come                               | `docs/roadmap/`        |
| Current status of a bounded context / feature        | `docs/product/`        |
| How to run / build / contribute to the backend       | `backend/docs/dev/`    |
| How to run / build / contribute to the frontend      | `frontend/docs/dev/`   |

### ADR conventions

- Files are named `NNNN-kebab-case-title.md` with a zero-padded, monotonically
  increasing number (this is `0001`). Numbering is **independent per `adr/`
  folder** — root, backend, and frontend each have their own sequence.
- Each ADR opens with a status (`Proposed` / `Accepted` / `Superseded`) and a
  date, then sections in this order: **Decision** first (lead with the answer),
  **Context** (the *why*), **Consequences**, and an optional **Trade-offs**
  section for costs and judgement calls.
- ADRs are immutable once `Accepted`. To change a decision, add a new ADR that
  supersedes the old one and update the old one's status to `Superseded by
  ADR-NNNN`.

## Context

`axonia` is a monorepo containing two deployable applications — `backend/`
(Java / Spring Boot / Maven) and `frontend/` (Vite + React + TypeScript) — built
around Domain-Driven Design, where each feature maps to a bounded context.

Documentation in such a repo serves several distinct audiences and lifecycles:

- **Architectural reasoning** that must outlive any single contributor and
  explain *why* a choice was made — and whether it was repo-wide or local to one
  application.
- **Operational and contributor knowledge** — how to run, build, and contribute
  to a given application — which is naturally tied to that application.
- **Product intent** — what is being built and what already exists — which spans
  both applications and is owned at the repository level.

Without an explicit convention, these concerns tend to pile into a single
`README` or an undifferentiated `docs/` folder, where forward-looking plans, the
current state of the product, decision history, and run instructions blur
together and rot. We want a structure where the *location* of a document signals
its *scope* and *purpose*.

## Consequences

- Location encodes scope and intent: where a doc lives tells you who owns it and
  how long it should live.
- Decision history is separated from operational docs and from product state, so
  none of them rots into the others.
- Per-application `adr/` and `dev/` folders keep app-specific concerns close to
  the code they describe and out of the root.
- The forward-looking `roadmap/` and current-state `product/` split gives a clear
  answer to both "what's next?" and "what exists today?".

## Trade-offs

- Contributors must learn the convention and consciously place docs correctly;
  the routing table above mitigates this.
- A decision occasionally has both repo-wide and app-local facets, requiring a
  judgement call on placement (default: put it where its primary impact lands,
  cross-reference from the other).
- Keeping `product/` as a faithful current-state view requires discipline — it
  must be updated as bounded contexts evolve rather than left to drift.
