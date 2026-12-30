# Backend Testing Guide

> Part of [[backend]]

This file contains detailed testing conventions and patterns for the backend.

## Testing Strategy

Tests use:
- **Spring Boot Test** framework - the stock `@SpringBootTest` in `cloud`, `@CoreSpringBootTest` in `core` (see "Test configuration rule" below)
- **@DataJdbcTest** for repository tests with `@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)`, via `JdbcTestSupport` directly in `cloud` or the `CoreJdbcTestSupport` family in `core`
- **Testcontainers** for integration tests with PostgreSQL
- **Spring Modulith Test** for module verification
- Active profile: DEV (via `@ActiveProfiles("DEV")`)

The test suite includes modularity verification to ensure architectural boundaries are respected.
The Modularity tests hold the boundary between modules, and the hexagonal tests (`HexagonalArchitectureTest` in `core`, `CloudHexagonalArchitectureTest`, `SelfHostedHexagonalArchitectureTest`) hold the layout inside each module; see [[backend]] ("Architecture: DDD + Hexagonal").

## Test Placement

A test sits in the package of the class it tests, so package-private access keeps working.
A controller slice test sits in `adapter.in.web`, a repository or persistence adapter test in `adapter.out.persistence`, a service test in `application`, and a test exercising a whole module through HTTP in `adapter.in.web`.
A service unit test mocks or fakes the module's outbound ports, never a repository: the repository is visible only to the persistence adapter.
A migration, schema or row-level-security test sits in `adapter.out.persistence`, and a test against the Keycloak realm a module drives sits in that module's `adapter.out.keycloak`.
A fake sits beside the port it implements, and a Mother beside the type it builds.
Two kinds of test sit outside a layer package, and only these two.
A test that spans several modules - the architecture and guard tests, a cross-module read-budget or end-to-end test - sits in `dev.axonia` itself, beside the test applications.
An edition-wide test that boots the self-hosted edition and drives it across modules, and the test support only those tests share, sits at the root of `dev.axonia.selfhosted` in `selfhosted-app`.

## Running Tests

See [[backend]] ("Build & Run Commands", "Testing") for the reactor commands - `./mvnw test` for everything, and the focused `-pl cloud -am` / `-pl core -am` forms for one class or method.
"Test configuration rule" under "Test Base Classes" below covers which base class or annotation a test must use in `core` versus `cloud`.

## Test Naming Conventions

Test method names should match the method being tested, with optional suffixes for specific scenarios:
- Base pattern: `methodName()` (e.g., `save()`, `findById()`, `deleteById()`)
- With specifics: `methodName_specific()` (e.g., `save_update()`, `findById_missing()`)
- Use underscores to separate the method name from the specific scenario

Examples:
```java
@Test
void save() { ... }  // Tests basic save operation

@Test
void save_update() { ... }  // Tests save for updating existing entity

@Test
void findById() { ... }  // Tests successful findById

@Test
void findById_missing() { ... }  // Tests findById when entity doesn't exist
```

## Test Variable Naming

- Use `actual` for the variable holding the result to be asserted/validated
- This clearly distinguishes the value being tested from setup/given variables

Example:
```java
@Test
void findById() {

	// given
	var savedCommunity = communityRepository.save(CommunityEntityMother.any().build());

	// when
	var actual = communityRepository.findById(savedCommunity.getId()).orElseThrow();

	// then
	assertThat(actual).usingRecursiveComparison().isEqualTo(savedCommunity);
}
```

## Test decoupling 

- Always using gherkin style // given // when // then

## Test Assertions

Use **recursive comparison** instead of field-by-field assertions:
- `usingRecursiveComparison()` for comparing entire objects
- `usingRecursiveAssertion()` when asserting on nested structures
- Use `ignoringFields("fieldName")` to exclude auto-generated or irrelevant fields (e.g., `id`, `version`)
- Use `usingComparatorForType()` to handle timestamp precision differences

### Temporal Comparison

