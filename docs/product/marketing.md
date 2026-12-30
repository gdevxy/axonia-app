# Product: Marketing landing page

- **Status:** Live
- **Context:** `src/cloud/features/marketing` · `src/cloud/features/coffee` (both frontend-only - no backend module)
- **Roadmap:** [[docs/roadmap/0020-marketing-landing-page]] · [[docs/roadmap/0045-findable-the-public-front-door-readable-by-machines]] · [[docs/roadmap/0046-the-public-trust-surface]]
- **Decision:** [[docs/adr/0023-indexability-is-an-allowlist-at-the-edge]] · [[docs/adr/0025-every-response-carries-a-content-security-policy]] · [[docs/adr/0066-axonia-online-is-free-and-collects-nothing]]
- **Updated:** 2026-12-30

## Purpose

The product's public front door: the one surface a stranger can reach without
signing in. It exists to turn "a demo behind a login" into "a product you can
evaluate".
It says what axonia is, for whom, that it is free, and in which two ways a guild can run on it: open to all, or on own servers.
It owns positioning and first impression, not product functionality.

It also owns the one place axonia mentions money: a quiet link for whoever would like to buy its author a coffee.

## Ubiquitous language

- **Landing page** - the public, unauthenticated page served at the site root `/`.
- **Story** - the page's opening: one picture of a guild's threads that changes while the reader scrolls.
  A ring comes apart into loose threads, a session gathers them, one subject grows over a year, all subjects stand side by side, and the ring closes around the last words.
- **Chapter** - one step of the story: a heading and a sentence that hold still while the picture behind them moves on.
- **Facts** - the plain part of the page after the story: what axonia takes care of, the two ways to run a guild, and assistants.
- **Call to action** - the page asks for one thing, **Start a guild**, at the opening and in the closing ring; the top bar offers it in between.
  **What it does** leads to the facts further down, and **Sign in** is in the top bar.
- **Start a guild** - begins social sign-in and, once signed in, opens the dialog that creates a community in the Discover lobby.
- **Coffee link** - a plain link to a separate site where anyone who wishes to can thank axonia's author.
  It buys nothing in axonia, and axonia never learns who followed it or who gave.

## Capabilities

- A stranger can reach axonia at `/` without an account and read the full pitch.
- A visitor sees the idea of the product happen while scrolling: what one evening leaves behind is scattered, then gathered, then found again a year later.
- A visitor whose browser draws no picture, or who asked for less motion, reads the same headings, sentences, talks and subjects from top to bottom.
- A visitor learns that a guild can be public or run on own servers, and that any assistant that speaks MCP can connect as the person who connected it.
- A visitor can **Start a guild** (begin Google or GitHub sign-in) from the opening, the
  top bar, or the closing section; an authenticated visitor who lands on `/`
  is sent straight into the in-app experience instead of the marketing page.
- The page is shareable: it carries a title, description, and social-card metadata,
  and reads correctly in both light and dark themes.
- The front door is readable without JavaScript: the pitch is prerendered into the
  HTML body of the first response, so a crawler that never runs a browser can read
  and quote it rather than receiving an empty root element.
- A link to the page unfurls as a real 1200x630 card, and the page tells a machine
  what axonia is through structured data rather than leaving it to be inferred from
  prose.
- A visitor can reach axonia's privacy notice, terms of use and security page from the
  footer, without an account - the published legal documents, owned by [[docs/product/legal]].
- A reader who follows an old link to the pricing page lands on the front door, which says that axonia is free.
- A signed-in person finds "Buy me a coffee" in the account menu, and it opens the other site in a new tab.
- Somebody who already belongs to a community meets a coffee card at the end of their communities page and of Discover, with a drawn cup and the same link.

## Model & rules

- The root route `/` is **public**. An anonymous visitor sees the landing page; an
  authenticated visitor is redirected into the app by the same landing decision the
  rest of the product uses - the two never diverge.
- The landing page owns **no backend data** - it is purely presentational and holds
  no domain model of its own. It reuses existing authentication and the existing
  self-serve community funnel; it invents no onboarding.
