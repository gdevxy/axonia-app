# Product: Access (roles, permissions & admin console)

- **Status:** Live - RBAC scoped to the single Organization boundary; a catalog of 22 open permissions, plus the two the Cloud's single sign-on module contributes and the two a Self-hosted installation's mail server contributes, **classified by the Organization kind it applies to**, so a self-serve Community Hub never offers, grants, or holds the enterprise-only permissions (SSO, directory sync, community-kind catalog, starting a community, reading every community's health, whole-Organization data export); predefined system roles (Owner and Member, both seeded; any further role is a custom one); directory-driven admin Users roster; group-derived role provenance; assignee counts; and a user's groups (all powered by the SCIM-synced directory).
  Community creation is a granted capability, offered in an enterprise's roles matrix like any other, and every Organization (hub or enterprise) receives a kind-appropriate system-seeded role catalogue at birth.
  An enterprise Organization's Owner role is bound at founding, to the directory group a Self-hosted installation names in its configuration.
  Every act that moves authority - authoring a role, changing one, granting a binding and revoking one - is held to what the person doing it can already do, an Organization can never be left with nobody bound to Owner, and an agent's token carries only the permissions bound to the person who minted it.
  That ceiling is **stated before it is met** rather than only enforced on the way through: a capability this account does not hold is drawn locked, and an act that reaches past the limit is offered as refused rather than withdrawn from the page.
  Reading **which roles one holds** in the active Organization is a baseline right answered without any administrative permission, and it is named on the member's own account profile.
- **Context:** `dev.axonia.access` (backend) · `src/features/admin` (frontend) · `src/cloud/features/sso` (login methods and domain claims) · `dev.axonia.broker.adapter.out.access.SsoPermissions`, `src/cloud/features/sso/permission-group.ts` (the Cloud's contributed permissions)
- **Roadmap:** [[docs/roadmap/0006-enterprise-foundation]] · [[docs/roadmap/0048-the-periodic-roundup]] · [[docs/roadmap/0080-a-limit-nobody-could-see-and-a-role-nobody-could-read]]
- **Updated:** 2026-12-31

## Purpose

This context answers one question for every protected action in the product -
*may this person do this, in this Organization?* - and gives an administrator the
surface to shape that answer. It owns the vocabulary of authorization (permissions,
roles, and who holds what) and the single checkpoint the rest of the product asks
before letting an action through. For a CoP Leader or a customer's IT administrator it
is the place to see the people in their Organization, hand out or take back
capabilities, design the roles that bundle those capabilities, and delegate access to
whole identity-provider groups - without an engineer editing config. It is the
governance layer of the enterprise-foundation epic: identity says *who you are* and
*which Organizations you belong to*; access says *what you may do inside the one you
are in*.

## Ubiquitous language

- **Permission** - the atomic right to do one thing, written `resource:action`
  (e.g. *assign a role*, *manage SSO connections*). The unit every check resolves
  against; defined by the product, not editable from inside an Organization. The Cloud
  edition knows exactly 24 permissions, and a Self-hosted installation the 22 open ones and the two of its mail server.
  Human-readable labels and descriptions live in the frontend
  permission catalog, which is presentation only - the product's catalog is the backend's,
  and a permission the frontend does not describe is still a real permission that the
  authorization gate enforces and a role may carry. That gap can no longer open: the two
  catalogs are held together by a gate, so every permission the gate enforces is offered in
  the roles matrix.
- **Applicable permission** - a permission that is meaningful for a given Organization
  **kind**. The catalog is classified so that the enterprise-only permissions
  (managing **SSO connections**, **directory sync**, the **community-kind catalog**,
  **starting a community**, and the **whole-Organization data export**) apply only to an enterprise
  Organization. A Community Hub authenticates socially and has no SSO, no directory
  sync, an implicit single community kind, one community born with it and no room for another, and no company whose data an administrator would export
  on its behalf, so those permissions are neither offered,
  granted, nor accepted inside a hub. A hub member's own
  *Download my data* is untouched by this: it is a standing member surface owned by
  [[docs/product/privacy]], not a granted administrative capability.
  Managing **communication** is deliberately *not* classified that way even though half of
  what it governs, the quarterly roundup, is enterprise-only. The other half is the
  organization-wide mail kill switch, which governs a hub's mail just as much, so inside a
  hub the permission has one thing to govern rather than two. That is more honest than a
  second permission a hub could never hold.
- **Role** - a named bundle of permissions, owned by the Organization. A role is
  defined once for the Organization and carries permissions drawn only from the known
  catalog. Roles are either **system** (predefined, immutable) or **custom** (fully
  editable).
- **System role** - a predefined role seeded per Organization, flagged immutable. It
  cannot be renamed, re-permissioned, or deleted. Today there are two: **Owner** and
  **Member**.
- **Custom role** - an Organization-owned, fully editable role composed freely from the
  permission catalog. The escape hatch for anything between Member and Owner (e.g. a
  view-only Auditor, an operations administrator or a delegated SSO Admin).
- **Reach** - how far a role extends into one permission domain: none of it, some of it,
  or all of it. A role's reach across every applicable domain is its shape, and two roles with
  the same permission count can have very different shapes. Reach is what the roles surface
  shows at a glance, before anyone opens a role.
- **Read-only role** - a role whose every applicable permission is a right to view. It is a
  standing fact about what the role grants, not a flag anyone sets, and it is the difference
  between delegating oversight and delegating authority. A role that grants nothing applicable
  is empty rather than read-only.
- **Member** - the baseline standing of someone who belongs. It exists in two flavours by
  Organization kind: in an **enterprise** Organization it is implicit - any directory
  member is a Member, no binding rows exist. In a **Community Hub** it is an explicit
  system role (with no permissions of its own) bound to each joiner - the binding *is* the
  hub membership record, honouring "access derives solely from role bindings". Either way,
  Member grants participation, never administration or community creation.
- **Role binding** - the act of attaching a role to a *subject* within the
  Organization. This is what makes someone capable of something beyond the Member
  baseline. (Still spoken of as *granting* and *revoking*.)
- **Subject** - who a binding is given to: an individual person, or an
  identity-provider **group** (everyone in it).
- **Effective roles / permissions** - what you can actually do *right now*: the union
  of permissions from every binding whose subject is you (directly or through a group
  you belong to) within the Organization you are acting in.
- **Provenance ("via")** - how a role reached you: **direct** (granted to you as a
  person) or **via group** (you have it because you are in a bound group).
- **Ceiling** - the limit every act that moves authority is measured against: what the
  person doing it can already do.
  It governs handing authority out and taking it away alike, so nobody can create, grant,
  revoke or edit their way to a reach they do not already hold, and nobody can strip a reach
  they could not have granted.
  It is shown before it is met, not only enforced on the way through: every surface that moves
  authority says what lies past the limit while the limit is still unmet, so it is read rather
  than discovered by being refused.
- **Held group** - a directory group that arrived under a key some role binding was already
  waiting on. Binding a role to a group before the directory pushes it is the ordinary
  onboarding order, so the push is not refused; the group is held instead, confers nothing
  while it is held, and is released by somebody who could have granted those roles directly.
- **Authorization gate** - the one deny-by-default checkpoint every protected action
  passes through. It only ever asks "do you hold this permission?", never "are you an
  admin?".
- **IdP group binding** - granting a role to an identity-provider group, so every
  member of that group inherits it. In the Cloud, a group counts only when a connection of the same Organization asserted it. Honoured live from the group membership asserted
  on each request - no overnight sync stands between a binding and its effect.
  Enterprise only: a self-serve hub brokers no directory, so nothing signing in there can
  assert a group, and the surface is not offered at all.
- **Organization** - the single hard isolation boundary and the unit of
  administration. You always administer and act within the one Organization your
  session is scoped to (the signed `org` claim). Reading your own Organization's
  name and profile is a baseline right, not a grantable permission.
- **Organization access** - *within* an Organization, who may act is derived from the
  bindings that reach a person (directly or through a group). *Whether* a person belongs
  to an Organization at all - and which others they can switch into - is owned by
  identity (Keycloak membership), not by access.

## Capabilities

- **See the people in an Organization.** An administrator browses and searches all
  members of the current Organization - everyone in the directory, not only those with
  explicit role bindings - and reads each person's effective roles at a glance,
  with when they were last seen signing in, or an explicit "not recorded" where that
  predates the signal being captured. A person with no binding shows as "Member (default)".
- **Grant and revoke a person's roles.** From a user's detail, grant a role directly
  or revoke a direct grant; the binding takes effect within the Organization. Roles a
  person holds through a group are shown but managed at the group, not here.
- **See what a person can do.** A user's detail lays out each role they hold, its
  **provenance** (direct or via which group), and the **permissions** it grants - one
  place to read a person's whole reach in the Organization.
- **See role provenance.** On a user's detail, each role carries its source: **direct**
  (granted to this person) or **via group X** (inherited through a bound group). Sourced
  from the SCIM-synced directory, not from the live token.
- **See how many people a group covers.** On the roles matrix, each bound group shows
  how many members it has in the synced directory - so an administrator knows the reach
  of a group binding before they change it.
- **See a user's groups.** On a user's detail, the groups from the synced directory that
  the person belongs to are listed, independent of whether those groups are bound to a
  role.
- **Read a role, one at a time.** Roles are a list to pick from beside the one role being
  read, rather than a wall of every role against every permission. The list carries each role's
  **reach** - how far it extends into each permission domain - so the shape of a role is legible
  before it is opened. Opening one shows every domain the Organization can exercise, expanded,
  with what the role grants in each: the whole catalog is what a role is authored against, so
  none of it is hidden behind the grants already made.
  Folding is the reader's to do, not the page's: one control shuts every domain down to its
  name and its tally, and holds that across the roles opened after it, so coverage can be read
  domain by domain down the list.
  A domain the search matched opens whatever the reader shut, since a match nobody can see
  reads as a search that failed.
- **Ask which roles can do a thing.** The search answers by capability as well as by name, so
  "who can manage single sign-on" is a question the surface can answer: a role survives the
  search when its name matches or when it grants a permission the query matches, the matching
  capability is marked where it appears, and the roles that grant nothing matching are counted
  rather than silently dropped.
- **Read two roles against each other.** A second role can be pinned beside the open one as a
  read-only column, and the reading narrowed to only the permissions the two disagree on, with
  the agreeing remainder stated rather than silently removed. The open role, the pinned one and
  the search all live in the address, so a comparison is a link somebody else can open.
- **Change what a role allows by flipping one capability.** Edits apply where they are read
  rather than in a separate form, and they are serialized, so two capabilities flipped in quick
  succession cannot lose one to the other. A refused change is reported and does not stall the
  ones behind it.
- **See only capabilities this Organization can exercise.** The surface is **scoped to the
  Organization's kind**: inside a Community Hub every enterprise-only permission is dropped, and
  any domain left with nothing in it disappears with it, so single sign-on, directory sync,
  and data export are absent entirely, while catalog stays but without the community
  kinds. System roles are read-only and say so; a person holding only the right to view roles
  reads the whole surface and is offered no act on it.
- **Author custom roles.** Create, duplicate, rename, change the permissions of, and
  delete custom roles. A role that still has anyone assigned to it cannot be deleted.
- **Delegate to whole groups.** Discover the Organization's identity-provider groups
  and bind or unbind them to roles, so access follows the org chart the customer
  already maintains.
- **Vouch for a group a binding was already waiting on.** A directory group that lands on a
  key some binding already names is listed as held, saying plainly that its bindings grant
  nothing yet, with the release offered to anyone whose own reach covers every role bound to
  that key. Releasing takes effect for the key, not for one binding, so it cannot be reached
  through the least of the roles waiting on it.
- **Read the roles one holds, with no administrative rights at all.** Anyone who belongs
  reads the roles bound to them, on their own account profile, beside the Organization they
  hold them in.
  It is the role's name and nothing else: not how the role reached them, not what it grants,
  because anyone who needs to know what a role allows has the roles surface.
  The answer covers the **active Organization alone**, the only one an Organization-scoped
  read may speak for.
  Where the baseline carries no binding at all, as it does in an enterprise Organization,
  the answer is empty and the profile names the baseline itself rather than inventing a
  binding.
- **See only what you may touch, and read the limit before meeting it.** Every admin surface
  is permission-gated - an unauthorised person is told so plainly rather than being shown
  controls that would fail.
  Someone who may act, but whose own reach does not cover the act, is answered differently:
  the control stays **present and inert**, carrying the reason, because a control that is
  missing teaches nothing about why.
  So a capability this account does not hold is a locked row rather than a movable switch, the number of locked capabilities is stated once above them and not at all for someone holding every capability the page draws, a role that reaches too far stays listed in a picker without being choosable, and duplicating, deleting, granting, revoking, binding, unbinding and releasing each refuse in place.
  Renaming a role is deliberately not among them: it moves no permission and changes nobody's
  reach.

## Model & rules

### Permission catalog

Twenty-two open permissions, in the Cloud three more that its single sign-on and hub modules declare beside the code that checks them, and in a Self-hosted installation two more that its `installation` module declares, grouped by resource:

| Group | Permissions | Notes |
|---|---|---|
| **Workspace** | `organization:write`, `organization:delete`, `ownership:transfer` | The latter two are Owner-only. Reading one's own Organization is baseline, not a permission. `organization:write` is reserved for an editable Organization profile, which does not exist yet: no endpoint is gated on it today, so granting or withholding it restricts nothing. |
| **Communication** | `communication:write` | The whole of an Organization's outbound-mail governance: the organization-wide kill switch, and whether the quarterly roundup goes out. Applies to both Organization kinds. |
| **Mail server** | `mail_server:read`, `mail_server:write` | Self-hosted only, declared by the `installation` module. Seeing the installation's mail server and sender, and setting it up, testing, changing and clearing it. Write does not imply read. |
| **Members** | `member:read`, `member:write` | |
| **Roles & access** | `role:read`, `role:assign`, `role:write` | |
| **Single sign-on** | `sso:read`, `sso:write` | Cloud only, declared by the `broker` module. Gates SSO connection configuration; independently grantable from directory sync. |
| **Invitations** | `invite:write` | Cloud only, declared by the `hub` module. Seeing, making and resetting the invite link of a company. Switching links on or off is the Owner's alone. Enterprise-only: in a hub the community's own policy says who invites. |
| **Directory sync** | `scim:read`, `scim:write` | Gates SCIM provisioning token management; independently grantable from SSO. |
| **Communities** | `community:create`, `health:read` | Starting a community is a granted capability, not something every member may do. Enterprise-only: a hub's one community is born with it, and another is refused. `health:read` opens the Health dashboard of every community in the Organization to its holder, member or not, so management can read how communities are doing without joining them. It grants no membership and no management power, and it deliberately does not open session feedback results, which stay with organizers, members the community has opened them to, and presenters. Enterprise-only. |
| **Catalog** | `community_kind:read`, `community_kind:write`, `library_type:read`, `library_type:write`, `section_type:read`, `section_type:write`, `reaction:read`, `reaction:write` | The vocabularies an Organization curates. Reactions are the custom ones a community proposes and the Organization approves or retires. |
| **Data** | `organization:export` | Downloading the personal data the Organization holds about its members, as a portable archive. |

In the Cloud, nine of these are **enterprise-only** and do not apply to a Community Hub: `sso:read`, `sso:write`, `scim:read`, `scim:write`, `community:create`, `health:read`, `community_kind:read`, `community_kind:write`, and `organization:export`.
A hub's applicable catalog is therefore the remaining fifteen permissions, across five of the Cloud matrix's nine groups: Workspace 3, Communication 1, Members 2, Roles & access 3, Catalog 6.
Hub roles founded while `community:create` still applied there lose it by a migration.
A group the filter empties disappears with its permissions rather than standing as a header over nothing.

A Self-hosted installation knows the open permissions and the two of its mail server: its roles matrix has a Mail server group after Communication and no Single sign-on group, its Owner is founded with every one of them, and a role naming a Cloud permission is refused as an unknown permission.

Each edition's frontend catalog is a hand-written mirror of the permissions its backend knows, and it is **gated rather than trusted**: the open build holds the open `permission-catalog.ts` to the open permissions, the Cloud build holds it together with the groups the Cloud's slices contribute to everything the Cloud knows, the Self-hosted build holds it together with the mail server's group to everything the Self-hosted edition knows, and each fails if its roles matrix names a permission the gate does not know, misses one it does, or disagrees about which are enterprise-only.
The guard lives in the backend build on purpose, because that is where the drift starts, and CI verifies only the apps a change touched.
No permission may be left out of the matrix: the guard keeps no list of deliberate omissions.
`community:create` was the last one left out, until an enterprise Owner needed to delegate starting a community.
A permission enforced but missing from the matrix could be granted by nobody, and each app checking only its own copy would never notice.

`communication:write` is the one permission whose scope is deliberately wider than the
surface that introduced it. The organization-wide kill switch originally rode on the
generic right to write to the Organization, which meant anyone who could rename the account
could also silence every community's mail. Configuring the roundup and holding the kill
switch are the same authority over the same thing at the same scope, so they are one
permission rather than two, and the older switch was moved onto it rather than left where
it was.

### Predefined system roles

| Role | Permissions | Notes |
|---|---|---|
| **Owner** | Every permission applicable to the Organization's kind | A Cloud enterprise Owner holds all twenty-five, a Self-hosted Owner the twenty-two open ones and the two of the mail server (including `organization:delete` and `ownership:transfer`); a hub Owner holds the fifteen hub-applicable ones and never the enterprise-only twelve. An installation founded before the mail server permissions existed receives them by a migration, and an Organization founded before `health:read` existed receives it on its Owner role by a migration, hubs and custom roles excepted. `invite:write` reached the Owner roles of existing companies the same way. |
| **Member** | None | Enterprise: implicit baseline, no binding rows, shown as "Member (default)". Community Hubs: an explicit system role bound to each joiner - the binding is the membership record. |

Only Owner and Member are seeded: there is no system Admin role, and an operations administrator without the two Owner-only permissions is a custom role an Owner authors.

System roles are **immutable**: rename, re-permission, and delete are rejected at the service layer for any role flagged `system = true`. The UI renders them read-only.

A **Community Hub** is born with its role catalogue seeded by the system - Owner (every
hub-applicable permission, bound to the creator) and Member (none, bound to each joiner) - a
system-initiated grant path that exists only at hub creation and join; every other binding
still goes through the gated role administration above.

An **enterprise Organization** is seeded the same way at birth.
In the Self-hosted edition its Owner role binds at founding to a directory group named in the installation's configuration, because the identity provider is configured before the first start (ADR-0051); every start binds the configured group again if it is missing and never removes a binding.
A company that a person opens binds its Owner role to that person ([[docs/adr/0072-anybody-can-open-a-company]]).
Founding an enterprise Organization whole is recorded in [[docs/adr/0012-enterprise-organizations-are-provisioned]].

### Authorization

- **Authorization is permission-based and deny-by-default.** Checks resolve against
  permissions, never role names; with no matching binding you can do nothing beyond the
  Member baseline.
- **Effective permissions are a union, within one Organization.** Hold two roles and
  you get the combined permissions of both - resolved entirely within the Organization
  your session is scoped to.
- **Reach is derived from bindings, and only from bindings.** Inside an Organization,
  administrative capability is exactly what a binding grants; the Member baseline
  requires no binding.
- **A role may only carry permissions applicable to its Organization's kind.** Authoring
  or editing a role in a Community Hub is refused if it would attach an enterprise-only
  permission; the rule holds against direct API calls, not just the admin UI, which never
  offers those permissions inside a hub in the first place.
- **Belonging to an Organization is not an access decision.** Which Organizations a
  person can enter or switch into is governed by their identity-provider membership
  (Keycloak) and carried as the signed `org` claim. Access never gates entry - it
  governs only what a caller may do once an Organization is in force.
- **Roles are Organization-owned and uniquely named within an Organization.** A role
  may only carry permissions drawn from the known catalog.
- **Nobody moves authority past their own ceiling.** Authoring a role, changing one,
  granting a binding and revoking one are all measured against what the person doing it can
  already do, and taking authority away is measured the same way as handing it out.
  A delegated role administrator who cannot manage single sign-on cannot strip that ability
  off the role that carries it, and cannot revoke a binding to a role that reaches further
  than they do.
  Delegating role administration is delegating within a reach, never above it.
  What an edit is measured on is **narrow**: only the permissions it genuinely adds and
  genuinely removes.
  A permission the edit leaves untouched is measured neither way, so a role reaching past its
  editor is not frozen whole, and the limit is only ever met by the change actually being
  made.
- **A role is not granted to somebody who is out.** Whoever was removed or has left holds no role, and none can be waiting for them.
- **An Organization always has an Owner.** The last person bound directly to Owner cannot
  have that binding revoked, and can neither leave nor be removed.
  An Owner whose profile is inactive or whose membership has ended does not count as another one, because they cannot act.
  Their binding stays while a directory has them switched off, and ends when they erase their account.
  A group that also carries Owner does not count towards it: this
  context's own notion of who owns an Organization only ever names people, so counting a
  group would let the Organization be left with an owner nobody can name. A Self-hosted
  installation is the exception: its configured owner group is bound to Owner again at every
  start, so its operator can always restore ownership, and a person's direct Owner binding is
  revocable like any other.
- **An agent holds what its owner holds, and nothing a group confers.** A member's
  "acts-as-you" token carries exactly the permissions bound to that person directly; the
  groups their directory places them in are not read for it at all. A directory is written by
  a provisioning client that chooses its own group keys, so letting one speak for an agent
  would turn the right to provision into the right to own the Organization.
- **A directory group confers nothing until somebody vouches for it.** A group pushed under
  a key a binding already names, or renamed onto one, is held; a held group grants none of
  the roles waiting on it. Releasing it is itself held to the releaser's own ceiling over
  every role bound to that key, so a trivial binding of one's own cannot be used to release a
  key an Owner binding is also waiting on.
- **An Organization cannot lock itself out of administering roles.** Editing or deleting
  a role is refused when it would remove the last remaining ability to manage roles in
  the Organization, or strip that ability from whoever currently relies on it.
- **A role in use cannot be deleted** - everyone still bound to it must be moved off
  it first.
- **Group-granted roles are governed at the group.** A role someone holds through a
  bound group cannot be revoked from that individual; you change the binding instead.

## Boundaries

This context owns the **permission catalog, role definitions, role bindings, and
the authorization checkpoint** that every other context calls to gate its own actions,
plus the admin console that administers all of the above. It deliberately does
**not** own:

- **Who a person is** - display name, email, tenure, and last-active belong to
  [[docs/product/identity]]; access consumes them to put real faces and recency on
  the Users list, but never authors them.
- **The synced directory** - `directory_group` and `directory_group_member` are
  owned by [[docs/product/identity]]; access reads them through a `DirectoryGroups`
  port for the directory-driven Users roster, provenance, assignee counts, and a
  user's groups. The **assertion stays the authority** for the live authorization gate: it
  resolves the acting caller's groups from what this Organization's identity provider stated at sign-in.
  The synced directory stands in for that only where the assertion is empty and the
  Organization's provider is one that can drop the claim entirely, which is a silent denial
  otherwise - and never for an agent's token, which reads no groups at all. A Self-hosted
  installation that reads another claim as its groups, such as Entra's app roles, gets no
  group membership from the assertion at all, so there the synced directory's groups are
  added to whatever the assertion carries.
- **The Organizations themselves, and membership of them** - an Organization's
  creation and identity belong to [[docs/product/organizations]], and *which*
  Organizations a person belongs to and can switch into is Keycloak membership read
  through identity ([[docs/product/identity]]). Access only binds roles to subjects
  within whichever Organization is currently active; it neither creates Organizations
  nor decides who may enter them.
- **Library-types and community-kind administration** - those screens share the
  admin frontend slice but are governance for
  [[docs/product/knowledge-capture-and-discovery]] and
  [[docs/product/communities-and-membership]], not part of this context. The
  permissions that gate them (`community_kind:*`, `library_type:*`) live in the access
  catalog and are enforced by the authorization gate.

- **An Organization's outbound mail** - access defines `communication:write`, which says *who
  may govern an Organization's mail*; what that governance actually does belongs to
  [[docs/product/communication]] (the kill switch) and [[docs/product/roundup]] (the quarterly
  message and its one switch). Access never decides whether a message goes out, only who is
  allowed to decide.

This context defines the permissions that gate an Organization's **SCIM/directory-sync token** management (`scim:read` / `scim:write`); the Cloud's `broker` module declares the two that gate its **SSO connection** administration (`sso:read` / `sso:write`) through access's contribution port, and the two pairs are independently grantable.
The connections and tokens themselves belong to [[docs/product/identity]]: access says *who may manage SSO or directory sync*, identity owns *the SSO and SCIM*.
Likewise, **Organization data isolation** is enforced at the database for every context
(owned by [[docs/product/identity]]); access simply benefits from it like everyone else.
