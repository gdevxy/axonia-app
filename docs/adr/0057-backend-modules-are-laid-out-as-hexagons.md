# ADR-0057: Backend modules are laid out as hexagons

- **Status:** Accepted
- **Date:** 2026-10-10
- **Scope:** Repository-wide (every Spring Modulith module of `backend/`: `core`, `cloud` and `selfhosted-app`)
- **Amends:** [[docs/adr/0002-hexagonal-architecture-with-ddd.md]] (its backend half)

## Decision

**Every backend module states its hexagonal role in its package layout, and only its `api` package is reachable from another module.**
The "root package is public, `internal/` is private" layout of ADR-0002 is retired: no package is named `internal`, and no class but the application classes sits in `dev.axonia`.

### Module anatomy

```
dev.axonia.<context>/
├── package-info.java        @ApplicationModule(displayName = ...)
├── api/                     @NamedInterface("api"): the only package other modules reach
│   ├── <UseCases>.java          interfaces other modules call
│   ├── <Record>.java            records those interfaces take and return
│   ├── <Something>Event.java    events this module publishes
│   └── spi/                     interfaces this module declares and another module implements
├── domain/                  aggregates, value objects, domain services, rules
├── application/             use-case services: implement api interfaces, own transactions, map domain <-> api
│   └── port/out/                outbound ports in domain language
├── adapter/
│   ├── in/web/                  controllers, request and response DTOs, controller advice
│   ├── in/event/                listeners for other modules' events
│   ├── in/schedule/             ClusteredTask beans, @Scheduled methods
│   ├── in/<other>/              other driving adapters (security filters, the agent's MCP tools, SCIM)
│   ├── out/persistence/         @Table entities, Spring Data repositories, JDBC code, entity <-> domain mapping
│   ├── out/privacy/             this module's personal-data exporter, eraser, purger and footprint
│   ├── out/security/            the outbound ports read off the caller's token (CurrentUser, OrganizationContext)
│   └── out/<system>/            Keycloak, HTTP clients, S3, mail, implementations of another module's api.spi
└── configuration/           @Configuration, @ConfigurationProperties, wiring
```

A subpackage exists only when it holds something.
A module that no other module calls has no `api`.
`identity` keeps two extra named interfaces under its `api`, `api.pat` and `api.connection`.

The worked example is `bookmarks`.
`BookmarkService` (in `application`) depends on the port `BookmarkStore` (in `application.port.out`), which takes and returns the domain record `Bookmark`.
`JdbcBookmarkStore` (in `adapter.out.persistence`) implements the port, holds the package-private `BookmarkEntity` and `BookmarkRepository`, and does the mapping both ways.
What `bookmarks` needs from `community`, `events` and `knowledge` is a port each (`CommunityAccess`, `SessionAccess`, `ArtifactAccess`), implemented by an adapter under `adapter.out.<that module>` that calls that module's `api`.

### Outbound ports

A port is named for what the use case needs, in domain terms (`BookmarkStore`, `MembershipLedger`, `MailSender`), never after the technology.
It takes and returns domain types, or api records where the domain has no richer type, and never an entity.
`Page`, `Pageable` and `Sort` from `org.springframework.data.domain` are allowed in its signature, since paging is already the published shape of the list endpoints.
The application service owns the use case's `@Transactional`.
An adapter annotates its public reads `@Transactional(readOnly = true)` and its writes `@Transactional` (`REQUIRED`), so it joins the service's transaction when one exists and opens its own only when called outside one.

### Inbound api

Another module calls an interface in `api` named for the capability (`Communities`, `MemberDirectory`), never a concrete `@Service`.
The application service implements it.
`api` never refers to its own module's `domain`, `application`, `adapter` or `configuration`.

### Dependency rules

Spring Modulith holds the boundary between modules: another module's types are reachable only through its `api` named interface.
Inside a module, dependencies point inward:

| Package | May not depend on |
|---|---|
| `api` | its module's `domain`, `application`, `adapter`, `configuration`; outside `shared`, also `java.sql`, `javax.sql`, Spring JDBC and Spring Data other than its paging types |
| `domain` | `application`, `adapter`, `configuration`; Spring Web, Servlet, `java.sql`, `javax.sql`, Spring JDBC, Spring Data repositories, mapping, `@Id`-style annotations and `Persistable`, Spring Security |
| `application` | `adapter`, `configuration`; Spring Web, Servlet, `java.sql`, `javax.sql`, Spring JDBC, Spring Data repositories, mapping, `@Id`-style annotations and `Persistable` |
| `adapter.in` | `adapter.out`, `application.port.out` |
| `adapter.out` | `adapter.in` |
| `configuration` | no restriction inside the module |

Spring is allowed in `domain` for what eases modelling and validation (Bean Validation, a `@Component` domain service, `Assert`); infrastructure is not.
Security is allowed in `application`, because a use case reads the caller through the tenancy types and a few check authorities directly.

Where a type must sit is fixed by what it is:

- every `@Table` class, Spring Data repository and class using `JdbcClient`, `JdbcTemplate` or `NamedParameterJdbcTemplate` sits in `adapter.out` (JDBC is also allowed in `configuration`, for wiring a datasource);
- every `@Controller` and `@RestController` sits in `adapter.in`;
- every `@Configuration` and `@ConfigurationProperties` class sits in `configuration`.

