# ADR-0023: Indexability is an allowlist at the edge

- **Status:** Accepted (amended by ADR-0025; its back office part no longer applies since ADR-0067)
- **Date:** 2026-07-30
- **Scope:** Repository-wide (the `axonia` monorepo)
- **Roadmap:** [[docs/roadmap/0045-findable-the-public-front-door-readable-by-machines.md]]
- **References:** [[docs/adr/0018-the-origin-is-reachable-only-through-our-edge.md]]

## Decision

**Every response from `edge/` that reaches the Worker carries `X-Robots-Tag: noindex` unless its path is `/`, `/robots.txt` or `/sitemap.xml`.**
The stamp sits at the Worker’s single exit point, so it lands on every backend proxy response and on every asset response the Worker actually handles, and a route added next year is excluded before anyone remembers to think about it.
A request that matches a static asset exactly is served by Cloudflare’s asset server and never reaches the Worker at all, so it carries no stamp regardless of path.
On `axonia.dev` that is true of `/`, `/robots.txt` and `/sitemap.xml` themselves, all three deliberately indexable anyway, of `/og-card.png`, an image that unfurlers must be able to fetch, and of `/app`, which instead carries its own static `<meta name="robots">` in the shell it serves.
Every non-asset route, which is every credential-bearing and hub route, does reach the Worker and is stamped: `/invite/<code>`, `/impersonate` and `/c/<address>` were all measured returning `noindex` against the real platform.
`INDEXABLE_PATHS` is a module-private, three-entry set rather than a list of routes to exclude, and that inversion is the whole decision: enumerating what must stay private only works until someone forgets to add to it, while enumerating what may be indexed fails safe.
`bo-edge/` stamps `noindex, nofollow` on every response with no allowlist at all, because nothing on the back-office host is ever indexable and there is no path worth exempting, and it sets `run_worker_first = true` so the same asset-server bypass cannot exempt a navigation request there, backed by a static `<meta name="robots">` in `backoffice/index.html`.

**The exclusion is a response header rather than a `<meta name="robots">` tag, because a meta tag injected by React is invisible to the crawler being excluded.**
Only `/` is prerendered; every other route is still assembled in a browser, so a robots meta tag written into JSX would never reach a crawler that does not execute JavaScript, which is precisely the crawler this decision targets.
A header set by the Worker before the response leaves the edge has no such dependency on who renders the body.

**`robots.txt` carries exactly one `User-agent: *` group, because group matching is most-specific-wins and a named group would silently exempt that crawler from every rule in `*`.**
Writing a friendly `User-agent: GPTBot` / `Allow: /` block would not add a welcome, it would remove GPTBot from the `Disallow` lines already written for everyone, including the credential paths.
`frontend/public/robots.txt` therefore welcomes every crawler through the one wildcard group and disallows `/invite/` and `/impersonate` inside it, because both are URLs where the code is the authorization, and for a credential in a URL, never being fetched matters more than never being indexed.

**`bo.axonia.dev` is deliberately crawlable, because a `Disallow` there would stop crawlers from ever reading the `noindex` that host already sends.**
`backoffice/public/robots.txt` allows everything on purpose: fetching is what lets a crawler read `X-Robots-Tag: noindex` and act on it, so blocking the fetch would trade a reliable exclusion for the weaker, URL-only kind.

**`/` is prerendered at build time, and the SPA shell is a second, separately authored document, so the prerendered page can never be served at an arbitrary URL and never lends it a canonical.**
`frontend/scripts/prerender.mjs` renders the React landing tree in Node and injects the markup into `dist/index.html`, and the build fails outright if the hero copy is missing from the result.
`frontend/app.html` carries none of the canonical, Open Graph or JSON-LD tags that `index.html` carries, and the Worker serves it for unmatched navigations instead of falling back to the marketing document, so a soft 404 at `/anything-at-all` never gets to claim it is the landing page.
Requesting `/app.html` against the real platform returns an HTTP 307 redirect to `/app`, confirming Cloudflare’s asset server redirects the file name to its extensionless path, which is why the Worker asks its asset binding for `/app` rather than for `/app.html`.

