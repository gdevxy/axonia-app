# ADR-0025: Every response carries a content security policy

- **Status:** Accepted (amended 2026-10-01, see Amendments; its back office part no longer applies since ADR-0067)
- **Date:** 2026-07-31
- **Scope:** Repository-wide (the `axonia` monorepo)
- **Amends:** [[docs/adr/0023-indexability-is-an-allowlist-at-the-edge.md]]
- **Roadmap:** [[docs/roadmap/0046-the-public-trust-surface.md]]
- **References:** [[docs/adr/0018-the-origin-is-reachable-only-through-our-edge.md]]

## Decision

**Every response a Worker produces carries a `Content-Security-Policy` header, stamped at that Worker's single exit point, so no response can leave having missed it.**
In `edge/src/index.ts` the stamp sits in the exported `fetch` beside `withRobotsPolicy`, wrapping every branch of `route()` at once: the backend proxy responses, the asset responses, the app shell, and the 502 the Worker synthesises when the backend is unreachable.
`bo-edge/` does the same at its own exit point.
The two apps are separate deployables and share no module, so each carries its own copy of the policy in its own `csp.ts`, and the back-office copy is deliberately narrower: it admits no inline script at all, because it has no marketing document, no prerender and no theme bootstrap to admit.
Duplication between two deployables is the lesser cost here; a shared module would mean a back-office policy that widens whenever the main host's does.

**The policy is `default-src 'none'` with an enumerated allowlist on top of it.**
That is the same inversion as `INDEXABLE_PATHS` in ADR-0023 and it is the whole decision: enumerating what may load fails safe, while enumerating what must be blocked only works until someone forgets to add to it.
A capability added next year - a web socket, a worker script, an embedded frame, a third-party pixel - is excluded before anyone thinks about it, and admitting it is a deliberate edit to a named directive.

```
default-src 'none'; script-src 'self' '<theme hash>'; style-src 'self' 'unsafe-inline';
img-src 'self' https://cf.axonia.dev; font-src 'self'; connect-src 'self' https://login.axonia.dev;
manifest-src 'self'; form-action 'self' https://login.axonia.dev; frame-ancestors 'none';
base-uri 'none'; object-src 'none'
```

**The one inline script on the main host, the theme bootstrap in `frontend/index.html`, is admitted by digest rather than by `'unsafe-inline'`.**
`'unsafe-inline'` on `script-src` would surrender most of what the policy exists for.
The script cannot become an external file either: it runs before first paint precisely so a dark-mode visitor does not see the prerendered landing page flash light, and a separate request would reintroduce the flash it was written to remove.
`edge/src/csp-hash.test.ts` reads `frontend/index.html`, asserts it holds exactly one bare inline script, and recomputes the digest from its body, so editing the script without updating the constant fails the build.
That is the same shape as `prerender.mjs` failing when the hero copy goes missing: the check exists because nothing else would notice, and the failure mode it guards is silent.

**`edge/wrangler.toml` sets `run_worker_first = true`, which ends the asset-server bypass.**
ADR-0023 records that a request matching a static asset exactly is answered by Cloudflare's asset server and never reaches the Worker.
For `X-Robots-Tag` that bypass was harmless, because the paths it exempted were the indexable ones anyway.
For a content security policy it is a hole exactly where the header matters most: `/` and `/app` are the prerendered landing page and the SPA shell, the two documents a policy most needs to reach.
`bo-edge/` already set the flag for the equivalent reason under ADR-0023.

**This ADR amends the paragraph of ADR-0023 asserting the asset-server bypass, rather than superseding the ADR.**
ADR-0023 is `Accepted` and immutable by ADR-0001's rule, so its third paragraph is now read together with this one: the bypass it describes is real Cloudflare behaviour, but `edge/` no longer relies on it, and the consequences it drew from it - `/og-card.png` and `/app` carrying no stamp - no longer hold.
Everything else ADR-0023 decides still stands, including the allowlist itself, the header-over-meta-tag reasoning, the single `robots.txt` group, and the two-document prerender.

## Context

ADR-0018 made the origin reachable only through our edge, and ADR-0023 put an indexing stance on every response that edge produces.
Neither put any constraint on what a document, once served, is allowed to load.
A single injected string in any rendered field - a display name, a community description, a docs page - could reach any host on the internet, and nothing in the platform would have objected.

Two concrete things made that abstract risk current.
The first is that the frontend was mirroring identity-provider avatar URLs and rendering them directly, so the product was already hotlinking third-party image hosts by design; the first part of [[docs/roadmap/0046-the-public-trust-surface.md]] removes that, and a policy is what keeps it removed.
The second is that the public surface is growing: a prerendered landing page, a docs surface, and now three legal documents, all of them pages a stranger reaches without signing in.

A content security policy is the one control that is declarative, enforced by the browser rather than by our code, and independent of which component rendered the string.
Putting it at the edge rather than in a meta tag follows the same reasoning ADR-0023 already recorded for `X-Robots-Tag`: only `/` is prerendered, so anything a React tree injects arrives too late for a document that is being parsed, and a header has no dependency on who renders the body.

## Consequences

- **A human verified the policy in a real browser, and the policy did not survive the walk unchanged.**
  A production `pnpm build` was served by a throwaway static server stamping the exact production directives, and walked across the marketing page, a signed-in session at `/app`, the profile surface at `/me/profile`, and the docs surface at `/docs/agent-overview`, the last three against the real DEV backend with a real Keycloak token.
  The plan's suggested vite-dev header was deliberately not used, because it carries `script-src 'unsafe-inline'` and would have masked the exact question the walk exists to answer.
  The walk changed two directives and one line of frontend code, all recorded below.
  This is the second time in this repository that running the real app found what every suite and every review passed.
