# Roadmap: Knowing before the customer does

- **Status:** Exploring
- **Decision:** [[docs/adr/0035-telemetry-is-otlp-and-carries-opaque-ids-only]]
- **Stakeholders:** Whoever is on the end of the alert (primary) · every stakeholder indirectly, because none of them can report a failure the product cannot see
- **Theme:** Enterprise / platform
- **Date:** 2026-08-23

> **In flight.**
> The instrumentation has landed on every surface.
> The dashboard and the alert rules are the remaining half, and the privacy page has to name the recipient and its retention.

## Problem / Opportunity

When this was written, the only way to find out that axonia was broken was for somebody to say so.

The platform draws container graphs and streams stdout, and that was the whole of it.
A scheduler that stops firing produces no error, no log line, and no missing row anyone would look for.
The Worker retained no log, so a 500 at the edge left nothing behind once the request ended, and neither browser reported anything, so a white screen for a member was invisible.
Six classes in the whole backend used a logger, which meant "diagnose it afterwards" had almost nothing to diagnose with.

And a push to `main` is an unattended production deploy.
Between "CI went green" and "production is running that commit" there is no human, and afterwards there was no signal.

## Why it matters

The gap this closes is not a dashboard.
It is the interval between something breaking and anyone knowing, which today is bounded only by how patient a customer
is.

A company that considers using axonia asks what happens when it breaks at three in the morning.
"A member reports it" is not an answer, and a security review asks the next question as well: what leaves the building and who holds it.

The honest value is a shorter interval and a real answer to both questions, not an improvement anybody using the product
will notice.

## What shipped

Three producers, one protocol, one destination, and **zero new services to operate**.
That last part is a requirement rather than a preference: a monitoring stack self-hosted beside the product dies in
exactly the incident it was bought for.

**The backend exports all three signals over OTLP**, natively, with no collector, no `-javaagent` and no vendor SDK.
Traces, metrics and log records leave by push, so nothing new became reachable from outside and ADR-0018's posture is
untouched.
It is inert everywhere but production: DEV and the whole test suite export nothing and work offline.

**Six scheduled ticks acquired a deadman.**
Each one records a last-success gauge and a run counter under its own name, and every gauge is registered when the
process starts rather than on that sweep's first success, because a gauge that only appears after a success emits
nothing at all for a job that has never succeeded - silent for exactly the failure it exists to catch.

**Every outbound call the application's own code makes is counted**, with success, failure and latency, for Keycloak,
Entra, Paddle, chat webhooks, R2, Resend and avatar fetches.
When Resend starts refusing mail, that is now a line on a graph rather than the absence of a roundup nobody notices.

**Six product-usage counters** sit on the same page and the same time axis as the system ones: sign-ups, organizations
provisioned, communities created, sessions held, emails sent, checkouts completed.
A drop in sessions held and a spike in mail failures are usually one incident, and they only look like one when they
share an x-axis.

**Both Workers emit a span per request and retain their logs.**
`badGateway()` now says which of three outages it was, and that value comes from the Worker's own return rather than
from a header the origin could also write, so a Railway outage can no longer relabel itself as a misconfigured edge.

**Both browsers report**, through axonia's own origin rather than to a vendor host, which is what keeps
`connect-src 'self'` sufficient, keeps the credential out of the bundle, and keeps a content blocker from recognising a
telemetry vendor.
Faro loads after first paint, so the tuned landing page did not regress.

**One trace id spans the whole path**, from a click in the browser, through the Worker, and into the controller that
answered it.
That is what turns "a customer says it broke" into a single search.

**And the personal-data rule is enforced rather than intended.**
Every signal carries `organization_id` and an opaque user UUID and no other identifier, held there by an allowlist at
each exit and a test that fails the build.
The reasoning, and the two exposures that are accepted knowingly, are recorded in
[[docs/adr/0035-telemetry-is-otlp-and-carries-opaque-ids-only]].

## What was consciously left out

**Keycloak and Postgres instrumentation.**
Failures in either generally surface as backend errors anyway.
Keycloak's own metrics endpoint is the obvious follow-up on the day login failures or brute-force lockouts become a
question rather than a guess.

**Session replay.**
Not declined on cost.
A product whose whole personal-data posture is opaque ids only does not casually start recording what members do on
screen.

