# Roadmap: Findable - the public front door, readable by machines

- **Status:** Shipped
- **Stakeholders:** Somebody looking for a tool and arriving cold (primary) · Hub owner whose community must *not* be published to the open web · axonia's operator, whose sensitive surfaces are one crawl away from the index
- **Theme:** Go-to-market
- **Date:** 2026-07-29

> **Shipped 2026-07-30.** The landing page is prerendered at build time, so a crawler that runs no
> JavaScript receives the real copy rather than an empty root div, and it carries a canonical URL, a
> 1200x630 share card and a JSON-LD graph that names the founder, so a machine
> can tell axonia from other uses of the word. Indexability is an allowlist at the edge: only `/`, `/robots.txt` and
> `/sitemap.xml` are indexable, while every other path on `axonia.dev` and the whole of
> `bo.axonia.dev` carry `noindex`. See [[docs/adr/0023-indexability-is-an-allowlist-at-the-edge]].

## Problem / Opportunity

axonia has exactly one page worth indexing, and machines cannot read it.

The landing page shipped by [[docs/roadmap/0020-marketing-landing-page]] is client-rendered.
A crawler that does not execute JavaScript fetches `https://axonia.dev` and receives `<div id="root"></div>` and a script tag.
The pitch, the positioning, every word written for that page, is assembled in a browser that a crawler does not run.

The other half of the problem is the mirror image.
Nothing anywhere tells any crawler where it may not go.
`bo.axonia.dev` serves the operator back-office from a public hostname with no crawl policy.
`/impersonate` is the operator handoff.
`/invite/<code>` is a credential in a URL: the code *is* the authorization, and an indexed invite link is a permanently public door into a private community.
`/c/<address>` renders a customer's community name, tagline and member count to anonymous visitors.
All four are reachable, all four return HTTP 200, and none of them carries a single instruction to stay out of the index.

Alongside that sit the small omissions: no `robots.txt`, no sitemap, no canonical, and an `og:image` pointing at `favicon-180.png`, so every link anyone shares of axonia unfurls as a 180-pixel icon rather than a card.

## Why it matters

Two honest gains, and one non-gain that this brief must not pretend to deliver.

**Being present in assistant answers.**
This is the larger of the two.
When someone asks an assistant what tools exist for running an engineering community of practice, the answer is assembled from pages those crawlers ingested.
OpenAI's `OAI-SearchBot`, Anthropic's `Claude-SearchBot` and `PerplexityBot` fetch raw HTML.
axonia is absent from that channel today by construction rather than by competition: there is nothing wrong with the page except that it does not exist until a browser builds it.
For a product with no brand recognition and no backlink profile, this is plausibly a wider door than Google's blue links.

**Not leaking.**
An indexed `/invite/<code>` is a security incident, not an SEO defect.
An indexed customer hub publishes a community name and headcount that its owner never agreed to publish (see the open question below).
An indexed back-office is an invitation to probe.
The cost of the policy is a few response headers; the cost of not having it is unbounded and hard to reverse, since eviction from an index is slower and less certain than exclusion from it.

**What this does not buy: Google traffic.**
With one public page, axonia will rank for the word "axonia" and for nothing else, because there is no page that answers any question a stranger would type.
That is a content problem, not a crawling problem, and no work in this item moves it.
It is treated separately.
This brief should be judged on whether machines can read the front door and stay out of everything else, not on traffic.

## Sketch

**Default deny, one exception.**
Rather than enumerate the routes that must stay private, invert it: the edge Worker stamps `X-Robots-Tag: noindex` on every HTML response except the landing page itself.
Nothing new leaks by default, and no future route has to remember to opt out.
`bo-edge` does the same unconditionally for the whole back-office host.

Two details make this the response header rather than a `<meta name="robots">` tag or a `robots.txt` rule, and both are easy to get wrong:

- A meta tag injected by React is invisible to a crawler that does not run JavaScript, which is precisely the crawler being excluded. Only `/` is prerendered, so every other route stays JavaScript-rendered and a meta tag there is unreliable.
- A `Disallow` in `robots.txt` prevents *fetching*, which also prevents the crawler from ever seeing a `noindex`. A disallowed URL that is linked from elsewhere can still be indexed URL-only. So `bo.axonia.dev` must be crawlable in order to be reliably de-indexed, which reads backwards until you follow the mechanics.

`robots.txt` still carries the invite path as an explicit `Disallow`, because those URLs are credentials and should not be fetched at all, and it carries the sitemap pointer.

