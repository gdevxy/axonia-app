# ADR-0008: Caches come from a library, chosen by what they hold

- **Status:** Accepted
- **Date:** 2026-10-01
- **Scope:** Backend
- **References:** [[docs/adr/0020-rate-limit-state-is-shared-across-instances.md]] · [[docs/adr/0002-hexagonal-architecture-with-ddd.md]]

## Decision

**No backend class keeps its own map of expiring entries.**
Every cache is built from a library, and which library depends on what the cache holds.

| What is cached | Mechanism | Where |
| --- | --- | --- |
| A client-credentials access token | Spring Security OAuth2 Client: `OAuth2ClientHttpRequestInterceptor` over an `AuthorizedClientServiceOAuth2AuthorizedClientManager` | Keycloak admin token (Cloud `broker`), Microsoft Graph token per tenant (`identity`) |
| A fixed-lifetime read of remote data, behind a public method | Spring's cache abstraction, `@Cacheable(sync = true)` on a `CaffeineCacheManager` | Entra groups per tenant |
| Anything whose entries expire individually, or that needs an atomic read-modify-write | Caffeine directly: `Expiry`, `maximumSize`, `get(key, loader)` (an `AsyncCache` where the load is a remote fetch), `asMap().compute`, `asMap().putIfAbsent` | Client ID Metadata Documents, `RecentlySeen`, `InMemoryRateLimitStore` |
| State that must be one view across instances | Redis, behind a port | Rate-limit buckets (`RedisRateLimitStore`), session devices (Cloud) |

Four rules hold for all of them.

**Time comes from the application's `Clock`.**
Caffeine reads a `Ticker`, so the kernel's `ClockTicker` adapts the `Clock` bean to one, and every Caffeine cache, including the one under the `CaffeineCacheManager`, is built with it.
Spring Security's client-credentials provider takes the same `Clock` through `setClock`.
Spring stamps a new token's `issuedAt` from the wall clock, so the kernel's `ClientCredentialsAuthorization` re-anchors each minted token's lifetime to that `Clock` as well.
A test that steps the shared `SteppableClock` fixture therefore expires cache entries exactly as it moves every other deadline.

**Every cache is bounded.**
A Caffeine cache always has a `maximumSize`, and runs its maintenance on the calling thread (`executor(Runnable::run)`), so a single caller sees the eviction its write caused before the call returns, and concurrent writers exceed the bound only until one of them drains.
The OAuth2 client's authorized-client store holds one entry per registration, and there is one registration per Keycloak realm and one per Entra tenant an Organization has proved it owns, so its size follows the data rather than the traffic.
It is never pruned: a tenant that stops being read keeps its one entry until the instance restarts.

**Credentials and access tokens never leave the process.**
No token, secret or token-bearing value is written to Redis or to any store shared between instances.
Each instance mints its own tokens.

**Redis only where correctness needs one view across instances.**
A per-instance copy of derived or remote data is harmless, so Caffeine is the default.
Redis is used where a rule is about the cluster rather than the instance: a rate limit is one budget, not one per replica.
Anything Redis-backed sits behind a port with an adapter the Self-hosted edition can run without Redis, as `RateLimitStore` does with `axonia.rate-limit.store=memory`.

### Access tokens

Both client-credentials flows are Spring Security OAuth2 Client registrations, assembled by one kernel type, `ClientCredentialsAuthorization`.
None of the OAuth2 client's parts is a Spring bean, so Spring Security's own OAuth2 client configuration stays inert, and the token request's HTTP client can be customised apart from the API client.
The HTTP clients that call the protected APIs carry `OAuth2ClientHttpRequestInterceptor`.
An adapter makes its call and never sees a token.