- **All motion is opt-out.** Under a reduced-motion preference the page has no picture behind it and shows everything in its final, fully legible state.
- **The threads answer a tap.** A tap on open ground, beside links, buttons and words, sends a wave through them and rings a soft bell, higher the faster one taps.
  Nothing sounds before a tap, a scroll or a selection is no tap, and under a reduced-motion preference there is neither wave nor bell.
  The same holds wherever the threads are drawn in the app.
- **The picture carries no meaning of its own.** It is hidden from assistive technology; the page's meaning lives entirely in real headings and copy.
- **Words come first.** The headings and sentences are in the first response and are painted before the picture's code has loaded.
- **The guild in the picture is invented.** Its subjects, talks and dates belong to nobody.
- **No link on the page ends at a sign-in form.** Discover and the documentation need an account, so the page does not lead to them; signing in is asked for only by *Start a guild* and *Sign in*.
- **The page asks for nothing.** Neither support nor the coffee link is on it; the link to the source code, with the GitHub mark where the page speaks of own servers, is switched off until the code has moved to its new address.
- **The page says only what is true today.** Where it links to the code it calls it public; the licence is Apache-2.0 since [[docs/adr/0068-axonia-is-one-public-repository-under-apache-2-0]], so it may call it open source.
- **Indexable surfaces are admitted one exact path at a time.** They are the landing page and each legal document [[docs/product/legal]] publishes, each named individually rather than admitted as a prefix - a legal document held back from publication is therefore excluded without anybody having to exclude it.
  Every other route on `axonia.dev` stays excluded from search indexes at the edge, by default rather than by remembering; see [[docs/adr/0023-indexability-is-an-allowlist-at-the-edge]].
- **The page promises no price and no tier.** It says that axonia is free for every community, and no capability it shows is reserved for a kind of organization.
- **Coffee never interrupts.** It is a menu entry and a card at the end of a page: no dialog, no banner, no mail and no reminder.
  The card waits until the list above it is complete, so it never moves under a finger, and it does not appear in a search on Discover.
- **The coffee card waits for a first community.** It is shown only to somebody who already belongs to a community.
- **Coffee exists online only.** The Self-hosted edition carries neither the link nor any trace of it.
- **The page may load nothing axonia does not serve.** Every response leaves the edge
  carrying a policy that denies everything by default and enumerates what may load, so
  the browser - not the codebase - is what enforces that this page reaches no
  third-party origin. See
  [[docs/adr/0025-every-response-carries-a-content-security-policy]].

## Boundaries

- Owns **the public marketing surface** - the outward-facing pitch and its call to action - and **the coffee link**. It does not own, and defers entirely to, the contexts it points
  at: sign-in belongs to [[docs/product/identity]]; the post-login home and
  community creation belong to [[docs/product/hub]] (the Discover lobby); the
  capabilities it advertises - health & ROI, recognition, sessions, knowledge, and the
  agent surface - are owned by [[docs/product/community-health-and-value]],
  [[docs/product/participation-and-recognition]], [[docs/product/events]],
  [[docs/product/knowledge-capture-and-discovery]], and [[docs/product/agent]]. The
  landing page only *describes* them; it holds none of their logic or data.
- Deliberately excludes a contact form, CRM, blog, and testimonials. English only.
- Excludes analytics, and no longer only by choice: the content security policy stamped
  on every response denies everything by default and names what may load, so a
  third-party analytics script could not run here even if somebody added one. Admitting
  one would be a deliberate edit to a named directive rather than an oversight nobody
  notices.
- Owns the footer, which carries the wordmark and the legal links and nothing else, but not what those links point at, nor which of them exist: the
  documents, and the decision of which are published, belong to [[docs/product/legal]].
- Does not own what happens on the coffee site: the payment, its terms and its privacy notice are that site's own.
- Unlike most contexts, these slices have no `domain`/`adapters`/`api` layer: this
  is a frontend-only presentational surface, an honest exception to the usual
  hexagonal shape because there is no domain to model.
