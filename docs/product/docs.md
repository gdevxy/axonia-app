# Product: Docs

- **Status:** Live - an in-app documentation surface living at a single address that every
  member can reach, whatever kind of organization they belong to, seeded with an Agent
  overview and a step-by-step guide for connecting a member's own AI agent.
  It owns its own chrome, a slim bar carrying the way back into the app and the account menu,
  rather than rendering inside an application shell that decides who may see it.
  Reachable from the account menu, and contextually from the API keys page.
  Frontend-only; it presents authored content and owns no server-side domain.
- **Context:** `src/features/docs` (frontend)
- **Roadmap:** [[docs/roadmap/0025-in-product-documentation-surface]]
- **Updated:** 2026-12-29

## Purpose

Axonia's capabilities used to be discoverable only by using them; there was no place inside
the product to *read* how something works. This context is that place: a documentation
surface a signed-in member can browse without leaving the app. Its first, load-bearing job is
self-serve enablement for the [[docs/product/agent]] context: the agent surface is
self-describing to a machine, but a human still needs to be told where the endpoint is and how
to point their particular client at it. The Docs context closes that last mile, and is built
to grow into the product's general in-app help as more content is written.

## Ubiquitous language

- **Documentation surface** — the in-app `/docs` area a member browses: a page menu, the page
  they are reading, and an "on this page" outline of its sections.
- **Doc page** — one unit of documentation, authored as content and shown on its own. Every
  page belongs to a named **group** and has a stable slug used to link and navigate to it.
- **Page registry** — the single ordered list of the doc pages that exist. It is the one
  source of truth: the menu, the reading routes, and the "which pages exist" question are all
  answered from it, so publishing a page is authoring its content plus listing it once.
- **Connect guide** — the seed page that walks a member through connecting their own agent:
  mint a key, find your endpoint, configure your client.
- **Endpoint** — the single agent-surface address a member points their client at. The Docs
  context always shows the member's *live* endpoint, filled in for them, never a placeholder
  to hand-edit.
- **Connect widget** — the interactive piece of the connect guide: the member picks their
  client (Claude Code, Claude Desktop, Cursor, or a generic MCP client) and gets a
  ready-to-paste configuration snippet carrying the live endpoint, with a copy action.
- **Provider** — one supported agent client the connect widget knows how to configure.

## Capabilities

- **Read documentation inside the app.** A member reaches Docs from the account menu, browses
  the pages grouped in a menu, reads a page, and jumps to its sections via an outline.
- **Learn how a connected agent works.** An Agent overview explains, in plain terms, what a
  connected agent is and the bounded-delegation promise behind it.
- **Connect an agent by following a guide.** The connect guide takes a member from "I have an
  account" to a working connection: it links to where the key is minted, shows the live
  endpoint, and gives a copy-paste configuration for the member's chosen client.
- **Get to the guide when the need arises.** The API keys page links straight to the connect
  guide, so the explanation sits next to the moment a member is trying to connect.

## Model & rules

- **The registry is the single source of truth.** The navigation menu and the set of readable
  pages are both derived from one ordered list of pages; they cannot drift apart, and a page
  the registry does not list is not reachable.
- **A requested page that does not exist resolves to a clear "not found",** never a broken or
  blank view.
- **The endpoint shown is always the member's real, live endpoint,** computed for them rather
  than written into the content, so a copied configuration works as-is. The Docs context and
  the API keys page draw the endpoint from one shared definition and cannot disagree about it.
- **Documentation content is authored and trusted, not user-supplied.** Pages are written as
  part of the product, so the surface renders known content and has no user-submitted-content
  risk.
- **Documentation is readable by every member, whatever organization they belong to.**
  Reading how something works is never itself a gated act.
- **A configuration snippet never contains a real secret.** It carries the live endpoint and a
  clearly-marked key placeholder; the actual key is minted and shown once by the
  [[docs/product/identity]] context, not by Docs.

## Boundaries

This context owns the **in-app presentation of documentation** — the page menu, the reading
view, the section outline — and the **connect widget** that turns a chosen client into a
paste-ready configuration. It deliberately does **not** own:

- **The agent surface itself, its protocol, its tools, or the scope model** — that is the
  [[docs/product/agent]] context. Docs only *describes* how to reach it and reuses the one
  shared endpoint address; it defines nothing about how the surface behaves.
- **The credential** — minting, showing-once, and revoking a personal access token belong to
  [[docs/product/identity]]. The connect guide points a member at the API keys page; it never
  issues or handles a key.

Deferred by design (named in the design, not built): a public, unauthenticated documentation
surface that would reuse the same authored content, and a broader
library of pages beyond the agent-connection seed.
That public surface is nearer than it was: this context no longer depends on an authenticated
application shell to render, so a sign-in requirement is all that now stands between the
authored content and an anonymous reader, and the slim bar this context owns is the piece a
public page would swap for a public call to action.