- **Keycloak admin (Cloud).** One `ClientRegistration` for the `axonia-svc` service account, built in code from `KeycloakGroupsProperties` rather than from `spring.security.oauth2.client.*` properties, so no Boot auto-configuration reads it as a login client. `keycloakAdminRestClient` carries the interceptor. The nine Keycloak adapters lose their verbatim copies of `fetchServiceAccountToken()`, and the five helpers their `token` parameters.
- **Microsoft Graph (open core).** The token endpoint is per tenant, so a `ClientRegistrationRepository` builds the registration `entra:<aadTenantId>` on demand and each Graph call names it as a request attribute. `EntraGraphTokenSource` keeps only the consent probe, which deliberately mints an uncached token and reads the raw error body for `AADSTS700016`.

The interceptor resolves its principal from the security context by default, which for a client-credentials grant would mint and store one token per signed-in person.
Both interceptors therefore use a fixed principal, so one token serves every caller of a registration.

A 401 from the protected API removes the stored token through the interceptor's `authorizationFailureHandler`, so the next call mints a fresh one rather than replaying a token the server no longer accepts.
A 403 keeps the token: a role granted to the service account reaches the API when the token next renews.
Microsoft Graph adds one exception: when the consent check finds a tenant's consent granted, `EntraConsentProbe` drops that tenant's stored token through `ClientCredentialsAuthorization.forget`, so a permission an administrator has just consented to reaches the next Graph call instead of waiting out the rest of the token's hour.
The drop is per instance, like the store: another instance keeps its token until it renews.
The Entra token request is observed under the template `/{aadTenantId}/oauth2/v2.0/token`, as before, so no customer's tenant id reaches a metric or a span; the Keycloak token request is observed under its literal path, which names the deployment's own realm and no customer.
The clock skew, the margin before expiry at which a token is renewed, is 60 seconds for Keycloak's five-minute tokens and five minutes for Entra's hour-long ones.

### Client ID Metadata Documents

`HttpClientMetadataDocuments` caches a resolved document in Caffeine, keyed by `client_id`, with the lifetime the document's own response asked for, bounded.

- The lifetime is the response's `max-age`, clamped to between one minute and 24 hours. `no-store`, `no-cache` and `max-age=0` fall to the one-minute lower bound. A response with no `max-age` is kept for one hour. An unreadable `Cache-Control` or `max-age` makes the response stale (RFC 9111 section 4.2.1), so it falls to the one-minute bound.
- The directives of a shared cache, `private` and `s-maxage`, do not apply: axonia fetches the document for itself. `Age` and `Expires` are not read.
- `Cache-Control` is read by a parser of the RFC 9111 section 5.2 grammar, not by pattern matching: a comma-separated list of directives, names compared case-insensitively, arguments as tokens or quoted strings. A qualified `no-cache="Set-Cookie"` restricts only the named field and leaves the document cacheable. A repeated `max-age` makes the response stale (RFC 9111 section 4.2.1), and a `max-age` past 2^31 seconds is read as 2^31 (section 1.2.2).
- Only a `200` response is a document (section 5). A failed fetch, any other status, a non-JSON body and an invalid document are never stored. The next request fetches again.
- No document is served past its lifetime. A refetch that fails after an entry expires fails the authorization request.
- Concurrent resolutions of one `client_id` share one fetch, whether it succeeds or fails. The fetch runs on the first caller's thread, outside any lock of the cache.
- The body is read up to 5 KB, the size the specification recommends, and a longer body is an invalid document.

### Entra groups

`EntraDirectoryAdapter` checks that the Organization may read its tenant (`aadTenantId` present and `graphReadsAllowed()`) and only then asks a `GraphGroups` bean, whose `@Cacheable(cacheNames = "entra-groups", key = "#aadTenantId", sync = true)` method holds Graph's answer for five minutes.
The cache is keyed by tenant because Graph's answer depends on the tenant alone, and the ownership check stays outside the cache so a revoked proof takes effect at once.
The `CaffeineCacheManager` registers its caches explicitly and creates none on demand, so a cache name nobody registered fails the first call that names it instead of quietly caching with no bound, and callers name a cache through a constant on `CacheConfig`, so a misspelling does not compile.

