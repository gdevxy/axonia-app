# ADR-0002: Hexagonal architecture alongside DDD

- **Status:** Accepted (backend layout amended by ADR-0057, see Amendments)
- **Date:** 2026-05-31
- **Scope:** Repository-wide (the `axonia` monorepo)
- **Amended by:** [[docs/adr/0057-backend-modules-are-laid-out-as-hexagons.md]]

## Decision

Both applications follow **Domain-Driven Design with Hexagonal (Ports &
Adapters) architecture**, under one slicing rule: **one feature = one bounded
context**. The domain core owns the model and business rules and is kept
framework-light; it reaches the outside world only through **ports** (interfaces
it owns), and **adapters** at the edges implement or drive those ports.
Dependencies always point **inward**, toward the domain.

### Backend — one Spring Modulith module per context

> The package layout below is amended by [[docs/adr/0057-backend-modules-are-laid-out-as-hexagons.md]]: no module has an `internal/` package any more, and only a module's `api` package is reachable from another module.

A bounded context is one package under `dev.axonia.{context}`. The module's
public API is the framework-light core (record DTOs named by domain concept, and
the service holding the use cases). Persistence detail is hidden in `internal/`.

```
src/main/java/dev/axonia/community/
├── package-info.java          @ApplicationModule — declares the bounded context boundary
├── Community.java             domain model — record DTO, part of the module API
├── CommunityService.java      application core — use cases; maps Entity ↔ Community
├── CommunityController.java   inbound (driving) adapter — REST, drives the core via the service
└── internal/                  hidden from other modules
    ├── CommunityEntity.java        persistence model (@Table)
    └── CommunityRepository.java    outbound (driven) PORT — Spring Data JDBC supplies the adapter
```

Dependency direction: `Controller → Service → Repository (port) ← Spring Data
adapter`. The service is the only thing that touches the repository port and is
responsible for mapping the persistence entity to the API model. Cross-module
integration goes through another module's public API (or Spring Modulith
events), never its `internal/` package — the Modulith verification test enforces
this.

### Frontend — one feature slice per context, with a shared UI layer

A bounded context is one feature slice under `src/features/{context}/`. The
`domain/` layer is framework-free (model, Zod schema, pure logic) and declares a
gateway port; adapters plug in at the edges.

```
src/features/community/
├── domain/
│   ├── community.ts             model + Zod schema — the contract (no React, no fetch)
│   └── community-gateway.ts     outbound PORT — interface the feature needs
├── adapters/
│   └── http-community-gateway.ts  driven adapter — implements the port via @/lib/api-client
├── api/
│   └── use-communities.ts       TanStack Query hooks wiring the gateway into React
└── ui/
    └── CommunityList.tsx        inbound (driving) adapter — domain-aware components
```

Dependency direction: `ui → api (hooks) → gateway (port) ← http adapter`.

Hexagonal slices the *domain*, not the *presentation*. Composable UI components
are domain-agnostic, so they live in a shared layer *beneath* every feature's
inbound adapter, organised in three tiers:

| Tier | Location                    | Role                                                              |
| ---- | --------------------------- | ----------------------------------------------------------------- |
| 1    | `src/components/ui/`        | Primitives — thin styled wrappers over React Aria. Zero domain.   |
| 2    | `src/components/patterns/`  | Composites built from primitives. Domain-agnostic, props-driven.  |
| 3    | `src/features/{ctx}/ui/`    | Domain-aware — composes tiers 1–2 and binds to the feature's hooks. |

Tiers 1–2 never import from `features/` and never call a gateway or query hook;
data and callbacks arrive via props. A component is born in a feature's `ui/`;
when a second feature needs it, it is promoted to `components/patterns/` if
domain-agnostic, or shared through the owning feature's public API if
domain-aware — never via feature→feature imports.

## Context

`axonia` is a DDD monorepo of two deployable applications built around bounded
contexts (see ADR-0001 for the documentation structure that mirrors this split).
DDD tells us *how to carve the problem* — into bounded contexts — but not *how to
structure the code inside one* so that business rules don't fuse to a web
framework, an ORM, or `fetch`.

Without an explicit boundary discipline, the usual decay sets in: controllers
grow business logic, entities leak across module lines, React components fetch
and validate inline, and "shared" UI quietly couples to one feature's domain.
Each of these makes a bounded context hard to test in isolation and hard to
change without ripple effects — the exact properties DDD is meant to protect.

Hexagonal architecture supplies the missing intra-context rule: keep a pure
domain core, define ports for what it needs, and push every framework concern to
adapters that depend inward. Applying the *same* shape on both sides of the
monorepo means a contributor who understands one application can navigate the
other, and the "one feature = one bounded context" rule reads identically in
Java packages and in frontend folders. The frontend's heavy need for reusable UI
forced one extra clarification — that presentation is orthogonal to the hexagon
and belongs in a shared layer — which the three-tier scheme records.

## Consequences

- Business rules are testable in isolation: the backend service and the frontend
  `domain/` layer have no framework or IO imports, so unit tests need no
  Spring context, no DOM, and no network.
- Boundaries are explicit and enforced: backend `internal/` packages plus the
  Spring Modulith verification test prevent cross-context reach-through; the
  frontend's no-feature→feature-import rule does the same by convention.
- The two applications share one mental model, so the documentation split in
  ADR-0001 and the code structure reinforce each other.
- Swapping an adapter (a different persistence mechanism, a different HTTP
  client) is a localised change that the domain core does not see.
- Reusable UI scales independently of features: domain-agnostic components
  accumulate in tiers 1–2 and are composed by many features without coupling.

## Trade-offs

- More indirection up front: a context that could be a single class or component
  is now a small set of files (model, port, adapter, core). For genuinely
  trivial features this is overhead we accept for uniformity.
- Mapping cost: the backend maps persistence entities to API models, and the
  frontend validates at the adapter boundary with Zod — duplication that buys
  decoupling.
- The conventions are descriptive until the first real feature lands; the first
  context built in each application establishes the canonical layout and must be
  reviewed with extra care so later features have a faithful template to copy.
- The promotion path for shared UI requires judgement (is this component
  domain-agnostic enough to live in `patterns/`?); getting it wrong risks either
  premature abstraction or feature coupling, so promotion is a deliberate,
  reviewed step rather than a default.

## Amendments

- **Amended 2026-10-10, by ADR-0057.**
  The backend layout above, a public root package with entities and repositories hidden in `internal/`, is retired.
  Every module is now laid out as `api`, `domain`, `application` (with `port/out`), `adapter/in`, `adapter/out` and `configuration`, only `api` is reachable from another module, and the repository is no longer the port: the application layer depends on a port in domain terms, which a persistence adapter implements.
  The frontend half and the rule both halves share are unchanged.