**`/invite/` and `/impersonate` are disallowed from being fetched at all, accepting URL-only indexing as the better half of a trade for a URL whose code is the authorization.**
A disallowed URL that is linked from somewhere can still appear in an index by its address alone, because the crawler never fetches it and so never reads the `noindex` header sitting behind the block.
For an ordinary page that would be a bad trade; for a credential, not being fetched is worth more than not being indexed, so the direction is deliberate and applies only to these two paths.

## Context

`https://axonia.dev` shipped client-rendered by [[docs/roadmap/0020-marketing-landing-page.md]]: a crawler that does not run JavaScript received `<div id="root"></div>` and a script tag, so the one page worth indexing was unreadable to exactly the audience it needed to reach.
At the same time, `/invite/<code>` is a credential in a URL, `/impersonate` is the operator handoff, `/c/<address>` publishes a customer’s community name and headcount, and `bo.axonia.dev` serves the operator back-office, and none of the four carried a single instruction to stay out of an index.
All four returned HTTP 200 regardless.

Both halves of the problem share one root cause: nothing in the product ever had to declare an indexing stance, so the default was silence, and silence indexes everything a crawler can reach.
[[docs/roadmap/0045-findable-the-public-front-door-readable-by-machines.md]] closes both halves in one change because they are the same mechanism pointed in opposite directions: a default-deny stamp at the edge, with the landing page as the one deliberate exception, and a build-time prerender so that exception has something real to serve.

## Consequences

- **Making a new route indexable is now a deliberate edit to a three-line allowlist, not a decision nobody has to make.**
  A future route ships noindexed by construction, and the person who wants it found has to add it to `INDEXABLE_PATHS` and mean it.
- **The back-office host stays crawlable forever, which looks wrong until you read the header it sends.**
  Anyone tightening `backoffice/public/robots.txt` in the future needs to know that a `Disallow` there would remove the mechanism that keeps the host out of the index, not strengthen it.
- **The landing page and the SPA shell are two build artifacts instead of one, so Vite emits two HTML entry points over the same chunks.**
  Metadata that belongs only to the marketing document, the canonical, Open Graph tags and JSON-LD, can never be inherited by a route it was never written for.
- **The prerender’s correctness is enforced at build time, not by a test suite that exercises components rather than build output.**
  `scripts/prerender.mjs` fails the build if the hero copy is absent from the rendered markup, which is the one check that would actually catch `/` quietly going back to serving an empty div.
- **`/invite/` and `/impersonate` can still surface in a search index by URL alone if either is ever linked publicly.**
  That is an accepted, direction-specific trade rather than an oversight: it only applies to paths where the code itself is the authorization, and it is recorded again in the design’s "Known limits".
- **A human partner verified in a real browser that there is no dark-mode flash and that every section is legible with JavaScript disabled.**
  Both properties depend on code paths that do not run in an automated test: the inline theme-bootstrap script running before first paint, and `useScrollReveal` starting sections visible when `IntersectionObserver` is absent.

## Alternatives considered

**A Playwright DOM snapshot of the running page, instead of a Node-side SSR render, was rejected.**
It needs no refactor of the marketing tree at all, but it puts a Chromium download and a wait-for-idle into a build that is otherwise deterministic, and it captures incidental runtime state such as React Aria’s generated ids, whichever animation frame the machine happened to land on, and whichever theme the build environment implies.

**Serving crawlers a static shell at the edge, keyed on user agent, was rejected as cloaking-adjacent.**
Serving different HTML to a crawler than to a human is exactly what search engines’ guidelines are written to catch, and the rule of thumb is that if the crawler and the human get different documents, there is a problem regardless of intent.
Build-time prerender gives every visitor, human or crawler, the same document, which avoids the question entirely rather than defending an answer to it.
