# ADR-0035: Telemetry is OTLP, and carries opaque ids only

- **Status:** Accepted (its back office part no longer applies since ADR-0067)
- **Date:** 2026-08-24
- **Scope:** Repository-wide (the `axonia` monorepo)
- **Roadmap:** [[docs/roadmap/0067-knowing-before-the-customer-does.md]]

## Decision

Four decisions, written separately because each one is independently reversible.
Reversing any one of them leaves the other three standing.

### 1. Telemetry leaves over OTLP, and the destination is configuration rather than code

The backend exports traces, metrics and log records over OTLP/HTTP, configured entirely by property.
`spring-boot-starter-opentelemetry` and `micrometer-registry-otlp` do the work Boot already knows how to do, and
`opentelemetry-logback-appender-1.0` covers the one signal Boot does not auto-configure.
There is no OpenTelemetry Collector, no `-javaagent`, and no vendor SDK on the classpath.
Both Cloudflare Workers build OTLP/JSON by hand and POST it, for the same reason: one span shape does not justify a
third-party package inside the request path of every page load.

One environment variable names the credential on the backend, and three Wrangler secrets do it on each Worker.
`OTEL_EXPORTER_AUTH` is read by `application-PROD.properties`, which composes the three per-signal URLs from a literal
gateway endpoint because all three share a single OTLP gateway host that names no secret and does not change between
deploys; `OTEL_ENDPOINT` and `OTEL_AUTH` are read by `emitSpan`, and `FARO_COLLECTOR_URL` by `handleTelemetry`.
Nothing in the backend or in either Worker names Grafana, and moving to another OTLP endpoint is a change to those
variables and nothing else.

The browser is the one place that does name the vendor, and it is named honestly rather than worked around.
`@grafana/faro-web-sdk` and `@grafana/faro-web-tracing` are dependencies of `frontend/` and `backoffice/`, because Faro
does not speak OTLP and no OTLP browser SDK captures Web Vitals, uncaught errors and unhandled rejections in one piece
the way it does.
That is a bounded exception: it is a producer, not a destination, and it posts to a path on axonia's own origin.

### 2. Browser telemetry posts to axonia's own origin, never to a vendor host

Faro's collector URL is `new URL("/telemetry", location.origin).href` on both SPAs.
The Worker handles `POST /telemetry` itself, and the path is deliberately absent from `BACKEND_PATHS`, so it never
reaches Railway.
`handleTelemetry` scrubs the payload and forwards it to `FARO_COLLECTOR_URL` under `ctx.waitUntil`.

Four properties follow, and together they are why this beats posting to the vendor directly:

- Both Workers already ship `connect-src 'self'`, so no CSP edit is needed at all.
  A direct-to-vendor collector would have needed one in `edge/src/csp.ts` and `bo-edge/src/csp.ts`, which no gate
  outside those two Worker workspaces can see.
- The credential is a Wrangler secret and is never shipped to a browser.
- A content blocker sees a first-party path rather than a recognised telemetry host, so coverage does not silently
  collapse to a fraction.
- Scrubbing happens in one server-side place, rather than in a browser that cannot be trusted to have run it.

It also preserves ADR-0010's single-origin property, which that record treats as load-bearing rather than incidental.

### 3. The only identifiers of a tenant or a person on any signal are `organization_id` and an opaque user UUID

`RequestTelemetryFilter` stamps exactly two keys, onto the MDC and onto the current span: `organization_id`, the
Organization id, and `user_id`, the internal user UUID that `SubjectResolver` reads off the token's `sub`.
Neither is a name, an address, or anything a person could be recognised by outside axonia's own database.
No email address, display name, avatar URL, tag text, free-text body, query string, bearer token or IP address is
attached to any signal by axonia's own code.

That rule is held by an allowlist at each exit, and by a test that fails the build.

