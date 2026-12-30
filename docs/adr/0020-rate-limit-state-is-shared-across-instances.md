# ADR-0020: Rate-limit state is shared across instances

- **Status:** Accepted
- **Date:** 2026-07-30
- **Scope:** Repository-wide (the `axonia` monorepo)
- **Roadmap:** [[docs/roadmap/0043-rate-limits-that-are-actually-per-client.md]]
- **References:** [[docs/adr/0018-the-origin-is-reachable-only-through-our-edge.md]] · [[docs/adr/0002-hexagonal-architecture-with-ddd.md]]

## Decision

**Every rate-limit bucket lives in one Redis shared by every instance, and the token-bucket algorithm is ours rather than a library's.**

`dev.axonia.shared.api.ratelimit.RateLimiter` holds no state.
It reads through the `RateLimitStore` port, whose single production adapter, `dev.axonia.shared.adapter.out.ratelimit.RedisRateLimitStore`, runs one Lua script per decision through Spring Data Redis:

```
ratelimit:<limiter>:<key>   ->   hash { tokens, at }, PEXPIREd to its own refill time
```

The script refills lazily at `capacity / window` per millisecond, spends a token if one exists, and returns a single integer: `0` for allowed, otherwise the milliseconds until a token exists.
A single integer is unambiguous because the refusal branch takes `math.ceil` of a strictly positive quantity and therefore always returns at least 1.
Atomicity comes from Redis executing Lua single-threaded, so a hot key costs one round trip rather than a compare-and-swap retry loop.

`now` is passed in from the application's `Clock` as `ARGV[3]` and never read with `redis.call('TIME')`.
`TIME` is non-deterministic and unsafe to replicate, and passing the clock in is also what lets the tests step time.

**Keys are namespaced by their limiter, and the name may not contain a colon.**
This is load-bearing rather than tidy.
Each limiter previously owned a private in-memory map, so one client address was a separate bucket in each of the four.
In one shared keyspace an un-namespaced key would let a scripted MCP authentication-failure flood spend that same address's impersonation-redeem budget, which is precisely the cross-contamination [[docs/roadmap/0043-rate-limits-that-are-actually-per-client.md]] existed to remove.
Colons rather than braces: `{}` is Redis Cluster hash-tag syntax, so `ratelimit:{mcp-calls}:...` would silently make the limiter name the shard key.

## Why Redis, when roadmap 0043 rejected sharing

0043 shipped the per-instance limiter knowingly and recorded why:

> That is recorded honestly rather than solved, because the natural fix puts a database round trip on the anonymous authentication-failure path, which would turn a flood into write load: a limiter that amplifies the attack it guards.

That objection is correct, and it is an objection to **Postgres**, not to sharing.
The path it protects is the one an unauthenticated attacker can drive at will, and making each attempt a durable write to the transactional database that serves every other request would indeed have made the guard rail into an amplifier.

A token-bucket check against an in-memory store on the project's private network is not that thing.
It is one round trip, no durability, no fsync, no shared buffer pool, no contention with application queries, and it is bounded by an eviction policy rather than by disk.
The distinction is the whole reason this became solvable without revisiting the conclusion 0043 reached.

## Why not Bucket4j on a Redis backend

The smaller-looking change was to swap `bucket4j-caffeine` for `bucket4j-lettuce` and keep everything else. It was rejected on two independent grounds.

**A version coupling that cannot be designed away.**
`com.bucket4j:bucket4j_jdk17-lettuce:8.19.0` declares `io.lettuce:lettuce-core:6.1.8.RELEASE` at `provided` scope.
Spring Boot 4.1.0 manages Lettuce `7.5.2.RELEASE`.
`provided` means the jar is compiled against 6.1.8 and runs against whatever the classpath supplies, so the application would run a library built for one Lettuce major on the next one.
It happens to work today, which is worse than failing: the failure mode is a future patch bump rather than a build error.

