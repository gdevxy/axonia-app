# ADR-0018: The origin is reachable only through our edge

- **Status:** Accepted (amended 2026-08-28, 2026-08-30 and 2026-09-30, see Amendments; its back office part no longer applies since ADR-0067)
- **Date:** 2026-07-30
- **Scope:** Repository-wide (the `axonia` monorepo)
- **Roadmap:** [[docs/roadmap/0043-rate-limits-that-are-actually-per-client.md]]
- **References:** [[docs/adr/0010-production-deployment-topology.md]]

## Decision

**The backend refuses any request that did not arrive through one of our Cloudflare Workers.**

`EdgeGateFilter` runs at `Ordered.HIGHEST_PRECEDENCE`, ahead of every Spring Security chain.
It compares the `X-Axonia-Edge-Auth` header against each entry of `axonia.edge.shared-secrets` with `MessageDigest.isEqual`, without an early exit, and refuses anything that matches none of them with a bare `403` in `application/problem+json` that names no reason.
There is exactly one exemption, and it is an exact-match set of three paths rather than a prefix: `/actuator/health`, `/actuator/health/liveness`, `/actuator/health/readiness`.
A prefix test would have exempted `/actuator/health/../../axonia/communities`, because `getRequestURI()` returns the verbatim request line rather than the normalized servlet path.

Both Workers, `edge/` (serving `axonia.dev`) and `bo-edge/` (serving `bo.axonia.dev`), build a mutable copy of the inbound headers before forwarding and set two headers of their own.

```
X-Axonia-Client-Ip:  the inbound CF-Connecting-IP
X-Axonia-Edge-Auth:  the shared secret
```

Both names are deleted from the copy before they are set, and `Headers.set` replaces rather than appends, so a caller-supplied stamp never survives the hop.
The secret is a Wrangler secret binding, never a `[vars]` entry.

**Rate limiting keys on the stamped address, never on `X-Forwarded-For`.**
`dev.axonia.shared.api.web.ClientAddress` reads `X-Axonia-Client-Ip` and falls back to `getRemoteAddr()` with a WARN.
No `server.forward-headers-strategy` is set anywhere in the repository, and none should be.

Enforcement is a property, `axonia.edge.gate-enabled`, so the gate can ship one release ahead of being switched on.
`application.properties` sets it `false`, `application-DEV.properties` and `application-PROD.properties` both set it `true`.
All three are checked-in lines rather than environment variables, so none of them can silently go missing.

## Context

Two of the product's four rate limiters claimed to be per-client and were not.
`PersonalTokenAuthenticationFilter` and `ImpersonationController` both keyed on `HttpServletRequest.getRemoteAddr()`, and with no forwarded-header handling configured the application saw the proxy rather than the caller.
Every caller in the world therefore shared one bucket, which inverts what a rate limit is for: instead of containing one bad actor it lets that actor spend everybody else's budget.

That had already cost a real guard rail.
Roadmap 0039 wanted the impersonation redeem budget at 10 per minute and settled for 60, specifically because a tight shared budget would have let a scripted flood from anywhere lock every operator out of starting a support session.

The fix is to make the application read the caller's real address.
Doing that safely is what this decision is about, because every way of learning the caller's address is a header, and a header is only worth as much as the guarantee that the caller did not write it.

**The origin is publicly reachable, and [[docs/adr/0010-production-deployment-topology.md]] said so on purpose.**
A Cloudflare Worker runs outside Railway and cannot reach Railway's private network, so the Worker calls the backend over a public `*.up.railway.app` hostname.
ADR-0010 recorded this as accepted rather than pretending it away, and its reasoning was sound for what the system did at the time: `/axonia/**` requires a Bearer JWT whichever origin the request arrives on, and row-level security enforces tenant isolation beneath that, so a direct caller gained nothing by skipping the Worker.

That stops being true the moment the application believes a header.
A direct caller who knows the hostname could stamp any address it liked and pick its own rate-limit bucket per request, which is not a shared budget but an unlimited one.
A soft fallback, trusting the stamp when present and the socket otherwise, would have left exactly that bypass open.
This ADR does not supersede ADR-0010; the topology it describes is unchanged.
It closes the one property of that topology that the new behaviour could not tolerate.

