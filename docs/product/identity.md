# Product: Identity

- **Status:** In progress - authentication, a user-profile read model, **self-service SSO federation** (a customer connects their own SAML/OIDC identity provider), **database-enforced Organization isolation**, **SCIM 2.0 provisioning/de-provisioning**, and **social sign-in** (Google/GitHub - an identity with no Organization attached) are all live. The synced directory now also carries each person's **org-unit** (team / department / business unit). **Cross-Organization identity** - one person belonging to many Organizations and switching between them - is shipped: `GET /me/organizations` lists the switch candidates. Every member's avatar is one **axonia stores and serves itself**: mirrored into its own storage from the corporate directory for Entra-federated Organizations, or otherwise from the picture their identity provider asserts, fetched by axonia itself from a fixed set of hosts it federates with - and a member may instead **override** it with a picture of their own, which always wins over the mirrored one and which the mirror keeps refreshing underneath even while it is hidden - so a member's browser never asks their identity provider for an image, uploaded or mirrored. Every member can also mint their own **personal "acts-as-you" access tokens** - a member-issued sibling of the SCIM token that lets their own AI agent act as them (the surface those tokens unlock is the [[docs/product/agent]] context). A member can also **connect an agent client** such as Claude Code by approving it in the browser, and identity holds the resulting **agent connection** and the short-lived secrets the client renews under it. A person's identity is **asserted by their identity provider and never collected by axonia**: signing in presents no profile form. The same is true of their **group membership**: the groups a customer's directory asserts at sign-in are carried through to the claim the product authorizes on, so a directory group bound to a role genuinely confers it. An SSO connection records **which provider it federates to, chosen from a catalogue** - Microsoft Entra ID over OIDC, Microsoft Entra ID over SAML, generic OIDC, generic SAML - together with the protocol it speaks, which the console now names beside the provider because the two Entra paths are configured in entirely different parts of Microsoft's own portal. For a Microsoft directory the administrator gives only the identifiers that name it - the directory, and on the SAML path the application registration - and axonia derives from those both the address it signs people in at and the address the provider publishes its federation metadata at. All of it is declared and repairable by the administrator in the console rather than carried in deployment config. **A connection's credential is watched rather than assumed good.** The identity provider axonia operates fetches a SAML connection's signing certificates from that metadata address itself and keeps them current, so a rolled certificate costs nobody a configuration change, and a daily watch records whether the address still answers and how old its last confirmation is. An OIDC connection states what axonia was told about its client secret - a date, an explicit "does not expire", or that nothing was recorded - and never the secret, which is passed straight through and stored nowhere here; the people who can renew it are told at thirty days and again at seven, and then not again. That warning respects the Organization-wide decision to silence mail. A credential that has already stopped working reads as its own state in the console rather than as an early warning about a date in the past, and that state is reached by a metadata address that answered once and stopped as much as by a lapsed secret - while an address nobody ever got an answer from stays the milder one, since nothing about it broke. What a connection **reports about itself is what a real sign-in found**, not whether its broker configuration is self-consistent: an administrator runs a brokered **sign-in test** through the connection, and the connection then reads as disabled, not reachable, reachable but routing nobody, or live. The broker consistency check survives as a **health** detail beneath the provider's own facts, where it describes what it always described. An Entra-federated connection additionally reports whether axonia's directory application holds **admin consent** in the customer's own directory, and offers the administrator the link that grants it: consent is what unlocks directory group discovery and corporate avatars, and its absence is reported as exactly that rather than as a broken connection, because sign-in keeps working without it. Each connection's registration in the central identity provider is **its Organization's own**, and the email domains it routes are the ones that Organization has **proved it owns** - by publishing a record in the domain's own DNS, or, for the names Microsoft issues and operates itself, by the Microsoft directory a connection has proved; an Entra connection reads its customer's directory, and vouches for a name Microsoft issued, only once a first sign-in has established that Microsoft really authenticates people there, and only where the assertion carrying that came in on keys that are Microsoft's rather than on a certificate an administrator pasted - which the SAML path earns from the metadata address axonia derives, exactly as the OIDC path earns it from discovery. All of a connection's routes now resolve to **one identity**: a member of a company that renames itself and rewrites every address arrives at a registration they have never signed in through before and is recognised anyway, by the person their own identity provider asserts them to be rather than by the address that just changed, so a rename costs nobody their contributions, expertise, standing or impact and asks nothing of the administrator who made it - and because that recognition is scoped to the one connection those registrations belong to and never reads an email address at all, nothing another company's identity provider asserts can reach an existing person. Where the provider itself was replaced and every address rewritten with it, the customer's administrator **declares a succession**: a window opened on the new connection, naming another connection of the same Organization as the one its people used to arrive through, ending on a date the administrator chooses and closable the moment the migration is done. While it is open, an arrival that matches nobody by upstream identity is matched by the address it carries, reconstructed where the administrator said which domain those addresses came from - and what keeps that from being a takeover is that it reaches only accounts the predecessor connection had already authenticated, in a window the customer opened over two of their own connections and can shut. The same declaration governs what the replacement directory pushes, so a new set of directory identifiers **adopts** the people already there instead of doubling the roster before anybody signs in, and every member matched into the new connection is listed back to the administrator, each one reversible on its own. Identity is the local directory of record; JIT provisioning is a fallback - but never a second-class one: every person the product knows is **addressable by the directory that provisions them**, whoever created them, so a member who arrived by signing in can be matched by a provisioning job rather than handed back as a nameless record. When a directory pushes a person or a group that already exists, the refusal **names the duplication**, which is what lets the provisioning job go reconcile instead of retrying forever. **How someone arrived** - pushed by the directory, or provisioned by their own first sign-in - is a fact the product records when the profile is created, not one it deduces afterwards from whichever field happens to be empty. Resolving a batch of subjects is now **total**: a subject that no longer resolves - because the person behind it was erased - comes back as a distinct, neutral entry rather than being silently dropped, so a departed member is shown as gone rather than making a list quietly shrink. A member can now also read **the sign-ins the identity provider is holding open for them** and end any one of them, or all of them at once, from their own account settings: the last of the three weaknesses a long-lived sign-in carried, since somebody who loses a laptop no longer has to ask an administrator to close the session on it. Each row is now named by the device it was reached from, a browser and a platform such as "Chrome on macOS", because a member recognises their own laptop instantly and an IP address never. The identity provider keeps no such record, so axonia observes it from the requests a session makes and holds it only as long as that session can live; a session it never saw a request from says it has no device rather than being filled in with a guess. What is still deliberately absent is a place: an address is shown as the literal string it is, never dressed up as a location. The browser itself no longer holds a lasting credential of any kind: what keeps a member signed in is sealed at axonia's own edge, which is also why an ended session stops at the identity provider first and reaches an already-open page only at its next renewal. A member also carries **a clock**: the zone their browser reads, reported once and kept current as they travel, and above it a zone they may **declare** for themselves and take back. It is a preference rather than an assertion, which is why the browser's own answer is never allowed to overwrite it, and it is what every hour the product states to that person is read on - in the product and in the mail alike. The identity provider axonia operates on its customers' behalf is kept **current and least-privileged**: it tracks the vendor's supported patch line rather than drifting behind it, and the admin identity the product authenticates to it with holds only the narrow set of permissions its own work needs, not the realm-wide authority that would let it rewrite authentication itself. An Organization can declare **name patterns** that read its directory's house format, so a member asserted as `Rochat, Aurélia-NORTHWIND` is shown as Aurélia Rochat and greeted as Aurélia, while the name as received is kept untouched for the directory.
- **Context:** `dev.axonia.identity` (backend) · `src/features/identity` · `src/features/admin` (frontend) · `src/cloud/features/sessions` (the signed-in sessions page)
- **Roadmap:** [[docs/roadmap/0006-enterprise-foundation]] · [[docs/roadmap/0023-entra-graph-avatar-sync]] · [[docs/roadmap/0024-bring-your-own-agent]] · [[docs/roadmap/0032-enterprise-groups-actually-carry-roles]] · [[docs/roadmap/0019-enterprise-go-live-production-keycloak-and-live-entra]] · [[docs/roadmap/0041-gdpr-right-to-be-forgotten-member-data-export-and-erasure]] · [[docs/roadmap/0043-rate-limits-that-are-actually-per-client]] · [[docs/roadmap/0046-the-public-trust-surface]] · [[docs/roadmap/0069-a-session-worth-sixty-days-of-trust]] · [[docs/roadmap/0070-a-session-with-a-name]] · [[docs/roadmap/0072-keycloak-26-7-the-patch-line-moved-on-without-us]] · [[docs/roadmap/0073-the-company-changed-the-person-did-not]] · [[docs/roadmap/0074-the-rename-that-made-a-stranger]] · [[docs/roadmap/0075-never-checked-and-never-reached]] · [[docs/roadmap/0076-the-credential-nobody-renewed]] · [[docs/roadmap/0079-the-reply-url-the-second-domain-never-had]] · [[docs/roadmap/0084-smart-scheduling-with-timezones]]
- **Decision:** [[backend/docs/adr/0002-cross-organization-identity-and-token-scoped-switching]] · [[docs/adr/0012-enterprise-organizations-are-provisioned]] · [[docs/adr/0013-group-bindings-authored-by-value-directory-enumeration-optional]] · [[docs/adr/0014-enterprise-identity-configured-in-customer-tenant]] · [[docs/adr/0017-personal-data-footprint-is-a-hard-gate]] · [[docs/adr/0070-an-account-belongs-to-whoever-holds-a-way-in]] · [[docs/adr/0018-the-origin-is-reachable-only-through-our-edge]] · [[docs/adr/0020-rate-limit-state-is-shared-across-instances]] · [[docs/adr/0025-every-response-carries-a-content-security-policy]] · [[docs/adr/0031-a-member-may-override-their-mirrored-avatar]] · [[docs/adr/0036-the-edge-is-the-oauth-client]] · [[docs/adr/0038-axonia-ships-a-keycloak-server-extension]] · [[docs/adr/0039-a-microsoft-issued-domain-is-proved-by-the-directory-that-issued-it]] · [[docs/adr/0040-keycloak-fetches-saml-metadata-and-axonia-derives-the-url]] · [[docs/adr/0041-communication-asks-for-a-recipient-directory-rather-than-importing-one]] · [[docs/adr/0042-an-entra-saml-connection-proves-its-directory-on-microsofts-keys]] · [[docs/adr/0047-axonia-is-the-mcp-authorization-server]] · [[docs/adr/0061-a-name-is-read-only-through-a-declared-pattern]]
- **Updated:** 2026-12-31

> **Terminology note (Organization-tenancy collapse, 2026-06-24/25).** The former hard
> **`tenant`** boundary and the soft in-tenant **`organization`** sub-unit have been collapsed
> into a single hard **Organization** (the signed `org` claim, RLS key `app.current_org`).
> Where this document still says "tenant", read **Organization**; the `X-Axonia-Organization`
> header is gone. Membership is now cross-Organization: one `sub` may belong to many
> Organizations. See [[docs/product/organizations]] and the ADR above. A full prose pass to
> retire the word "tenant" here is tracked as a follow-up.

## Purpose

Until this context existed, every action in the product was attributed to one
hard-coded user in a single tenant - so no multi-user behaviour could ever be
exercised: a members list had one member, engagement never varied, bus factor was
meaningless. Identity turns that single placeholder into **real, distinct,
authenticated people across tenants**. It owns *who a user is* - a local profile the
product can name and render - and it makes the acting user and their tenant real
everywhere the other contexts already attribute work to a member. It is the first
slice of the enterprise-foundation epic, and it is deliberately SSO-shaped so the
later move to a customer's own identity provider is a configuration change, not a
rewrite.

Beyond authentication, identity is now the product's **local directory of record**: user
profiles (and groups) are provisioned ahead of first login from a customer's directory via
SCIM 2.0, so the product always knows who exists in an organization and can de-provision
people automatically when they leave. Just-in-time provisioning on first login remains as
a fallback for tenants not yet using SCIM.

## Ubiquitous language

- **User** - a person's profile as the identity provider asserts it: a stable id, a
  display name, an avatar, and an email. Identity is also the **local directory
  of record**: a user exists here before they ever log in once SCIM provisioning is
  active.
- **Asserted identity** - who a person is is *stated by the identity provider they signed
  in with*, be that Google, GitHub, or their company's own IdP, and never asked of them
  here. The product reads a person's name, picture, and email from the provider's
  assertion and lets them in; there is no profile form on the way to the product, on
  first sign-in or ever. One model of a person, the same whether they arrived through a
  social account or through corporate SSO.
- **Display name** - the name the product shows for a person, as *one whole name*.
  It is never guessed apart: many people and many providers have no given-name/family-name
  split, and inventing one out of a single name mangles it. Without a name pattern it is the
  received name, free text with its punctuation and all. Where the person's Organization has
  declared a name pattern that matches, it is the tidied `{given} {family}` form.
- **Name pattern** - a format an Organization declares for the names its directory asserts,
  such as `{family}, {given}-NORTHWIND`. It holds literal text with one `{given}` and one
  `{family}`, matches the whole received name ignoring case, and is the only way the product
  reads a name into parts. An Organization holds an ordered list, and the first match wins.
- **Received name** - the name exactly as the provider or the directory asserted it. It is
  stored untouched, it is the source of truth that every recomputation starts from, and it is
  the only name a SCIM read returns.
- **Given name** - the `{given}` part a matching name pattern captured. It is absent when no
  pattern matched, and a greeting then falls back to the display name.
- **Asserted address** - the email address a connection states for somebody at sign-in.
  It becomes the account's address when its domain is proven for that connection's Organization.
- **Provider login** - the handle a person is known by at their provider (a GitHub
  username, for instance). It is the honest fallback name: a provider that asserts no
  name at all leaves the member shown by their login rather than stopped at a form to
  supply one.
- **Subject** - the identity provider's stable identifier for a person (the token
  `sub`). This is the `userId` every other context already stores against
  memberships, likes, and contributions; identity is what gives that opaque id a
  name.
- **Platform account** - the record that a person has signed in to axonia at all,
  independent of any Organization: their subject, the email and name they last signed
  in with, and when axonia first and last saw them. Every other identity record hangs
  off an Organization; this one exists so a person who signs in and joins nothing is
  still somebody the platform knows about. Whoever has a way in of their own - Google,
  GitHub or a password - keeps one, also when an enterprise is their only membership.
  A person whose one way in is their enterprise's login or directory, and who belongs
  only to it, has none, whether they sign in through the enterprise or land in the
  lobby first: that account belongs to the enterprise.
  A person the enterprise's directory switched off no longer belongs to it, so a later sign-in that reaches the lobby records an account.
  The ways in are read from the
  identity provider at sign-in and never copied; see
  [[docs/adr/0070-an-account-belongs-to-whoever-holds-a-way-in]].
  It outlives every hub and is erased with the person. An agent
  acting through a personal access token is never recorded as that person signing in.
