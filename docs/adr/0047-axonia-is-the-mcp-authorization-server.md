# ADR-0047: axonia is the MCP authorization server; Keycloak stays the identity provider

- **Status:** Accepted
- **Date:** 2026-09-24
- **Scope:** Repository-wide (the `identity` and `agent` bounded contexts, `edge/`, `frontend/`)
- **Roadmap:** [[docs/roadmap/0024-bring-your-own-agent.md]]
- **References:** [[docs/adr/0036-the-edge-is-the-oauth-client.md]], [[backend/docs/adr/0004-mcp-tokens-act-with-user-bound-permissions-only.md]]

## Decision

**axonia is the authorization server for the MCP endpoint.**
`/mcp` gains the MCP authorization flow alongside the personal access tokens it already accepts.
axonia serves the protected-resource and authorization-server metadata, issues authorization codes and opaque access and refresh tokens, and answers the token and revocation endpoints itself.
Keycloak stays the identity provider behind the flow: the consent page sits behind the same sign-in guard as the rest of the app, so a person reaches it through the usual Keycloak login, enterprise SSO included.

**Clients are identified only by Client ID Metadata Documents (CIMD), never by Dynamic Client Registration (DCR).**
The MCP spec's 2026-07-28 revision deprecates DCR in favour of CIMD, and CIMD needs no open registration endpoint on axonia.
A client's `client_id` is the HTTPS URL of its own metadata document, and the authorization server metadata advertises no `registration_endpoint`.
Only hosts on `axonia.mcp.oauth.trusted-client-domains` are resolved: `claude.ai` by default, and an empty list turns the flow off.

**Tokens are opaque and hashed, like personal access tokens.**
An access token (`axa_`) and a refresh token (`axr_`) are looked up by SHA-256 hash, the same shape `identity/pat/PersonalAccessTokens` already uses, so a check for one is a check the reviewer of that code has already read.

**Consent, including organization choice, is an axonia concern, not a Keycloak one.**
The consent page is a focused card outside the app shell, on the SPA route `/oauth/authorize`.
It reuses the organization switcher and the `AgentScope` catalog, so which organization a token acts in and which permissions it carries are decided on the same surface a member already uses to switch organizations and mint personal access tokens.

**No Spring Security authorization server module.**
A thin axonia OAuth layer is built instead, in the `agent` and `identity` bounded contexts, reusing `oauth2-core` for parameter names, grant types and error codes, and a small hand-rolled `Pkce` value tested against the RFC 7636 test vector.

## Context

Claude Code's MCP client requires the authorization flow for any server it is pointed at with no bearer token, and a growing share of MCP clients follow it: the endpoint currently accepts only a personal access token pasted by hand, which is a fine credential for a script and friction for a person connecting an interactive agent for the first time.
Enterprises evaluating axonia expect a credential their SSO can gate and their admins can see, not a bearer secret a member copies from a settings page.
[[docs/roadmap/0024-bring-your-own-agent.md]] shipped the personal access token as the first, simplest path and deferred "spec-compliant MCP OAuth" for exactly this reason.

Two authorization servers already sit in the stack for different purposes.
Keycloak issues the session that signs a person into the web app, behind the edge OAuth client [[docs/adr/0036-the-edge-is-the-oauth-client.md]] describes.
axonia's own backend already issues and checks personal access tokens for the MCP surface, scoped to user-bound permissions as [[backend/docs/adr/0004-mcp-tokens-act-with-user-bound-permissions-only.md]] records.
Adding the MCP authorization flow means choosing which of the two becomes the authorization server an MCP client talks to, or building a third option.

## Alternatives considered

**A: Keycloak as the authorization server.**
Rejected.
It needs the experimental `cimd` realm feature, and for an exact audience also `resource-indicators`, turned on for the realm every sign-in already uses, so an experimental flag protecting one new surface would sit on the login path for every member.
The `org` claim mapper lives on the `axonia-frontend` client and never reaches a CIMD client, so organization scoping would need duplicating or reworking.
Organization choice for a member of more than one Organization is unproven on a Keycloak consent screen, which is also all-or-nothing over scopes rather than per-permission.
Listing or revoking a connection from axonia would need new Keycloak Admin API roles, and a revocation would not take effect before the issued access token expires, unlike a hash lookup axonia controls end to end.

**C: Pre-registered Keycloak clients only.**
Rejected.
It avoids both CIMD and a Keycloak authorization-server upgrade, but it leaves every new MCP client host, Claude Code today, another agent tomorrow, to a realm change, which is exactly the friction CIMD exists to remove.

## Consequences

- axonia owns a token endpoint, `POST /oauth/token`, and its own rate limit, rather than delegating that traffic to Keycloak.
- Revocation is immediate: `POST /oauth/revoke` and the Disconnect action both invalidate a hash lookup axonia holds, with no wait for a Keycloak-issued token to expire.
- OpenCode and any other DCR-only client are unsupported until one ships a CIMD client identity; this is deliberate, tracked as deferred scope rather than a gap.
- A new client host is a configuration change, an addition to `axonia.mcp.oauth.trusted-client-domains`, not a realm change or a code change.
- Listing a host trusts it with more than its document: a client may return the browser, and so the authorization code, to an `https` address on its own `client_id` host, as Claude Desktop and claude.ai do.
  Only a host whose every path its owner controls belongs on the list; one where third parties can publish files would let any of them register a return address there and collect codes.
- Keycloak's role is unchanged everywhere else: it remains the one place a password is checked and the one source of enterprise SSO, and the consent page reaches it through the same sign-in guard as every other authenticated route.