**`X-Forwarded-For` was rejected because it would have been strictly worse than the bug it replaced.**
Cloudflare **appends** to a caller-supplied `X-Forwarded-For` rather than replacing it.
A caller who sends `X-Forwarded-For: 1.2.3.4` arrives at the origin as `1.2.3.4, <real address>`.
Spring's `framework` strategy is backed by `ForwardedHeaderFilter`, which reads the **leftmost** entry.
The rate-limit key would therefore have been a value the attacker chooses per request: unlimited budget by rotation, dressed up as a fix.

**A trusted-proxy list was rejected because the list cannot be written.**
The `native` strategy, backed by Tomcat's `RemoteIpValve`, takes the rightmost untrusted entry and is correct only when the trusted-proxy set is accurate.
The set of Cloudflare and Railway egress addresses in front of this application is neither knowable from this repository nor stable over time, and Railway's own router appends to `X-Forwarded-For` a second time after Cloudflare has.
A shared secret needs no knowledge of the network at all: it proves the request passed through code we wrote, which is the actual property we want.

**The gate is safe only because nothing legitimate arrives any other way, and that was audited rather than assumed.**
The backend contains zero `sendRedirect` and zero `RedirectView`, so it is never a redirect target.
Authentication redirects run between the browser and `login.axonia.dev`, which is DNS-only, and land back on `axonia.dev`.
Keycloak never calls the backend: the realm declares no event listeners and no webhooks.

| Caller | URL it uses | Through a Worker |
| --- | --- | --- |
| SPA | `/axonia/**`, `/public/**` on `axonia.dev` | yes |
| Back-office | `/ops/**` on `bo.axonia.dev` | yes, `bo-edge` |
| MCP agents | `frontend/src/features/agent/domain/mcp.ts`, `window.location.origin` + `/mcp` | yes |
| SCIM provisioning | `frontend/src/features/admin/ui/DirectorySyncPage.tsx`, `${VITE_API_BASE_URL}/scim/v2` | yes |
| CI provisioning, removed since | `/ops/**` | yes |
| Operator support session, removed since (ADR-0067) | `/axonia/**` on `axonia.dev` | yes |
| Railway health probe | `/actuator/health`, service-internal | **no** |

One caller, one exemption.
If a future integration needs to reach the origin without a browser in front of it, it either goes through a Worker or this table gains a row and this ADR gains a successor.

## Consequences

- **The client address becomes trustworthy, and per-client rate limits become real.**
  The impersonation redeem budget returns to roadmap 0039's original 10 per minute, and MCP authentication failures rise from 10 to 30 because a real per-address key puts a NATed enterprise's whole agent fleet in one bucket.
  Every refusal now logs one WARN naming the limiter and the key, because the counters say a limit was hit and only the log says who hit it.
  `ClientAddress`'s socket fallback survives for tests, not for the health probe: all three of its callers sit on gated paths, and the exempt probe never reaches a limiter.
  In production the fallback means the edge stopped stamping.

- **The secret is a list, so it can be rotated without an outage.**
  `axonia.edge.shared-secrets` accepts several values at once so a rotation has a window where both the outgoing and the incoming secret are honoured: add the new one, deploy the backend, set the new one on the edge, verify, then drop the old one and deploy again.

- **The stamp ships before the enforcement.**
  The deploy pipeline gives no ordering guarantee between the backend and the Worker, so shipping both in one release would open a window in which the backend refuses every request the Worker has not yet learned to stamp.
  `axonia.edge.gate-enabled` exists so that the stamp is live everywhere before the gate is on.

- **A health check says nothing about the gate.**
  The health probe is exempt, so a backend whose secret does not match the edge's is healthy to the platform while it refuses requests with a `403`.
  A check of the gate has to go through the edge.

