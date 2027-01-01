# Product: Organizations

- **Status:** Live - the **Organization is now the hard isolation root** (the former two-level `tenant → organization` model is collapsed into one boundary). Cross-Organization membership, the `GET /me/organizations` switcher read, and token-scoped switching are shipped and verified against the live identity provider. Organizations now come in two **kinds** - enterprise and self-serve Community Hub. Every Organization, of either kind, is **born complete or not at all**: registry identity, role catalogue, an Owner, and its three starting vocabularies, together in one stroke. No surface of the Cloud creates an enterprise Organization today; the Self-hosted edition founds its own at its first start, with an Owner bound to the directory group its configuration names. A token naming an Organization outside the registry is rejected outright, never a reason to create one. An Organization also carries a **lifecycle state**, and it is a real one: an Organization that is not active serves no requests at all.
- **Context:** `dev.axonia.organization` + `dev.axonia.identity` (backend) · `src/features/identity` + `src/features/admin` (frontend) · `src/cloud/features/sso` (login methods and domain claims)
- **Roadmap:** [[docs/roadmap/0006-enterprise-foundation]] · [[docs/roadmap/0021-self-serve-social-signup-and-community-hubs]] · [[docs/roadmap/0040-soft-disable-suspend-or-archive-an-organization]]
- **Decision:** [[docs/adr/0011-organization-as-the-single-tenancy-boundary]] · [[docs/adr/0012-enterprise-organizations-are-provisioned]] · [[docs/adr/0016-the-off-switch-is-enforced-at-axonias-request-edge]] · [[docs/adr/0067-axonia-online-has-no-back-office]] · [[docs/adr/0072-anybody-can-open-a-company]] · [[backend/docs/adr/0002-cross-organization-identity-and-token-scoped-switching]]
- **Updated:** 2027-01-01

## Purpose

axonia mirrors **Confluent Cloud's** tenancy: the **Organization** is the hard,
RLS-enforced isolation root, and one human identity can belong to **several** Organizations
and **switch** between them. There is no longer an in-tenant sub-unit and no
`X-Axonia-Organization` header — the older "soft organization inside a tenant" model was
collapsed because its sub-boundary was under-enforced (a class of cross-org enumeration bug)
and because Confluent's real shape is a single hard Organization with cross-org switching.

An Organization is a **fully isolated peer**: each one provisions a given person
independently, scopes its own communities, roles, and SCIM directory, and is walled off from
every other Organization by Postgres row-level security keyed on the signed `org` claim. A
person who belongs to two Organizations has a separate profile and separate role bindings in
each; switching changes the product entirely, the way switching organizations does in
Confluent.

## Ubiquitous language

- **Organization** — the hard tenancy boundary and unit of isolation. Every domain row
  carries an `organization_id` (string) and is fenced off by RLS on `app.current_org`. A
  person belongs to zero, one, or many Organizations.
- **Active Organization** — the single Organization a caller is currently acting within,
  carried as the **signed `org` claim** on their token (not a header). RLS keys every query
  on it. A token with **no** `org` claim belongs to a person acting within no Organization:
  they see no organization-scoped data at all (fail-closed, exactly like an anonymous
  caller), while the organization-agnostic surfaces — their own profile, their switch
  candidates, hub discovery and creation — keep working.
- **Kind** - what governs an Organization: **enterprise** (SSO/SCIM, founded
  complete, always private, never mixed with the public hub space) or **Community Hub**
  (self-serve, created by whoever makes one, who becomes its Owner). One entity, two
  governance modes; the hub side is described in [[docs/product/hub]].
  A hub can become an enterprise Organization, and never the other way round.
- **Founding** - bringing an enterprise Organization into existence, **complete or not at
  all**: registry identity, role catalogue, an Owner binding, and its three starting
  vocabularies, in one stroke. The Self-hosted edition founds its Organization at the first
  start. In the Cloud anybody opens one, and a company with a contract is provisioned by an operator.
- **Lifecycle state** - what an Organization currently is to the business, independent of anything inside it.
  **Active** is serving.
  **Suspended** is reversibly off: the account exists in full and answers nothing.
  **Closed** is torn down and terminal.
  It is a fact about the account, not about any person in it: suspending touches no membership, no role binding, and no row of the customer's data.
- **The off switch** - the single gate that makes a lifecycle state consequential, sitting on the seam every authenticated request already crosses to resolve its Organization.
  Suspension without it is a label; with it, "this account is offline" is true in the present tense rather than true once the last issued token expires.
