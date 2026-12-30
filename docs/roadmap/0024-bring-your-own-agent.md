# Roadmap: Bring your own agent (act on axonia as yourself)

- **Status:** Shipped
- **Stakeholders:** Member (primary), CoP Leader (secondary)
- **Theme:** Enterprise / platform (integration, toward the intelligence-layer / agent-accessible surface)
- **Date:** 2026-07-07

> **Shipped 2026-07-08.** Delivered as a personal "acts-as-you" access token in
> [[docs/product/identity]] plus a new **agent** bounded context (an embedded MCP surface)
> in [[docs/product/agent]].
> The open questions below were resolved as: a member-issued **personal access token** (a
> sibling of the SCIM token, one token = one Organization); a curated **first slice of 9
> tools** (4 read / 5 write) rather than a broad API; the trust line held by a **three-layer
> model** (surface allowlist + member-set scopes + every tool runs as the member) rather than
> draft/review or rate limits in v1; provenance kept at the **credential/audit layer**, not
> stamped on the work.
>
> **Tracked follow-ups (non-blocking, from the final review):** audit the auth-tier (401)
> outcomes, not just tool-call outcomes, once a "recent agent activity" view lands; reconcile
> the `agent_tool_call` token-id nullability with the acting-member invariant; paginate
> community discovery beyond the first page; serialize the 401 body through the shared mapper
> rather than by hand. Deferred by design: scope-filtered tool advertisement, domain-stamped
> provenance, group-derived admin tools, and a broader catalog.
>
> **MCP OAuth (2026-09-24, [[docs/adr/0047-axonia-is-the-mcp-authorization-server.md]]).**
> The MCP endpoint gained the MCP authorization flow: axonia is the authorization server,
> Client ID Metadata Documents (CIMD) identify the client, and Keycloak stays the identity
> provider behind the consent page. Claude Code connects with a browser sign-in and a consent
> screen instead of a pasted personal access token; personal access tokens are unchanged for
> service use. OpenCode and any other Dynamic Client Registration (DCR)-only client stay
> deferred until one ships a CIMD client identity.
>
> **Library tools (2026-07-08).**
> The catalog gained `library.search`, `session.artifacts`, `session.attachArtifact` and
> `session.detachArtifact`, plus the `session:attach` and `session:detach` scopes. Detach is the
> first destructive tool on the agent surface: the "nothing destructive" invariant is retired
> and replaced with "exactly one destructive tool, behind its own scope", asserted end to end
> against the declared tool annotations. A latent bug was fixed on the way: the six read tools
> inherited the MCP default `destructiveHint=true`, so every client had been told they were
> destructive since the surface shipped.
>
> **New tracked follow-ups:** `library.search` returns one page with no total and no
> `hasNext`, so an agent cannot report how many artifacts match or walk a large library
> reliably. An artifact captured *from* a session (provenance) rather than attached to it
> surfaces in `session.artifacts` with a null attachment id and cannot be detached; consider a
> `detachable` flag on the view. Read tools do not check community membership (matching the
> REST surface, so the scope ceiling stays honest). Revisit if the REST rule tightens.

## Problem / Opportunity

Engineers increasingly work *through* AI agents: a member drafts an RFC with Claude,
triages their calendar with an assistant, lives inside a chat surface. Axonia today is a
closed destination: every capability is locked behind the interactive web UI and a human
session, so a member whose natural instinct is "have my agent add this to the guild
library" or "sign me up for next week's talk" has no door in. There is no way for a
member's *own* automation to act on their behalf. This is the same activation-energy wall
[[docs/roadmap/0008-bot-as-interface]] names, but wider: rather than axonia building one
first-party bot, the opportunity is to let members bring the agent they already use.

## Why it matters

This is the concrete, member-owned step toward the "intelligence layer on top" positioning
that 0008 only gestured at, and it scales without axonia building every integration
itself: give members a credential and a discoverable surface, and their agents do the
integrating. Be honest about the value: it is reduced friction, wider reach, and *presence
in the AI-native workflow* (all leading indicators), not a measurable business return.
The strategic bet is that being agent-accessible is table stakes for a developer-facing
product in the near future, and that the members hardest to activate through a web app are
exactly the ones an agent can reach.

## Sketch

A member mints a **personal, acts-as-you credential** (an API key / user-scoped OAuth
token) from their account. Unlike the org-level SCIM token identity already issues, it
carries *their own* identity and grants *exactly their own* permissions, never more.
Behind it sits a **discoverable, agent-friendly API** exposing a curated slice of existing
member capabilities (add to the library, list upcoming events, sign up for a talk) as
another **adapter over the existing ports**, so the domain doesn't change. The agent acts
as the member, bounded by what that member could already do by hand.

## Open questions

- **Discoverability shape** (design-time, not now): a discoverable MCP server (the literal
  fit for "an AI with skills discovers and calls capabilities") versus a curated REST +
  OpenAPI surface, or both. Which serves the bring-your-own-agent goal best?
- **Which capabilities first?** A small, high-value slice (add-to-library, upcoming events,
  talk sign-up) versus a broad API. What handful is worth exposing before the rest is noise?
- **Holding the trust line.** An LLM acting *as you* can push low-quality content into
  *shared* spaces (the library, sign-ups). How is quality held: draft/review state,
  narrower-than-you scopes, rate limits, provenance ("added via agent")? This is the
  agent-generalization of 0008's write-only trust concern.
- **Credential lifecycle & home.** Expiry, revoke, rotation, per-token scopes: reuse the
  SCIM-token lifecycle pattern in [[docs/product/identity]], or a distinct personal-token
  concept? Which context owns it (identity is the obvious candidate)?
- **Identity & org scoping.** Keycloak-issued personal OAuth token versus a homegrown API
  key, and how a personal token relates to the signed `org` claim (a member belongs to many
  Organizations: is a token scoped to one, or does it carry the switch).
- **Attribution.** Should an agent-performed act be distinguishable from a human one to the
  rest of the community, and does that visibility matter for trust?
- **Relationship to 0008.** Does the Teams/Slack bot become one *consumer* of this surface,
  or stay a separate first-party adapter?

## Success signal

Members who rarely or never open the web app nonetheless show up in the community
(content added, talks signed up for, "who knows X" lookups), arriving through personal
agent credentials rather than the UI. A stronger signal: the surface is adopted by more than one
kind of agent or script, not just a single first-party integration.
</content>
</invoke>