**A robots.txt that welcomes AI crawlers, carefully.**
The stance is to allow all of them: `GPTBot`, `OAI-SearchBot`, `ChatGPT-User`, `ClaudeBot`, `Claude-SearchBot`, `Claude-User`, `PerplexityBot`, `Perplexity-User`, `Google-Extended`, `Meta-ExternalAgent`, `CCBot`.
The only thing on offer is marketing copy written to be repeated.

There is a trap in expressing that welcome.
`robots.txt` group matching is most-specific-wins: a bot with its own `User-agent` group ignores the `*` group **entirely**.
Writing `User-agent: GPTBot` / `Allow: /` as a friendly gesture would therefore silently exempt GPTBot from the invite-path `Disallow` in the `*` group.
Either every named group repeats the disallow rules, or, better, there are no named groups at all and the single `*` group already permits everyone.
A named group per AI crawler is worth adding only if the stance later diverges between them.

**Make the front door readable.**
Prerender `/` to static HTML at build time so the first byte of `https://axonia.dev` contains the pitch.
This is a build step over one route, not a server: no SSR runtime, no hydration architecture, no second deployment target.

That change has a trap of its own.
`edge/wrangler.toml` sets `not_found_handling = "single-page-application"`, so every unmatched path returns `index.html` with HTTP 200.
Once `index.html` *is* the prerendered landing page, `axonia.dev/anything-at-all` returns a 200 response full of marketing copy.
That is the textbook soft-404 that Google penalises, and it is created by the prerender rather than existing today.
The prerendered document and the SPA fallback shell have to stop being the same file.

**The ordinary metadata.**
Canonical URL, `og:url`, `og:site_name`, `twitter:card` upgraded to `summary_large_image`, and a real 1200x630 share card replacing the favicon.
JSON-LD for `Organization` and `SoftwareApplication`, which is how a machine learns that axonia is a product, made by whom, in what category, rather than inferring it from prose.
A sitemap listing one URL, which is worth approximately nothing for discovery, costs ten lines, is what Search Console expects, and stops being pointless the day there is a second page.

## Open questions

- **Should a hub owner be able to opt into web indexing?** `HubVisibility.PUBLIC` currently means "listed in Discover and instantly joinable", and Discover is a page behind a login. Indexing `/c/*` would silently widen that to "and on Google, indefinitely", on the strength of a flag whose copy never said so. This item keeps hubs `noindex`. Giving owners a real opt-in is a consent design problem with product copy attached, and deserves its own item. Load-bearing: hub pages are the only plausible route to a public surface larger than one page, so the answer shapes how long axonia stays a one-page site.
- **Does `/docs` become public?** [[docs/roadmap/0025-in-product-documentation-surface]] produced the only substantial prose axonia has written, and it sits behind a login where neither a newcomer nor a crawler can reach it. Publishing it is the cheapest content surface available. It also means committing to it being read by strangers, which changes how it must be written.
- **Is `llms.txt` worth shipping?** The evidence says no, and this is a correction to the obvious answer. Measured crawler behaviour through Q1 2026 shows `GPTBot`, `ClaudeBot`, `PerplexityBot`, `OAI-SearchBot` and `Google-Extended` overwhelmingly skipping the file and reading HTML directly, and no major model provider has committed to consuming it. Its real users are IDE agents pointed at documentation sites, which axonia does not publicly have. Once `/` is prerendered, `llms.txt` duplicates content the crawlers are already reading, and a second copy of the pitch is a second thing to keep true. Revisit if `/docs` goes public, which is the case it was designed for.
- **Where does the share card come from?** A designed asset or a generated one. Generating it per-route only matters once there is more than one indexable route, so a single static card is probably right, but it is still an asset someone has to make.
- **Prerender at build, or serve crawlers a static shell at the edge?** The latter looks cheaper and is cloaking-adjacent: serving different HTML by user-agent is what Google's guidelines are pointed at, and the rule of thumb is that if the crawler and the human get different content you have a problem. Build-time prerender gives everyone the same document and avoids the question.

## Success signal

`curl https://axonia.dev` with no JavaScript returns the pitch in the HTML body.
Search Console's URL Inspection confirms Google received that document rather than an empty div.
An assistant asked about tooling for communities of practice can describe axonia accurately from its own page.
A search for `site:axonia.dev` returns the landing page and nothing else: no `/invite`, no `/impersonate`, no `/c`, no `bo.axonia.dev`.
A link to axonia.dev pasted into Slack or LinkedIn unfurls as a real card.

The signal this item explicitly does **not** claim is search traffic.
Impressions for anything other than the brand name are out of its reach and belong to the content work.