**Product analytics proper.**
The six counters and their dashboard row are in scope.
Funnels, cohorts, retention curves and per-organization usage breakdowns are not, and the reason is structural rather
than a matter of appetite: they need a per-tenant dimension that the cardinality rule deliberately keeps off metrics.
They belong in the product's own reporting, which already holds that data at a fidelity no counter could match.

**A bespoke dashboard estate.**
One hand-built page in two rows, plus Grafana's stock JVM and Spring Boot dashboards.
Building an estate is how observability projects die.

**High availability for telemetry.**
If the telemetry backend is down, axonia is blind and keeps serving.
That is the correct trade, not a gap.

## Owed by this work

**The Faro view name collapses to a path's first segment, and the cost is larger than that sounds.**
Against the real route table, depth-1 collapse folds roughly twenty-one authenticated routes into the single name
`/communities/*`: every section of every community, plus the whole settings subtree mounted under a community.
The back-office collapses the same way: its three `/organizations/:id...` routes become one name, leaving only the
roster at `/`, `/activity` and `/provision` telling themselves apart.
A signed-in session spends nearly all of its time under one name, and a signed-in session is the overwhelming majority,
so "errors by view" is close to a constant rather than a dimension.

The collapse itself is not the bug.
A raw pathname could not have shipped: `/invite/:code` is a route, and the join link a member is given is
`<origin>/invite/<code>`, so that pathname is a credential.
The collapse is safe by construction for every path that exists today, and stays safe for every path added tomorrow
right up until a top-level `/:something` route appears, which is the one shape it cannot see.

The fix is a router change rather than a telemetry one: lift the route tree into one `RouteObject[]` consumed by both
`useRoutes` and `matchRoutes(routes, location)`, so the matched pattern comes from the same array the router renders and
cannot drift from it, then replace each `:param` with `*`.
Depth survives, and no second table exists to forget.
That restructures a live router in an application whose routing was not what this work was about, so it was landed
rather than fixed, and it deserves its own change with its own review.

**No test fails when a tenant identifier becomes a metric label.**
ADR-0035's fourth decision is that `organization_id` never becomes a metric dimension, because a per-organization label
multiplies series by customer count and exhausts the free tier's ceiling silently, at which point metrics are dropped
with nobody told.
`UsageCounters` and `IntegrationMetrics` say so in their own javadoc, and that is the whole of the enforcement.
Alert 6 is the only backstop and it fires after the mistake rather than before it.
A source-scanning test in the shape `ScimIdNullnessGuardTest` already uses would close it.

**`POST /telemetry` is limited per client address, counted per Cloudflare location.**
The handler refuses a cross-origin `Origin` and caps the body, and deliberately does not refuse a missing `Origin`, because gating on the header's presence would silently drop telemetry from any client that omits one.
A non-browser client can therefore post, so the Worker's rate limiting binding, `TELEMETRY_LIMITER` in `edge/wrangler.toml`, answers `429` past 600 posts a minute from one address.
It fails open, because losing the limit is better than losing the telemetry.
A caller spread over many addresses is not stopped by it.

**Two comments still rest on a premise that was struck everywhere else.**
`RequestTelemetryFilter` and `AttributeAllowlist` both justify what they do by "this product puts member handles in
paths", and it does not: no route in either app carries a person handle.
The behaviour they describe is correct on the invite-code argument alone, which is what the documents were corrected to
say, so this is two sentences to bring into line rather than a defect.

**Browser telemetry carries no identity, and whether it should is undecided.**
Nothing in either SPA calls `faro.api.setUser`, so a Faro record joins to a backend span on nothing but a
`traceparent`, which a fetch-derived span carries and an uncaught render error does not.
Both Workers already filter a `user` object down to its id, so turning it on is one call.
It is left undone because putting a user identifier into browser telemetry is a personal-data decision that deserves
taking deliberately, alongside the privacy page, rather than as a side effect.

**The Worker's workspace has no duplication or lint gate.**

**The span-attribute guard is a sample, not a universal.**
`TelemetryPersonalDataGuardTest` fails the build when an emitted key is missing from `AttributeAllowlist`, but only for
the four routes it drives.
An attribute added on a path it does not exercise is dropped at export in silence, with the symptom being a panel
dimension nobody can explain.

## Success signal

The next production incident is found by an alert rather than by a message from a customer, and the trace it points at
answers what happened without anyone having to reproduce it.

Until Task 12 lands and something has actually paged, that is a claim rather than a result, which is why this item is
still in flight.