- **Tenant** - the organisation a user belongs to, asserted as a claim on their
  token. The product is multi-tenant: a user acts within exactly one tenant, and
  identity reads which one from the token.
- **Just-in-time provisioning** - a user's profile is created or refreshed on first
  login from their token claims. Now a **fallback**: if a SCIM record exists for the
  logging-in email, it is reconciled instead of replaced. Provisioning only ever happens
  for an Organization the local registry already knows: a token naming one that is not
  there is **rejected outright**, never a reason to create it. This is checked on every
  request, not merely on first sight: a deleted hub, or a realm and database that have
  drifted apart, fails the same loud way every time.
- **SCIM provisioning** - pushing users and groups from a customer's directory (Okta,
  Microsoft Entra) into axonia's own store ahead of login, via the SCIM 2.0 protocol
  (`/scim/v2/Users`, `/scim/v2/Groups`). Axonia is the *service provider*; the
  customer's IdP is the *provisioning client*.
- **SCIM token** - a per-Organization bearer secret that authenticates a directory's SCIM
  requests and resolves which Organization they act on. Stored hashed; shown once on
  creation. Every token is minted with a required future **expiry** and can be **revoked**
  outright; an expired or revoked token is refused. A directory secret is administrator-issued and
  outlives the person who set it up, so the option to mint one that never expires does not exist
  here; a personal access token is held by one member who can revoke it, and is treated
  differently. Several tokens can be live for one Organization at once, and
  each records when it was **last used**.
- **Token rotation** - replacing an Organization's SCIM secret without an outage: a fresh
  token is issued while the old one still works, the directory is repointed to it, then the
  old token is revoked. Rotation is additive - issuing a new token never invalidates the
  others, so the sync never goes dark mid-change. The same additive rotation applies to a
  personal access token.
- **Personal access token** - a member's own "acts-as-you" credential: an opaque bearer a
  member mints for themselves so their own AI agent can act as them within one Organization.
  A near-sibling of the SCIM token in its machinery (stored hashed, shown once, revocable,
  last-used tracked), but its **expiry is optional**: a member may set one, and a token minted
  without one lasts until it is revoked. Revocation is the control this credential rests on, and
  it takes effect at once. A date, if given, must be in the future. Member-issued rather than
  administrator-issued, and it carries a **person's own identity plus a member-chosen set of
  capability scopes** rather than a directory's provisioning rights. Managed self-service from
  a member's own account, never gated by an administrator. To identity the scopes are just
  opaque strings; what they permit lives in [[docs/product/agent]], and so does whether an
  Organization may hold such a credential at all.
- **Agent connection** - the consent a member gave one agent client, in one Organization, for a
  chosen set of capability scopes, together with the secrets issued under it.
  The client never holds a lasting secret: it redeems a one-time proof once, then holds a
  short-lived access secret and a renewal secret it exchanges for fresh ones.
  Like a personal access token it acts as its member and carries opaque scopes, but it is given
  through a consent page rather than minted and copied, and it ends by itself.
- **Owner-active guarantee** - a personal access token never outlives its owner's standing:
  the instant that member's profile is de-provisioned (its active flag goes false), the token
  stops authenticating even if it is otherwise unexpired. A member's agent loses its door the
  moment the member does, and is answered 401 until the member is back.
- **Provisioned user** - a user record written by SCIM before their first login. They
  have a display name, email, and org-membership, but no auth `sub` yet.
- **SCIM resource id** - the handle a provisioning directory uses to address one person or
  one group in axonia. Every person the product knows carries one from the moment their
  profile exists, whoever brought it into being: a directory that cannot address someone
  cannot manage them.
- **Arrival** - how a person's profile came to exist: **synced**, pushed by the customer's
  directory, or **first sign-in**, provisioned just-in-time by their own first
  authenticated request. It is a standing fact about a person rather than a stage they
  pass through - signing in later does not change how they arrived.
- **Uniqueness conflict** - the answer to a directory pushing a person or a group that
  already exists. It refuses the duplicate *and* says the refusal was about uniqueness, so
  the provisioning client knows to go match the record it already has rather than keep
  retrying a create that can never succeed.
- **Active flag** - whether a user profile is enabled. SCIM `PATCH active:false` or
  `DELETE` sets this to false (de-provisioning), and so does a push that already says `active:false`.
  A push that says nothing about it leaves it as it is, and a new record starts active.
  While it is false, every request that names the Organization is refused as an ended membership, and the
  profile and history are retained.
  An inactive record is also excluded from login reconciliation.
- **De-provisioning** - removing a person from the product when they leave a
  customer's directory. SCIM signals it via `active:false` or `DELETE`; axonia
  deactivates the profile and, on axonia.dev, records that the membership ended and removes it at the identity provider.
  Roles, community memberships and history stay, so switching the person on again brings those back.
  Mentoring pairings end when the person is switched off, and stay ended.
- **Reconciliation** - on first OIDC login, attaching an auth `sub` to a
  pre-provisioned SCIM record matched by email: the one the token carries, then those the Organization vouches for. The profile is already there; login
  completes the link. A de-provisioned record takes the `sub` as well, and stays inactive: its person is refused
  from their first request, and switching them on in the directory lets them in.
- **Directory group** - a group synced from the customer's directory via SCIM. Stored
  with a **reconciliation key** (display name for Keycloak-brokered tenants, object id
  for Entra) so the `access` context can join synced membership to its group→role
  bindings.
- **Org-unit** - where a person sits in the company's structure, as three nested
  altitudes from coarse to fine: **business unit** ⊃ **department** ⊃ **team**. Synced
  from the corporate directory alongside the person's profile, never a member's own to state. It is
  a person's *attribute*, not a role or a permission - it says where someone sits, never
  what they may do. Absent for anyone the directory carries no such data for (e.g.
  self-serve sign-ups), and absence is a first-class "unknown".
- **`teamOf`** - the question "which org-unit does this person belong to?", answered from
  the synced directory: their team (the finest altitude) together with the department and
  business unit above it. Empty when nothing is synced for that person.
- **Mirrored avatar** - a person's profile photo, copied into axonia's own storage and
  served from there. It is a person's *attribute*, sourced from wherever their identity
  comes from: the corporate directory or the identity provider's assertion. It is one of two
  sources for what a member wears as an avatar; a member's own upload, when supplied, is the
  other, and it wins. There is one avatar pipeline for everybody, with two mirrored byte
  sources, and whatever the product records as a person's picture - mirrored or uploaded -
  only ever names storage axonia controls.
- **Avatar source** - where a person's bytes come from, decided per member rather than per
  feature: a member's own **upload**, when they have supplied one, outranks everything else.
  Failing that, the **corporate directory** (Microsoft Graph) when their Organization
  federates Microsoft Entra ID, the directory can address them and the deployment holds a
  directory application to read it with, and otherwise the
  **asserted picture** their identity provider states at sign-in. The directory wins over the
  assertion; an upload wins over both. None of the three is a mode the product is configured
  into - each is simply the better source available for that person.
- **Federated avatar hosts** - the fixed set of hosts axonia is willing to fetch an
  asserted picture from: the identity providers axonia itself federates with, and nowhere
  else. A picture served from anywhere else is declined - not an error, a decision, since a
  customer whose provider serves photos from an unrecognised host is not an incident. The
  list is axonia's, not derived per customer, and the cost of that is named under the rules
  below.
- **Avatar reconciliation** - keeping a person's mirrored avatar in step with its source:
  on login the product checks whether their photo has changed and, if so, refreshes it; if
  the photo is gone, the avatar is dropped. A person with no available photo simply has
  none. The check is *coarse* - at most once per person per day - and it self-heals: a check
  that fails is retried on a later login, never left half-done. Where the source can be
  asked whether the photo changed, it is asked; where it cannot, the bytes are refetched and
  compared, so a photo that changes behind an unchanging address is still picked up.
- **Sign-in provider** - which identity provider vouched for the current session: a social provider named for itself, or an Organization's SSO connection named by its display name together with the provider it federates to.
  It is a fact about *this sign-in*, derived from the token afresh on every request and never stored - not an attribute of the person, since the same person can sign in through a different provider on a different occasion.
  It is simply absent when there is nothing to name, and that absence is never reported as an unknown provider.
- **Member clock** - the zone a person reads hours on.
  Two values, one answer: an **observed** zone the browser reports on its own, refreshed whenever it changes so somebody who moves is followed rather than left behind, and a **declared** zone the member set deliberately, which wins for as long as it stands and can be taken back to return them to the observed one.
  A person who has never opened the product in a browser has neither, and that is a real answer rather than a gap to fill with a default: a message to somebody with no clock states the hour on the session's own, which is a fact, where UTC would have been a guess dressed as one.
  It is a preference, not an assertion, so nothing a directory or an identity provider pushes touches it.
- **Member since** - how long a person has been known to the product: the moment
  their profile first came into being - either SCIM provisioning or first JIT login.
  A derived fact, never declared.
- **Last active** - when a person was last seen acting in the product. A deliberately
  *coarse* recency signal ("active today", "last seen in March"), not real-time
  presence - it answers "is this person engaged?", not "are they online right now?".
- **Resolve** - turning a set of subjects into display names for rendering. The way
  any list of ids ("who is in this community") becomes a list of real names.
- **Member status** - whether the person behind a subject is still here: present, deactivated (their directory record survives, marked inactive), or erased (no record survives at all - see [[docs/product/privacy]] for what causes that).
  Resolving a batch of subjects is now **total**: an id that no longer resolves to a row comes back as an erased entry with a neutral label, never silently dropped, so a list of names can never quietly shrink because one of the people it names is gone.
- **Session** - the logged-in identity on the frontend: who you are right now, shown
  as "you are alice", with a logout that lets a tester switch person.
- **Signed-in session** - one live sign-in the central identity provider is holding open for a person, and the unit a member sees and ends on their own account.
  Its existence is the identity provider's record, never axonia's: no table here holds one, and the product reads and revokes them through an outbound port.
  What the identity provider can be asked about a session is exactly the address it was reached from, when it began, and when it was last seen, and no more.
- **Device label** - what the browser said about itself, reduced to the two facts a member can recognise a session by: a browser and a platform, as in "Chrome on macOS".
  It is the one thing on a session the identity provider does not hold, so axonia observes it for itself, from the requests that session makes, and remembers it only for as long as that session can live.
  A session axonia never served a request for, or one whose requests said nothing it could read, has no device label at all and says so.
- **A device label is observed, never asserted, and never invented.** The product states what the browser claimed and nothing beyond it: no version numbers, which browsers freeze and misreport; no place, because an address is an address and nothing here claims to know where it is.
  A session with no observed device reads as having none rather than borrowing a placeholder, because on a page whose whole job is deciding which sessions to end, a member cannot tell an invented row from a real one.
  This is the narrowing that survived measurement. The capability was asked for as "signed-in devices"; what the identity provider actually keeps is an address and two timestamps, so the device had to become something axonia records or something it does without.
- **This session** - the one row in a member's list that is the sign-in they are reading it through, identified by the `sid` claim on the token that carried the request.
  It survives token renewal, so the marking stays true for as long as the sign-in lasts rather than only until the first refresh.
  A credential carrying no `sid` at all, such as a personal access token, marks nothing rather than marking the wrong row.
- **Sign out everywhere** - the one act that ends every session a member has, the one they are asking through included.
  Excluding the caller is not something the identity provider offers, and it is not what a member reaching for this after losing a device wants: the browser that asks is signed out along with the rest.
- **SSO connection** - a tenant's link to its *own* corporate identity provider. An
  administrator declares one (or more) per tenant; employees then sign in with their
  company credentials. The product holds the connection's shape (which provider is on the other
  end, the protocol it speaks, its display name, the email domains it serves, where its provider
  publishes metadata and what it was told about its credential lapsing) but never its secrets.
  A connection's registration in the central identity provider is its Organization's own:
  two Organizations may each connect a provider they both call "Okta" without either being
  able to see, repoint or remove the other's.
- **Setup walk** - the ordered route a connection is built along, five steps at most: choose the provider, give its credential (OIDC only), connect it, declare the domains it routes, prove a sign-in through each of them.
  Connect carries the addresses the two sides exchange, and nothing else; the domains have a step of their own, before the test that cannot pass without them.
  The order is forced by what each step rests on rather than chosen for presentation, which is what makes it honest: a domain can be proved by its directory only once a sign-in has proved that directory, and the walk finishes only once the test passed and a domain routes.
- **A tick means a checked fact, and a position means outstanding work.** These are two different answers and the walk gives them two different marks, because on some connections they differ: a Microsoft SAML connection has its metadata the moment it is created, since the address it is published at is derived from the application registration named at creation.
  A step is ticked because the product checked something - discovery answered, metadata parsed, a sign-in landed, a record resolved - never because a screen was visited or a form was filled in.
  A step that checked what it can see and found nothing that settles its own question says exactly that, and the walk still stops there: holding a parsed document proves the provider published one, not that axonia was ever registered inside the customer's application, which only a sign-in can show.
  A step whose check failed says that instead of falling silent.
- **Advancing is not a claim.** Moving past a step records nothing: the work it covers happens in somebody else's console, where axonia has no way to look, and a stored assertion that it was done would be a tick bought with no knowledge.
- **Graduation** - what a connection's page becomes once the walk is finished.
  The route is the same, and the walk gives way to a summary a returning administrator reads by section: domains, connect, credentials, directory access, provider.
  It opens on Domains, because they are what changes most.
  A setup route that never leaves optimises the single first visit at the cost of every visit after it, and a connection is something an administrator comes back to months later to rotate a secret or add a domain.
  A regression pulls the walk back and offers to resume at the step that broke.
- **Domain claim** - one Organization's assertion that it owns an email domain, and the proof that settles it.
  A claimed domain is recorded either way; only a proved one routes anybody, and only one Organization can prove a given domain.
  A claim records **how** it was proved, because the two proofs do not carry the same weight and do not have the same lifetime.
- **DNS proof** - the ordinary proof of a domain, and the only one for every name a customer registered: the product issues a token, the administrator publishes it in that domain's own DNS, and the product reads it back.
  Publishing a record in a zone is a capability only the zone's owner holds, which is what makes it proof.
- **Directory-issued domain proof** - the second proof, for the names a directory issues and operates itself: Microsoft places the domain in a directory, and this Organization holds a connection that has proved that directory by a real sign-in.
  It exists because for those names the DNS proof is not merely inconvenient but impossible - Microsoft owns the zone and delegates no part of it, so no administrator can ever publish a record there, and an Organization whose only address is one of those names could never sign in at all.
  It is **weaker than the DNS proof, not stronger**, and that is exactly why it is confined to those names: a DNS record needs control of a zone, while a directory stamp needs only that somebody could authenticate at the directory, which every employee and many guests can do.
  On a domain a customer registered it would let an insider claim their own employer's name and lock the real owner out of onboarding, so every such domain keeps DNS as its sole proof.