### `RecentlySeen` and the in-memory rate-limit store

`RecentlySeen` is a Caffeine cache expiring each key one window after it was written, with `claim` an atomic `asMap().putIfAbsent`.
A `compute` that returns the existing value restarts the entry's write time in Caffeine, so a claim written that way would push a busy key's window forward on every losing call, and the key would never fall due again.
At its cap it evicts single entries rather than clearing the whole map.
It stays per instance: every caller is already safe to run twice, which is the property that let it be a debounce rather than a coordinator.

`InMemoryRateLimitStore` keeps its arithmetic, transcribed from the Lua script so the two stores make the same decision from the same state.
Its map and its once-a-minute sweep become a Caffeine cache whose `Expiry` drops each bucket the millisecond after its own `fullAt`, the in-memory counterpart of the script's `PEXPIRE`: Redis keeps a key through the millisecond its expiry names, and at `fullAt` itself the refill from the stored, rounded tokens can still fall short of capacity.
The cache holds at most 100,000 buckets, a bound the map never had.

## Context

The backend had grown five hand-rolled caches and one missing one.

`HttpClientMetadataDocuments` kept a `ConcurrentHashMap` capped at 256 entries, evicted the soonest-expiring entry by scanning the map, read `max-age` with a regular expression, cached every failure for five minutes, and served a lapsed document for up to a day when its refetch failed.
`EntraGraphTokenSource` and `EntraDirectoryAdapter` each kept an unbounded map with a hand-computed expiry, the second reading `Instant.now()` instead of the application's clock.
`RecentlySeen` cleared its whole map when it reached its cap, so every key became due at once.
`InMemoryRateLimitStore` kept an unbounded map with its own periodic sweep.
And nine Cloud Keycloak adapters each minted a fresh client-credentials token on every call, through nine verbatim copies of one method held apart by `CPD-OFF` markers.
The comment justifying the missing cache said provisioning was an infrequent admin operation; by the time of this decision, `SuccessionRecorder` and the session list called Keycloak per request, and `SuccessionRecorder` kept a negative memo largely to avoid the token round trip.

Each of these reimplemented eviction, expiry and concurrency that a library already gets right, and each did one of them subtly wrong: no bound, a whole-map clear, a check-then-act race that let concurrent callers all fetch, or a clock the tests could not step.

The Client ID Metadata Document cache was also out of line with its specification.
`draft-ietf-oauth-client-id-metadata-document-02` (2026-07-06), section 5.2, says the authorization server "SHOULD respect HTTP cache headers", "MAY define its own upper and/or lower bounds on an acceptable cache lifetime", and "MUST NOT cache error responses" or "documents which are invalid or malformed".
Section 5.1 says that when the fetch fails the server "SHOULD abort the authorization request".
Section 8.7 recommends reading at most 5 KB.
The MCP authorization specification repeats "SHOULD cache metadata respecting HTTP cache headers".
The five-minute failure cache broke a MUST, and stale-if-error contradicted section 5.1.
Stale-if-error had been justified by one failure mode: an upstream hiccup at the moment a real client's entry lapsed would refuse every consent for the next five minutes.
That failure mode was created by caching the failure, and it disappears with it: without a cached failure, a hiccup refuses one attempt and the next one fetches again.

The access tokens fell to a framework rather than to Caffeine because Spring Security's OAuth2 Client is the framework's cache for exactly this job.
It mints a token, keeps it, renews it before expiry with a configurable skew, and removes it on a 401, and it puts the header on the request so no adapter handles a token at all.
A Caffeine token source would have been our own code doing the same thing.

[[docs/adr/0020-rate-limit-state-is-shared-across-instances.md]] rejected Bucket4j on Redis for two reasons: its Lettuce module is compiled against a Lettuce major older than the one Spring Boot manages, and its Redis integrations spend compare-and-swap round trips under contention where one Lua script spends one.
Both still hold: Bucket4j's Redis integrations remain compare-and-swap based.
Moving only the in-memory store to Bucket4j would give the two stores two different algorithms and lose the parity `RedisRateLimitStoreTest` proves, so the in-memory store keeps its arithmetic and Caffeine replaces only its map and sweep.
ADR-0020 recorded that Caffeine left the build; it returns here for caching and bucket expiry, not as a rate-limit algorithm.