- **Visibility** — whether an Organization can be found and joined freely: **public** (only
  possible for hubs — listed in discovery, instant self-join) or **private** (invisible to
  non-members). Enterprise Organizations are always private.
- **Membership** — a person's belonging to an Organization, **owned by Keycloak** (the
  identity provider). One Keycloak user (`sub`) is a member of N Keycloak Organizations within
  one realm. Membership is the prerequisite for being issued an Org-scoped token.
- **Per-Organization profile** — the downstream directory row (`identity_user`, keyed by
  `(organization_id, sub)`) that each Organization holds for a person: display name, email,
  groups, org-unit. What the Organization's own connection asserts about groups is read here and in no other Organization. Provisioned independently per Organization, JIT or via SCIM. Distinct from
  membership, which lives in Keycloak.
- **Switcher** — the account-area control that lists the Organizations a person can switch
  into, driven by `GET /me/organizations`. Unobtrusive for a single-Organization user; a
  clear empty state for none.
- **Token-scoped switching** — changing the active Organization by **re-issuing the token**
  scoped to a different Organization the person is a member of (a seamless re-authorization
  against the identity provider — a refresh can only narrow a token's scope, so switching
  always re-authorizes), equivalent to Confluent's `login --organization`. The active Org is
  bound to the authenticated session, never selected per-request from a multi-org token.
- **Organization registry** - the local record of every Organization's core identity and
  governance facts: an opaque id (the isolation key, never a human-readable handle), name,
  kind, lifecycle state, and the communications kill switch.
  It is written whole at founding for enterprise Organizations (never a side effect of a
  token showing up) and at creation for hubs.
  A hub's public-facing facts - visibility, tagline, member count, its **mark** (badge +
  accent colour shown on its public card), and its **public address** - are not registry
  metadata at all.
  They live on the hub's own card, owned by the hub module and kept in step with the
  community's edits, described in [[docs/product/hub]].
  The source of truth for *membership* is Keycloak; the registry holds identity and lifecycle
  facts about the Organization itself, never what a hub shows the outside world.

## Capabilities

- **Belong to several Organizations.** One identity can be a member of many fully isolated
  Organizations; each provisions that person independently.
- **See only your active Organization's product.** Communities and every sub-resource are
  RLS-scoped to the active Organization. Nothing from another Organization is readable or
  writable, by construction.
- **List the Organizations you can switch into.** `GET /me/organizations` returns the
  caller's Organizations (id + name), authorizing on the identity (`sub`) alone — it ignores
  the active-`org` claim, so even an Org-scoped (or not-yet-scoped) token can enumerate its
  peers. Each row also wears its community's mark **where the caller may already see the
  hub's card** (public hubs, plus the active Organization); a row whose card is not
  visible simply stays unadorned. Decoration never filters.
  The identity provider decides what you belong to, and the registry says what it is called.
  An Organization that was deleted here is not listed, also while the identity provider still holds it.
- **Switch Organizations from your profile.** The switcher triggers a silent token re-scope;
  subsequent requests key RLS on the newly active Organization without a full re-login.
- **Follow a link into the Organization it names.** A link from a message carries its Organization.
  Opened from another Organization the person belongs to, the Cloud app switches into it once per tab and drops the marker.
- **Stay isolated by default.** With no Organization in force, the safe outcome is *nothing*,
  never *everything*: a query that forgets to scope itself, or a request with no `org` claim,
  sees and writes no rows.
- **Found an enterprise Organization.** It is born **complete or not at all**: registry row,
  role catalogue, an Owner binding, and its three starting vocabularies, in one stroke.
  The Self-hosted edition does this at its first start, for the Organization and the Owner
  directory group its configuration names.
  Whoever is a member of that group is Owner from their first sign-in, resolved live by the
  identity provider.
- **Read your active Organization.** The product exposes only the *current* Organization
  (`GET /axonia/organizations/current`): its id, name, kind, lifecycle state, whether
  communications are enabled, and its member tally.
  A company also says whether a person opened it, whether its invite links are on, whether a connection exists, and whether it has a company login, which a directory in use counts as too.
  Reading never creates anything, for either kind. A token naming an Organization the registry does not know is
  **rejected outright**, never a reason to conjure one: a stale session scoped to a deleted
  hub, or a realm and database that have drifted apart, fails loudly rather than resurrecting
  or silently tolerating a phantom Organization. Who may act within one is the role bindings of [[docs/product/access]].
  Opening, converting, renaming and deleting are owned by [[docs/product/hub]], for communities and for companies that a person opened, and deletion removes the registry entry with everything else.
  A provisioned company has no in-app surface to delete it.
