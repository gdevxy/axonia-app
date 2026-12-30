# ADR-0004: MCP tokens act with USER-bound permissions only

- **Status:** Accepted
- **Date:** 2026-07-11
- **Scope:** `dev.axonia.agent` (backend)
- **Relates to:** `security-review.md` Finding 11

## Decision

The synthesized JWT that `PersonalTokenAuthenticationFilter` builds for an MCP call deliberately carries `.claim("groups", List.of())`.
An agent acting on a member's personal access token therefore holds only the RBAC permissions granted through `USER`-typed `RoleBinding`s.
Any permission the same member holds solely through a `GROUP`-typed `RoleBinding` is not available over MCP.
This is intentional and stays fail-closed by design, not an oversight to be fixed by widening the claim.
If a member needs an admin-level permission to be usable from their agent, the fix is to grant that permission through a `USER`-typed binding, not to populate the synthesized JWT's `groups` claim.
The behavior is pinned by `PersonalTokenAuthenticationFilterTest.synthesizedJwtCarriesNoGroups_soOnlyUserBoundPermissionsApply`, which asserts the synthesized JWT's `groups` claim is empty.

## Context

Finding 11 in `security-review.md` observed that `CurrentToken.groups()` feeds the RBAC gate, and the RBAC gate matches `GROUP`-typed `RoleBinding`s against those group names.
Because the personal-token filter always synthesizes `groups=[]`, an MCP caller can be denied a permission that the same member's web session would grant through a group membership.
The security review flagged this as fail-closed and therefore not an escalation, but asked for an explicit decision: either populate real group memberships into the synthesized JWT, or document and test the USER-only behavior as intended.
Populating real group memberships was considered and rejected.
The only membership source available to this filter is `PersonalTokenPrincipal`, which carries no group information at all, so any group population would have to come from the IdP group directory (`IdentityProviderDirectory`), and `application.properties` marks that directory as "admin only, NEVER on the auth path".
Even setting that constraint aside, the directory's group names are display names sourced from SCIM, and they are not guaranteed to match the group-claim names Keycloak emits into a normal user session's JWT.
Feeding directory names into the synthesized claim could therefore either silently fail to match any `RoleBinding` or, worse, coincidentally match a `RoleBinding` the token owner was never meant to receive through this path, changing the trust model in a way no one asked for.
Keeping `groups=[]` avoids both risks and keeps the MCP trust boundary simple: a personal access token can only exercise what its owner holds directly, never what they hold transitively through a group.

## Consequences

A member who can perform an action in the web app through a group-derived permission may be denied that same action when acting through an MCP agent, until the permission is also granted through a `USER`-typed binding.
This functional gap is expected and is the whole point of the decision: it is documented here rather than silently discovered by an operator.
Community-level checks such as `isMember` and `isOrganizer` are unaffected, because they are backed by database membership rows, not by the `groups` claim.
If the RBAC model ever introduces an allow-by-default rule or a `GROUP`-scoped deny semantic, `groups=[]` would need to be re-evaluated, because an empty group list would then no longer be uniformly safe.
The regression test pins the current, safe behavior so any change to the synthesized claim is a deliberate, reviewed decision rather than an accidental drift.

**Amended 2026-08-27, after implementation:** until this date nothing enforced the decision above as a rule about agents specifically, and the synthesized claim's emptiness only happened to produce the right outcome.
`CurrentTokenCallerIdentity.groups()` treats any empty `groups` claim, agent or not, as a signal to substitute reconciliation keys read from the SCIM-synced directory, and every MCP token carries an empty claim by construction, so every agent request took that substitution.
A SCIM client chooses its own `externalId`, and `GROUP`-typed `RoleBinding`s match on it, so a member holding `SCIM_WRITE` without `ROLE_ASSIGN` could mint a personal access token, provision a SCIM group whose `externalId` matched an Owner-bound `GROUP` binding, add themselves as a member, and have every subsequent agent request for that token evaluate as Owner.
`CurrentToken.isAgentToken()` now enforces the decision directly: it reads the `tokenId` claim that only a personal-access-token-derived JWT carries, and `CurrentTokenCallerIdentity.groups()` checks it first, returning no groups unconditionally before the SCIM-directory substitution is ever reached.
A browser session carries no `tokenId` claim, so the substitution described above is unaffected for a person.
This also holds independently of a change not yet shipped that would move group resolution off the token claim onto the org-scoped directory for every caller: that change is correct for a person and would otherwise have reopened this exact gap for an agent.