## Consequences

- No class in `backend/` declares a field map whose values carry their own expiry. `AvatarSyncService.inFlight`, which tracks work in progress and empties itself as each task ends, is not a cache and is unaffected.
- Every cache has a bound, and every expiry is driven by the application's `Clock`.
- Concurrent misses on one key share one load wherever Caffeine or `@Cacheable(sync = true)` sits in front of it.
- The Keycloak admin API sees one token request per token lifetime per instance instead of one per call, and the nine adapters no longer contain token code.
- A Client ID Metadata Document is fetched again after a failure on the very next attempt, is never served past its lifetime, and is never larger than 5 KB.
- Changing an Organization's `aadTenantId` shows the new tenant's groups at once instead of the old tenant's for up to five minutes.
- `RecentlySeen` reaching its cap no longer makes every key due at once.
- The in-memory rate-limit store has a bound and drops each full bucket when it fills rather than at the next sweep.
- The Self-hosted edition gains no Redis dependency: every new cache is in-process.

## Trade-offs

- **No single flight for tokens.** The OAuth2 client does not collapse concurrent first requests for a registration, so N calls racing a cold or just-expired token can mint up to N tokens once. Before this decision every Keycloak call minted one, so the worst case is still far below the old steady state, and it is accepted rather than wrapped in our own lock.
- **A one-minute floor overrides `no-store`.** The specification allows a lower bound, and the floor keeps one consent flow, which resolves the same document more than once, to one fetch. A client that changes its document sees the change within a minute.
- **A one-hour default replaces 24 hours.** A document served with no `max-age` is fetched more often than before. The hosts are operator-allowlisted and the fetch is small, and a client that changes its redirect URIs is no longer refused for up to a day.
- **A refetch failure after expiry refuses the consent.** This is the specification's behaviour, and the person can retry at once.
- **A 401 removes whatever token is stored.** The failure handler removes by registration, not by token value, so a 401 that answers a stale token can remove one another thread has just minted, which costs one more mint.
- **A 401 is not retried.** The failure handler removes the token, and the call that received the 401 still fails; the next call mints a fresh token. A retry would need the interceptor to replay the request body, and a 401 on a token the cache considered valid is rare enough to surface rather than hide.
  A Keycloak read that asks whether something exists answers "absent" only on a 404, so a refused token fails the call instead of answering for it, and a create that fails once it has written a provider, reconciling its mappers, linking it to the Organization, retiring old providers or verifying it, removes the providers that call created, never one whose create Keycloak refused with 409.
- **`Age` and `Expires` are not read.** A metadata document's freshness comes from `max-age` alone, which is what an origin server serving a static document sends. A document behind an intermediary cache may be held up to its `Age` longer than the origin meant, within the 24-hour bound.
- **Two caching styles.** Most caches use Caffeine directly and one uses `@Cacheable`. The split follows what each needs: per-entry expiry and atomic compute are not expressible through the cache abstraction, and the one fixed-lifetime memo is.
- **The Entra groups read holds a map lock.** With `sync = true`, the `CaffeineCacheManager` loads inside Caffeine's `compute`, so a tenant's Graph read, its token and every page, holds one bin of the underlying map, and another tenant that hashes to the same bin waits for it. The read is admin-only discovery over at most 256 tenants, so the wait is accepted in exchange for one Graph read per tenant at a time.
- **Special-use addresses are left to the host allowlist.** Section 8.6 asks a server not to fetch a metadata document from a special-use address. Only a host the operator listed is ever fetched, and a Self-hosted operator may list an agent on the company's own network, which a check of the address would refuse.