- **Spans.** `AttributeAllowlist.PERMITTED` names every attribute key permitted to leave the process, and
  `ScrubbingSpanFilter` drops everything else, plus every attribute of every span event.
  `SpanStatusScrubbingProcessor` blanks the description of an ERROR span status, which is the one carrier the filter
  cannot reach.
- **Log records.** The OTLP appender in `logback-spring.xml` is configured with
  `captureMdcAttributes=organization_id,user_id`, which is an allowlist rather than a passthrough: an unrelated MDC key
  added later cannot ride along.
- **Browser payloads.** `scrub()` in `edge/src/telemetry.ts` rebuilds the Faro payload against its own key allowlist,
  and collapses every absolute address to its origin plus a first-segment route.
  The forward builds its headers from scratch, so no header of the incoming request survives it and `CF-Connecting-IP`
  in particular is never attached or forwarded.
- **The build.** `TelemetryPersonalDataGuardTest` drives real requests through the real context, waits for four named
  routes to be exported, and asserts that no seeded sentinel identity reaches an exporter and that every emitted
  attribute key is on the allowlist.

An allowlist rather than a denylist, for the reason ADR-0023 gives for indexability: a field added next year is excluded
before anyone has to think about it, and publishing one is a deliberate edit to one file.

### 4. `organization_id` never becomes a metric label

It goes on traces and on log records, where cardinality is free.
It never becomes a dimension of a metric.
A per-organization label on request metrics multiplies series by customer count and by endpoint, and exhausts the metric
series ceiling silently, at which point metrics are dropped with nobody told.
The five meters this work adds are tagged accordingly, and each one carries only what it needs:

| Meter | Tags |
| --- | --- |
| `axonia.sweep.runs` | `sweep`, `outcome` |
| `axonia.sweep.last.success.seconds` | `sweep` |
| `axonia.integration.calls` | `integration`, `outcome` |
| `axonia.integration.latency` | `integration` |
| `axonia.usage.events` | `event` |

The two that carry no `outcome` are the ones an alert rule reads most, so the absence matters in practice: a deadman
query written as `axonia_sweep_last_success_seconds{sweep="billing-collection", outcome="success"}` matches nothing.

Those five are what this work adds, and they are not the whole cardinality account.
Spring Boot and Spring Framework register meters of their own that this decision also governs, and one of them breaks
the rule as shipped: `http.client.requests` covers every `RestClient` built from the auto-configured builder, and
`DefaultClientRequestObservationConvention` tags it with the raw host that was called, as a low-cardinality key value,
under `client.name`.
One of those clients posts to webhook URLs a customer configured, and the Teams host shape varies per tenant, so the
tag grows without bound.
`HttpClientMetricsConfig` registers a `MeterFilter` that keeps the hosts this repository names and rewrites every
other host to a single `other`.
It rewrites that one tag and nothing else, so a folded series still carries `status`, `outcome`, `method`, `exception`
and `uri`, and an alert written against any of those still matches a call to a tenant-configured host.
Boot's `max-uri-tags` ceiling does not cover `client.name`: that bounds `uri`.

Every other auto-instrumented meter that was looked at is bounded by the values it can carry: `http.server.requests`
(`uri` is the templated route, and both the server and client `uri` tags are capped at 100 values by Boot's own
filter), the JVM, process and Logback binders, the three Hikari pools, the task executors, Spring Security's
observations, and `tasks.scheduled.execution`.
That list is what was checked rather than everything that exists, so a meter appearing from a dependency upgrade is
unexamined until somebody examines it, and alert 6 is what notices.
`axonia.rate_limit` is a sixth meter this application defines, tagged `limiter` and `outcome`, bounded the same way
`axonia.integration.calls` is: by a literal name at each `RateLimiters.create` call site.

## Context