- **Remove somebody, and let them back in.** An Owner removes a person from the users list, or in a community hub from its member list.
  Their access ends with their next request, whatever credential it carries: roles, community memberships and the profile end in one act, and what they contributed stays.
  A removed person is refused by every way in, including Discover, an old invite link and a new one, until an Owner lets them back in as a Member.
  Somebody let back in is no longer managed by the company login: they belong to the Organization like anybody who joined by a link.
  Removing can also reset the invite links, so that a link already passed around opens nothing.
- **Leave.** A member of an enterprise Organization leaves it themselves.
  Leaving sets no block, so an Owner can let them back in and, in a hub, an invite or Discover works again.
- **Meet one calm screen when a membership has ended.** Whoever still has a tab open sees that the membership ended and a way to the lobby, never a sign-in loop.
- **Leave directory-managed people to the directory.** A person the customer's directory manages is neither removed nor able to leave here, since the next sync would undo it.
  When the directory switches them off, their membership ends as well: their next request is refused and the Organization leaves their list.
  Their roles and communities stay, and are theirs again once the directory switches them on.
  The users list shows them as switched off in the directory, which is where they are switched on.
  This holds while the directory has a SCIM token that is neither revoked nor expired.
  Without one an Owner decides: they let a switched-off person back in, and remove somebody the directory used to manage.

- **Be switched off, and switched back on.** A suspended or closed Organization serves nothing.
  Every request naming it is refused, whatever credential it arrives on: a member's token, an agent's personal access token, or a directory-sync token.
  The refusal names the state rather than being a bare denial, so the product can tell a member that their organization's account is suspended and that nothing has been deleted, instead of showing them a wall of failing requests.
  A hub in either state also leaves the public directory, has no public page and takes in nobody new.
  Nothing is deleted and no credential is revoked, so unsuspending restores the account whole.
  That is what makes the state a reversible switch rather than a slow teardown.
  No surface of the product throws the switch today: the state is changed in the database, and the refusal reads it on every request.

A production database starts with **no Organizations at all**. Every Organization is created
deliberately: Community Hubs and companies by whoever opens one, provisioned companies through
founding. The `default` Organization that older documents mention was an artifact of
the tenant-to-Organization migration and no longer exists (see
[[docs/adr/0011-organization-as-the-single-tenancy-boundary]]). DEV recreates `default` and `acme`
through `backend/cloud/src/main/resources/db/devseed/R__dev_seed.sql` for local work only.

## Model & rules

- **An Organization is born complete or not at all.** Registry identity, role catalogue, at
  least one Owner, and its three starting vocabularies are created together, in one stroke,
  never a bare registry row with nothing behind it. A half-built Organization is worse than
  none, because it looks reachable and is not.
- **Changing its kind leaves an Organization the same one.** Its identifier stays, so sessions, links and everything that refers to it go on.
  It takes a name of its own, its Owner role gains every permission that applies now, and who holds which role stays.
- **The departure is a record of its own.** It names the Organization, the person, whether they were removed, left or were switched off by the directory, and when.
  It is not a flag on the profile, and it does not say who did the removing.
  A removal by an Owner stands whatever the directory says, and only an Owner lifts it.
  Where the directory has switched a removed person off as well, it switches them on first.
  The directory lifts its own switch-off, and brings back somebody who left when it switches them on.
- **An Organization keeps an Owner.** The last Owner can neither leave nor be removed, and nobody removes themselves.
  An Owner who is switched off is no other Owner.
  The directory itself is never refused, so it can switch off the last one.
  Changes to who belongs wait for each other per Organization, so two Owners acting on one another at the same moment still leave one.
- **The first Owner of a company somebody opened is that person.** They have an account of their own, so nothing has to be connected first.
- **A provisioned Organization's first Owner is a directory group, not a person.** Whoever the
  customer's identity provider places in that group is Owner from their first sign-in, resolved
  live at token issuance rather than fixed at provisioning time. A person-shaped Owner cannot
  work here: the customer's own directory has no `sub` to crown until it is connected, and
  connecting it is itself an Owner-only act.
- **An unrecognized Organization is never created on the fly.** A token naming an Organization
  absent from the registry is rejected outright; nothing about a token showing up can bring an
  Organization into being. This holds for every caller, not only a first one.
