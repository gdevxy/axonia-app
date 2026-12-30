# ADR-0016: The off switch is enforced at axonia's request edge

- **Status:** Accepted (the switch has no operator surface since ADR-0067; the enforcement stands)
- **Date:** 2026-07-27
- **Scope:** Repository-wide (the `axonia` monorepo)

## Decision

An Organization that is not `ACTIVE` is refused by **axonia's own request edge**, not by the identity provider.

Concretely: a single filter, `OrganizationLifecycleFilter`, sits on the `OrganizationResolver` seam, the one place every authenticated request already resolves its Organization (it is what sets the `app.current_org` GUC for row-level security).
It reads the registry row once and decides the request from the lifecycle state it finds there.

| Resolution | Outcome |
| --- | --- |
| No Organization resolved | Pass through |
| Organization not in the registry | 401, `code: unknown_organization` |
| `ACTIVE` | Pass through |
| `SUSPENDED` | 403, `code: organization_suspended` |
| `CLOSED` | 403, `code: organization_closed` |

Because that seam is credential-agnostic, one gate covers all four ways into the product: a Keycloak-issued JWT, an axonia-issued impersonation session ([[docs/adr/0015-impersonation-sessions-are-axonia-issued]]), an agent personal access token, and a SCIM directory-sync token.
The refusal is `application/problem+json` everywhere except `/scim/v2/**`, which gets the same status in SCIM's own error schema so a customer's directory sync fails legibly rather than off-spec.
Every refusal carries a machine-readable `code`, which is the difference between a screen that can name the state and a bare 403 the frontend cannot interpret.

Keycloak is not asked to do anything.
It keeps issuing tokens for a suspended Organization, and those tokens keep being perfectly valid tokens.
They just cannot buy anything.

## Context

[[docs/roadmap/0038-safe-teardown-deprovisioning-an-organization]] shipped the lifecycle core that Close needed: a stored `lifecycle_state` on `organization`, `suspend` and `unsuspend` transitions, an audited pair of operator actions, and a roster facet.
What it did not ship was any consequence.
Nothing on the request path read the column, so a suspended Organization's members kept signing in, kept reading, kept writing, and kept syncing their directory exactly as before.
Suspension was a staging flag for Close wearing the name of an off switch, and [[docs/roadmap/0040-soft-disable-suspend-or-archive-an-organization]] opened with precisely this question: where is the switch actually enforced?

There were two candidates.
The first is upstream: disable the Keycloak Organization, or disable each of its members, so the identity provider stops handing out anything that names the Organization.
The second is this one.
Four independent arguments favour the edge, and each of them is on its own sufficient.

**It bites immediately.**
Whatever the identity provider refuses, it refuses only *new* tokens.
Every token it has already handed out stays valid for its full lifetime, because axonia validates a JWT against the realm's signing keys rather than asking Keycloak about it on each call.
A member mid-session therefore keeps working until their token expires, so the account is not off, it is off *soon*.
An off switch whose effect is scheduled is not an off switch.

**It covers every credential, not just interactive sign-in.**
Three of axonia's four credential paths are not Keycloak's to refuse.
An agent personal access token and a SCIM directory-sync token are minted and validated by axonia, and so is an impersonation session bearer.
Neither upstream variant reaches any of the three, because none of them asks Keycloak for anything.
The two variants differ only in what they do to the fourth path, interactive sign-in: disabling the Organization refuses new Organization-scoped tokens while the member still signs in perfectly well (see the next argument), and disabling each member stops that member from signing in at all.
So the best case upstream is that a suspended customer's *people* are stopped while their directory sync keeps landing writes and their agents keep acting, and the likelier case is that even the people are not stopped, only their access to that one Organization is.
Neither is an account that is offline, and neither is what the operator believes they just did.

**The upstream switch reaches less than its name suggests, and the part that would reach further does not reverse cleanly.**
A Keycloak Organization does carry an `enabled` flag, and it is not nothing.
Measured against the version this repo pins, `quay.io/keycloak/keycloak:26.6` in `backend/compose.yaml` (the running server reports 26.6.4): with the flag off, the authorize endpoint redirects straight back with `error=invalid_scope` for `organization:<alias>`, and a direct grant for the same scope is refused identically.
No new token can carry that Organization's `org` claim while it is off.
What the flag does not do is stop the person.
The same member, authenticating with their own realm credentials and simply not asking for the organization scope, signs in exactly as before and receives a realm token with no `org` claim.
So the flag governs the Organization scope, not the member, and the only upstream way to stop the member themselves is to disable each of them individually.
That variant is lossy in one direction: a member already disabled before suspension is indistinguishable from one disabled by it, so unsuspend cannot know whom to leave alone.
The edge gate reverses by flipping one column, with no upstream state to reconstruct and nothing to get wrong.