- **The two questions the design refused to answer without a browser both came back "no policy change".**
  The `application/ld+json` block on the landing page needs no `script-src` hash: Chrome does not treat a data block as script, the block is present in the DOM and parses, and no violation is reported.
  A code review during implementation asserted the opposite; the browser says otherwise, and the browser decides.
  Nothing in either app needs `data:` in `img-src` - there is no `data:image` anywhere in `frontend/src` or `backoffice/src`, and no walk produced a `data:` violation.
- **`style-src` carries `'unsafe-inline'`, and this is the weakest directive in the policy.**
  The design asserted that nothing here needs an inline `<style>` block, and the browser disproved it: React 19 injects an inline `<style>` element at runtime, an `@layer` block backing its style-prop machinery, and it was blocked outright on `/`, `/app` and `/me/profile` in the production bundle.
  A hash was considered and rejected, because that element's content belongs to React, is not versioned in this repository, and would change on a React upgrade - which would break styling with no build failure to flag it, the exact failure mode `csp-hash.test.ts` exists to prevent for the one script we do own.
  `style-src-attr` was dropped rather than kept alongside it: both `style-src-attr` and `style-src-elem` fall back to `style-src` when it alone is present, so a second directive would only be one more thing to keep in sync.
  Recording it plainly: injected CSS is not blocked by this policy, and the honest reading is that the style directives buy far less than the script directives do.
- **The walk found a live third-party leak that two code reviews and both suites had passed.**
  `AccountMenu` still fell back to the OIDC ID token's `picture` claim when our API had no avatar, so the browser fetched an identity provider's CDN and `img-src` blocked it.
  It was firing more often than before, not less, because the avatar-mirroring work in this same epic makes `avatarUrl` null whenever the photo is not mirrorable.
  The policy caught the exact class of thing it was written to catch, before it was deployed, and the fallback was removed at the source.
- **Zod 4 probes for a JIT path with a guarded `Function("")`, and `'unsafe-eval'` was refused.**
  The probe is wrapped in try/catch and degrades gracefully, but under this policy it reports a `script-src` violation and logs a console error on every page load.
  Widening the policy to silence it was rejected: a policy that cries wolf on every load trains people to ignore violations, which costs more than the probe is worth.
  The probe is disabled at the source instead, with `z.config({ jitless: true })` at the frontend bootstrap.
- **`/og-card.png` and `/app` now carry `X-Robots-Tag: noindex` where they previously carried nothing.**
  For `/app` that is strictly better: it already carries a static `<meta name="robots">` for the same reason, and now the header agrees with it.
  For the card image it means dropping out of image search, which is accepted, because unfurlers fetch the image regardless of whether it is indexed.
- **`run_worker_first` buys the policy at the cost of availability and invocations.**
  `/` was previously served by the asset server even if the Worker was broken; it is now hard-dependent on the Worker, so a Worker failure takes down the landing page rather than degrading the routes behind it.
  Every static asset also bills a Worker invocation where it previously billed none.
  The trade is accepted because the two documents the bypass exempted are precisely the two a policy must reach, and a policy with a documented hole in the landing page is not worth shipping.
- **The claim is "every response this Worker produces", not "every response from `axonia.dev`".**
  Cloudflare generates responses that never reach the Worker at all: WAF blocks, Always-Use-HTTPS redirects, and 1101-class error pages.
  None of them carry the policy, and nothing in this decision can make them.
  They are also not documents that render our content, so the gap is narrow, but it is a gap and it should not be discovered by someone who read this ADR as an absolute.
- **The policy stops third-party loads; it does not stop same-origin exfiltration.**
  `connect-src 'self'` and `img-src 'self'` mean an injected string cannot reach an attacker's host, but they say nothing about a same-origin path being used to move data around inside our own origin.
  This is a boundary control, not an authorization control, and the authorization decisions recorded in ADR-0007 and ADR-0008 remain the thing that actually protects data.

## Alternatives considered

**A `Content-Security-Policy-Report-Only` rollout before enforcement was rejected.**
Report-only is the right tool when a policy has to be discovered against live traffic that nobody can fully enumerate.
Here the surface is small enough to walk in an afternoon, and it was walked; report-only would have traded a known answer for a slower one, and it needs a report endpoint and a triage habit that this product does not have.

**A nonce per response, instead of a digest for the one inline script, was rejected.**
A nonce is the stronger primitive and it would also cover React's injected `<style>` element, removing the `'unsafe-inline'` recorded above.
But it requires the Worker to rewrite the HTML body of every document response to inject the value, which means parsing and mutating the prerendered landing page at the edge on every request, and it defeats caching of the very assets `run_worker_first` now routes through the Worker.
That is a large, permanent piece of edge machinery in exchange for one directive, and it can be revisited if the style directives ever have to carry real weight.

**A single shared CSP module imported by both `edge/` and `bo-edge/` was rejected.**
It would remove a genuine duplication, but the two policies are not the same policy and should not be able to drift into being one.
The back-office admits no inline script; the main host admits exactly one by digest.
A shared module makes the narrower policy widen by accident the next time the wider one has to, which is the failure this decision is trying to design out everywhere else.

## Amendments

- **Amended 2026-10-01, by ADR-0053.**
  Since ADR-0053 `img-src` no longer names `https://cf.axonia.dev`: uploaded images are served from the application's own origin, and the back office, which shows none, names no media host.
  The main host's `img-src` is `'self' blob: https://*.paddle.com`, and the back office's is `'self'`; `edge/src/csp.test.ts` and `bo-edge/src/csp.test.ts` pin each header whole.