- **The Organization is the hard data wall.** Isolation is enforced by Postgres RLS on the
  signed `org` claim (`app.current_org`), fail-closed at both ends. There is no soft
  sub-boundary and no `X-Axonia-Organization` header.
- **Membership lives in Keycloak; profiles live here.** Keycloak owns who is a member of
  which Organization (and enforces it at token issuance). The per-Organization `identity_user`
  profile is the downstream, JIT/SCIM-synced directory row — one per `(organization, person)`.
- **The active Organization is a signed claim, not a request parameter.** Switching re-scopes
  the session via Keycloak; the backend only validates the claim it already trusts and lists
  candidates. The backend mints no tokens.
- **`/me/organizations` enumerates outside RLS, decorates inside it.** The membership list
  authorizes on `sub` only, never reads the `org` claim, and works for a token with no active
  Organization yet. The card-look decoration is the one thing it reads locally - and only
  hub cards the caller's scope may already see; an invisible card can never leak through
  a membership row.
- **Same person, same `sub` across Organizations.** A human spanning Organizations resolves
  to one Keycloak user; switching is only possible because the `sub` is constant. No cross-IdP
  email linking.
- **Per-Organization role bindings.** Roles and bindings are scoped to the active Organization
  (RLS-isolated); the same group name in two Organizations grants independent permissions.
- **An Organization that is not active serves no requests.** The check lives on the one seam every authenticated request already crosses to resolve its Organization, which is the same seam that fences the request under row-level security.
  Putting it there is what makes a single rule cover every way into the product, rather than one rule per surface that a new surface can quietly forget.
- **The switch bites on the next request, not at the next sign-in.** Suspension asks nothing of the identity provider.
  It keeps issuing perfectly valid tokens for a suspended Organization; those tokens simply buy nothing.
  Refusing at token issuance instead would have let every already-issued token work out its full lifetime, would never have reached the credentials the identity provider does not mint, and could not have said why it refused.
- **Suspension is not revocation.** Every credential survives it intact and works again the moment the account comes back, which is exactly what makes the state reversible.
  A credential that must be stopped is stopped by revoking it, and that remains its own act.
- **Being suspended never confiscates an invitation to somewhere else.** The surfaces authorized by what the caller holds rather than by the Organization they stand in - a public hub's card, an invite code - stay open to a signed-in member of a suspended Organization, because they are already open to a stranger.
  Nobody may get *less* access by being signed in than they would get signed out.

## Boundaries

This context owns **Organization identity, lifecycle, and the registry of core governance
facts** - id, name, kind, lifecycle state, and the communications kill switch.
It deliberately does **not** own:

- **A hub's public card** - visibility, tagline, member count, its mark, and its public
  address are owned by [[docs/product/hub]], not this registry.
  A private or enterprise Organization has none of these at all, rather than a private-shaped
  value of them.
- **Membership** — owned by Keycloak (the identity provider) and read through the
  `OrganizationMembershipSource` port in [[docs/product/identity]]. This context holds local
  display metadata, not the membership truth.
- **RBAC roles and permissions** — who may do what inside an Organization is governed by
  [[docs/product/access]]. Membership says *you belong here*; a role assignment says *you may
  do this here*.
- **The authentication seam and the RLS isolation guarantee** — owned by
  [[docs/product/identity]] (the signed `org` claim and the row-level-security convention).
- **What a locked-out member sees** - the named screen that offers them the way into another Organization is the product app's, and it exists only because the refusal here carries a reason a screen can read.
- **Communities, memberships, and sub-resources** — RLS-scoped to the active Organization via
  their `organization_id`, but their domain logic lives in
  [[docs/product/communities-and-membership]] and the events, knowledge, recognition, and
  health contexts.

Now shipped (previously deferred): the **consumer / self-serve tier** - Google/GitHub
sign-in with no enterprise Organization, self-serve creation and joining of Community Hubs.
It landed exactly as the 0..N-membership model anticipated: a hub *is* an Organization, and
the self-serve life-cycle around it (create, discover, preview, join) is owned by
[[docs/product/hub]].
The only sanctioned relaxation of isolation that came with it: a public hub's card - owned
by the hub module, not this registry - is readable across Organization boundaries, and
nothing else is.

Still deferred: **team / department / business-unit modelling** *within* an Organization
(the `teamOf` seam and health's cross-team reach) is owned elsewhere; an Organization here
is the flat isolation boundary.