axonia is live at `axonia.dev` and a push to `main` is an unattended production deploy.
Before this work the only production signal was the platform's container graphs, its stdout stream, and somebody
saying something was broken.
The scheduled ticks ran with nothing watching them.
Neither Worker declared `[observability]`, so a 500 at the edge left nothing behind once the request ended.
Neither SPA reported anything, so a white screen was invisible.

Three constraints shaped the answer more than the choice of vendor did.

**No new service to operate.**
A monitoring stack self-hosted beside the product dies in exactly the incident it was bought for.
Everything here is an exporter inside a process that already exists.

**Telemetry may never be the reason a request fails.**
Export is asynchronous and bounded on every surface, the Workers forward under `ctx.waitUntil`, and `emitSpan`'s call
site wraps it in its own `try`/`catch` because a response that has already been built must not become an error page.

**The personal-data rule needed enforcement, not a convention.**
The failure mode is silent: an address lands in a span attribute, nothing breaks, and it surfaces during a customer's
security review.
ADR-0017's `PersonalDataFootprintTest` guards tables, and a span is not a table, so that gate is structurally blind to
this entire surface.

## Consequences

- **ADR-0017's footprint gate does not cover telemetry at all, and `TelemetryPersonalDataGuardTest` is what does.**
  The footprint gate reasons about columns in the schema.
  Telemetry has no schema, so nothing about adding a span attribute or an MDC key trips it.
  The guard test is the only build failure standing between an attribute and a third-party backend, and it is a sample
  rather than a universal: it drives four routes, so it cannot see a key that only some untested request emits.
  That is why the filter defaults to dropping rather than to keeping.

- **A hand-registered `SpanProcessor` bean would bypass the scrubber entirely, and an assertion on the context's bean
  names is what stops it.**
  There are two real routes.
  Boot's `spanProcessors(ObjectProvider<SpanProcessor>)` collects every such bean into its composite, and
  `otelSpanProcessor` is `@ConditionalOnMissingBean`, so a hand-declared `BatchSpanProcessor` replaces Boot's composite
  outright.
  That is the shape most "add a debug exporter" snippets take.
  `TelemetryPersonalDataGuardTest.nothingElseRegistersASpanProcessor` asserts the context holds exactly
  `otelSpanProcessor` and `spanStatusScrubbingProcessor`, so adding a third is a build failure and the fix is to justify
  it.

- **Adding a span attribute is an edit to `AttributeAllowlist`, and nothing else will remind anyone.**
  A new attribute that is not on that list is dropped at export, silently and correctly.
  The symptom is a panel with an empty dimension, not an error.

- **The cardinality rule is documented, not gated.**
  No test fails when a metric gains an `organization_id` tag.
  `UsageCounters` and `IntegrationMetrics` say so in their own javadoc, and alert 6 in the runbook is the backstop:
  it watches the active-series count rather than the mistake that would raise it.

- **Boot's own OTLP property names are load-bearing and were not obvious.**
  `management.opentelemetry.tracing.export.enabled` does not exist in Boot 4.1.0.
  The switches that work are `management.tracing.export.otlp.enabled`, `management.otlp.metrics.export.enabled` and
  `management.logging.export.otlp.enabled`, all three bound to `axonia.telemetry.enabled`, which defaults to `false`.
  DEV and the whole test suite therefore export nothing and work offline.

- **`logback-spring.xml` exists, so Boot's default logging setup does not.**
  Declaring the file replaces it, which is why `defaults.xml` is included and why the console appender is spelled out
  per profile.
  Including Boot's own `console-appender.xml` would have made `logging.structured.format.console` inert, so PROD would
  have asked for ECS JSON and kept getting the human pattern.

- **`edge/src/telemetry.ts` and `bo-edge/src/telemetry.ts` are one file kept in two places by hand.**
  `jscpd` is configured per workspace, in `frontend/` and `backoffice/` only, and neither Worker workspace runs it or
  any linter at all.
  A divergence between the two is invisible to every gate.
  Today they differ on exactly one line, the `service.name` resource attribute.

