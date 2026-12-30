# Backend Guide

This file provides guidance for working with the Spring Boot backend in this repository.

## Stack

Java 26 / Spring Boot / Maven. Architecture is DDD with Spring Modulith - **one feature =
one bounded context**, one module. Package root `dev.axonia`. Persistence is Spring Data JDBC
on PostgreSQL with Flyway migrations; tests run against Testcontainers. Auth via Spring Security.

## Architecture: DDD + Hexagonal (Ports & Adapters)

Each bounded context is one Spring Modulith module, one package under `dev.axonia.{context}`, laid out as a hexagon.
The decision and its reasons are [[docs/adr/0057-backend-modules-are-laid-out-as-hexagons.md]], which amends the backend half of [[docs/adr/0002-hexagonal-architecture-with-ddd.md]].

| Package | Holds |
|---|---|
| `api` | the only package another module reaches (`@NamedInterface("api")`): use-case interfaces other modules call, the records they take and return, events this module publishes; `api.spi` holds interfaces this module declares and another module implements |
| `domain` | aggregates, value objects, domain records and enums, rules and policies |
| `application` | `@Service` use cases: implement the `api` interfaces, own `@Transactional`, map domain to api records |
| `application.port.out` | outbound ports, named in domain terms (`BookmarkStore`), taking and returning domain types |
| `adapter.in.web` | `@RestController`, request and response DTOs, `@ControllerAdvice` |
| `adapter.in.event` | listeners for other modules' events |
| `adapter.in.schedule` | `ClusteredTask` beans and `@Scheduled` methods |
| `adapter.in.<other>` | other driving adapters: `security` filters, `mcp`, `scim` |
| `adapter.out.persistence` | `@Table` entities, Spring Data repositories, `JdbcClient` code, and the `Jdbc<Port>` classes implementing the ports |
| `adapter.out.privacy` | the module's personal-data exporter, eraser, purger and footprint |
| `adapter.out.security` | the outbound ports read off the caller's token: `Jwt<Port>` classes implementing `CurrentUser`, `OrganizationContext` |
| `adapter.out.<system>` | Keycloak, HTTP clients, storage, mail, and implementations of another module's `api.spi`, named for that system or module |
| `configuration` | `@Configuration`, `@ConfigurationProperties`, bean wiring |

A subpackage exists only when it holds something.
No package is named `internal`, and no class but `AxoniaApplication` and `AxoniaSelfHostedApplication` sits in `dev.axonia`.
`bookmarks` is the worked example; no other module calls it, so it has no `api`:

```
core/src/main/java/dev/axonia/bookmarks/
├── package-info.java                @ApplicationModule - declares the bounded context boundary
├── domain/                          Bookmark, SaveableRef, SaveableType, SaveState, ...
├── application/
│   ├── BookmarkService.java         use cases; the use case's @Transactional lives here
│   ├── SavedItemView.java, ...      what the use cases return
│   └── port/out/
│       ├── BookmarkStore.java       outbound PORT, in domain terms: takes and returns Bookmark
│       └── ArtifactAccess.java, CommunityAccess.java, SessionAccess.java, CurrentUser.java, ...
└── adapter/
    ├── in/web/                      BookmarkController, HelpfulRequest - drives BookmarkService
    ├── out/persistence/
    │   ├── JdbcBookmarkStore.java   implements BookmarkStore; maps Bookmark <-> BookmarkEntity
    │   ├── BookmarkEntity.java      @Table, package-private
    │   └── BookmarkRepository.java  Spring Data JDBC, package-private
    ├── out/community/               CommunityAccessAdapter - implements CommunityAccess over community.api
    ├── out/events/                  SessionAccessAdapter
    ├── out/knowledge/               ArtifactAccessAdapter
    ├── out/health/                  ReuseSignalsAdapter - implements health.api.spi
    ├── out/security/                JwtCurrentUser, JwtOrganizationContext - implement CurrentUser, OrganizationContext
    └── out/privacy/                 BookmarksPersonalDataExporter, ...Footprint, ...MemberDataEraser, ...DataPurger
```

Dependency direction: `adapter.in -> application -> port.out <- adapter.out`, and everything may depend on `domain`.
`BookmarkController` calls `BookmarkService`; the service knows only `BookmarkStore`; `JdbcBookmarkStore` is the only class that sees `BookmarkEntity` and `BookmarkRepository`.
Inside a module:

- every class sits in one of the five layer packages, never directly in the module or in another subpackage of it;
- `api` depends on nothing else in its module, and outside `shared` publishes no persistence type (`java.sql`, `javax.sql`, Spring JDBC, Spring Data other than `Page`, `Pageable` and `Sort`);
- `domain` depends on no other layer and on no infrastructure: no Spring Web, Servlet, `java.sql`, JDBC, Spring Data repository, mapping, `@Id`-style annotation or `Persistable`, or Spring Security (Bean Validation, `@Component` and `Assert` are fine);
- `application` depends on no adapter and no configuration, and on no web or persistence API, `java.sql` and Spring Data's mapping annotations included (`Page`, `Pageable` and `Sort` are fine in a port);
- a driving adapter (`adapter.in`) never reaches a driven one (`adapter.out`), nor the reverse, and never calls an outbound port: it goes through an `application` service;
- entities, repositories and JDBC sit in `adapter.out`, controllers in `adapter.in`, `@Configuration` and `@ConfigurationProperties` in `configuration`.

The application service owns the use case's `@Transactional`.
An adapter annotates its public reads `@Transactional(readOnly = true)` and its writes `@Transactional` (`REQUIRED`), so it joins the service's transaction when one exists and opens its own only when called outside one.

Across modules, a module reaches another only through that module's `api` (or through Spring Modulith events published there), and calls an interface such as `Communities`, never a concrete `@Service`.
Universal contracts that no context owns live in the `shared` module: the error exceptions (`shared.api.error`), tenancy (`shared.api.tenancy`), scheduling (`shared.api.schedule`), rate limiting, and the personal-data contracts every module implements (`shared.api.personaldata`).
Make public only what crosses a subpackage; Spring Modulith still hides it from other modules.