Use `AssertjComparators.temporalCloseTo()` for comparing `Instant` fields to handle database timestamp precision:
```java
import static org.assertj.core.api.Assertions.within;
import java.time.temporal.ChronoUnit;

assertThat(actual)
    .usingComparatorForType(AssertjComparators.temporalCloseTo(within(10, ChronoUnit.SECONDS)), Instant.class)
    .usingRecursiveComparison()
    .isEqualTo(expected);
```

### Entity Auditing Assertions

Use helper methods from `AssertjAssertions` to verify entity auditing behavior:
```java
// For save operations - verifies id, version, createdAt, updatedAt are not null
AssertjAssertions.assertEntityAuditingOnSave(actual);

// For update operations - verifies:
// - id stays the same
// - version increases
// - createdAt stays the same
// - updatedAt increases
AssertjAssertions.assertEntityAuditingOnUpdate(beforeEntity, afterEntity);
```

### Complete Example

```java
@Test
void save() {

	// given
	var community = CommunityEntityMother.any().build();

	// when
	var actual = communityRepository.save(community);

	// then
	AssertjAssertions.assertEntityAuditingOnSave(actual);

	assertThat(actual)
			.usingComparatorForType(AssertjComparators.temporalCloseTo(within(10, ChronoUnit.SECONDS)), Instant.class)
			.usingRecursiveAssertion()
			.ignoringFields("id", "version")
			.isEqualTo(community);
}

@Test
void save_update() {

	// given
	var savedCommunity = communityRepository.save(CommunityEntityMother.any().build());

	var updatedCommunity = savedCommunity.toBuilder()
			.name("Updated Name")
			.build();

	// when
	var actual = communityRepository.save(updatedCommunity);

	// then
	AssertjAssertions.assertEntityAuditingOnUpdate(savedCommunity, actual);

	assertThat(actual)
			.usingComparatorForType(AssertjComparators.temporalCloseTo(within(10, ChronoUnit.SECONDS)), Instant.class)
			.usingRecursiveAssertion()
			.ignoringFields("id", "version")
			.isEqualTo(updatedCommunity);
}
```

For collections and counts:
- Use `hasSizeGreaterThan()` instead of exact counts when testing that items exist
- Use `isGreaterThan()` for numeric comparisons when exact values aren't critical

## Test Object Creation Pattern

Use the **Mother pattern** for creating test objects:
- Create a Mother class in the test package of the type it builds, under `core/src/test/java` for an open module or `cloud/src/test/java` for one of the eight closed modules: `BookmarkMother`, which builds the domain record `Bookmark`, is `dev.axonia.bookmarks.domain.BookmarkMother`, and an entity's Mother sits in `adapter.out.persistence` beside the entity
- Mother classes belong to the same module as the type they create
- Use `@UtilityClass` from Lombok
- Mother classes should have an `any()` method that returns a builder
- Tests call `.build()` on the builder or override specific fields
- **Always prefer immutable collections** in test data using `Map.of()`, `List.of()`, or `Map.ofEntries()` for better safety

Example (for community module):
```java
package dev.axonia.community.adapter.out.persistence;

import lombok.experimental.UtilityClass;

@UtilityClass
public class CommunityEntityMother {

	public static CommunityEntity.CommunityEntityBuilder any() {

		return CommunityEntity.builder()
			.name("Backend Guild")
			.logoUrl("https://example.com/backend-guild.png");
	}
}

// Usage in tests:
var community = CommunityEntityMother.any().build();
var customCommunity = CommunityEntityMother.any().name("Custom Name").build();
```

Example with collections (using immutable collections):
```java
package dev.axonia.knowledge.adapter.out.persistence;

import lombok.experimental.UtilityClass;
import java.util.Map;

@UtilityClass
public class ResourceEntityMother {

	public static ResourceEntity.ResourceEntityBuilder any() {

		return ResourceEntity.builder()
			.name("Onboarding Guide")
			.type("markdown")
			.metadata(Map.of(
				"format", "markdown",
				"level", "beginner"
			));
	}
}
```

## Test Helper Utilities

The project includes three test utility classes for common test patterns:

