# Backend Coding Conventions

> Part of [[backend]]

This file contains coding standards and conventions for the backend.

## Naming Conventions

- **Entity classes**: Must end with `Entity` suffix (e.g., `CommunityEntity`)
- **Repository interfaces**: Must end with `Repository` suffix (e.g., `CommunityRepository`)
- **Outbound ports**: Named for what the use case needs, in domain terms (e.g., `BookmarkStore`), never after the technology
- **Persistence adapters**: `Jdbc` plus the port's name (e.g., `JdbcBookmarkStore`)

Entities and repositories live in the module's `adapter.out.persistence` package, package-private wherever the persistence adapter is their only user.
The application layer never sees them: it depends on a port in `application.port.out`, which the adapter implements and maps to and from domain types.
The layout is in [[backend]] ("Architecture: DDD + Hexagonal").

## Lombok Usage

For entities and POJOs, use:
- `@Getter` - generates getters
- `@Builder` - generates builder pattern
- `@ToString` - generates toString method

**Do NOT use `@Data`** as it generates `equals()` and `hashCode()` by default which is not desired.

## Entity Field Conventions

All entities must:
- Implement the `Entity` interface
- Include standard auditing and versioning fields
- Use `@Builder(toBuilder = true)` for immutable updates in tests

### Entity Interface

All entity classes must implement the `Entity` interface (`dev.axonia.shared.api.persistence.Entity`) which provides:
```java
public interface Entity {
	Long getId();
	Instant getCreatedAt();
	Instant getUpdatedAt();
	Long getVersion();
}
```

### Auditing Fields

Managed by Spring Data JDBC with `@EnableJdbcAuditing`:
- `createdAt` (Instant) - annotated with `@CreatedDate`
- `updatedAt` (Instant) - annotated with `@LastModifiedDate`

### Versioning Field

For optimistic locking:
- `version` (Long) - annotated with `@Version`

### Important Conventions

- Use `Instant` type for all datetime fields (NOT `LocalDateTime`)
- Database columns for Instant fields: `TIMESTAMP WITH TIME ZONE NOT NULL`
- Database column for version: `BIGINT NOT NULL`
- Do NOT set default values in database migrations - values are managed by the application
- Mother classes should NOT set auditing or version fields - they are managed by Spring Data
- Use `toBuilder = true` for entities to enable creating modified copies in tests

### Complete Entity Example

```java
@Getter
@Builder(toBuilder = true)
@ToString
@Table("communities")
public class CommunityEntity implements Entity {

	@Id
	private Long id;

	private String name;
	private String logoUrl;

	@CreatedDate
	private Instant createdAt;

	@LastModifiedDate
	private Instant updatedAt;

	@Version
	private Long version;
}
```

### Corresponding Flyway Migration

```sql
CREATE TABLE communities (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    logo_url VARCHAR(255),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    version BIGINT NOT NULL
);
```

## Personal Data Footprint

Every table added by a migration must be claimed by its owning module's `PersonalDataFootprint`, and every column of a claimed table must be classified.
This is not a style guideline: `PersonalDataFootprintTest` reads `information_schema` and fails the build on anything undeclared.
See [[docs/adr/0017-personal-data-footprint-is-a-hard-gate]] for why this is a hard gate rather than a convention.

When you add a table, declare it as a `TableFootprint` returned from the owning module's `PersonalDataFootprint`, which lives in that module's `adapter.out.privacy` package.
Every `TableFootprint` also takes a `DataCategory` - which section of the public privacy notice describes this table, in terms a member reading it recognises (`WHO_YOU_ARE`, `WHAT_YOU_CONTRIBUTE`, `ACCESS_AND_SECURITY`, and so on).
It is a required constructor argument, so a table cannot compile in without one; assign it by what the table is about, not by which module owns it.
See [[../../core/src/main/java/dev/axonia/shared/api/personaldata/DataCategory.java]] for the full set and what each one covers.
An unclaimed table fails with:

```
tables in the schema that no module claims - declare them in that module's PersonalDataFootprint, or add them to UNCLAIMED with a reason
```

When you add a column to an already-claimed table, add it to that table's `TableFootprint`: either as a `ColumnFootprint(column, Classification, Disposition)` if it holds a person's identifier or personal content, or to the `notPersonal` set if it plainly does not.
An undeclared column fails with:

```
columns of '<table>' with no declaration - classify each as personal with a disposition, or list it under notPersonal
```

A personal column also needs a `Disposition` (what erasure does with it: `DELETE_ROW`, `ANONYMISE`, `CLEAR`, `EXPORT_ONLY`, or `RETAIN`) and, unless it is `RETAIN`, a matching key in that module's `PersonalDataExporter` fragment - the build checks that agreement too.
Never restate a module's column list in prose elsewhere; the footprint bean is the only place that list is guaranteed to stay correct.

## Caching

No class keeps its own map of expiring entries.
Pick the mechanism by what is cached, as [[backend/docs/adr/0008-caches-come-from-a-library-chosen-by-what-they-hold.md]] records:

- A client-credentials access token: `dev.axonia.shared.api.http.ClientCredentialsAuthorization` (Spring Security OAuth2 Client) on the `RestClient` that calls the protected API. The adapter never sees a token.
- A fixed-lifetime read of remote data behind a public method: `@Cacheable(cacheNames = CacheConfig.<NAME>, sync = true)`, with the cache registered explicitly in `dev.axonia.identity.configuration.CacheConfig`, the application's one `CacheManager`.
- Per-entry expiry or an atomic read-modify-write: Caffeine directly, built with `.ticker(new ClockTicker(clock))` (`dev.axonia.shared.api.time.ClockTicker`), `.executor(Runnable::run)` and a `maximumSize`.
- One view across instances: Redis, behind a port, with an adapter the Self-hosted edition can run without Redis.

Never write a credential or an access token to Redis.
Never store a failure in a cache unless a rule names how long, and never serve an entry past its lifetime.
In a test, step the shared `SteppableClock` (in `dev.axonia`, core's test sources); every cache expires on it.

## Code Style

### Type Inference

Use `var` for local variables when the type is obvious:
```java
var community = CommunityEntity.builder().build();
var savedCommunity = communityRepository.save(community);
```

### Method Spacing

Always include a blank line after the method signature before the first statement:
```java
void save() {

	var community = CommunityEntityMother.any().build();
	// ...
}
```

## Data Transfer Objects (DTOs)

Use Java records with `@Builder` for DTOs:
- DTOs represent the API contract, separate from entities
- A record another module uses lives in the module's `api`; a request or response DTO only a controller uses lives in `adapter.in.web`
- Use records for immutability
- Add `@Builder` annotation for easier construction in tests
- Name them by their domain concept (e.g., `Community`, not `CommunityDTO`)

### DTO Example

```java
@Builder
public record Community(
	Long id,
	String name,
	String logoUrl
) {
}
```