**It can say why, where the upstream refusal actively cannot.**
`invalid_scope` is the same answer Keycloak gives for an Organization that was deleted, renamed, or never existed, and axonia already reads it that way.
`AuthScopeRecovery` treats it as a stale Organization, forgets the stored choice, and silently re-authorizes with no organization scope at all.
Suspending by disabling the Organization would therefore drop every member into the lobby without a word, through a recovery path built to absorb precisely that signal.
The per-member variant is no better, only louder: on the same pinned version it answers a disabled member with `invalid_grant` and "Account disabled", which is a Keycloak refusal in a Keycloak flow, says nothing about the customer's account being suspended, and is indistinguishable from a member an administrator disabled for their own reasons.
Only the product can tell a member that their organization's account is suspended rather than gone, and only if the refusal it meets carries a reason.

## Consequences

- Suspension takes effect on the customer's next request rather than after a token lifetime, so an operator who suspends an account can say the account is offline in the present tense.
- Unsuspend is one column write. There is no upstream state to reconstruct, no per-member disabling to undo, and nothing that can be half-restored.
- Keycloak keeps issuing tokens for a suspended Organization, and that is deliberate: the token is not the capability, the request is. A member's credential survives suspension intact and works again the moment the account comes back, which is what makes the state genuinely reversible.
- `/ops/**` is exempt by construction. Operator authentication produces an `OperatorAuthentication`, which is neither a `JwtAuthenticationToken` nor an `OrganizationBoundAuthentication`, so the shared resolver returns empty for it and the gate passes the request through. That exemption is what makes unsuspend possible at all while the account it targets is off, so it is pinned by a test rather than left to a type coincidence nobody declared on purpose.
- The edge is the whole surface. The backend runs no scheduled work, so every effect axonia produces is downstream of an HTTP request, and a gate on the request path is a gate on the product. No second enforcement point is owed.
- Enforcement adds no read at all. `UserProvisioningFilter` was already fetching the registry row on every authenticated request to check the Organization existed; the gate took that lookup over rather than adding one beside it, and decides existence and lifecycle from the same row. The hot path carries exactly the read it carried before.
- The gate is kind-agnostic. `OrganizationService.suspend` refuses a Community Hub today, and if that ever changes it costs one transition guard rather than a second enforcement design.
- The frontend gains an honest terminal state instead of a wall of failing requests, because the refusal names itself. That screen is the visible half of this decision.

## Trade-offs

- axonia now owns the enforcement, which means a future credential that reaches the application without passing the resolver would also skip the gate. The mitigation is that the resolver is also the row-level-security seam, so a request that misses it has a much larger problem than lifecycle; but the coupling is real and a new credential shape must be added to the seam, not beside it.
- Keycloak's picture of the world and axonia's now diverge. An operator reading the identity provider sees a live Organization issuing tokens to a customer who is entirely offline. The back-office is the only place the truth is legible, which is acceptable because it is the only place the switch is thrown.
- Suspension does not invalidate anything. Tokens, personal access tokens and SCIM tokens all survive it, so a leaked credential is no less dangerous during suspension than before it. Suspension is a commercial lever, not a security response; revocation remains its own act.
- The refusal happens per request rather than at the door, so a suspended customer's traffic still reaches axonia and is still authenticated before it is refused. That is the price of refusing at the only seam that sees all four credentials, and it is a cheap price: the decision is one already-loaded registry row.
- Authentication is not entirely free of side effects, so "refused" is not quite "as if the call never happened". The security chain runs ahead of the gate, and while it authenticates a token-bearing caller it stamps `last_used_at` (`ScimTokenAuthenticationFilter`, `PersonalTokenAuthenticationFilter`) and spends that token's rate-limiter budget. A refused call therefore still moves both. Neither reads or writes anything the suspended Organization owns beyond its own credential row, so this is an accuracy wrinkle in "when was this token last seen", not a hole in the switch.