- **A vouched domain lives as long as the vouching stamp.** A domain proved by a directory loses its proof, and stops routing, the moment the connection that vouched for it loses its own directory proof - which is what happens when the connection is repointed at another directory.
  Otherwise repointing a connection would launder one directory's ownership into another's.
  A DNS-proved domain is untouched by any of that.
- **Directory proof** - the fact that Microsoft has authenticated somebody at the directory an Entra connection names, through that very connection.
  Naming a directory is an administrator's claim about somebody else's directory; the proof is the first thing about it that the administrator cannot simply assert.
  It is earned by a sign-in test, which is the cheapest real sign-in the product can arrange.
  Everything the product asks a customer's directory - group discovery, corporate avatars, the consent check - waits for it.
- **Provider** - which vendor is on the other end of a connection, held beside its protocol: **Microsoft Entra ID**, **Okta**, **Google Workspace**, or the honest generic answer, a provider that simply speaks OIDC or SAML and about which axonia claims nothing more.
  Protocol says how the assertion travels; the provider says who is answering, and it is what tells the product that a Microsoft-only behaviour - a directory, a Graph consent, a tenant proof - applies to this Organization at all.
  It is a **catalogue rather than a binary**. A field holding "Entra" and "not Entra" names no vendor at all, and leaves the second value meaning only the absence of the first, with nowhere to hang any other vendor's own facts.
- **A catalogue entry earns its place by presetting something.** The console offers four ways to start a connection - Microsoft Entra ID over OIDC, Microsoft Entra ID over SAML, generic OIDC, generic SAML - because those are the ones where naming the vendor changes what the product asks for.
  A Microsoft directory appears twice because an administrator does not choose a protocol at all: they discover which part of their own directory's console the sign-on was configured in, and the entry follows what they found.
  No entry costs a capability any more.
  A Microsoft directory reached over SAML was the one that did, and that cost turned out to belong to a connection rather than to an entry: such a connection vouches for the names Microsoft issues while its sign-in keys come from Microsoft, and only one resting on a pasted certificate, or one whose trust root was never recorded, cannot.
  So it is stated in front of the connection it is true of rather than on the tile somebody starts from.
  Okta and Google are recorded honestly when a connection is one, but neither is offered as a starting point, because neither has a preset that survives contact: Google publishes one address shared by every Google account rather than one per customer, and Okta's varies by host, by authorization server and by mode.
  What a connection *is* and what the console *offers* are different questions, and the product answers them separately.
- **Scopes** - what a connection asks the customer's identity provider to state about a person, named in the console rather than left as a blank box.
  Three carry the product.
  `openid` is a fact rather than a choice: the broker sends it whatever the connection asks for, so the console shows it and offers no way to remove it.
  `email` is what a first sign-in recognises a member by, and the domains a connection declares route nobody without it.
  `profile` is what a member's display name arrives in, and without it they are named by their address alone.
  A connection may ask for more, and every scope it asks for stands in the list as its own badge, the three named ones included, because a provider that refuses one scope refuses the whole sign-in and the administrator reading that refusal needs to see the exact request.
  A scope taken off the list is offered back in place, next to what it costs, rather than left to be remembered.
- **Directory (tenant) ID** - the Entra directory a connection is federated to, recorded on the connection itself rather than in deployment configuration.
  It is what lets the product address the right customer directory when it has to ask Entra a question the sign-in assertion could not answer.
  An Entra connection **asks for identifiers and never for addresses**: where Microsoft signs people in, and where it publishes the connection's federation metadata, both follow from which directory it is, so axonia builds those addresses rather than asking an administrator to supply, and get right, values that were never theirs to choose.
  The connection's own credential is still the customer's to provide; what the derivation removes are fields whose only possible contributions were to agree with the identifiers or to be wrong.
  An Entra connection is not complete without the directory.
- **Application registration** - the second identifier an Entra connection over SAML names: the registration in the customer's directory that axonia's sign-on is published under.
  It is the other half of the metadata address axonia builds, which is why it is asked for at all, and it is not a secret - it rides in the open on the provider's own overview screen.
  On the OIDC path the same field holds the client id, for the same reason: naming axonia's registration at a provider is not a credential, so the product shows it rather than making an administrator retype it beside every rotated secret.
- **Federation metadata address** - where a SAML connection's provider publishes the document that names its signing certificates and its sign-on addresses.
  Derived for a Microsoft directory from the two identifiers above, and supplied for a generic provider, and the difference is a security fact rather than a form preference: it is the identity provider axonia operates, not axonia, that dereferences the address, from a place no outbound guard of axonia's can see.
  So a derived address is refused if a caller sends one, and a supplied one is admitted only under the same rules an OIDC issuer is.
- **Trust root** - whose keys a SAML connection's assertions are actually checked against, and therefore whose word anything they carry is.
  Two answers: the certificates the identity provider took from the provider's own metadata address, which are the provider's, or a certificate an administrator pasted, which is that administrator's.
  For a Microsoft directory the difference is what decides whether a sign-in through the connection proves that directory at all.
  Nobody picks it: it falls out of the hand-over, so it is recorded there and read back afterwards rather than offered as a setting of its own.
  A connection whose trust root was never recorded counts as not resting on the provider's keys, because the alternative is guessing, and everything the product would guess from can move while the keys stay where they are.
- **Certificate rotation is the identity provider's, not axonia's.** Given that address the identity provider fetches the signing certificates from it and keeps them current on its own schedule, and axonia holds no certificate at all on that path.
  A customer rolling a certificate therefore costs nobody a configuration change, and there is no rotation sweep here to run, fail, or fall behind.
- **Metadata freshness** - what the daily watch found the last time it asked that address, and how old the last confirmation is.
  Three answers, and the difference between them is the point: **never asked**, **asked and nothing usable answered**, and **confirmed**, with the moment of the last confirmation carried separately from the moment of the last attempt so that a watch that has stopped running ages a confirmation without ever asserting a failure it never ran.
  Freshness is a fact about one address and never about the connection, so repointing a connection somewhere else drops the confirmation the old address earned rather than carrying it across.
- **Secret expiry** - what axonia was *told* about a connection's client secret ending: a **date**, an explicit **does not expire**, or **nothing recorded**.
  Never something axonia observed. It is the administrator's word, copied from the screen their provider showed them at the moment the secret was minted, and it is the only fact about that credential's health axonia can ever hold, because the secret itself goes straight to the identity provider and is stored on no row here.
  "Does not expire" is a real answer rather than a missing one - some providers genuinely issue such a secret - and so is "nothing recorded", which is what a write that replaces the secret and says nothing about it leaves behind.
- **Expiry warning** - the notice sent to the people who can actually renew a credential: whoever holds the standing to write SSO connections in that Organization, at thirty days and again at seven, and then not again.
  Rotating the secret re-arms both, because the credential the standing warning described is gone the moment a write replaces it.
- **Credential attention** - how badly a connection's credentials need a look, in two levels that are deliberately not one, each reachable by either of the two watched credentials.
  **Needs attention** is a cause nothing has broken over yet: a secret inside its thirty-day window, or a metadata address that has never answered, which is a setup nobody finished rather than something that failed.
  **Not working** is a fact that once held and no longer does: a secret past its date, where sign-in through the connection fails until it is replaced, or an address that answered once and has stopped.
  The second level is named for the state rather than for the secret, because a SAML connection reaches it holding no secret at all.
  Both consoles draw the same two levels from the same facts, so the Organization whose telephone is about to ring is never rendered the same as the one with four weeks in hand.
- **Provisioning scope** - the set of directory groups a customer has assigned to the axonia enterprise application in Entra, and therefore the only groups Entra ever provisions over SCIM.
  It is the customer's to decide, and axonia cannot see its edges: the product knows which groups it was given, never which groups it was meant to be given.
- **Axonia enterprise application** - the single Microsoft Entra application the product publishes and every customer *consents to* inside their own directory, rather than each customer building and maintaining an application for axonia.
  It is multi-tenant and read-only, granting the product just two things: reading a person's directory photo and listing the directory's groups.
  It is the one directory credential axonia holds of its own, and it is how the product reaches a customer's directory - for avatar sync and group discovery - without the customer ever handing over, or keeping current, a secret.
  The customer's part is a one-time consent; the credential is axonia's to rotate, and it is the same one application for every tenant.
- **Identity-provider brokering** - the product authenticates everyone through its own
  central identity provider, which *federates* to each customer's IdP rather than
  trusting many issuers directly. A customer's SAML or OIDC provider plugs in as an
  upstream; the product stays a single, stable issuer downstream.
- **Home-domain routing** - a signing-in user is sent to their tenant's identity
  provider by the domain of the email they enter, so each company lands at its own
  login without choosing from a list. Only a domain its Organization has proved it owns
  routes anybody, so routing is a consequence of ownership rather than of typing.
  **Every** proved domain routes, not only the first one a connection lists: a company
  with a country domain, an acquisition, a rebrand or a separate contractor domain is
  the ordinary case rather than an exotic one.
- **Route** - the pairing of one proved email domain with the registration in the central
  identity provider that serves it. A connection holds one route per proved domain, and a
  domain belongs to exactly one route, so the mapping from an address to a provider is a
  function rather than a guess. Routes are what a connection actually offers a member;
  the domains an administrator typed are only the request. Every route of one connection
  resolves to the **same person**: they all reach the same customer identity provider, so the
  person it asserts is the same person whichever route carried them.
- **Upstream identity** - who a customer's own identity provider says a person is, stated as an
  opaque, stable key of that provider's choosing rather than as an address. It is the one thing
  about a person that a company rename does not touch, which is why it, and never the email
  address, decides whether an arrival is somebody the product already knows. The single exception is
  a **succession**, and it exists because a replaced identity provider issues a new key for
  everybody: there the upstream identity is genuinely new, so there is nothing left to carry forward
  and the address is all anybody has.
- **Succession** - a customer's declaration, made on one connection about another, that the people
  arriving through this one are the people who used to arrive through that one. It is the answer to a
  merger or an identity-provider replacement that moved everybody's address as well, and it is a
  **window** rather than a setting: opened deliberately, carrying an end date, closable early, and
  matching nobody once it is shut. Address matching is not something the product does; it is
  something a customer switches on over two of their own connections, for a migration, and switches
  off again.
- **Predecessor connection** - the connection a succession names, the one those people used to arrive
  through. It belongs to the same Organization, and it stays alive for the whole window: the members
  it has already authenticated are exactly the set the succession is permitted to reach, so retiring
  it early would destroy the evidence the matching rests on.
- **Address rewrite** - what an administrator states, per routed domain, about where those addresses
  came from: mail arriving at this domain used to arrive at that one. A domain whose addresses did
  not change needs none. It is what makes a renamed member findable at all, since the address they
  arrive with is not the address the product holds for them.
- **Succession match** - one member a succession recognised, recorded with the address it was matched
  on and whether that address was the one the member already held or one a rewrite reconstructed.
  The record is the connection's rather than one declaration's, so a connection declared a second
  time before the first record aged out goes on showing what the first one matched. It is a fact
  about the customer's migration rather than part of the relaxation, so it outlives the window by
  ninety days and then survives only as a count, and while it stands any single match can be
  **undone** without disturbing the others.
- **Adoption** - the same declaration applied to what a directory pushes rather than to a sign-in. A
  customer who replaces their identity provider usually replaces the directory behind it, and the
  new one issues fresh identifiers for everybody; adoption recognises the person already there and
  updates them, keeping the handle the directory addresses them by, instead of answering that the
  person is a duplicate and letting the roster double before anybody has signed in.
- **Asserted group** - a group a person belongs to *according to the identity provider
  that just authenticated them*, stated in the sign-in assertion. It is the enterprise
  counterpart of the asserted name and picture: the customer's directory is the authority
  on who is in which group, and axonia reads that rather than mirroring the directory's
  group graph into its own. What the group is *called* is the customer's business (a name
  for a Keycloak-brokered directory, an object id for Entra); axonia treats it as an opaque
  key and matches it against the bindings the product owns.
- **A group counts where it was asserted.** Each group is kept with the connection that stated it, and is read only in the Organization that connection belongs to.
  Somebody in two federated Organizations holds in each what that Organization's own provider says.
- **Group membership is asserted, not mirrored** - a person's groups are re-read from the
  assertion at every sign-in, so a change made in the customer's directory takes effect the
  next time that person logs in. That next-login latency is the deliberate trade for not
  keeping a second copy of someone else's group graph.
- **Connection status** - what a connection reports about itself, derived from facts the product actually checked rather than stored as a word somebody set.
  A connection is **disabled** (switched off deliberately, the one state that is a stored flag), **not reachable** (its last sign-in test failed, shown with what actually failed, or no test has ever been run), **reachable, routing nobody** (a sign-in test passed and no domain routes yet, which is the honest name for a connection mid-setup), or **live** (a sign-in test passed and at least one domain routes).
  The four are what an administrator came to find out: whether people can sign in through this connection, and if not, why not.
- **Sign-in test** - a real brokered sign-in through one connection, and the only thing that proves a connection works.
  It reaches the connection directly rather than by anybody typing an address, so it can be run before any domain routes, and for an Entra connection a passing test is also what stamps the directory proof.
  It cannot be run in a browser already signed in to axonia, which is a fact about how sign-in works rather than a caution: the identity provider refuses the second sign-in outright.
- **Test link** - the copyable, single-use link a sign-in test is run from.
  It carries an authorization minted in advance, while the administrator is still signed in, so the test can be run in a private window or by a colleague in the customer's directory who holds no axonia standing at all - which is the only place it can run.
  It authorizes one test, once, and expires.
- **Connection health** - whether the identity provider is provisioned the way the connection asks for it to be.
  This is a comparison of a configuration against a specification, and it says nothing about whether anybody can sign in: a connection whose identity provider does not exist passes it.
  It is genuinely useful when the specification is what just changed, so it is a detail of the provider rather than the connection's headline: a word in the headline position is read as an assurance about authentication, and this check is not one.
  A connection **matches the spec**, **does not match the spec** (with the first rule that failed named), or has **not been compared** yet.
  It is *diagnostic*: it never gates a login.
- **Verification** - the act of comparing a connection against the live identity provider.
  It happens automatically whenever a connection is created or changed, and can be re-run on demand at any time.
  On-demand re-checking is what catches **drift**: a connection whose provisioning has since been undermined by a change made elsewhere in the identity provider.
- **Graph admin consent** - a customer's own decision, taken in their directory, to let
  axonia's directory application read on their behalf. Consent is granted **once, by a
  directory administrator, in the customer's directory** - never by axonia - and it is what
  brings directory group discovery and corporate avatars to life. A connection's consent is
  **granted**, **incomplete** (consent exists but does not cover every permission the
  product needs, which is the state of a customer who consented before a permission was
  added), **absent** (nobody ever granted it), or **not established**. It is deliberately
  *not* part of health: consent and health answer different questions about different
  things, and absent consent degrades features while leaving sign-in whole.