**AssertjComparators** (`core/src/test/java/dev/axonia/AssertjComparators.java`):
- `temporalCloseTo(TemporalUnitOffset offset)` - Creates a comparator for `Instant` fields that handles timestamp precision differences between Java (nanoseconds) and PostgreSQL (microseconds)
- Use with `usingComparatorForType()` in assertions

**AssertjAssertions** (`core/src/test/java/dev/axonia/AssertjAssertions.java`):
- `assertEntityAuditingOnSave(Entity e)` - Verifies that id, version, createdAt, and updatedAt are populated after save
- `assertEntityAuditingOnUpdate(Entity before, Entity after)` - Verifies correct auditing behavior on updates (id unchanged, version incremented, createdAt unchanged, updatedAt incremented)

**SteppableClock** (`core/src/test/java/dev/axonia/SteppableClock.java`):
- A `Clock` a test moves by hand with `advance(Duration)`, shipped in the core test-jar for Cloud tests too.
- Every Caffeine cache reads the application's clock through `ClockTicker`, so stepping it expires cache entries as it moves every other deadline.

`AssertjComparators` and `AssertjAssertions` use `@UtilityClass` from Lombok for static-only utility methods.

## Test Base Classes

Use test base classes to share common configuration.

**Test configuration rule.**
A test in `core` cannot use the stock Spring Boot test annotations, because there is no `@SpringBootConfiguration` in `core` for them to find - `AxoniaApplication` lives in `cloud`, and a stock `@SpringBootTest` fails with "Unable to find a @SpringBootConfiguration".
A test in `core` instead names `CoreTestApplication` through `@CoreSpringBootTest`, `@CoreWebMvcTest`, or the `CoreJdbcTestSupport` family - `CoreJdbcTestSupport` itself, or a class that extends it, such as `FootprintTestSupport` or `PurgerTestSupport`.

A test in `cloud` uses the stock annotations (`@SpringBootTest`, `@WebMvcTest`, `@DataJdbcTest`, and so on) and discovers `AxoniaApplication` normally.
A `cloud` repository test that extends a `core` class from the `CoreJdbcTestSupport` family resets the inherited configuration with `@ContextConfiguration(classes = AxoniaApplication.class, inheritLocations = false)`, the way `CloudFootprintTestSupport`, `CloudPurgerTestSupport` and `CloudForeignKeyIndexGuardTest` do.
A `cloud` repository test that extends `JdbcTestSupport` directly needs no such reset: `JdbcTestSupport` carries no `@ContextConfiguration` of its own, and the stock `@DataJdbcTest` search finds `AxoniaApplication` the ordinary way.
No `cloud` class extends a `@CoreSpringBootTest` class.

A Spring test in `selfhosted-app` uses `@SelfHostedSpringBootTest`, which starts `AxoniaSelfHostedApplication` on `SelfHostedDatabase` (its own Postgres, connected to as `axonia_app` and `axonia_communication_read`, so row-level security holds) and `MockOidcIssuer` (tokens signed by a real issuer); `SelfHostedTestsRunTheSelfHostedApplicationTest` refuses any other.
Its contexts are shared across classes and the database is never reset: a test makes its own rows, with ids no other test uses, and counts through `SelfHostedDatabase.countAsOwner`.
The Self-hosted test classpath has its own `application-DEV.properties` (`selfhosted-app/src/test/resources`), which shadows the main one in every Spring test, so `SelfHostedDevProfileTest` reads the main DEV profile from its files to hold the local run to its Keycloak client and dev server.
Two application starts that must reach a step at the same moment meet at an `ApplicationReadyEvent` listener ordered first, added through `spring.main.sources` (`SelfHostedFoundingIntegrationTest.ReadyTogether`).

The same split applies to `@WebMvcTest` slices: an open module's controller test uses `@CoreWebMvcTest`, a closed module's uses the stock `@WebMvcTest`.
A nested configuration class inside a test that names its own configuration is `@Import`ed, never left to be discovered by scanning.

### JdbcTestSupport