**We used one feature of it.**
The product's entire usage was a single-bandwidth token bucket with greedy refill plus a wait hint.
That is roughly twenty lines of Lua.
Against those twenty lines the dependency brought a compare-and-swap protocol costing extra round trips under contention, an opaque serialization format inside Redis, and an abstraction stack (`ProxyManager`, `BucketConfiguration`, `ConsumptionProbe`, `ExpirationAfterWriteStrategy`, and a `TimeMeter` shim over the injected `Clock`) supporting cases this product does not have.

Writing the script ourselves also removes the coupling rather than testing around it.
Execution goes through Spring Data Redis's `RedisTemplate.execute(RedisScript, keys, args)`, which owns the `EVALSHA`/`NOSCRIPT` handling, so no application code touches a raw Lettuce type and Lettuce's version is Spring Boot's problem rather than ours.

`bucket4j_jdk17-core`, `bucket4j_jdk17-caffeine` and `caffeine` are gone from the build.

## Redis is a soft dependency: fail open, fast, and loudly

**An unreachable Redis allows the call.**

This is a deliberate trade rather than an oversight, and it is stated here so nobody has to infer it.
What is given up is real: while Redis is unavailable, the product has no rate limiting at all.

It is the right trade for these four budgets specifically.
They are abuse backstops, not security controls.
The operator's support session, removed since (ADR-0067), did not rely on a budget for its safety; the MCP authentication-failure budget caps log spam and scripted noise.
Refusing traffic because Redis restarted would convert a dependency added for correctness into a new single point of failure on `/mcp` and on the impersonation handoff.

Fail-open is not sufficient on its own, and two properties of the implementation are not optional.

**It must also fail fast.**
`spring.data.redis.timeout` is 250ms.
A refused connection fails in about a millisecond, but a *hung* Redis would otherwise cost Lettuce's default on every request before allowing it.

**It must not re-dial into a wall.**
After three consecutive failures `RedisRateLimitStore` stops calling Redis for 30 seconds.
An outage therefore costs the timeout once rather than once per request.

**It must be visible.**
Every such decision increments `axonia.rate_limit{outcome="degraded"}` and logs one WARN naming the limiter and the key.
`GET /ops/diagnostics/rate-limits` reports `degraded` beside `allowed` and `refused`, so an operator can tell "nothing was refused" apart from "nothing was enforced".
A guard rail that is known to be down is much better than one that has quietly stopped guarding.

One failure is deliberately **not** tolerated.
A null script reply is impossible unless the script itself is wrong, so it raises `IllegalStateException` rather than degrading.
Swallowing it would read as "allowed" forever and hide the defect.

**Redis does contribute to `/actuator/health`, and that is correct.**

An unreachable Redis is a real fault, and the aggregate health endpoint exists to say so, exactly as it would for a failing database or a failing disk.
Suppressing the contributor would have made the endpoint report green through a genuine dependency failure, which is worth less than having no health endpoint at all.

What the product *tolerates* and what it *reports* are separate concerns, and conflating them was the mistake worth recording here.
The limiter fails open, so an unreachable Redis does not stop the product serving traffic.
That is a reason to keep serving; it is not a reason to claim nothing is wrong.

**The probe groups are what must not move.**
Railway's healthcheck calls `/actuator/health/readiness`, which asks whether this instance can serve traffic rather than whether every dependency is healthy.
Its group holds only `readinessState`, so a Redis outage leaves readiness UP and nothing pulls a serving backend out of rotation.
`management.endpoint.health.probes.enabled=true` therefore moved from `application-PROD.properties` into `application.properties`: the probe contract now exists in DEV and in the test suite too, rather than only in the one environment where it could not be tested.

Both halves are pinned by tests, and pinned against a real outage rather than a simulated one, because the suite already runs with Redis pointed at a dead port:

- `HealthEndpointTest.theAggregateReportsDownWhenADependencyIsUnreachable` asserts the aggregate is 503 / `DOWN`. It remains the authentication test it was originally written as, since a 401 or 403 fails it too.
- `HealthEndpointTest.readinessStaysUpBecauseItAnswersWhetherThisInstanceCanServeTraffic` asserts readiness is 200 / `UP`. Widening the readiness group to include the aggregate's contributors fails here.
- `EdgeGateInstalledTest.exemptsEveryHealthPathFromTheGateWhateverTheirVerdict` asserts the gate refuses none of the three exempt paths. The gate's responsibility is reachability, not verdict, so it checks "not 403" rather than 200.

**A wrong turn worth recording.**
This ADR first specified `management.health.redis.enabled=false`, on the reasoning that a Redis blip would otherwise make Railway restart a healthy backend.
That reasoning depended on the platform probing the aggregate, which nothing in this repository establishes: there is no `railway.json`, `railway.toml`, `nixpacks.toml` or `Procfile`, only a comment naming a path, and `EdgeGateFilter` exempting all three health paths reads as hedging rather than knowledge.
The platform probes readiness, so the restart never could have happened, and the suppression bought nothing while costing the endpoint its honesty.
The lesson generalises past Redis: suppress a health contributor only when the thing it reports on is genuinely not a fault, never to keep an endpoint green.

## The configuration hazard that fail-open creates

[[docs/adr/0018-the-origin-is-reachable-only-through-our-edge.md]] records that the configuration binder does **not** fail on an unresolved `${...}`; it binds the placeholder's own text as the value.
For most settings that produces a loud failure shortly afterwards.

Combined with fail-open it would not.
A PROD deployment with `REDIS_URL` unset would boot cleanly, dial a host literally named `${REDIS_URL}`, fail every call, allow every request forever, and report itself healthy while enforcing nothing.
This is the one configuration mistake that fail-open converts from an outage into a silent absence of the guard rail.

`dev.axonia.shared.configuration.RedisUrl` therefore rejects a bound URL containing `${` at boot, the same way `EdgeProperties` rejects an unresolved edge secret.
`application-PROD.properties` binds `spring.data.redis.url=${REDIS_URL}` with no default, so there is nothing to silently fall back to.

## Consequences

**Horizontal scaling no longer multiplies the limits.**
This was the point. Two replicas now spend one budget.

**Redis is a new deployment dependency.**
`backend/redis/` carries its `Dockerfile` and `redis.conf` in the repository rather than in a platform dashboard, because the settings that make Redis correct as a rate-limit store are exactly the ones a general-purpose template gets wrong: an LRU-bounded keyspace for attacker-chosen keys, no persistence for disposable state, and an IPv6 listener for Railway's private network.
The image is pinned to the minor, `redis:8.8-alpine`, for the reason `backend/keycloak/Dockerfile` gives about Keycloak: dev and prod on the same minor avoids untested drift, and `latest` would let a rebuild change major with nothing in the history recording it.

**The keyspace bound moved out of Java.**
`RateLimiter.MAX_TRACKED_KEYS` is gone. Its job is now done by the per-key `PEXPIRE` plus `maxmemory-policy allkeys-lru`, which makes those two settings load-bearing rather than tuning.

**One test class needs Docker.**
The arithmetic lives in Lua, so `RedisRateLimitStoreTest` proves it against a real Redis, including the case no in-process test can show: a second store instance observing the first one's consumption.
Every other test uses a counting fake through the port, which is what the port is for.

## Known next gap

**The Micrometer counters are still per instance.**
This decision makes *enforcement* cluster-wide; it does not make *observability* cluster-wide.
`RateLimitCounters` reads the in-process meter registry, so with more than one replica `/ops/diagnostics/rate-limits` reports whichever instance served that request rather than the fleet.

That is recorded here rather than solved, the same way 0043 recorded the gap this ADR closes.
Fixing it means a second Redis write on every request including the allowed path, and reworking the diagnostics read away from the meter registry, which is a larger change than the one this ADR makes and is not needed while the product runs a single replica.