- **Tenant isolation** - the guarantee that one tenant can never read or change
  another's data. It is enforced by the database itself, not merely by convention in
  each query.

## Capabilities

- **Sign in as a real person.** A user authenticates through a login flow and every
  action they take is attributed to their own subject, not a shared placeholder.
- **Arrive without being asked who you are.** Signing in lands a member in the product,
  never on a form: their name, picture, and email come from the provider that just
  vouched for them. Nobody is made to re-type, confirm, or repair a value they never
  entered. Someone whose provider offers no name is shown by their provider login and
  goes straight in, the same as everyone else: the people with least to give are not the
  ones stopped at the door.
- **Sign in with a social identity.** Google and GitHub are first-class ways in: a stranger
  authenticates with an account they already have and receives an identity that belongs to
  **no Organization** - a person first, a tenant member only if and when they create or
  join one (self-serve hubs: [[docs/product/hub]]). Social accounts are never silently
  merged across providers by email; a person's identity stays one stable subject.
  Their address is taken over when the provider states that it is verified. Somebody without one signs in all the same, and a later sign-in fills it in.
- **Be someone even without an Organization.** A person with no active Organization can
  still read their own profile (served from their sign-in identity until an
  Organization-scoped profile exists) and list the Organizations they could switch into:
  the organization-agnostic surfaces authorize on the identity alone.
- **Know who you are.** The app shows the logged-in user and offers logout - so a
  tester can act as alice in one browser and bob in another, two distinct people in
  the same community at once.
- **See real names, not ids.** Any surface that lists users - first and foremost a
  community's members list - renders display names by resolving the underlying
  subjects, with a graceful fallback for anyone not yet known, and a distinct,
  muted rendering for anyone departed - deactivated or erased - rather than a
  blank where their name used to be.
- **See who's engaged.** Alongside a user's name, identity exposes when they joined
  and when they were last active - so an administrative surface listing people can
  tell newcomers from veterans and active members from dormant ones at a glance, and
  a member reads the same two facts about their own tenure on the account page.
- **Act across tenants.** Distinct users in different tenants can use the product
  independently, with each request carrying its own tenant.