The Flyway Java migrations under `db` are not a module and keep their packages.

### The `shared` module

`dev.axonia.shared` is an ordinary module, laid out the same way, whose `api` every module may depend on.
It holds what is universal and owned by no context:

- the HTTP error vocabulary (`shared.api.error`) and its `GlobalExceptionHandler`;
- scheduling: the `ClusteredTask` and `SweepHeartbeat` contracts (`shared.api.schedule`), and the Quartz registrar and job (`shared.adapter.in.schedule`);
- rate limiting (`shared.api.ratelimit`, with the Redis and in-memory stores in `shared.adapter.out.ratelimit`);
- tenancy and caller identity (`shared.api.tenancy`, `shared.api.security`), the edge's client address (`shared.api.web`), metrics, secrets, time and text utilities;
- the personal-data contracts every module implements (`shared.api.personaldata`);
- the cross-cutting infrastructure configuration of the former `config` module (security chain, persistence, Jackson, clock, telemetry, rate-limit store, scheduler).

A type used by one context's neighbours moves to that context's `api` instead (`ImageValidator` to `media.api`, `MemberTag` to `expertise.api`), unless that placement makes a cycle between modules, in which case it goes to `shared`.

The personal-data contracts (`PersonalDataExporter`, `PersonalDataFootprint`, `MemberDataEraser`, `PersonDataEraser`, `OrganizationDataPurger` and their records) are the case that rule decides.
They are `privacy`'s contracts in spirit, but `privacy` depends on `identity`, and `identity` implements them, so in `privacy.api` they would close a cycle.
In `shared.api.personaldata` every module, `privacy` and `identity` included, depends on them in the same direction it did through the root package.

### Guards

`HexagonalRules` states the rules above as ArchUnit rules, and three tests run them: `HexagonalArchitectureTest` in `core`, `CloudHexagonalArchitectureTest` in `cloud` and `SelfHostedHexagonalArchitectureTest` in `selfhosted-app`, beside each one's Modularity test.
They also fail a class anywhere in a module outside its five layer packages, a class in `dev.axonia` other than an application class, and any package named `internal`.
A driving adapter reaches the module only through `application`: a class that implements an outbound port is a driven adapter and sits in `adapter.out` (the token readers in `adapter.out.security`, for instance).
Web types in a non-`shared` `api` are not banned yet; `media.api.ImageUploads` takes a `MultipartFile`.
A violation fails the gate, and there is no allowlist.

## Context

ADR-0002 made every backend module a hexagon, and its backend half described one: a public root package holding the model and the service, and an `internal/` package hiding entities and repositories.
That layout said what was public, but not what role a class played.
A controller, a service, a listener, a scheduled job and a footprint all sat side by side in the root package, and the repository, which ADR-0002 called the outbound port, was a Spring Data interface typed on the entity, so every service that used it saw the `@Table` class and did the mapping itself.
Only review kept a domain rule from importing `JdbcClient`, or a controller from reaching a repository.

The root package `dev.axonia` had grown its own problem.
Seventy-two types sat loose in it, from the error vocabulary to the personal-data contracts, beside a `config` module that held both cross-cutting infrastructure and configuration belonging to one context.
Every module depended on both, so neither had an owner, and Spring Modulith could not tell a deliberate contract from a convenience.

Naming each role as a package lets the guard check direction mechanically instead of by review, and makes a module's public surface the one package called `api`.

## Consequences

- A module's public surface is its `api` package, and another module calls an interface there rather than a concrete service; swapping the implementation behind it does not touch the caller.
- The application layer never sees an entity, a repository or a JDBC client; a unit test of a use case stubs or fakes a port, not a repository.
- Where a class goes is decided by what it is, so two contributors place the same class in the same package, and the guard tests fail a placement that breaks a rule.
- `dev.axonia` holds only `AxoniaApplication` and `AxoniaSelfHostedApplication`, and the `config` module is gone.
- A test sits in the package of the class it tests, so a controller slice test sits in `adapter.in.web`, a persistence test in `adapter.out.persistence` and a service test in `application`.
- ADR-0002's frontend half is unaffected, and so is the rule both halves share: one feature is one bounded context, and dependencies point inward.

## Trade-offs

- **More public types inside a module.**
  A class used across two of its module's subpackages (an adapter implementing a port, a service implementing an api interface) must be `public`, where the old flat layout let most classes stay package-private.
  Spring Modulith still hides them from other modules, so the cost is visibility inside one module, not across modules; types used inside one subpackage stay package-private, entities and repositories in particular.
- **Ports and mapping cost.**
  Each aggregate gains a port, an adapter and a domain record that is often a near copy of the entity's columns, and each mapping moves from the service into the adapter.
  For a module whose use cases are mostly CRUD this is overhead accepted for uniformity, as ADR-0002 already accepted it for small contexts.
- **A deeper tree.**
  A module that was a dozen files in two packages is now spread over up to six layer packages and several adapter subpackages, which makes a small module look larger than it is.
- **`shared` can become a dumping ground.**
  It is held to what is universal and owned by no context; a type whose owner can be named goes to that owner's `api`, and only a cycle sends it to `shared`.