The Modularity tests (`CoreModularityTests`, `ModularityTests`, `SelfHostedModularityTests`) hold the boundary between modules, and the hexagonal tests (`HexagonalArchitectureTest`, `CloudHexagonalArchitectureTest`, `SelfHostedHexagonalArchitectureTest`, all running `HexagonalRules` from `core`'s test-jar) hold the direction inside each one.
Concrete entity, repository, service, controller, and DTO conventions live in the docs below.

## Which module

`backend/` is a Maven reactor: parent `axonia-parent`, and three modules.

- **`core`** (artifactId `axonia-core`) holds every open bounded context.
  A class goes here unless it belongs to one of the six closed modules below.
  Shared test support (base test classes, Mothers for open modules, assertion helpers) lives in `core`'s own tests and ships to `cloud` as `core`'s test-jar.
- **`cloud`** (artifactId `axonia-cloud`) holds `AxoniaApplication` and the six closed modules: hub, ring, retired, support, broker, departure.
  It is pulled into the reactor through the `cloud` profile, which is file-activated (`cloud/pom.xml` existing is the trigger) rather than named on the command line.
- **`selfhosted-app`** (artifactId `axonia-selfhosted`) holds `AxoniaSelfHostedApplication` and the `selfhosted` module: the installation's settings (`SelfHostedProperties`), its adapters for the open ports, and its tests, which start the application on their own Postgres and a real OIDC issuer (`@SelfHostedSpringBootTest`).
  It runs locally beside the Cloud's DEV run, on ports of its own, as "Running the Self-hosted edition" below describes.

A SpotBugs exclusion for an open class goes in `config/spotbugs-exclude-core.xml`, and one for a closed class in `config/spotbugs-exclude-cloud.xml`.

## Scheduled work

Ask one question of a new job: would two instances doing it at the same time be wrong, or wasteful?
If yes, the module contributes a `dev.axonia.shared.api.schedule.ClusteredTask` bean from its `adapter.in.schedule` package, and clustered Quartz runs it on one instance per slot.
Its name is the job's `SweepHeartbeat` tag and its identity in the scheduler's tables, so it is never renamed once deployed: a renamed task is a deleted job plus a new one whose timer starts over.
Its schedule is `ClusteredTask.Cron` with a Quartz cron expression evaluated in UTC, which needs `?` in the day-of-month or day-of-week field (`0 20 3 * * ?`), or `ClusteredTask.Every` with an interval and an initial delay.
If no, because each instance does the work for itself (the outbox drain, a refresh of the instance's own settings), it stays a plain `@Scheduled` method.
Domain code never imports Quartz.
Tests never start the scheduler (`spring.quartz.auto-startup=false`); they call the job's method directly.
The split and its reasons are in [[backend/docs/adr/0009-cluster-wide-scheduled-work-runs-on-clustered-quartz.md]].

## Database credentials (Flyway vs app role)

The app connects as the least-privilege role `axonia_app` (subject to Row-Level Security),
while Flyway runs migrations as the schema owner (bypassing RLS by ownership). Boot builds a
dedicated Flyway datasource automatically when `spring.flyway.url` is set - no custom bean
needed.

### Production env vars (must be set in the deployment environment)

| Variable | Purpose |
|---|---|
| `DATABASE_URL` | JDBC URL for the Postgres database |
| `DATABASE_PASSWORD` | Password for `axonia_app`, the role the application connects as (its name is fixed). Two consumers: the runtime datasource, **and** the `app-password` Flyway placeholder that `V1__baseline.sql` substitutes into `CREATE ROLE`. They must be the same value. |
| `DATABASE_COMMUNICATION_READ_PASSWORD` | Password for `axonia_communication_read`, the tenant discovery pool's role. Also the `communication-read-password` Flyway placeholder that creates it. |
| `DATABASE_OWNER_USERNAME` | Schema owner role (the one that owns all tables) |
| `DATABASE_OWNER_PASSWORD` | Password for the owner role |

#### First production deploy

`V1__baseline.sql` creates the `axonia_app` role itself, guarded by `IF NOT EXISTS`. Creating a
role needs `CREATEROLE` - **not** superuser. Verified against a non-superuser owner: without
`CREATEROLE` the migration aborts with `ERROR: permission denied to create role` (SQLSTATE 42501)
and rolls back to an empty database. Loud, and safe to retry, but a failed deploy.

So the first deploy needs exactly one of:

- **`CREATEROLE` on `DATABASE_OWNER_USERNAME`**, with `DATABASE_PASSWORD` set. Flyway creates
  the role with that password. Preferred.
- **`axonia_app` pre-created by a DBA**, with a password *equal to* `DATABASE_PASSWORD`. The
  `IF NOT EXISTS` guard then skips `CREATE ROLE` and the placeholder is never used. If the two
  passwords differ, the migration succeeds and the application then cannot authenticate.

Do **not** run `ALTER ROLE axonia_app PASSWORD ...` before the first migration: the role does not
exist yet. The `DO` block is create-only and never reconciles an existing role's password.

Pre-flight, against the target database:

```sql
SELECT rolcreaterole FROM pg_roles WHERE rolname = current_user;   -- expect t
SELECT count(*) FROM pg_tables WHERE schemaname = 'public';        -- expect 0
```

The second check matters because `spring.flyway.baseline-on-migrate` is deliberately unset: a
non-empty schema now fails the boot instead of silently baselining and skipping `V1`.

**`DATABASE_PASSWORD` must match `[A-Za-z0-9._~-]+`** (`openssl rand -hex 32` is safe). Flyway
splices the placeholder into a single-quoted SQL literal without escaping, so an apostrophe breaks
the migration, and a failing `V1` echoes the offending statement (password included) into the
application log.

#### Where a migration goes

One version sequence runs across these folders, and a new migration takes the next number after the highest one in any of them.

| Folder | Holds | Run by |
|---|---|---|
| `core/src/main/resources/db/selfhosted-baseline/` | one generated file: the open schema at the cut-over | Self-hosted |
| `core/src/main/resources/db/migration/` | every change to a table the open core owns | both editions |
| `cloud/src/main/resources/db/cloud/` | every change to a table only the Cloud has | Cloud |
| `cloud/src/main/resources/db/cloud_history/` | the history up to the cut-over, frozen | Cloud |
| `selfhosted-app/src/main/resources/db/selfhosted/` | every change to a table only the Self-hosted edition has | Self-hosted |

A change to an open table goes in `db/migration`, even when only the Cloud needs it today: `SchemaParityTest` fails a `db/cloud` migration that changes an open table's columns, constraints, indexes, policies, triggers, grants or seeded rows.
It cannot see a data-only migration (an `UPDATE`, a `DELETE`, a Java backfill), which runs on empty databases.
Any other object only the Cloud runs (a view, a table no closed module claims, a policy or a trigger on an open table that reads or writes a closed one, a function, a type) goes in `db/cloud` and is registered in `CloudOnlySchema`; each entry is a decision, and the test fails an entry the Cloud does not hold or the Self-hosted edition holds too.
A table only the Self-hosted edition has goes in `db/selfhosted` and is claimed by the `selfhosted` module's footprint, which `SelfHostedPersonalDataFootprintTest` checks against the Self-hosted schema.
A migration that seeds rows writes literal values only, never `now()` or a generated id, since `SchemaParityTest` compares the rows the two chains leave.
A released file in `db/migration` is a public contract and is never edited, renumbered or removed.
The same holds for `db/selfhosted`; `SelfHostedMigrationLayoutTest` and the Cloud's `MigrationLayoutTest` hold it to the one version sequence.
Nothing in `db/cloud_history` or `db/selfhosted-baseline` ever changes; `MigrationCutOverTest` holds the history to the record of what production applied, and `SelfHostedMigrationTest` holds the baseline to its checksum.
A Java migration lives in the package its folder names (`db.migration`, `db.cloud`), which is why no folder name carries a hyphen.
Each application names its own folders in `spring.flyway.locations`; no core file does, and a folder missing from the build refuses the start.

After pulling a commit that moves a migration between modules, build once with `./mvnw clean` and rebuild the project in the IDE.
Neither the pre-push hook nor an incremental IDE build removes the old copy from `target/classes`, and Flyway then finds each version twice.

#### Adding a migration that creates a table

Add no per-table `GRANT` for `axonia_app`.
The first migration of either chain (`V1__baseline.sql` in the Cloud's history, the baseline in Self-hosted) sets `ALTER DEFAULT PRIVILEGES`, which gives it table and sequence rights on every object the owner role creates later, so no migration since `V67` grants it anything.
A narrower read role, such as `axonia_communication_read`, still needs its own explicit `GRANT`.
A table whose grants for `axonia_app` are narrower than the defaults states them in full rather than revoking from the defaults: `REVOKE ALL`, then `GRANT` exactly what it may do, as `V120__selfhosted_settings.sql` does.
Those default privileges are recorded against the role that ran that first migration, so they do not cover an object created by a *different* owner role (after a credential rotation, say).
Only if migrations ever run under another role, end the migration with the sweep, or the first application write fails with `42501 permission denied`:

```sql
GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO axonia_app;
GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA public TO axonia_app;
```

Never write a second `${...}`-shaped token in a migration, **not even inside a `--` comment**:
Flyway substitutes placeholders textually across the whole script and `errorOnMissingPlaceholders`
defaults to true, so an unconfigured one aborts the migration wherever it appears.

#### After pulling the baseline squash

The 21-file chain was collapsed into a single `V1__baseline.sql`. Any local database created before
that will fail Flyway validation. Wipe it once:

```bash
docker compose -f backend/compose.yaml down -v
```

### Local DEV profile

`application-DEV.properties` sets `spring.datasource.username=axonia_app` and `spring.flyway.user=admin` (the local Docker Compose owner).
Tests are unaffected: the test DEV profile imports `core/src/test/resources/axonia-core-test.properties`, which pins Flyway to the `jdbc:tc` superuser datasource and never sets `spring.flyway.url`.

## Related Documentation

Based on your task, refer to the appropriate guide:
- **[Testing](testing_conventions.md)** - Test conventions, Mother pattern, assertions, unit/integration testing
- **[Coding Conventions](coding_conventions.md)** - Naming, Lombok, entity patterns, DTOs, code style
- **[Local IdP](local_idp.md)** - Keycloak dev realm: seeded users, tenants, how auth runs locally
- **[SSO local verification](sso-local-verification.md)** - Two-realm OIDC brokering: simulating a customer IdP (customer-acme) and verifying tenant routing end-to-end

## Build & Run Commands

All commands run from `backend/`.

### Building

The full build is `./mvnw verify`.
Never publish a reactor module to `~/.m2`: an `axonia-core` left behind there would be tested instead of the one in the tree.

```bash
./mvnw verify         # full build, every module in the reactor, with tests
./mvnw clean verify   # same, from clean
./mvnw compile        # compile only
```

A build scoped to one module always adds `-am` (also-make), so Maven builds that module's own dependencies (`core`) from the tree rather than resolving `axonia-core` from `~/.m2`:

```bash
./mvnw -pl cloud -am verify
./mvnw -pl core -am verify
```

### Running

```bash
./mvnw -pl cloud -am -DskipTests spring-boot:run -Dspring-boot.run.profiles=DEV
```

**IntelliJ run configuration:** main class `AxoniaApplication`, module `axonia-cloud`, working directory `backend`.
Without the working directory set to `backend`, Docker Compose finds no `compose.yaml`, and media lands in `backend/cloud/build/media`.
With it, media lands in `backend/build/media`, the same place `spring-boot:run` puts it.

**Media.** Images are served by the backend at `/public/media/<key>`, in every mode, `local` included.
A response built for the application's pages carries that path, which the browser resolves against the page's own origin: locally `http://localhost:3000`, whose dev server proxies `/public` to the backend, so an image needs no tunnel and no setting.
The pages still need the API calls that return those paths to succeed, and `frontend/.env.development` names no API address, so those calls go to the page's own origin: `http://localhost:3000` with the tunnel down, the tunnel's host through it.
A mail carries the absolute form, built from `axonia.public-base-url`, so a badge in a locally sent mail loads only while that address is reachable.
There is one type for each, `MediaLinks` and `AbsoluteMediaLinks`; a new reader outside the application's pages injects the second and resolves from a key, and `MediaAddressFormTest` names the packages that must.
Keys are minted and recognised by `MediaKeys`; a new kind of image needs a shape there, or the route answers 404 for it.

### Running the Self-hosted edition

The Self-hosted edition runs beside the Cloud's DEV run on ports of its own, from open files alone: its database, a stand-in identity provider and a mail catcher come from `deploy/dev/compose.yaml`, the backend runs on 8090 and its dev server on 3200.
The steps, the sign-in and the reset are in [[../../../deploy/dev/README.md]], the one place a public contributor finds them too.

**IntelliJ run configuration:** main class `AxoniaSelfHostedApplication`, module `axonia-selfhosted`, working directory `backend`, active profile `DEV`.
The DEV profile starts those services itself through Boot's Compose support, as the Cloud's DEV run starts `backend/compose.yaml`; the working directory matters, since the profile names the file as `../deploy/dev/compose.yaml`.
Images land in `backend/build/media-selfhosted`.
The DEV profile stays out of the built jar, so an installation that sets `SPRING_PROFILES_ACTIVE=DEV` finds no profile to apply.
`spring-boot:run` and the IDE read it from `target/classes`, and CI's `selfhosted-edition / backend` job fails if the jar ever ships it.

The image an installation runs is built from `selfhosted-app/Dockerfile`, with `backend/` as its context: `docker build -f selfhosted-app/Dockerfile backend`.
Its `Dockerfile.dockerignore` lets in only the open reactor, so the image cannot reach the Cloud's tree, and `SelfHostedImageBuildContextTest` holds what it copies to what the build reads (the analysis is `DockerfileBuildContext`, in core's test-jar, which `CloudImageBuildContextTest` runs over `backend/Dockerfile` too).
The image runs as user `10001:10001` with a read-only root in compose and the chart: it writes only `/tmp` and `MEDIA_LOCAL_PATH`, `/var/lib/axonia/media`, where a volume is mounted.

### Testing

```bash
./mvnw test
./mvnw -pl cloud -am test -Dtest=ClassName -Dsurefire.failIfNoSpecifiedTests=false
./mvnw -pl cloud -am test -Dtest=ClassName#testMethod -Dsurefire.failIfNoSpecifiedTests=false
```

The first runs every test in the reactor.
The second and third run one class or method in `cloud` (swap to `-pl core -am` for a `core` class, `-pl selfhosted-app -am` for a Self-hosted one).

A focused run always keeps `-am`: without it, Maven resolves `core`'s classes (and its test-jar) from `~/.m2` instead of the tree, so a local change to `core` silently does not apply to a focused `cloud` run.
A focused run also always keeps `-Dsurefire.failIfNoSpecifiedTests=false`: `-am` puts `core` in the build too, Surefire's `failIfNoSpecifiedTests` defaults to `true`, and `core` fails first with "No tests matching pattern ... were executed!" before `cloud` ever runs.

See [[testing_conventions]] ("Test configuration rule") for which base class or annotation a test must use in `core` versus `cloud`.
Every test must run both from IntelliJ and from Maven.

**On colima:** symlink `/var/run/docker.sock` to colima's socket and set `docker.host=unix:///var/run/docker.sock` in `~/.testcontainers.properties`.
Testcontainers mounts the `docker.host` path into its Ryuk container, and `/var/run/docker.sock` exists both on the host and inside the colima VM.
With the colima path (`~/.colima/default/docker.sock`) there instead, Ryuk finds no daemon, and every Testcontainers test fails with `Container startup failed for image testcontainers/ryuk` behind a cascade of `ApplicationContext failure threshold exceeded` errors.
This covers every launcher at once: Maven, IntelliJ's JUnit runner and IntelliJ's Maven lifecycle buttons, none of which then needs `TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE`.