## Trade-offs

- **A third party now holds a record of how every request behaved.**
  Which tenant called which route, when, how long it took, and whether it failed, for every request axonia serves.
  That is the point of the feature and it is also a real transfer.
  It is why the destination is pinned to the EU region and why a Data Processing Agreement is a precondition rather than
  a formality.

- **Erasure there is retention expiry, not deletion.**
  A user UUID cannot be surgically removed from a telemetry backend.
  What actually happens is that the records age out on their own schedule, and erasure elsewhere does not shorten it.
  That is stated as what happens rather than implied to be deletion, and it is what the privacy page has
  to say.

- **If the telemetry backend is down, axonia is blind and keeps serving.**
  There is no high availability for telemetry and no queue that survives it.
  A failed export drops.
  The alternative, blocking or buffering a request path on a third party's availability, is worse in exactly the
  incident that matters, so this is the correct trade rather than a limitation.

- **An exception's own message and stack trace reach the log signal unscrubbed, and deliberately.**
  `RequestTelemetryFilter` logs an escaping exception at ERROR with the throwable attached, and the OTLP appender ships
  the message and the stack with it.
  A framework exception can carry a customer value inside its message: a `DuplicateKeyException` off `identity_user`
  embeds Postgres' own `Key (organization_id, email)=(...)` text.
  The span carrying the same text is scrubbed, on both the event and the status description, so this is a log-only
  exposure and a knowing one.
  An exception logged without its message and its stack cannot answer "why did it fail", which is half of what this
  feature exists for.
  A regex denylist over log text would contradict the allowlist principle everywhere else in this record, would still
  fail to recognise a display name, and would make the message untrustworthy without making it safe.
  What axonia itself deliberately attaches to a log record stays exactly the templated route, the organization id and
  the user id; what a third party's exception says about itself is accepted as-is.

- **The status half of the scrub is coupled to `ExtendedSpanProcessor`, an OpenTelemetry internal API.**
  `SpanStatusScrubbingProcessor` implements `io.opentelemetry.sdk.trace.internal.ExtendedSpanProcessor`, whose javadoc
  says the API may change.
  It is the only seam that works: `onEnding` is the last window in which the status description both exists and is
  still writable, because `SdkSpan.endInternal` sets `ENDED` before calling `onEnd` and every mutator is then refused.
  A rename or removal is a compile error, which is loud, and a change in when `onEnding` fires is asserted against a
  real exporter by `SpanStatusScrubbingProcessorTest`.
  The stable-API alternative, a `BeanPostProcessor` wrapping every exporter bean, is structurally weaker: it is bypassed
  by a hand-added exporter exactly as this is by a hand-added processor, and it moves the scrub outside the SDK so a
  second-level processor still sees raw data.
  Accepted knowingly, with one method on one class to swap if it ever breaks.

- **Two scrubbing seams exist where one would be clearer.**
  No single SDK mutation window admits both jobs.
  No span API can remove an attribute, so the attribute half has to run at export time on Micrometer's `FinishedSpan`;
  `FinishedSpan` has no status accessor at all, so the status half has to run inside the SDK before the span ends.
  A wrapping `SpanExporter` would reach both at once and was rejected on reach rather than on timing: a `SpanFilter`
  bean is applied automatically to every exporter in the context, whereas a wrapping exporter covers only the ones
  something remembered to wrap.

- **The browser bundle carries a vendor SDK, loaded late.**
  Faro with web-tracing is roughly 40 to 60 kB gzipped and loads once the main thread first goes idle, or after two
  seconds where `requestIdleCallback` does not exist.
  The accepted cost is losing telemetry for errors in the first few hundred milliseconds of a page's life, in exchange
  for not regressing LCP on a landing page that has been tuned.
  Faro core without tracing would be a fraction of the size and would break the browser-to-backend trace spine, which is
  most of the value; it was considered and rejected.