For repository tests:
```java
@DataJdbcTest
@ActiveProfiles("DEV")
@Import({PersistenceConfig.class, TimeConfig.class})
@ImportAutoConfiguration(FlywayAutoConfiguration.class)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
public abstract class JdbcTestSupport {
}

// Usage in an open module (core), naming CoreTestApplication via CoreJdbcTestSupport,
// in the repository's own package, community.adapter.out.persistence:
class CommunityRepositoryTest extends CoreJdbcTestSupport {
	@Autowired
	private CommunityRepository communityRepository;
	// tests...
}

// Usage in one of the eight closed modules (cloud), extending JdbcTestSupport directly - no reset needed:
class SsoConnectionRepositoryTest extends JdbcTestSupport {
	@Autowired
	private SsoConnectionRepository repository;
	// tests...
}
```

### ControllerTestSupport

For controller tests:
```java
@ActiveProfiles("DEV")
public abstract class ControllerTestSupport {
	@Autowired
	protected MockMvcTester mvc;
	@Autowired
	protected ObjectMapper jsonMapper;
}

// Usage in an open module (core), in community.adapter.in.web - note @CoreWebMvcTest, not the stock @WebMvcTest:
@CoreWebMvcTest(controllers = CommunityController.class)
class CommunityControllerTest extends ControllerTestSupport {
	@MockitoBean
	private CommunityService communityService;
	// tests...
}
```

## Unit Testing Conventions

For service layer unit tests:
- Use `@MockitoSettings` instead of `@ExtendWith(MockitoExtension.class)`
- Use `@Mock` for dependencies: the module's outbound ports (`application.port.out`), never a repository
- Use `@InjectMocks` for the service under test
- Name the service under test variable `sut` (System Under Test)
- **Use full recursive assertions** - always assert against the complete domain model, not partial fields

### Assertion Patterns

- **Single objects**: Use `.usingRecursiveAssertion().isEqualTo(expectedDTO)` to compare all fields
- **Collections/Pages**: Use `.usingRecursiveFieldByFieldElementComparator().containsExactly(...)` for lists
- **Optional values**: Use `.isPresent().get().usingRecursiveAssertion().isEqualTo(...)` for Optional.of() results
- **Empty Optional**: Use `.isEmpty()` for Optional.empty() results

### Testing Not Found Scenarios

- **findById**: Test that it returns `Optional.empty()` when entity not found
- **update**: Test that it throws `IllegalArgumentException` when entity not found
- **deleteById**: Test that it does NOT call the port's delete when the item is not found (idempotent behavior)

### Complete Service Test Example

`ArticleStore` is the module's outbound port; it takes and returns the domain record `Article`, and the service returns the api record `ArticleSummary`.

```java
@MockitoSettings
class ArticleServiceTest {

	@Mock
	private ArticleStore articleStore;

	@InjectMocks
	private ArticleService sut;

	@Test
	void findAll() {

		// given
		var article = ArticleMother.any()
			.id(1L)
			.name("Effective Code Reviews")
			.description("Best practices for reviewing pull requests")
			.build();

		var pageable = PageRequest.of(0, 10);
		var articlePage = new PageImpl<>(List.of(article), pageable, 1);

		when(articleStore.findAll(pageable)).thenReturn(articlePage);

		// when
		var actual = sut.findAll(pageable);

		// then
		assertThat(actual).usingRecursiveFieldByFieldElementComparator()
			.containsExactly(ArticleSummary.builder()
				.id(article.id())
				.name(article.name())
				.description(article.description())
				.createdAt(article.createdAt())
				.updatedAt(article.updatedAt())
				.build());
	}

	@Test
	void findById() {

		// given
		var article = ArticleMother.any()
			.id(1L)
			.build();

		when(articleStore.find(1L)).thenReturn(Optional.of(article));

		// when
		var actual = sut.findById(1L);

		// then
		assertThat(actual).isPresent().get().usingRecursiveAssertion()
			.isEqualTo(ArticleSummary.builder()
				.id(article.id())
				.name(article.name())
				.description(article.description())
				.createdAt(article.createdAt())
				.updatedAt(article.updatedAt())
				.build());
	}

	@Test
	void findById_notFound() {

		// given
		var id = 999L;

		when(articleStore.find(id)).thenReturn(Optional.empty());

		// when
		var actual = sut.findById(id);

		// then
		assertThat(actual).isEmpty();
	}

	@Test
	void deleteById() {

		// given
		var articleId = 1L;
		var article = ArticleMother.any().id(articleId).build();

		when(articleStore.find(articleId)).thenReturn(Optional.of(article));

		// when
		sut.deleteById(articleId);

		// then
		verify(articleStore).remove(article);
	}

	@Test
	void deleteById_notFound() {

		// given
		var articleId = 999L;

		when(articleStore.find(articleId)).thenReturn(Optional.empty());

		// when
		sut.deleteById(articleId);

		// then
		verify(articleStore, never()).remove(any());
	}
}
```