- **Belong to many Organizations and switch between them.** One person (one `sub`) can be a member of several fully isolated Organizations.
  `GET /me/organizations` lists the Organizations they can switch into - authorizing on the identity alone, ignoring the active Organization, and reading membership live from the identity provider (Keycloak in the Cloud edition; in the Self-hosted edition every subject belongs to the installation's one Organization), so even a token scoped to one Organization (or not yet scoped to any) can enumerate its peers.
  The switch itself re-scopes the session's token to the chosen Organization (a silent OIDC re-scope); the backend validates the resulting signed `org` claim but mints no tokens.
- **Connect your own identity provider, along one route with a beginning and an end.** An administrator opens a "Login methods" console, picks the provider they are connecting from a short catalogue, and is walked through the connection one step at a time, with no engineer in the loop.
  Each step is ticked by a fact the product checked, so the page states what is actually established rather than what has been typed.
  Everything the two sides have to exchange - what axonia calls itself, where it expects the sign-in to come back to, what the customer's own metadata says - is asked for and shown at the point in the route where it is needed, rather than in a place of its own that never names the connection it belongs to.
  Employees then sign in with corporate credentials and are provisioned on first login.
- **Read a SAML paste before saving it.** An administrator pasting their provider's federation metadata can have axonia read it back and show what it found, before anything is stored.
  The alternative is accepting an opaque document and discovering at the first sign-in that it named the wrong thing.
- **Prove the email domains a connection covers, and route every one of them.** Each domain an administrator claims is shown with the record to publish in that domain's own DNS and its standing: waiting, or proved.
  The product reads the record back on demand and, once the connection declares that domain, sends visitors with that address to it.
  A domain proved from inside a connection's own setup is declared on that connection as it is proved: the check was run there, so the connection meant is the one on screen and a second act saying so again establishes nothing.
  The declaration stays a record of its own, so it can be withdrawn without giving up the proof, and a domain proved anywhere else is still put on a connection deliberately, which is what lets a domain move between connections without being proved again.
  Claiming a domain and putting it on a connection are asked for once, in one place, rather than as two unconnected asks neither of which said it was inert without the other.
  A domain nobody has proved stays claimed and routes nobody, so an administrator can set SSO up before they can reach DNS, and a domain that belongs to somebody else can be typed but never used.
  A connection covers all of its proved and declared domains at once, and a connection that covers only some of the people it claims cannot match its specification: the check names the domain that is not routing rather than agreeing with whichever domain happened to be listed first.
  Each domain is marked routing or not routing from the registrations actually serving it rather than from the list of domains proved.
  The two can differ, and where they differ the marker is the one an administrator can act on.
- **Connect a login before its domain is proven.** Employees who arrive at a domain still waiting for its proof are signed in without an address on their account.
  The first sign-in after the proof gives them the address.
- **Sign in on a name only Microsoft can vouch for.** An Organization whose only address is one Microsoft issued and operates - a name for which no DNS record can ever be published, by anybody - proves it in one action, from the directory a sign-in through its own connection has already proved.
  Without that second path such an Organization cannot sign in at all, because the only proof otherwise accepted is one it is impossible for them to give.
- **Keep a member one person when their company renames itself.** A company that adds a domain and
  rewrites every address changes which registration its members reach, and nothing about who those
  people are. A member arriving at a registration they have never used before is recognised as
  themselves, signed straight in, and keeps everything they had, because recognition is the identity
  their own provider asserts and not the address it happens to carry. It needs nothing from the
  administrator who made the change and shows the member no screen: the whole capability is that
  nobody notices anything. Recognition never crosses a connection, so an identity provider asserting
  somebody else's address reaches nobody and still lands at the confirmation screen it always did.
  A connection registered before recognition existed carries it from the next time anybody saves that
  connection, or from a one-off repair an operator runs across the whole deployment, whichever comes
  first; a connection created since carries it from the moment it is created.
- **Declare, once, that the people on a new connection are the people who were on the old one.** A
  customer whose identity provider and email domains both changed opens a succession on the new
  connection from a Continuity section of its own: which connection it succeeds, when the window
  ends, and, for each domain sign-in now arrives on, which domain those addresses came from. It is
  one declaration for a company of any size rather than a mapping of one row per person, and a member
  the rule does not match is simply new rather than wrongly merged. The end date is the
  administrator's to pick, no earlier than today. The section also says, where somebody would
  otherwise go looking for it, what a migration that did *not* move anybody's address needs instead,
  which is nothing; and the declarations that mean nothing are refused: a connection succeeding
  itself, two connections succeeding each other, a window ending in the past, and a rewrite whose two
  domains are not ones the two connections actually route.
- **Close it the moment the migration is done.** Closing stops the matching there and then, whatever
  the date said, and is the administrator's own gesture rather than something they wait for. What
  closing does not do is retract the migration: the members already matched keep their accounts and
  stay listed.
- **See every member a succession recognised, and take a single match back.** The Continuity section
  names each matched member, the address the match was made on and the address they hold now,
  distinguishing a member whose address never changed from one found through a rewrite; a match
  whose member cannot be resolved still appears, under the address it was made on, rather than
  dropping out of the record. What the section lists and counts is the connection's whole record, so
  a connection declared a second time shows both declarations' matches together as long as the
  earlier record still stands; once it has aged into a count, declaring again clears it and the
  section starts over with the new declaration's matches alone. The list is searched and paged
  rather than read whole, and the search takes the name or either address, because an administrator
  chasing one complaint knows whichever of the three.
  Undoing one match detaches that arrival from the account it was joined to and leaves every other
  match standing; the account itself is untouched and stays reachable through the predecessor
  connection, which is still live. Ninety days after a succession stops matching the matches are
  cleared and what survives is how many there were, so the count still reports how many that
  connection matched and the section says plainly that the list behind it is no longer kept.
- **Migrate the directory behind the provider without doubling the roster.** While a succession is
  open, a person pushed from the customer's replacement directory under a brand new identifier is
  recognised as the member already there and updated in place, keeping the handle the directory
  addresses them by, rather than refused as a duplicate or created a second time. Without this the
  roster would double before a single person had signed in, which would defeat the declaration on its
  own.
- **Read a customer's directory only once they have proved it is theirs.** An Entra
  connection's directory discovery, corporate avatars and consent check all wait for a
  first sign-in through that connection to establish that Microsoft really does authenticate
  people there. The console says which of the two states a connection is in, so an
  administrator waiting on a sign-in is told that, rather than shown a consent check that
  looks broken and invites a retry.
- **Say which provider is on the other end, and which protocol it speaks.** A connection starts from a catalogue naming the providers axonia can preset something for, and an administrator who picks a Microsoft directory names it by its identifiers and nothing else about where anything lives: axonia works out the addresses from those and shows what it will use before it uses it.
  Every field that has a home in the provider's own console is told which part of it to look in, because a Microsoft directory keeps the two protocols in different places and reading the wrong one as a missing feature costs real time.
  The connection list and the connection's own header read back what was declared - the provider, the protocol, and for a Microsoft directory which directory - so an administrator can tell at a glance which of two connections to the same vendor is which, and which configuration path they are on.
- **Connect a Microsoft directory whose sign-on is published as SAML.** It is its own choice in the catalogue rather than a protocol toggle, taking the directory and the application registration and no pasted document at all, because axonia builds the metadata address from exactly those two.
  Those two identifiers are also what makes such a connection provable: the identity provider validates its assertions against certificates it took from Microsoft, so a sign-in through it confirms the directory and unlocks everything that waits on that confirmation, the names Microsoft issues included.
  Only a connection resting on a pasted certificate, or one whose trust root was never recorded, confirms nothing, and that cost is stated where an administrator meets it rather than carried by the catalogue entry.
- **Let the identity provider keep a SAML connection's certificates current.** A connection resting on a published metadata address needs nothing from anybody when its provider rolls a signing certificate: the identity provider axonia operates re-reads the address on its own schedule and validates against what it finds there.
  Axonia points it at that address only once axonia has itself reached it, so a connection is never repointed at somewhere nothing has ever answered.
- **See whether that address still answers, and ask it again.** A daily watch records the answer and the console states it: confirmed, with the date of the last confirmation; stopped answering, with the same date and the fact that sign-in continues on the certificates last fetched; or never answered yet, with the date it was last asked.
  A connection whose address has never answered - the ordinary state of one set up before sign-on was finished at the provider - can be asked again from the console, which is the one gesture that turns such a draft into a working connection without pasting a document it should never need.
- **Say what axonia holds for a client secret, without ever showing one.** The credentials panel states the client id it holds and, for the secret, one sentence: set and expiring on a date, set and never expiring, set with no expiry recorded, or expired on a date.
  There is no masked placeholder anywhere near it, deliberately: an empty box means leave it alone and a filled one means replace it, and a row of asterisks that reads as data is how somebody eventually saves the asterisks as the secret.
  Setting a secret in the console requires saying what becomes of it, because the administrator is looking at the provider's own expiry screen at that moment and every warning downstream reads that answer.
- **Be warned before a credential lapses, and see it plainly once it has.** Whoever can renew the credential is told at thirty days and again at seven, by a message that names the connection, the provider and the date, and then not again.
  Once the date has passed the console stops promising a future expiry and says the credential has lapsed and that sign-in through the connection fails until it is replaced - on the credentials panel, on the connections list, and beside the sign-in test's own verdict.
- **Repair an Entra connection in place rather than deleting and rebuilding it.** The provider and the directory are carried on a connection from the moment it is created and can be corrected afterwards, so a connection recorded as Entra with no directory is fixed by editing it, keeping the same identity provider registration and the same alias the customer already trusts.
  This matters because such a connection signs people in perfectly well while quietly doing nothing for group discovery and avatar sync, and deleting it to fix a field would tear down the live identity provider and lock the customer's employees out.
  The repair is not free, though: rewriting the provider's configuration means re-entering the connection's credential, because axonia never sends a stored secret back and so cannot prefill it.
  That is said where the fields are, rather than left for an administrator to discover by breaking sign-in with a placeholder.
- **Rename a connection, or put a domain on it, without holding its credential.** The two facts that are the customer's own words - what the connection is called and which domains it carries - are changed on their own, without the provider credential a full rewrite demands.
  Neither is evidence about the provider, so neither costs one, and neither moves a tick: a connection nobody has re-checked is never made to look as though somebody had.
- **Be warned before binding a role to a group the directory may never send.** An administrator of an Entra-federated Organization sees a note on the Group access page, once per page rather than per row, explaining that a member in more than roughly 200 groups arrives with no group claim at all, so their access is resolved from the SCIM directory instead - and the SCIM directory only holds groups assigned to the axonia enterprise application.
  The warning is deliberately general: axonia cannot tell whether any particular group is inside the customer's provisioning scope, so it names the trap rather than flagging a group. Organizations with no Entra connection never see it.
- **Have your directory groups actually confer the roles bound to them.** An administrator
  binds a group from their own directory to a role, and the people in that group hold it
  from their next sign-in onward - no per-person administration, and nothing for the
  customer to maintain in axonia. Membership is read from what their provider asserts, so
  the directory stays the single place their org manages who is in which group.
- **Know whether a login connection is really working, by making somebody sign in through it.** An administrator runs a real brokered sign-in against the connection, and the connection then says what that found: live, reachable but routing nobody, or not reachable with the actual failure named.
  Because the test cannot be run in a browser that is already signed in to axonia, it is handed over as a copyable single-use link, which anybody in the customer's directory can open without holding any standing in axonia at all.
  Nothing short of a real sign-in answers the question: a connection whose identity provider does not exist satisfies every configuration check there is and still refuses every visitor at its own door.
- **See how the identity provider is provisioned, where that is the question being asked.** The broker comparison is run on every change and re-runnable on demand, and when it fails the console names the specific rule that failed rather than reporting a generic error.
  It sits among the provider's own facts, described as what it is, so it cannot be read as an assurance that people can sign in.
  This class of misconfiguration fails *silently* - sign-in keeps working and only the group-derived access is quietly absent - which is why it is worth checking, and worth not calling by a bigger name than it deserves.
- **See whether the directory has let axonia in, and grant it in one step.** An
  Entra-federated connection states whether axonia's directory application holds admin
  consent in the customer's own directory, names what is switched off while it is missing -
  groups and avatars, with sign-in explicitly unaffected - and offers the administrator the
  link that grants it. The answer is established by asking the directory rather than
  inferred, is re-checkable at any time including while the connection is still a draft, and
  the grant link is a real link, so an administrator who is not the one holding directory
  authority can forward it to whoever is.
- **Stay isolated by default.** Every tenant's data is walled off at the database
  level: a query that forgets to scope itself, or a request arriving without a stated
  tenant, sees nothing rather than leaking across organisations.
- **Provision users from a corporate directory.** A SCIM 2.0 service provider endpoint
  (`/scim/v2/Users`, `/scim/v2/Groups`, plus discovery) accepts pushes from Okta or
  Microsoft Entra. Users and groups land in axonia's own store, the user is enrolled in
  the token's target organization, and they can be resolved by name before they ever log
  in. Filter support: `eq` on `userName` and `externalId`; bulk operations are not
  supported.
- **De-provision automatically.** When a user is removed from the customer's directory,
  SCIM signals it (`active:false` or `DELETE`) and the profile is deactivated.
  In both editions the person's next request to the Organization is refused as an ended membership, whatever credential it carries, also when they had never signed in before.
  An agent acting for them, on a personal access token or an agent connection, is answered 401, as for a token that is not valid.
  Upcoming sessions and every other message reach them neither by mail nor in their panel, and their private calendar feed answers as for somebody who is not a member.
  On axonia.dev the Organization also leaves their list and the identity provider forgets the membership; a call it misses is repeated.
  Their roles, community memberships and history are retained, and their mentoring pairings end.
- **Let them back in the same way.** Switched on again in the directory, the person has their access, roles and communities back, and on axonia.dev the identity provider holds the membership again.
  The same agent tokens and calendar feed work again, and messages sent from then on reach them.
  The directory decides this for somebody it switched off as long as it holds a SCIM token that is neither revoked nor expired; without one, an Owner on axonia.dev lets them back in.
  A removal an Owner made stands until an Owner lifts it.
- **Outlive a removal.** Removing somebody from an Organization ends their membership at the identity provider and never deletes their account, even where that Organization's own sign-in created it.
- **Reconcile on first login.** A SCIM-provisioned user who logs in for the first time is
  matched to their pre-existing profile by email, and their auth subject is attached. They
  arrive in the product with their profile already complete. A de-provisioned record never lets them in.
- **Hold a pushed person's subject before they sign in.** In a Self-hosted installation that matches accounts on Entra's object id, a directory that files people under that object id (`externalId` mapped from `objectId`) gives each pushed person the subject they will sign in with at provisioning time.
  They can be credited, assigned and granted roles at once, and their first sign-in finds them by subject rather than by address.
  A value that is not shaped like an object id, such as Entra's default `mailNickname`, is never taken for a subject, so a wrong mapping falls back to reconciliation by email.
  A `PATCH` of `externalId`, as `replace` or `add`, is applied, and a value another person already holds is refused as a uniqueness conflict.
  A subject is never moved: a person who holds one keeps it, and a subject somebody else already signed in as stays with them.
- **Record who has signed in.** Having signed in is its own recorded fact, set by every sign-in, because holding a subject no longer implies it.
  The admin console's Pending badge reads it.
  A person who has never signed in receives no mail until they do; in-app entries are still written, so what happened meanwhile is there when they arrive.
- **Manage the lifecycle of a SCIM secret.** An administrator issues a SCIM token for their
  Organization with a required future expiry, and can revoke any token outright the moment it
  is compromised or retired. Because tokens are additive, a replacement can be issued and the
  directory repointed before the old one is revoked - rotating the secret without ever
  breaking the sync. Each secret is shown once on creation; afterwards only a masked
  placeholder, the token's status (active, expired, or revoked), and when it was last used
  remain visible.
- **Mint a personal access token for one's own agent.** A member issues *themselves* an
  "acts-as-you" bearer for their active Organization, ticking which capabilities it may
  exercise and optionally setting an expiry - shown once, then listed with its status and
  last-used, revocable at any time. Left without an expiry, the token stands until revoked.
  Because the token carries the member's own identity, anything done with it is attributed to
  them and can never exceed what they could do by hand.
  Minting is open to every member of every Organization; an identity with no active Organization
  has nothing to mint against.
  What the token is allowed to *do* is owned by the [[docs/product/agent]] context: identity
  mints the credential, and the agent context gives its scopes their meaning.
- **Carry a person's place in the org chart.** When the customer's directory provides it,
  each person's org-unit - their team, within its department, within its business unit - is
  synced alongside their profile, so any context can ask where in the company a person
  sits. People the directory doesn't describe (self-serve sign-ups) simply have no
  org-unit, treated as a first-class "unknown" rather than a blank to be guessed at.
- **Wear your real photo, served by axonia.** A member sees their actual photo as their
  avatar everywhere the product shows people. Through the mirrored path this needs no upload
  and no setup: their Teams/M365 photo where their Organization federates Entra, and
  otherwise the picture their identity provider asserts. Either way axonia fetches it once,
  keeps its own copy, and keeps it current as it changes at the source. A member may instead
  upload a photo of their own, which is shown ahead of the mirrored one whenever it is
  present, and which is what lets someone whose photo axonia cannot mirror wear a picture
  instead of falling back to their initials, exactly as someone with no photo at all does.
- **Be shown a picture without your provider being told you are here.** Because the picture
  a member wears is served from axonia's own storage, looking at any page that lists people
  makes no request to anybody's identity provider - so no provider learns a member's address
  or which axonia page they are on from the mere act of rendering a face.
- **See a person, not a claims dump.** A member's account page names who vouched for the current sign-in, how long they have been known to the product, where they sit in the org chart, which Organizations they belong to, the roles they hold in the active one, and which areas of expertise they have demonstrated.
  Organizations, roles and expertise areas are read from the contexts that own them, [[docs/product/organizations]], [[docs/product/access]] and [[docs/product/expertise]], and shown here rather than restated.
- **See where you are signed in, and end it yourself.** A member's account settings list every session the identity provider is holding open for them, most recently seen first, each one named by the device it was reached from, with the address and both moments beneath it and the session they are reading through marked as such.
  Any of them can be ended on the spot, and one action ends all of them at once.
  This is what closes the case the long sign-in opened: somebody who leaves a laptop behind ends that session themselves, in seconds, instead of asking an administrator to find it in the identity provider.
  The list says only what is actually known, so a member reads where and when, never what: no device, no browser, no place, and no row that quietly implies one.
- **Recognise a session without decoding it.** A row says "Chrome on macOS", which a member matches to their own machine without thinking, rather than an address that reads identically on every row when several sign-ins came from one place.
  The name is the browser's own claim and nothing more: no version numbers, and no place. A session axonia never served a request for reads as having no recorded device, and the confirmation that ends it names it exactly as the row did, or names it by nothing at all when there is nothing honest to call it.

- **Read every hour on your own clock, without setting anything.** The browser reports the zone it is in the first time a member opens the product, and again whenever it changes, so a member who moves country reads the new hours on arrival rather than the old ones until they remember to say so.
  Nothing is reported when nothing changed, so the ordinary case is silent.
- **Say which clock is yours, and take it back.** A member's account settings state the time it is where the product thinks they are, and let them replace it with a zone of their own choosing: a person working permanently on another continent's hours, or one whose laptop reads a zone they do not live in.
  A declared zone stands until it is cleared, whatever the browser says afterwards; clearing it returns them to whatever their browser reads, with no second setting to find and no way to end up on neither.

- **Be told what ending a session does, rather than what it looks like it does.** Ending one is described as ending the sign-in, not as closing the other screen: the confirmation says a page left open elsewhere may keep working for a few more minutes, because that is true.
  The one browser that can be promised more is the one doing the asking, which is signed out on the spot when it ends its own session or signs out everywhere.

## Model & rules

- **A person's identity is asserted, never collected.** The provider that authenticates
  someone is the source of their name, picture, and email; the product's job is to read
  that assertion, not to interrogate the person. Nothing in signing in asks a member to
  supply or confirm their own details.
- **A person has one display name, and a name is read into parts only through a declared pattern.**
  The whole product models a person's name as a single shown string, held identically for
  social sign-ins, for enterprise SSO, and in the central identity provider itself. No part
  of the product guesses a given and family half out of it. Where an Organization has
  declared a name pattern that matches the received name, identity also keeps the given name
  and shows the tidied `{given} {family}` form; a name that matches no pattern is shown
  exactly as received. Structured names a provider sends are ignored, and a directory
  sync reads back only the received name.
- **An Organization declares how its directory writes names.** The Member names setting
  under People & access lists the name patterns in order, readable with `member:read` and
  editable with `member:write`. A live preview shows real members with their received name, resulting name, given
  name and matching pattern, computed by the same matcher that saving uses. Saving
  recomputes every member of the Organization at once and reports how many names changed.
  Every surface that addresses a person uses the given name and falls back to the display
  name.
- **A name is optional; absence falls back, it never blocks.** A provider that asserts no
  name yields a member known by their provider login. The name a person is shown by
  degrades gracefully, from asserted name to provider login, and a missing one is never
  a reason to interrupt a sign-in.
- **An asserted name and picture are refreshed, not frozen at first sight.** A person who
  changes their name at their provider is renamed here at their next sign-in, and someone
  whose profile pre-dates the assertion picks it up the same way: the provider stays the
  authority for as long as the person keeps using it.
- **Identity is the local directory of record.** With SCIM active, a user profile
  exists in axonia's own store before the person ever logs in. Just-in-time provisioning
  is a fallback, not the primary path.
- **One profile per user within a tenant**, holding id, display name, email (optional),
  an `active` flag, an `externalId` (the IdP's stable id, nullable), and a SCIM resource
  id. Before first login the auth `sub` is absent, unless the directory named it at provisioning; otherwise it is attached on reconciliation.
- **Every profile carries a SCIM resource id, and it is never reassigned.** Whoever created
  a person - their directory or their own first sign-in - they are addressable by the
  directory that will go on to manage them. The id is settled when the profile comes into
  being and never changes hands afterwards, because a handle a provisioning client has
  already learned must keep meaning the same person.
- **Arrival is stamped once and never rewritten.** A profile is recorded as synced or as
  first sign-in when it is created, and every later sign-in leaves that untouched. How a
  person came to be known is history, and history does not change.
- **Arrival never decides what a person has today.** Because everyone is addressable over
  SCIM, a directory links people who arrived at their own first sign-in into synced groups
  like anyone else. Group membership, and every role that flows from it, is read from the
  membership itself and never from how the person arrived.
- **A duplicate push conflicts, and says why.** Pushing a person or a group that already
  exists is refused as a uniqueness conflict rather than quietly creating a second record.
  The one exception is a person pushed while their Organization has an open succession: there the
  arriving identifier is new precisely because the directory behind it is new, and the push is
  understood as the member already present rather than as a second one - see **Adoption**.
  People and groups answer identically: the directory gets the same signal whichever
  resource it was pushing, and nothing is written on the refusal. For groups the store
  itself holds the rule, one group per account per reconciliation key, so a race between
  two pushes conflicts rather than slipping a second group past the check.
- **A group push with nothing to reconcile by is refused, not stored.** An Entra group is
  matched by its directory object id, so a push that omits it is answered as a bad request
  naming the missing attribute, rather than stored as a group no role binding can ever
  reach.
- **An inactive profile keeps its person out.** De-provisioning sets `active = false` and retains the record.
  Every request naming the Organization is checked against it before a profile is provisioned, and signing in leaves it as it is.
  Somebody without a subject yet is recognised by their address, as long as everybody present holds another one.
- **A push decides whether somebody is in when it says so.** Stating `active`, deleting a person and creating one each decide it, also where nothing changes.
  A push that leaves `active` out updates the profile, and a departure keeps the reason it was recorded with.
- **`active` is true or false.** A boolean and its name in any case, as Entra sends it, are read alike, and so is the path `urn:ietf:params:scim:schemas:core:2.0:User:active`.
  Any other value is answered as a bad request with the SCIM type `invalidValue`.
- **SCIM provisioning and JIT share the same profile store.** A SCIM record and a
  JIT-provisioned profile are the same entity - one row per user. Reconciliation by email
  on first login merges them; there is no separate SCIM-only table for users.
- **An address reconciles only the one profile nobody holds.** Where two profiles sit at an address, or the one there already belongs to somebody, the person arriving takes neither.
  An edition may vouch for further addresses of somebody whose token carries none or another one, and is asked only while the Organization has a pushed profile nobody has signed in as, or a switched-off one.
  On axonia.dev those are the addresses the Organization's own connections stated at the person's last sign-in through each of them, whether or not the domain is proven.
  Every connection of the Organization counts, and none of another Organization does.
  Where several of them match, a profile that is switched off decides.
  Where it cannot answer, the request ends and nobody is let in.
  A later sign-in without an address keeps the one the directory pushed.
- **Somebody who already has a profile is never reconciled onto a second one.** Matching by address
  is how a directory's record and a person's first sign-in become one profile, and it applies only
  while that person has no profile of their own yet. Once they do, theirs is refreshed and a
  directory record sitting at some other address in the same Organization is left where it is: it
  belongs either to a different person or to a directory that has pushed the same one twice, and
  neither is a reason to move an identity off the profile already holding it.
- **Directory groups live here too.** Synced groups (`directory_group` +
  `directory_group_member`) are owned by this context; the `access` context reads them
  through a port to compute provenance and assignee counts.
- **Org-unit is sourced only from the directory, never declared or inferred.** A person's
  place in the structure (business unit ⊃ department ⊃ team) is exactly what the corporate
  directory asserts. Absence is honest: a self-serve user, or anyone the directory doesn't
  describe, has no org-unit at all. Because it rides the same profile that login
  reconciles, a person's org-unit becomes answerable once their directory record and their
  sign-in are linked.
- **The product owns every avatar it shows, because it stores every one of them itself.**
  The mirrored pipeline and a member's own upload run side by side, not as mutually exclusive
  modes the product is configured into: which of the two is displayed for a given member is
  decided once, when their picture is resolved, and applied identically wherever a person is
  rendered. A picture an identity provider merely asserts is still a *lead* to fetch, never a
  picture to display; an uploaded picture is different - bytes the member handed the product
  directly.
- **A stored avatar only ever names storage axonia controls.** A provider's picture address
  is used to fetch bytes and then discarded; it is never persisted and never handed to a
  browser. An overridden avatar is no exception to this: a member's upload is bytes axonia
  stores under its own key and serves from its own storage, exactly like a mirrored photo,
  never a third-party address kept around and handed to a browser. This is a standing
  invariant rather than a habit, and it is what lets the product promise that rendering a
  page loads images from nowhere but axonia.
- **Axonia fetches an asserted picture itself, on its own terms.** The fetch happens on the
  server, away from any request a member is waiting on, only over a secure connection, only
  to a host on the federated list, only for something that is actually an image, and only up
  to a bounded size - and an allowlisted host cannot redirect the fetch somewhere else.
  Reaching out to an address a third party supplied is a power the product did not previously
  have, and it is constrained at the point it is exercised rather than trusted.
- **A member whose photo axonia cannot mirror shows initials, unless they upload one.** The
  federated host list is axonia's own and is not derived per customer, so a member signing in
  through a generic (non-Entra) enterprise connection has no mirrorable avatar. That is a
  named cost of not deriving trust per connection, deliberately preferred to widening what
  the product will fetch from; Entra-federated members are unaffected, because the directory
  is their source. An upload is exactly the answer for the population this cost falls on: a
  member with nothing to mirror can still choose to wear a picture of their own rather than
  their initials.
- **Avatar reconciliation is a byproduct of login, and self-heals.** The mirrored avatar is
  refreshed opportunistically when a person signs in, at most once a day per person. A
  successful check is remembered; a failed or lost one is simply retried at the next eligible
  login, so the avatar converges on its source without any durable queue or scheduler. New
  bytes are stored only when the photo actually changed.
- **Whether a member has an avatar, and whether they have one of their own, are different questions.** The first is true the moment a mirrored or an uploaded picture is showing; the second is true only when the picture is an upload.
  The product answers the second question distinctly because it is what decides whether removal makes sense at all: a member whose only picture is mirrored has nothing of their own to remove, so nothing is offered to take away.
- **A mirrored avatar is personal data and leaves with the person's Organization.** When an
  Organization is deleted, its members' photos are removed alongside their profiles; a stored
  photo never outlives the tenant it belonged to. An override is personal data on the same
  footing: erasure deletes its blob alongside the mirrored one, the data export bundles both,
  and both columns are declared in this context's personal-data footprint.
- **Connect an agent client.** A member approves a trusted agent client on a consent page,
  choosing the Organization and the capabilities; the client then acts as them without the
  member ever copying a secret. Their connected apps are listed beside their tokens, and any
  of them can be disconnected at once.
- **SCIM requests authenticate with a per-Organization bearer token.** The SCIM endpoint
  chain is separate from the product's JWT chain; a SCIM token resolves the Organization it
  belongs to, is stored hashed, and is honoured only while it is neither expired nor revoked.
  The product's resource-server chain is unaffected.
- **A personal access token acts as its owner and dies with them.** It is stored hashed,
  shown once, and honoured only while it is unexpired, unrevoked, *and* its owning profile is
  still active. One token belongs to exactly one member and one Organization; acting in
  another Organization means minting another there. Identity holds the token's granted scopes
  as opaque strings and never interprets them - it authenticates the bearer and reports whom
  it acts as; the agent context decides what that permits. Deleting an Organization takes its
  members' personal tokens with it, the same way it takes their profiles.
- **An agent connection acts as its member, in one Organization, for a bounded time.**
  Its secrets are stored hashed, and each belongs to the Organization its connection belongs to.
  The one-time proof lives a minute, an access secret an hour, a renewal secret thirty days
  unused, and the connection itself at most 180 days.
  Each secret is used once: renewing retires the old pair, and presenting a spent secret again
  ends the connection, except within half a minute's grace for a client racing itself.
  A member holds at most one live connection per Organization and client.
  Erasing a member erases their connections, and deleting an Organization takes them with it;
  spent and long-retired ones are swept away daily.
- **Axonia issues credentials of its own, and there are exactly three.** The identity provider is the sole authority on who a person is, but it is not the only thing that may mint a bearer: the SCIM token, the personal access token, and the agent connection's secrets are axonia's, hashed in axonia's store, and honoured on axonia's own terms.
  A bearer of no recognised shape is refused, and a fourth shape would be an architectural decision rather than a configuration change.
- **A signed-in session belongs to the identity provider; only its device label belongs to axonia.** Which sessions exist, and whether one is still open, is read and revoked through an outbound port and stored nowhere here, so the list can never disagree with the identity provider about what is open.
  The single exception is the device label, which the identity provider does not record and which axonia therefore observes from the requests a session makes.
  It is held in Redis under the identity provider's own session id, never in Postgres: a session's device is worthless the instant that session ends, its only reader is the member already looking at it, and an expiry does for free what a table would need a swept column to do.
  That expiry matches the identity provider's own idle timeout and is refreshed on every sighting, so a label cannot outlive the session it describes; ending a session forgets its label outright.
  The consequence, stated rather than glossed: this is personal data outside the reach of [[docs/adr/0017-personal-data-footprint-is-a-hard-gate]], whose guarantee is bounded to Postgres by that decision's own terms.
  What bounds it instead is that the stored value is a parsed label rather than a raw user agent, that every record expires, and that what could survive an erasure is a string of the form "Chrome on macOS" under an opaque session id belonging to an account that no longer exists.
- **Every route into a member's sessions is scoped by the caller's own subject.** The subject comes from the authenticated token and from nowhere else: no path, parameter, body field or header names a person, because the identity provider's own revoke call takes no user id, and a route that accepted one would hand any caller a stranger's session for the price of guessing its id.
  The port refuses a session that does not belong to the subject it was given as well, so the check stands even if the surface above it ever changes shape.
- **Ending a session is a fact about the identity provider, not about the other screen.** Revocation stops the sign-in at once; a page already open elsewhere keeps working until its next silent renewal is refused, which is at most one access token's life away.
  The product states that rather than papering over it, because an interface that claimed instant effect would be believed by exactly the member who most needs to know the truth.
  The single exception is the browser making the request: ending its own session, or signing out everywhere, clears the sealed session at the edge in the same breath, so that browser really is signed out when it is told so.
- **A sign-in the server refuses ends on a message, not in a loop.** When the server refuses the token a sign-in brought back less than a minute ago, as one configured for another audience or issuer does, the page keeps the token and says "Signed in, but this server refuses the session. An administrator can check the server's log." with a "Sign in" action.
  Another sign-in would come straight back with another refused token, so the next one is the person's choice; a refusal during an identity provider outage is held as before and never shows it.
- **Sign out everywhere means everywhere, the caller included.** The identity provider offers no way to end every session but one, and a member reaching for this after losing a device is asking for nothing to survive it, so the exception is not worth inventing.
  Signing back in afterwards is the price, and it is the smaller one.
- **Tenure and recency are byproducts of provisioning, not declared facts.** A user's
  *member since* is when their profile first came into being - whether by SCIM push or
  first JIT login; *last active* is when it last saw activity. Last-active is
  intentionally coarse.
- **Names live only here.** Display name and email are owned by this context alone;
  every other context stores only the bare subject and asks identity to resolve it.
  This keeps personal data in one place and out of the domains that merely reference
  a person.
- **Resolution is tenant-scoped and total.** Looking up a batch of subjects for one Organization never returns fewer entries than were asked for: an id that belongs to another Organization or was never seen resolves to a graceful fallback, and an id that once resolved but no longer does (the person was erased) resolves to a distinct erased entry rather than being dropped.
  A caller renders what it is given either way, so a missing, never-seen, or departed member never quietly shrinks a list.
- **Every caller inside the product is authenticated.** The one deliberate exception is
  the public hub directory and preview (owned by [[docs/product/hub]]): an anonymous
  visitor may read a public hub's card, and nothing else. Everywhere else, "public" only
  ever meant "no organizer gate", not "no login".
- **Tenant isolation is fail-closed and enforced by the database.** Isolation no
  longer rests on every query remembering to filter - the data store itself refuses
  to return or write another tenant's rows. With no tenant in force, the safe outcome
  is *nothing*, never *everything*.
- **A token without a stated Organization scopes to nothing, never to everything.** A
  caller whose identity names no Organization acts exactly like an anonymous one toward
  organization-scoped data - they see and write no rows - while the organization-agnostic
  surfaces (own profile, switch candidates, hub discovery/creation/joining) work on the
  identity alone. This is what makes a fresh social sign-in a usable state rather than a
  dead end. The old "fall back to a default tenant" leniency survives only as a
  local-development convenience.
- **A token scoped to an Organization the local registry does not know is rejected, not
  merely starved.** Stale credentials from a deleted hub, or any claim naming an
  unregistered Organization, fail the request outright rather than quietly proceeding with
  empty results: nothing is readable, and nothing (no profile, no organization record) is
  provisioned from the dead claim. The registry's word, not the token's age or the identity
  provider's say-so, decides whether an Organization is real; an Organization is never
  brought into being as a side effect of a token showing up. (The identity-provider record
  of a hub organization is created and deleted at the hub context's request through a port
  this context owns, but it is the local registry this filter consults.)
- **A connection's secrets never live here.** When an administrator connects an
  identity provider, its client secret or signing material is handed straight to the
  central identity provider and is never stored in, nor read back from, this context.
  Only the connection's non-secret shape is kept.
- **The product reaches a customer's directory through one consented application, not one credential per customer.** Everything the product asks a customer's directory - a person's photo, the directory's groups - goes through the single Axonia enterprise application the customer consented to, never through a registration or secret the customer had to create and keep current for axonia. A customer's obligation is a one-time consent; the credential that reads their directory is axonia's own, shared across every tenant, and theirs to rotate.
- **A federated person carries no axonia password.** Someone signed in from a customer's directory authenticates only through that directory, and someone signed in socially only through Google or GitHub; either way the product mints no local password for them and holds none. There is no separate credential for the product to protect or leak - and equally no break-glass password door, so recovering from a broken customer connection rests with the customer's own directory or with an operator, never with a password axonia keeps.
- **A connection is only advertised once it is real.** A new SSO connection is not
  treated as active until the central identity provider has accepted it, so what an
  administrator sees as "enabled" always matches what can actually be logged in with.
- **A connection's registration belongs to the Organization that made it.** The central
  identity provider has one namespace for every registration in it, and two customers will
  eventually both call their provider "Okta". A registration is claimed by the Organization
  that created it and can never be written over, repointed or removed by another; a name
  already spoken for is refused rather than adopted. Without that rule, naming a connection
  after somebody else's was a way to route their employees at your own provider while their
  existing sign-ins carried on working, and naming one after a social provider was a way to
  take over sign-in for everybody.
- **A registration two Organizations both hold is refused to both.** Connections made before
  that rule can genuinely be ambiguous, and no request can tell from its own side which of
  the two holders it is. So an ambiguous registration is refused every edit and every delete
  until an operator resolves it, and a check that cannot see the answer at all refuses too:
  reading silence as "nobody else holds it" is exactly the mistake that made the ambiguity.
- **A domain routes only once its owner has proved it.** Typing a domain is claiming a
  namespace, not owning one, and identity-first routing hands whoever holds a domain every
  visitor who uses it. A proved domain is exclusive to one Organization; an
  unproved one routes nobody rather than voiding the connection it sits on, because an
  administrator configuring SSO rarely holds the DNS in the same hour.
- **An address counts only on a proven domain.** What a connection asserts about an address is stored when its domain is proven for that Organization, for a first sign-in and for every later one.
  An account that already has an address keeps it.
- **An account is linked to a login by signing in through it.** This holds for a company's connection, Google and GitHub alike: no page and no request adds a login to an account.
  Somebody whose address already belongs to another account confirms that account at their first sign-in, or keeps an account of their own.
- **What the identity provider holds about a domain follows the claims stored here.** A withdrawn domain is given up as soon as the withdrawal is saved, and one proved again is routed again where a connection still declares it.
  A step the identity provider missed is repeated until it holds.
- **There are two proofs of a domain, and the product records which one was used.** The ordinary proof is a record in the domain's own DNS.
  The second is the directory that issued the name, and it applies to nothing else: only to the names Microsoft issues and operates itself, where no DNS record can exist for anybody to publish.
  Recording which proof stands behind a domain is not bookkeeping, because the two do not expire together.
- **The directory proof of a domain is the weaker of the two, and is confined for that reason.** A DNS record needs control of the domain's zone, which is an administrative capability a few people hold.
  A directory stamp needs only that somebody could authenticate at the directory, which every employee has and a guest may have.
  Accepting it on a domain a customer registered would let an insider claim their own employer's name in an Organization of their own, and lock the real owner out of onboarding - which is exactly the harm exclusive claims exist to prevent.
  It is safe only where the alternative proof is impossible rather than merely awkward, and where the worst residual case is somebody claiming a name nobody routes mail on.
- **Both halves of a directory proof are required, and not for symmetric reasons.** Microsoft's word alone is a squat vector: a directory's identifier is published for any caller to read, so anyone could name it.
  The Organization's own directory proof alone says nothing whatever about the domain.
  Neither half is evidence without the other.
- **A domain proved by a directory lives exactly as long as that proof.** Clearing a connection's directory proof - which is what repointing it at another directory does - withdraws every domain it vouched for, and those domains stop routing.
  Without that rule, repointing a connection would launder one directory's ownership of a name into another's.
  A DNS-proved domain is never touched by a connection's fortunes.
- **Matching anybody by their address is a thing a customer switches on, never a property of the
  product.** An address is not a credential: any administrator can point an identity provider at
  whatever directory they like and have it assert whatever they choose. So the relaxation exists only
  inside a window one Organization declared over two of its own connections, and it ends. For every
  connection nobody declared one on, which is nearly all of them, an arrival that matches no upstream
  identity meets exactly the confirmation screen it always did.
- **A succession reaches only the accounts its predecessor connection had already authenticated, and
  this is the whole of why it is safe.** A member is matched by address only if they already carry a
  sign-in through the predecessor connection. An administrator opening a succession therefore gains
  no reach over anybody they could not already authenticate: members who signed up socially, members
  invited at a domain the Organization does not route, and members of every other Organization are
  all outside it, and those are precisely the people an administrator has never been able to
  authenticate. Without that clause the same feature would be a way to take over any account whose
  address somebody can assert.
- **A succession is stated between two connections of one Organization, and never about itself.** The
  predecessor is resolved inside the declaring Organization rather than taken as named, a connection
  may not succeed itself, and two may not succeed each other. The first of those is what confines the
  address matching to one customer at all; the other two are incoherent as declarations and are
  refused where they are made rather than quietly ignored.
- **The evidence a succession rests on is kept alive for as long as the window stands.** A
  predecessor connection cannot be deleted, and cannot be stripped of a domain, while a succession
  names it. Retiring a registration takes with it the record of who signed in through it, which is
  the very thing the match is checked against, so allowing it would turn the rest of a customer's
  tail into new people silently, during the migration this exists to carry. Adding a domain is fine;
  only losing one is refused, and closing the succession releases it.
- **A window that nobody closes stops on its own date.** The end travels with the declaration to the
  place the matching happens, so a lapsed window fails shut there rather than waiting on any
  bookkeeping to catch up with it. Closing early is the same act brought forward, not a different mechanism.
- **Closing ends the matching, never what it decided.** The members a succession recognised keep
  their accounts, and the record of each match stays where it is: it is a fact about the customer's
  migration rather than part of the relaxation. Reversing one match is its own deliberate act. That
  record is named for ninety days after matching stops and counted from then on, which is the span
  over which anybody is still fielding complaints about a cutover. It belongs to the connection
  rather than to the declaration that filled it, so declaring a second succession on the same
  connection adds to the record instead of starting a new one as long as the record still stands;
  once it has aged into a count, declaring again clears it and the connection starts from zero.
- **A match is recorded as something observed, and undoing one moves the identity link and nothing
  else.** What is written down is the state a matched arrival leaves behind rather than an inference
  about what the rule decided, which is why an administrator can be shown a match that should not
  have happened and take it back. Undoing detaches that arrival from the account and leaves the
  account, its address and its route through the predecessor exactly as they were.
- **What a directory pushes obeys the same declaration the sign-in door does.** Adoption happens only
  while a succession of that Organization is open, applies the same rewrite, and stops when the
  window does. It keeps the handle the directory addresses a person by, because reassigning that
  handle is the identity swap provisioning forbids and adoption is its opposite: the person answered
  with is the person the member already was. The one clause it cannot ask is whether the member
  already signed in through the predecessor, because a push carries no assertion to check it
  against. What stands in its place is that a push is the customer's own credentialled directory
  acting on its own roster, rather than a stranger asserting an address.
- **Reading a customer's directory waits for a sign-in from it.** Which directory an Entra
  connection reads is typed by the same administrator who typed everything else about it, so
  the two agreeing proves only self-consistency, and the credential the product reads
  directories with is axonia's own rather than the customer's. Any directory that ever
  consented to the product could therefore be named by anybody. The one fact an
  administrator cannot assert is that Microsoft authenticated somebody at that directory
  through this very connection, so that is what unlocks it, and repointing the connection
  elsewhere discards the proof rather than carrying it over.
- **The directory proof belongs to every Entra connection federated on Microsoft's own keys, and what confines it is the keys and never the protocol.**
  An OIDC connection's directory id arrives inside an assertion validated against keys taken from Microsoft's own host, so it is Microsoft's word.
  A SAML connection's arrives on the same footing wherever the identity provider validates against certificates it downloaded from the address the product derives, and Microsoft states the directory on every such assertion without being asked.
  Either earns the same stamp, and with it directory discovery, corporate avatars and the standing to vouch for a name Microsoft issued.
  What is refused is the directory a connection claims when its assertions are validated against a certificate an administrator pasted: that is the administrator's own word about their own directory, whatever shape it arrives in.
- **A SAML connection has two possible trust roots, and only one of them is the customer's own word.**
  Where the connection rests on a metadata address the product built and has reached, the identity provider validates every assertion against certificates it downloaded from the provider itself, which is the same footing an OIDC connection's keys stand on.
  Where it rests on a pasted document instead, it validates against a certificate the same administrator supplied, which is self-assertion wearing the shape of proof.
  Which of the two a connection rests on is established at the moment its configuration is handed to the identity provider, from the same facts that configuration is built from, rather than deduced afterwards from whether the derived address has answered lately: a proof granted on a deduction would be a proof granted on keys the administrator chose.
- **A directory proof does not outlive the keys it was granted on.**
  A connection moved onto a pasted certificate loses its stamp exactly as one repointed at another directory does, and the domains that stamp vouched for stop routing with it.
  A connection saved as a draft hands the identity provider nothing and so changes no keys: it neither earns nor destroys a proof, and nothing is read from its directory while it stays one.
- **Acceptance is not evidence; the product checks what it provisioned.** Setting a connection
  up is not taken as proof that it was provisioned as asked - the product interrogates the
  identity provider afterwards and refuses to enable a connection whose provisioning did not
  take. This exists because the failure mode being guarded against is *silent*: an identity
  provider can accept a configuration it will never act on, so a connection could report success
  while the group membership it was meant to carry never arrived.
- **A configuration comparison is not a sign-in, and neither speaks for the other.** Comparing the broker against the specification asks whether what was provisioned is what was asked for.
  Only a real brokered round trip asks whether anybody can get in.
  Both are worth running, and they are reported as two different things in two different places, because one word covering both is a lie in the direction that costs most: it reads as an assurance about authentication while describing self-consistency, and a connection with no identity provider behind it satisfies it indefinitely.
- **A connection's status is derived from what was checked, never stored as a word.** Whether a connection is not reachable, reachable but routing nobody, or live follows from its last sign-in test and from what is actually routing.
  An untested connection is not reachable, because nothing about it has been exercised - unproved and broken read the same from outside, and claiming otherwise is the invention this derivation exists to stop.
  The single exception is being switched off, which is a decision rather than an observation and is therefore the one stored flag.
  A status nobody can set is a status nobody can leave behind when the thing it described stops being true.
- **"Routing nobody" is a state, not a failure.** A connection that has proved it works and has no domain routing yet is exactly what a connection mid-setup is, and every connection passes through it.
  Naming that state honestly is what stops an administrator repairing a connection that is merely unfinished.
- **A step is ticked by a checked fact, never by a visit.** Every mark on a connection's setup route stands for something the product established - discovery answered, metadata parsed, a sign-in landed, a record resolved.
  A step that has been visited and not established shows nothing, and a step whose check failed says so rather than going quiet.
  Facts about the provider move ticks; the customer's own words - a connection's name, the domains it declares - do not, because neither is evidence about anything.
  Where the route stops is a separate question from what it ticked, and is answered separately: a step can hold a real checked fact that still settles nothing about its own subject, and the route stops there rather than counting it as done.
- **A sign-in test is authorized before it is run, because it cannot be run where the administrator is.** The identity provider refuses a second sign-in in a browser that already holds one, so the test necessarily happens somewhere the administrator is not signed in and where no permission of theirs can be read.
  The authorization is therefore captured in advance, while they are still authenticated, and travels with the link: single-use, bound to one connection, and expiring.
- **A sign-in that did not go through the connection under test is not a pass.** The test is refused as evidence unless the token that comes back names the connection it was run against, and that token is verified against the realm's own signing keys rather than taken on the word of another of axonia's own components.
  What rests on that fact - a directory proof, and through it a domain's ownership - is too load-bearing to stand on an assertion.
- **A sign-in test records a verdict only when the sign-in comes back, so a refused credential leaves no verdict at all.** A brokered sign-in that the provider turns away for a bad client credential stops at the identity provider and never returns to axonia, so nothing is recorded: not a failure, not a reason, nothing. The last verdict a connection carries can therefore be a pass from months ago while sign-in through it is comprehensively broken today.
  That is structural rather than a passing quirk: axonia never holds the secret, so it can never present the credential itself and learn what the provider says about it. Every fact the product can hold about that credential's health is one it was told.
  So where a lapse is stated beside a recorded pass, the console weighs the two rather than asserting either. A pass predating the date is no evidence against the lapse and the connection is named as failing; a pass recorded on or after the date is evidence against the date, and what is called into question is the date on record rather than the connection.
- **A person's groups come from the assertion.** The directory that authenticated somebody is
  the authority on which groups they are in, exactly as it is for their name and picture, and
  what it states is always current. It is that authority for its own Organization and no other. The synced directory stands in for it only where the
  assertion carries nothing at all and the Organization's provider is one that can drop the
  claim entirely, because there that silence is otherwise a silent denial - and never for an
  agent's token, which reads no groups at all. The assertion is the source; the directory is
  the fallback for its absence, never a second opinion about its contents.
- **Which provider an Organization federates to is a property of its connection, not of the deployment.** The provider and, where it is a Microsoft directory, that directory are declared by the administrator who sets the connection up and are read back with it, so onboarding a customer is something they do in the console rather than something a release has to carry.
- **The provider names a vendor, and the generic entries claim nothing more than a protocol.** A connection axonia has no dedicated support for is recorded as speaking OIDC or SAML and left at that, rather than filed under a vendor's name it would then be reasoned about by.
  Exactly one provider federates a Microsoft directory, and every behaviour that presumes a directory, a Graph consent or a tenant proof asks that question rather than asking whether the provider is a particular vendor.
  So the next vendor with a directory is a catalogue entry rather than a search through every branch that happened to say Entra.
- **A stored provider the product does not recognise degrades to the least-claiming answer.** A value written before this catalogue existed, or by a caller rather than by a console tile, is read as a generic connection rather than refused.
  That answer federates no directory, so a row axonia failed to understand is never treated as one it did.
- **An Entra connection is incomplete without its directory, and incompleteness is repaired, never rebuilt.** The product refuses to save an Entra connection with no directory (tenant) ID, and a connection that predates the field is fixed by editing it in place.
  Deleting and recreating would tear down the live identity provider and lock the organisation's employees out, which is precisely the thing a repair path must not require.
  Rewriting the provider's configuration still pushes a complete one to the broker, so repairing a field costs the administrator a re-entry of the connection's credential; that is a real limit, stated where the fields are, not a claim that editing is free.
- **An Organization holds one naming convention for its directory groups, and changing provider changes it.** What a synced group is keyed by follows from the provider an Organization federates: the directory's own object id where that provider federates a Microsoft directory, and the group's display name otherwise.
  So moving a connection off a Microsoft directory re-keys every directory group the Organization holds, and the connection stops naming a tenant at all.
  This is not incidental tidying, and it is why the rule is stated rather than left implicit: an Organization holding both conventions at once is worse than one holding the wrong one, because a member's access is then resolved from a mixture of the two eras and comes back partial, which reads as a permissions bug rather than as a misconfiguration.
  Re-keying on every provider write is what keeps one Organization to one convention.
  It is also a change that can silently strip access from members whose token carries no group claim, since those are exactly the members whose access is resolved from the synced directory rather than from the assertion.
- **Where axonia can derive a value, it derives it rather than asking twice.** Both addresses a Microsoft directory is reached at - where it signs people in, and where it publishes its federation metadata - follow from identifiers the connection already holds, so the product builds them and shows what it will use, instead of asking an administrator for them.
  Building the address itself does not relax the rule that it must be a Microsoft one: that rule is what makes a directory proof mean anything, and it stands whether it is easy to satisfy or hard.
  Where an address is derived, one supplied in its place is refused rather than quietly overwritten, because silently replacing a value somebody sent lets them believe they pointed the connection somewhere they did not.
- **An address the product hands on is one the product has itself reached.** The identity provider is only ever pointed at a metadata address that has answered axonia at least once, whether on this write or on an earlier one recorded against that same address.
  Both halves of that are load-bearing. Pointing it at an address nothing has ever dereferenced would discard the certificates a working connection has for one that may not exist; requiring an answer on every single write would let an unrelated save made during a moment's outage at the customer's end silently strip a rotating connection back to a frozen certificate.
- **A watch records what it found and changes nothing else.** Asking whether a metadata address still answers never writes a certificate, never clears one, and never disables anything: an address that has stopped answering leaves a working connection working and records only that the confirmation is now old.
  It is a health signal rather than the rotation mechanism, which is why once a day is ample.
- **Never asked and answered nothing are different facts, and neither may be collapsed into the other.** A watch that has not run reads as never asked; an address that refused reads as refused. Collapsing them would make a dead scheduler indistinguishable from a dead customer address, which is the one confusion that sends somebody to repair the wrong thing.
- **What axonia knows about a secret's life is what somebody told it.** The secret goes to the identity provider and is stored on no row here, so the product can never present it to a provider and ask how it is doing. Every fact it holds about that credential is an administrator's statement, and the product says so rather than dressing a stated date as an observed one.
- **Replacing a secret clears what was said about the last one.** Every write of an OIDC credential replaces the secret outright, so an expiry carried across would be a date claimed for a credential the connection no longer holds. A write that restates nothing records that nothing is recorded, which is a true answer, and asking for the answer is the console form's job rather than the API's.
- **A warning goes to the people who could act on it, and stops.** The notice reaches whoever holds the standing to rewrite that Organization's SSO connections, because they are the only people who can renew the credential, and it fires once at each of two thresholds rather than every morning until somebody acts. Rotating the credential re-arms both.
- **This warning does not bypass an Organization's decision to silence its mail.** Nothing in the product overrides that switch and this does not become the first exception; an Organization may have turned mail off for a reason axonia cannot see. An Organization that silenced its mail sees the state in its console only.
  An individual can still turn the message off for themselves; what the Organization cannot do is decide on everybody's behalf not to be told that all of them are about to lose access.
- **A lapsed credential is its own state, not a louder warning.** A secret past its date is not something there is still time to act on, so it is never drawn as an early warning beside a date in the past. It says the credential has lapsed and that sign-in fails until it is replaced, in the administrator's console.
- **Provisioning scope is the customer's to see, so the product warns rather than judges.** Axonia holds the groups a directory pushed it and has no way to know whether a given group was deliberately left outside the customer's provisioning scope or simply not synced yet, so it never claims a specific binding is broken.
  It states the failure mode once, to the administrators it can apply to, and leaves the judgement with the people who own the directory.
- **Consent is the customer's to give, so the product's job is to make its absence legible.** Axonia cannot grant itself permission in someone else's directory, and an administrator setting up a connection has no way to tell from inside axonia whether the consent step was ever taken. So the product establishes the answer by asking the directory itself, names what is switched off while consent is missing, and hands the administrator the one link that grants it - a real link, so it can be forwarded to whoever in the organisation actually holds that authority.
- **Absent consent is never reported as a broken connection.** Consent is recorded beside health and never inside it, because the two failures have opposite shapes: without consent, groups and avatars go quiet while everyone still signs in. Reporting it as a provisioning mismatch would call a working connection broken and send an administrator to repair something that is not wrong.
- **A consent check that cannot reach a verdict says so, rather than guessing.** Only the directory's own answer that axonia's application is not there proves consent was never granted; a refused credential or an unreachable Microsoft is reported as an unestablished check. The product would rather say "could not establish" than tell a customer their consent is missing when it is not - and it never shows them the raw upstream diagnostics, which are kept for support.
  A connection whose directory is not yet proved is not asked at all, and is reported as waiting for its first sign-in rather than as an unestablished check, because the two send an administrator to entirely different places.
- **Checking consent can never break the operation it accompanies.** The check runs whenever a connection is created, changed, or verified, and on demand at any time including while a connection is still a draft, since consent belongs to the customer's directory rather than to the connection. A check that fails leaves no mark beyond an unestablished verdict: it can never fail the save that carried it.
- **Health is diagnostic and never gates a login.** A connection that does not match its
  specification keeps authenticating people, because the things that still work should keep
  working. Health answers "is this connection provisioned as asked?", never "may this person
  in?" - the two are kept deliberately separate so a diagnostic signal can never lock an
  organisation out.
- **A new connection that fails verification does not exist.** Setting up a connection is
  all-or-nothing: if the product cannot confirm the new connection works, it is withdrawn
  from the identity provider as well, so a half-built connection can never sit there
  claiming an organisation's email domains and catching real sign-ins that nobody owns.
  Re-verifying an *existing* connection is the opposite: a failed check leaves it standing
  and merely records that it does not match its specification, because a connection that
  people are already signing in through is never torn down over a diagnostic.
- **A group grants only what the product's own bindings say it grants.** An asserted group
  is an opaque key, not an instruction: it confers exactly the roles an administrator has
  bound to it here, and a group nobody has bound confers nothing. The customer controls who
  is in a group; the product controls what a group means.

## Boundaries

This context owns **user profiles, the authentication seam, each tenant's SSO
connections, and the tenant-isolation guarantee** - making the acting user and their
tenant real, and keeping tenants walled off from one another.

In the code this context is two modules.
The `identity` module holds the person record, the directory that provisions it, and the ports every other module reads identity through.
The `broker` module is the identity-provider half: Keycloak Organizations, federated sign-in connections, email domain proofs, platform accounts and signed-in sessions, implementing identity's ports.

It deliberately does **not** own:

- **What a person is called** - a member's display name and email are their identity
  provider's to state and to change; identity holds and refreshes what was asserted, but
  it neither authors those facts nor offers a place to edit them. There is no profile
  editor here for either, because neither is the product's to write. Their avatar is
  narrower still: the mirrored picture stays the provider's to state, but a member may
  override it with a picture of their own, which the product does accept, store and serve
  - see the **Mirrored avatar** and **Avatar source** entries above.

- **Whether you may manage SSO connections** - the *permission* gating the Login
  methods console is defined and granted in [[docs/product/access]]; identity owns the
  connections themselves, access owns who may touch them. That division is also what decides
  who a credential warning is addressed to: identity asks which people in an Organization hold
  the standing to rewrite its connections, and [[docs/product/access]] answers.

- **Keeping a SAML connection's signing certificates current** - identity records where the
  provider publishes them and watches whether that address still answers, but the fetching, the
  caching and the refreshing all belong to the identity provider axonia operates. There is no
  certificate rotation here to own, and no certificate.

- **Delivering the credential warning** - identity decides that a warning is owed, to whom, and
  when it stops; whether it actually reaches somebody is [[docs/product/communication]]'s, which
  owns the channels, the per-member preference and the Organization-wide silence.

- **Membership, roles, and organizer status** - who belongs to a community and what
  they may do lives in [[docs/product/communities-and-membership]]. Identity says
  *who you are*; it never says *what you may do*.
- **Which Organizations a member belongs to, and what they have demonstrated** - the
  account page lists both, but neither is identity's to define. Organization
  membership lives in [[docs/product/organizations]]; demonstrated expertise lives in
  [[docs/product/expertise]]. Identity reads each to render a member's own page and
  owns neither list.
- **The meaning of a person's acts** - likes in
  [[docs/product/participation-and-recognition]], contributions and attendance in
  [[docs/product/events]], captured artifacts in
  [[docs/product/knowledge-capture-and-discovery]]. Those contexts keep storing the
  bare subject; names are stitched in **at the frontend edge** by resolving ids,
  introducing no new cross-context coupling.
- **Health's read of engagement** - [[docs/product/community-health-and-value]] now
  sees its dials vary across real people because acts attribute to distinct subjects,
  but it still reads only anonymous aggregates and never the names identity holds.
- **What a community's spread of org-units means** - identity supplies each person's
  org-unit through the `teamOf` seam, but the *measure* of how many distinct org-units a
  community reaches across (cross-team reach) lives in
  [[docs/product/community-health-and-value]]. Identity says where a person sits; health
  decides what that says about a community.
- **Storing the avatar bytes** - identity decides *whose* photo a person wears and when to
  refresh it, but the actual image storage (holding the bytes, serving them, minting the
  address from the stored key) is a shared media-storage capability, the same one that backs community look-and-feel imagery.
  Identity holds the picture's *provenance and lifecycle*; it does not own the object store.
- **What a personal access token may actually do, and whether one may be minted at all** -
  identity mints and authenticates the credential and holds its (opaque) scopes, but the
  agent-facing surface it unlocks, whether that surface is available to the Organization in the
  first place, the meaning of each scope, and the record of what an agent did all live in
  [[docs/product/agent]]. Identity says the token is valid and whom it acts as; the agent
  context says which doors exist and enforces the ceiling.
- **A member erasing themselves, and exporting their own data** - identity is what makes an
  erased subject render as a distinct, unresolvable entry rather than a blank, but it neither
  decides that an erasure may happen nor carries it out: both the self-serve erasure and the
  data export live in [[docs/product/privacy]], which orchestrates every module (identity
  included) through a shared port.

Deferred to later slices of [[docs/roadmap/0006-enterprise-foundation]]:

- **SCIM bulk operations** and the full SCIM filter grammar (currently `eq` on
  `userName` and `externalId` only; SCIM for resources other than Users and Groups).

Now shipped (previously deferred): connecting a customer's own SAML/OIDC identity
provider, database-enforced multi-tenant data isolation, SCIM 2.0
provisioning/de-provisioning, org-unit mapping (the `teamOf` seam other contexts
read for a person's place in the org chart), asserted directory groups reaching
the claim that authorization reads, so a group bound to a role genuinely confers it,
the directory fallback for a provider that declines to assert groups for somebody who is
in very many of them, and naming a SCIM token's expiry from the console, which is now
required there rather than being something only the API could grant.
- **Identity announces a member deactivated,** so that [[docs/product/mentoring]] can end that member's pairings; it knows nothing of what listens.

## Known limits

- **A device label is only as truthful as the browser that sent it, and only as complete as what axonia has seen.**
  It is parsed from a self-declared header, so a browser that misreports itself is believed, and an iPad in desktop mode is indistinguishable from a Mac and reads as one. A session that predates the recording, or whose requests carried nothing readable, has no label until its next request supplies one, and the store that holds labels fails open, so a row can honestly say it has no device on a day the cache is unavailable.
  None of this can put a wrong device on the wrong session, which is the only failure that would matter here: a label is written under the session id of the very request that carried it.

- **A SAML connection routes every domain it proves and declares, from the console.** The first proved domain takes the registration the connection already owns; every later one gets a registration of its own, copied from that same connection rather than composed afresh.
  No credential is asked for, because none is needed: the provider settings live in the copy, and a connection's registrations differ only in which domain each one answers for.
- **A routed domain carries a proof of its own.** Every domain a connection routes after its first answers at an endpoint of its own, so the identity provider has to be told one reply URL per routed domain, and a sign-in proved through the connection's own endpoint proves nothing about the others.
  The Connect card shows that reply URL on the row of the domain it belongs to, for every alias but the connection's own, and each such row runs its own sign-in test through its own alias and records what came back: not proved yet, failed with the reason, or proved with the stamp.
  The first domain adopts the connection's base alias, so its row shows no second address and reads its proof from the connection's own test.
  The connection's headline is unchanged by any of this: Live still means the connection's own sign-in proved and at least one domain routing, and a route's proof is a fact about that row, reported on that row.
- **An OIDC connection still routes one domain from the console.** Its registration holds a client secret, and the broker answers a mask rather than the stored value, restoring the real one only when that mask is written back to the same registration.
  So a copy would carry the mask into the new registration and store it as the credential, and every sign-in routed there would fail while the connection still read as healthy.
  Routing a second domain on an OIDC connection therefore needs a save that carries the credentials, which no console step does today; the absence is stated where an administrator meets it.
- **A member who changes email domain on a SAML connection arrives as a new person.** Every SAML connection axonia provisions asks the customer's provider to identify people by their email address, and the brokered account is joined on that value, so a domain migration rewrites the very thing the join is keyed on.
  The member signs in without interruption and without error, under a second account holding none of their history, while the account they had stays behind on the domain their company has left.
  Routing both domains at once, which is what makes a migration survivable at all, does not change this: it decides which registration answers, not who the person on the other side turns out to be.
  It is measured rather than inferred, in `AliasLinkingProbeTest`, alongside a connection shape that does keep them one person.
- **A connection's scopes cannot be read back.** They live in the broker rather than on the connection row, so the console offers the three axonia relies on rather than the list actually in force, and saving the credentials replaces whatever was there.
  An administrator who narrowed the list once has to narrow it again on the next save.
  The step says so where the fields are, in the same sentence that explains why a stored secret is never prefilled, rather than presenting a default as a reading.
- **Changing a connection's provider is not something the console can write today.** The provider is chosen when a connection is created and is read back afterwards as a fact rather than offered as a field, so the re-keying above is reachable only through the API.
  The rule is the model's and stands whoever triggers it; what is missing is a console path, and with it the place to say out loud what such a change costs before it is made.
- **A refused sign-in test still leaves somebody behind in axonia's own realm.** The identity provider creates the person before it refuses the second sign-in, so an attempt made in a browser that is already signed in to axonia leaves a record carrying no federated identity, and that person meets the account-linking screen the next time they genuinely sign in.
  It is a consequence of the order the identity provider does its work in rather than of anything axonia chooses, so what the product can do about it is say so where the test is offered rather than prevent it.
- **An Entra SAML connection registered before its trust root was recorded proves nothing until it is saved once more.** Which keys a connection rests on is established when its configuration is handed to the identity provider, and a connection registered before that was established is refused rather than guessed at.
  Guessing is what is refused rather than merely awkward: how recently the derived address answered moves without the keys moving, so reading it as a trust root would grant the proof on keys the administrator chose.
  Such a connection signs people in exactly as it always did, and gets no directory discovery and no directory-vouched domain until an administrator opens it and saves it.
  The console reports it as a connection whose keys are not Microsoft's and names what would change that, which is a save only where the connection already carries the application registration its metadata address is derived from; nothing repairs it on the customer's behalf.
- **An existing Entra SAML connection cannot be given an application ID from the console.**
  One created without it keeps its pasted certificate, and with it the DNS proof only, until it is recreated or edited through the API.
  The metadata address a Microsoft directory's SAML keys are downloaded from is derived from the directory id and the application registration, and only the create step asks for the second of those, so a save carries nothing new to derive it from.
  The console says so rather than promising the save: such a connection is told that taking the keys from Microsoft needs the application ID, in place of the sentence that would send an administrator to save a connection that would come back the same.
- **Nothing tells anybody the day a credential actually lapses.** The last thing sent is the seven-day warning; the lapse itself is a standing condition rather than a threshold crossed, and there is no message for it. It is visible only to somebody who opens the connection, so an administrator who does not look learns that sign-in has stopped from whoever could not sign in.
- **A sign-in test cannot tell anybody that the credential is the problem.** The refused sign-in stops at the identity provider's own error page, which is not axonia's to write, so what an administrator driving the test lands on is a generic message about the provider. What shipped is the console half: the connection itself names the lapse and its date on return.
- **A generic SAML provider's metadata address can only be set through the API.** The console's generic SAML path still takes a pasted document, so certificate rotation, and the watch that comes with it, are reachable from a console tile only for a Microsoft directory.
- **An expiry nobody states stays unstated.** The console form requires the choice, but a write made directly against the API can replace a secret and say nothing about its lifetime, which records that nothing is recorded - and there is nothing to warn against. So the population of connections with no recorded expiry shrinks through the console and can still grow through the API.
- **Correcting a recorded expiry costs the secret as well.** Every save of the credential panel replaces the stored secret, because what is written to the identity provider is a whole configuration rather than a merge, so an administrator who only wants to fix the date has to paste the secret again alongside it.
- **A proof that lapses stops routing, but never deletes anything.** A domain the customer
  still lists whose DNS record has gone stops sending anybody to the identity provider, and
  its registration stays exactly where it is. Only the customer removing the domain retires
  that registration, because the people who signed in through it are linked to it, and a
  registration deleted underneath them cannot be recovered.
- **A connection nobody edits again keeps the routing it was registered with.** Email-domain
  proof governs what is written from a connection's next save onwards; it cannot reach back
  into what the central identity provider already holds. Domains registered before the rule
  keep routing until their connection is written again, and resolving one by hand is an
  operator's job.
- **A SAML connection whose provider asserts an email address as the person's identity defeats
  recognition across routes.** The identity a customer's SAML provider states is that provider's own
  choice, and one configured to state an address rather than a stable key puts the rename back where
  it was: the value that identifies the person is the value the rename changed. That configuration
  already breaks recognition on a single route today, so it is a limit of a customer-owned setting
  rather than one this introduces, and axonia does not control it.
- **A member split in two before any of this existed stays split.** Recognition across a connection's
  routes, and a declared succession across two connections, both stop the split happening again;
  neither goes back and rejoins the two records a rename or a replaced provider already made. Nor is
  there a per-person mapping for whoever a declared rule misses: a miss is deliberately a new member,
  because guessing at who somebody is would move one person's data onto another's account, which is
  the incident this whole design refuses to risk. Rejoining two records that already exist is
  unbuilt.
- **Closing a succession is not absolute.** Closing reaches the registrations serving the domains the
  connection currently routes. A domain whose proof lapsed between the declaration and the close is
  not among them, so the registration serving it goes on matching by address until the window's
  *original* end date, and proving that domain again is the only thing that clears it sooner. What
  those registrations cannot do is reach anybody new: the requirement of an existing sign-in through
  the predecessor is enforced where the matching happens and is untouched by any of this, so the
  accounts in reach stay exactly the ones that connection already authenticated. The console says so
  where it offers to close, rather than letting the action read as absolute.
- **Nothing caps how long a window may run.** An end date has to be in the future and is otherwise
  entirely the administrator's; a customer may declare a succession closing years away, and nothing
  refuses it or warns about it. The window is the only bound on address matching, so its length is
  the size of the relaxation, and shortening one rests on the customer closing it.
- **What a directory may adopt is wider than what a sign-in may match.** Sign-in matching is scoped
  to the connection the person arrived on. Adoption is keyed on the address alone and assembled for
  the whole Organization, so while *any* succession in that Organization is open, a push at an
  unchanged address belonging to an entirely unrelated connection adopts the member already there
  rather than reporting a duplicate. It is a chosen breadth rather than an inherent one, narrowable
  without anything new being recorded, and left alone because narrowing it changes behaviour for the
  members whose address never moved, who are as much part of a migration as the renamed ones.
  Meanwhile the bound on it is the window: it stops the day the succession closes.
- **Undoing a match is bounded in three ways.** The identity link is reversible; the actions taken
  under it are not, so somebody who posted, joined a community or answered a question while wrongly
  linked left all of that on the other person's account. And while the window is open the same
  address meets the same rule at the next sign-in and is matched again, so closing the succession
  first is what makes an undo hold. Both of those are said where the undo is offered. The third ends
  the offer: ninety days after matching stops there are no matches left to take back.
- **The list of matches can name somebody the succession did not match.** What is recorded is the
  state a match leaves behind rather than proof of what decided it, and a member who linked the two
  connections themselves at the confirmation screen leaves the same state behind. It is the narrower
  of the two honest options - the other being to record everybody who merely arrived while a window
  was open - and it is part of why a single match can be taken back.
- **Consent is not re-read the moment a directory proof lands.** An Entra connection that has
  just earned its proof through a first sign-in still reads as an unestablished consent check
  until something asks the directory again, so an administrator may have to re-run the check
  rather than watching the page change on its own.
