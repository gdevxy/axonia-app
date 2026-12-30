# Roadmap: In-product documentation surface

- **Status:** Shipped
- **Stakeholders:** Member (primary - the agent-connecting member) · Leadership (secondary, phase 2) · self / doc author (as maintainer)
- **Theme:** Documentation & self-serve enablement (new)
- **Date:** 2026-07-08

> **Shipped (2026-07-08):** phase 1 landed as the [[docs/product/docs]] context — an in-app
> `/docs` surface (menu, reading view, on-this-page outline) seeded with an Agent overview and
> the connect guide, reachable from the primary nav and contextually from the API keys page.
> The open questions resolved as: **authoring** = MDX compiled in-repo at build (not static
> markdown), so the connect widget can inject the member's **live endpoint** at render with no
> placeholder to swap; **providers** = Claude Code, Claude Desktop, Cursor, and a generic MCP
> client at launch; **IA** = a registry-driven docs shell with sidebar + outline from the start,
> seeded with two pages; **repo-docs relationship** = kept separate (in-app member help vs.
> contributor/architecture docs). **Phase 2** (a public, unauthenticated surface reusing the
> same content) is deferred by design; the content and connect widget were kept free of
> auth/shell coupling so it stays cheap later.
>
> Tracked follow-ups (non-blocking): in-app documentation links currently trigger a full page
> reload rather than client-side navigation (worth a shared link component for doc prose, plus
> an explicit overview-to-connect-guide link); the on-this-page outline's empty-page path is
> untested; and the mobile tab bar does not keep the Docs tab highlighted on `/docs`
> sub-pages (a pre-existing nav pattern that also affects Communities).

## Problem / Opportunity

[[docs/roadmap/0024-bring-your-own-agent]] shipped a self-describing agent surface: the MCP
door advertises its own tool catalog *to the agent*. But there is no human-readable guide that
tells a **member** how to actually walk through that door — where the endpoint is, how to mint
and scope a personal access token, and how to point their specific client (Claude Desktop,
Claude Code, Cursor, a generic MCP client) at it. The "bring your own agent" promise currently
stalls at the last mile: the door exists, but there is no sign explaining how to open it, so a
member is left to reverse-engineer the connection or ask a human. More broadly, axonia has no
in-product documentation surface at all — everything a user might need to learn lives in the
code repo, invisible to the people using the app.

## Why it matters

This is an **activation** lever, not a hard-dollar outcome — frame it honestly. The agent
capability only creates value once a member successfully connects; a clear, self-serve connect
guide is the cheapest way to lift the share of members who get from "I have an account" to "my
agent made a successful call" without a support conversation. Authoring docs as **markdown that
renders in-app** (rather than hand-built HTML pages) also makes the surface cheap to grow: new
guidance is a file edit, not a front-end task, so documentation can keep pace with the product
instead of rotting. Phase 2 — exposing the same source publicly — turns that same investment
into a top-of-funnel credibility asset alongside the [[docs/roadmap/0020-marketing-landing-page]].

## Sketch

A documentation surface inside the app (a `/doc`-style route) whose pages are authored in
**markdown and rendered to styled HTML**, so content is easy to write and evolve. Phase 1 is
member-facing and seeded with a single load-bearing guide — "connect your own agent" — covering
how the MCP surface works, token minting and scoping, and per-provider setup. It grows into a
small set of how-tos over time. Phase 2 reuses the same markdown source to serve an
unauthenticated public docs surface for prospects. Deliberately open on structure (single page
vs. multi-page with a nav) and on how much of the connect flow is static prose vs. personalized
to the reader.

## Open questions

- **Static vs. personalized connect guide.** The most useful "connect your agent" doc pre-fills
  the reader's real endpoint URL and links straight to token minting — but pure static markdown
  can't do that. How far do we bend "just render a markdown file" to inject per-member/live
  values, and is that tension worth it for the connect page specifically?
- **Which providers/clients do we document first** (Claude Desktop, Claude Code, Cursor, generic
  MCP), and how do we keep those instructions from drifting as external clients change?
- **Where is the markdown authored and stored** — in-repo, shipping with the app and edited by
  devs (simplest), vs. editable by non-devs later? In-repo is the likely phase-1 answer.
- **Information architecture** — one page now, or a docs shell with a sidebar/nav from the start
  so it can hold "more content, not only this" without a rewrite?
- **Relationship to the existing repo docs** (`docs/product`, `docs/adr`). In-product docs are a
  *different audience* (users) from the contributor/architecture docs — confirm they stay
  separate rather than trying to surface repo docs directly.
- **Phase-2 public exposure** — when, and does it need SEO, versioning, or its own IA distinct
  from the in-app view?

## Success signal

A member who wants to connect their agent can go from "I have an account" to "my agent made a
successful call" using only the in-product docs, without asking a human — and adding the next
piece of documentation is a markdown edit, not a front-end change.