The entity mapping the service used to do is now the persistence adapter's, so its test (`JdbcArticleStoreTest`, in `adapter.out.persistence`) mocks the repository and covers both directions of the mapping, as `JdbcBookmarkStoreTest` does.

## Controller Testing

Test controllers using `@WebMvcTest` with `MockMvcTester`:
- Extend `ControllerTestSupport` for common setup
- Use `@MockitoBean` for service dependencies
- Use `mvc.get().uri()` with URI placeholders instead of string concatenation
- Use query parameters for pagination
- Serialize expected response with `jsonMapper.writeValueAsString()`
- Use `refEq()` for matching `Pageable` in mock expectations

### API Versioning

The API version is negotiated via the `X-API-Version` header, not the URL path (see
`spring.mvc.apiversion.*` in `application.properties`). Because a default version is
configured, controller tests need not send the header - requests resolve to the default
version. To assert version-specific behavior, set it explicitly:
`mvc.get().uri("/axonia/communities").header("X-API-Version", "1")`. An unsupported
version yields a `400`.

### URI Placeholder Pattern

Always use URI placeholders with variable arguments instead of string concatenation:
```java
// CORRECT - Use placeholders
mvc.get().uri("/axonia/communities/{id}/members/{memberId}", communityId, memberId)
mvc.post().uri("/axonia/communities/{id}/members", communityId)

// INCORRECT - Do not concatenate strings
mvc.get().uri("/axonia/communities/" + communityId + "/members/" + memberId)
mvc.post().uri("/axonia/communities/" + communityId + "/members")
```

### Complete Controller Test Example

```java
@CoreWebMvcTest(controllers = CommunityController.class)
class CommunityControllerTest extends ControllerTestSupport {

	@MockitoBean
	private CommunityService communityService;

	@MockitoBean
	private MemberService memberService;

	@Test
	void findAll() throws JsonProcessingException {

		// given
		var community1 = CommunityMother.any().id(1L).build();
		var pageable = PageRequest.of(0, 5, Sort.by(Sort.Direction.DESC, "created_at"));
		var communityPage = new PageImpl<>(List.of(community1), pageable, 1);

		when(communityService.findAll(refEq(pageable))).thenReturn(communityPage);

		// when
		var actual = mvc.get()
			.uri("/axonia/communities")
			.queryParam("page", String.valueOf(pageable.getPageNumber()))
			.queryParam("size", String.valueOf(pageable.getPageSize()))
			.queryParam("sort", "created_at,desc");

		// then
		actual.assertThat()
			.hasStatus2xxSuccessful()
			.bodyJson()
			.isEqualTo(jsonMapper.writeValueAsString(communityPage));
	}

	@Test
	void findMemberById() throws JsonProcessingException {

		// given
		var communityId = 1L;
		var memberId = 1L;
		var member = MemberMother.any().id(memberId).communityId(communityId).build();

		when(memberService.findByIdAndCommunityId(memberId, communityId))
			.thenReturn(Optional.of(member));

		// when
		var actual = mvc.get()
			.uri("/axonia/communities/{id}/members/{memberId}", communityId, memberId);

		// then
		actual.assertThat()
			.hasStatus2xxSuccessful()
			.bodyJson()
			.isEqualTo(jsonMapper.writeValueAsString(member));
	}
}
```