- **Local development stamps too, deliberately.**
  A component whose failure mode is a total outage must not be exercised for the first time in production, so both dev proxies play the Workers' part: `frontend/vite.config.ts` stands in for `edge/` and `backoffice/vite.config.ts` stands in for `bo-edge/`.
  Each sets `X-Axonia-Client-Ip` from `req.socket.remoteAddress` and `X-Axonia-Edge-Auth` to the checked-in constant `local-dev-edge-secret`.
  Every front end that reaches the backend needs its own stamping proxy: the back-office is a separate deployable with a separate dev server, and it was missed on the first pass precisely because this list only named the frontend.
  That constant protects nothing and is not meant to.
  A direct call to `:8080` for debugging, and any local script that curls the backend, now needs one extra header.

  ```
  curl -H 'X-Axonia-Edge-Auth: local-dev-edge-secret' localhost:8080/axonia/communities
  ```

- **`/actuator` is unreachable from outside.**
  The Worker does not proxy it, and the gate closes the direct route.

- **A missing PROD secret is caught by validation, not by placeholder resolution, and the difference matters.**
  `application-PROD.properties` sets `axonia.edge.shared-secrets=${AXONIA_EDGE_SHARED_SECRET}` with no default so a PROD boot can never inherit the local constant.
  The placeholder alone is not the safety net.
  `ConfigurationPropertiesBinder` resolves with `ignoreUnresolvablePlaceholders = true`, so an unresolved `${...}` does not fail the boot: it binds as its own literal text.
  Without a further check, a deploy with `AXONIA_EDGE_SHARED_SECRET` unset would have come up with a live gate whose single accepted secret was the string `${AXONIA_EDGE_SHARED_SECRET}`, which is committed in this repository.
  The actual defence is element-level validation on `EdgeProperties`, and it covers each way the variable can be fumbled rather than only the missing case.

  ```java
  @NotEmpty List<@NotBlank @Pattern(regexp = "(?!.*\\$\\{).*",
      message = "must be a resolved value, not an unresolved property placeholder") String> sharedSecrets
  ```

  An absent variable leaves the literal placeholder, which `@Pattern` rejects.
  An empty variable binds to an empty list, which `@NotEmpty` rejects.
  A value of ordinary spaces disappears before validation, because the binder trims with `String.trim()`, and is caught by `@NotEmpty` as well; a wider Unicode space, the kind that rides along in a secret pasted out of a document, survives the trim and is caught by `@NotBlank`.
  The general rule to carry away: **a `${...}` with no default buys nothing on its own, and any property that must not be missing needs a constraint on the bound value.**

- **Every other required secret needs the same constraint.**
  The object store's credentials follow it, recorded in the amendment of 2026-09-30 below.

## Trade-offs

**We accept that one shared secret is now a single point of failure for the entire product.**
Before this change, a Worker misconfiguration took down whatever route it broke.
Now a mismatch between the Workers' `EDGE_SHARED_SECRET` and the backend's `axonia.edge.shared-secrets` takes down every route at once.
The rotation list and the separate switch for the gate keep the ways of reaching that state few.
The residual risk is the price of a trustworthy client address.

**We accept a secret rather than proof of origin.**
A shared secret in a header is bearer authentication: anyone who obtains it can impersonate the edge, and it travels on every request.
It travels only over TLS between Cloudflare and Railway, it is a Wrangler secret binding on one side and a deployment variable on the other, and it never reaches a log line or a response body.
Mutual TLS would be stronger and neither platform makes it cheap to run.
Rotation is the mitigation.

**We accept that this makes the local and CI request path slightly less like a bare HTTP call.**
Every direct `curl` at the backend now needs a header, and every new Spring context that boots the gate needs a secret to bind.
The alternative was a component exercised for the first time in production, which for a component whose failure mode is a total outage is not an alternative at all.

## Amendments

- **Amended 2026-08-28 and 2026-08-30, the CI provisioning caller.**
  The caller table's CI provisioning row first moved to the back office's hostname and then went away with the workflow it named: the back office provisioned Organizations through the same endpoints.
  The decision this ADR records is unchanged, because one fewer caller cannot make the origin more reachable.

- **Amended 2026-09-30, the object store credentials.**
  `app.media.s3.access-key` and `app.media.s3.secret-key` follow the rule above: `MediaStorageProperties` constrains what they bind to, so a deploy with either variable unset refuses to boot.
  `ProductionMediaStorageTest.refusesToBootWithoutTheCredentials` pins it.
