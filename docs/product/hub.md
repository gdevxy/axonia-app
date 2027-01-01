# Product: Community Hubs

- **Status:** Live — self-serve creation, public discovery, anonymous preview, instant
  self-join, **invite links** (the share-driven door, now the way into a **private** hub too),
  **leaving** (the member's exit), **account erasure** (the member's other, final exit, driven
  from [[docs/product/privacy]] across every Organization they belong to), and **deletion** (the Owner's
  exit path) all work end-to-end, and the hub is **flat**: one hub is one community, so joining
  and leaving it move both membership planes as one. Renaming happens through editing the
  community — the hub's public card and display name follow atomically. Moderation and the
  remaining hub settings (visibility change, hand-over) are deliberately not built yet.
- **Context:** `dev.axonia.hub` (backend) · `src/cloud/features/hubs` (frontend)
- **Roadmap:** [[docs/roadmap/0021-self-serve-social-signup-and-community-hubs]] ·
  [[docs/roadmap/0022-hub-tenant-deletion]] ·
  [[docs/roadmap/0026-shareable-community-invites]]
- **Updated:** 2027-01-01

## Purpose

Hubs open axonia to **individual practitioners** — people with no enterprise behind them.
Anyone who signs in with Google or GitHub can create a community, or discover and join a
public one, and start practicing — no admin, no SSO, no engineer in the loop. To the person,
what they create and join **is a community**: the hub — a self-serve Organization wrapped
around it — is invisible infrastructure that buys tenant isolation between strangers. This
context is the product's growth surface (the Discord/Slack-shaped "most people join, a few
create" model) and the foundation the marketing landing page's call to action stands on.

## Ubiquitous language

- **Community Hub (Hub)** — a self-serve Organization holding **exactly one community**.
  The person sees the community; the hub is the invisible wrapper providing the isolation
  boundary, the roles, and the starter vocabulary. Enterprise Organizations and Hubs are two
  *kinds* of the same thing, never two systems — the word "hub" never appears in the product's
  own copy.
- **Strict 1:1** — the load-bearing shape: the community is born in the same act that creates
  the hub, and the pair can never diverge. Creating a second community inside a hub is
  refused, and so is archiving the only one — a hub cannot outlive its community, and wanting
  another community means creating another one (its own isolated tenant). Renaming flows the
  other way: editing the community's name or description carries the hub's card and display
  name along in the same act. The same invariant applied in reverse is **deletion**: the
  community's end *is* the hub's end — they go together or not at all.
- **Deletion** — the Owner's exit path: one deliberate, hard-confirmed, immediately
  irreversible act ends the whole hub — the organization, its only community, every
  membership, all contributed content, and the identity-provider record. There is no
  grace period and no recoverable in-between state; the confirmation ritual (typing the
  community's name) is the regret protection. The people remain: accounts are never deleted with a
  hub, and someone whose only membership it was simply becomes an organization-less
  identity again — the same state a fresh sign-in starts in.
- **Public address** — the shareable, human-readable handle a **public** hub is reached by
  (`rust-practitioners`, in `axonia.dev/c/rust-practitioners`), derived from the community's
  name. It is unique across public hubs — a taken address is refused with a suggestion of the
  next free one, never silently deduplicated — but it is deliberately **not** the tenant's
  identity. A **private** hub has no public address at all, so two private communities may
  share a name without colliding, and an enterprise tenant never occupies the public-address
  namespace: what a private or enterprise organization is called can never reserve a public
  handle someone else might want.
- **Tenant identity** — every hub, public or private, is its own isolated tenant with an
  opaque, system-minted id: the isolation key everything hangs off, never shown as the public
  handle and never derived from the name. Separating identity from the public address is what
  lets a private hub exist without a handle and lets the same name live in many private hubs.
- **Visibility** — whether a community can be found and joined freely: **public** (listed in
  Discover, instant self-join) or **private** (hidden from Discover; reachable only through an
  invite link). Enterprise organizations are always private. An invite link is what makes a
  private hub something other than a dead end: without it, a private community can never gain a
  second member.
- **Public means joinable, not readable.** Discovery exposes only a public community's
  **card** — name, tagline, member count, and its **mark** (the community's badge and accent
  colour, so the card wears the community's own look & feel rather than a generic emblem).
  All actual content still requires joining. A
  private community is entirely invisible to non-members — asking about it is
  indistinguishable from asking about one that doesn't exist.
- **Owner** — the creator, holding every capability in the hub (including designing roles),
  and the community's first Organizer. Every hub has one from the moment it exists.
- **Member** — the baseline standing a joiner receives: enter the community and participate.
  Explicitly *not* granted: administering the hub — that remains the Owner's to hold or
  delegate.
- **Discover**: the org-less lobby and the in-product gallery of public communities.
  It is one full-page surface, with no nav rail, that opens with a **spotlight** above the searchable gallery, each entry a one-click join.
  The spotlight is a billboard: one community per slide, rendered large in its own colour.
  It shows only what the public card carries: badge, name, tagline and member count.
  It features at most five communities: the five with the most members for a newcomer, or the person's first five for Jump back in, while the gallery below still lists every public community.
  It swipes, drags and steps by arrows, dots or the arrow keys, advances on its own every 7 seconds, waits 12 seconds after a manual move, holds still under the pointer or keyboard focus, has an explicit pause, and never moves on its own under reduced motion.
  Its dots and slides are named after their community.
  Discover is reached from the community switcher, and it is also where an org-less sign-in lands.
  Somebody who pressed "Start a guild" on the front door arrives with the creation dialog already open, whatever they already belong to: any account may start a guild, a company member's included.
  Giving it up lands a member where signing in would have.
  It is for the org-less and the hub-scoped; an enterprise-scoped session that reaches it is turned back to its communities list.
  Searching collapses the spotlight, since search means "I know what I want".
- **Preview** — a public community's outward face at its shareable address, visible to people
  who are not signed in at all: the card plus an invitation to sign in and join. The preview
  *is* the funnel.
- **Invite link** — a shareable link, surfaced by whoever holds the *invite people* capability,
  that opens the door to a community, public or private alike. Discord-shaped and deliberately
  frictionless: the community has **one standing link**, minted on demand and reused thereafter,
  that expires 7 days after it is created and has no use cap — there is nothing to configure and
  nothing to manage. The code in the link is a shareable **address**, not a secret credential, so
  it is shown back in full. A **valid** link is the sanctioned reveal of a private community:
  whoever holds it sees the community's card, and the inviter's name, even logged out. A link that
  has expired, whose hub is gone, or that never existed is a uniform dead end that discloses
  nothing, indistinguishable from a community that was never there.
- **Accepting** — following a valid invite to become a Member: the recipient lands on the invite
  page, signs in if needed, accepts, and enters the community through the very same join path
  Discover uses. Accepting an invite one already holds a membership for simply takes the person
  inside.
- **Company** - an enterprise Organization that a person opened, or that an operator provisioned. It holds as many communities as it likes and is always private.
- **Company link** - the one invite link of a company. It works like a community's, except that a reset replaces it at once and that it can name one of the company's communities.
- **Converting** - turning a community into a company, by its Owner.
  It stays the same Organization, and whoever is not marked comes along.
- **Conversion notice** - what everybody who came along is told once: the community belongs to this company now.
- **Space** - a community or a company. A person owns at most ten, provisioned companies included.
- **Joining** — becoming a member in one step: hub standing and community membership are
  granted together in the same act — there is no half-joined state — and the person is
  switched straight into the community. Joining twice is refused as already-a-member.
- **Leaving** — joining's mirror: because the community *is* the hub, leaving the community
  ends the whole hub membership — standing, the member count, and the identity-side record
  all fall together, and the person lands back where a fresh sign-in starts: the Discover
  lobby, free to create or join again. The last organizer cannot leave (the Owner's exit is
  deletion); in an enterprise organization leaving a community never touches the tenant.
- **Account erasure** - the member's other exit, one level beyond leaving: leaving departs one
  hub and keeps the person's identity; erasure departs every Organization the person belongs to and
  removes the person themselves, deleting or anonymising what they leave behind everywhere on
  the platform.
  Owned by [[docs/product/privacy]], not this context - a hub only ever executes its own
  membership departure as one step erasure drives across every Organization in one act.
- **The switcher** — the one cross-boundary control. Inside a self-serve community it lists
  all the person's communities and organizations uniformly — each wearing its community's
  mark where the person may see it — and carries the two standing gestures: *Discover
  communities* and *Create*. Inside a company, both show for whoever owns their account.
- **Starter vocabulary** — the default taxonomies every new hub is born with; the community
  itself is born from it, as a *Community of Practice*.

## Capabilities

- **Sign in with a social identity and exist without any organization.** A Google or GitHub
  sign-in yields a person, not a tenant. With no memberships they land on the Discover lobby,
  whose spotlight invites them to join a featured community — or create their own, one click
  away in the topbar; once they belong anywhere, signing in lands them
  **inside** — a self-serve member lands directly on their community's page, never on a list.
- **Start something in one dialog.** Say who it is for: *everyone* (listed in Discover, open
  to join), *a private group* (one community, by invitation) or *a company* (many
  communities, by invitation). A community takes a name and an optional tagline, and its
  creator lands inside it as its Owner and first Organizer. A company takes its name and
  that of its first community, and opens on its lobby. Either way the
  community arrives fully furnished and ready to use; there is no empty container to fill
  first, and no half-created state can exist.
- **Live entirely inside the community.** The community page is the whole product for a
  self-serve member: its sections, the personal pages (impact, expertise, saved), and the
  Owner's administration (people, roles, taxonomies) all hang off the community's own
  navigation. Enterprise-only concerns (company login, directory sync) simply don't
  exist here — hubs are social-login by definition.
- **Discover public communities.** Browse and search the gallery; each card wears the
  community's own mark — its badge image, or accent-tinted initials when none is set —
  with tagline and member count. Already-joined communities say so, and their name opens
  the community directly instead of its public preview.
- **Jump back in.** The lobby greets a signed-in person who already belongs somewhere
  with their own communities in the spotlight, each one click from re-entry with **Open**. This
  spotlight is personal: it is the one place a **private** community shows itself, and
  only to its own members — the public gallery below it remains membership-blind, and to
  everyone else a private community still doesn't exist.
- **Share a community as a link.** Every public community has a shareable address whose
  preview renders to anyone — including the logged-out. A visitor who signs in from a
  preview returns to that same community, not to a generic landing.
- **Join instantly.** One click grants Member standing *and* community membership in the same
  act, then switches the session straight into the community — no second join awaits inside.
  Private communities cannot be self-joined — to a non-member they don't exist.
- **Invite people with a link.** In a self-serve community, anyone who holds the *invite people*
  capability (an organizer always, a member where the community has opened that axis) shares the
  community straight from its page with one gesture. That yields the community's standing link,
  ready to copy or hand to the device's own share sheet (messaging, mail, and the rest). There is
  nothing to set — no expiry, no use cap — and nothing to manage: the link auto-renews once its 7
  days lapse. This is the private community's only growth path and a first-class share affordance
  for public ones.
- **Accept an invite and land inside.** Opening an invite link shows the community's card wearing
  its mark and "*Inviter* invited you to join *Name*". A logged-out visitor signs in and returns to
  the same link; a signed-in non-member accepts and enters as a Member through the ordinary join
  path; someone already a member is simply taken in. A dead link (expired, its hub gone, or
  unknown) shows a neutral "invalid or expired" message and nothing about any community.
- **Open a company.** Whoever is signed in names a company and its first community, and stands in it as its Owner a moment later.
  Everything a company needs is there from the start: its roles, its vocabularies and that one community.
- **Bring colleagues in with one link.** Whoever holds the *invite* permission of the company shares its link, and can reset it when it went too far.
  An Owner can switch links off altogether, which also stops the one in circulation. In a provisioned company they are off until its Owner switches them on.
- **Follow a company link.** The page names the company, whoever invited, and the community when the link names one.
  Accepting makes the person a Member of the company and of that community. Somebody already in the company joins the community alone.
- **Turn a community into a company.** The Owner sees everybody who would come along, newest first, names the company and marks whoever does not come along.
  The community keeps its name, its address inside the product, its sessions and its library.
  Its public card, its public address and every invite link are gone, and new links are on as in any company.
  The Owner holds every permission of a company from then on, and everybody else who stays is told once.
- **Rename a company.** An Owner changes its name on the organization page, in a provisioned company as well.
  Everything else stays, its invite link included, which shows the new name from then on.
- **Delete a company.** An Owner deletes the company they opened by typing its name, once its company login is removed.
  All it holds goes. Its members keep their accounts, their rings and everything elsewhere.
- **Leave, and be gone entirely.** A member leaves from the community page; that single act
  ends their membership on every plane — the community, the hub standing, the member count,
  and the identity provider's record — and returns them to the Discover lobby. No lingering
  half-membership can exist. Neither the last organizer nor the last Owner can leave; for the Owner the exit is
  deletion (or, one day, hand-over).
- **Remove a member.** The Owner removes somebody from the member list and, by default, resets the invite links with it.
  The removal, the refusal on every way back in and letting them back in are owned by [[docs/product/organizations]].
- **Delete the account entirely, everywhere.** Beyond leaving one hub, a member can end their
  whole standing on the platform: every Organization they belong to is departed in the same act, and the
  person themselves is erased rather than merely absent from one community.
  This is the member's final exit and it is owned by [[docs/product/privacy]]; a hub's part in
  it is only the same membership departure leaving already performs, run once per hub the
  person is in.
- **Switch, discover, and create from one control.** Inside a community, the switcher at the
  top of the page carries every cross-boundary gesture. Outside one — before belonging, or
  while exploring — the Discover lobby does the same job, opening with the person's own
  communities in its spotlight.
- **End the community entirely.** The Owner deletes the community from its manage menu —
  exactly where Archive sits in an enterprise community, since archiving is refused in a
  hub. The act is unconditional regardless of member count (the dialog states plainly how
  many members lose the community), demands typing the community's name to confirm, and cannot be
  undone. Afterwards a public hub's address is free for anyone to claim again, like an
  unregistered domain — nothing survives, no tombstone. The deleting Owner lands back where a fresh sign-in
  would: the Discover lobby, free to create or join again.
- **Keep enterprise tenants untouched.** Enterprise Organizations never appear in discovery,
  accept no self-join, keep their two-level navigation (organization → many communities), and
  their isolation guarantees are unchanged.

## Model & rules

- **A Hub is an Organization.** One entity, one isolation boundary, one switcher — kind and
  visibility are attributes, not a parallel system. Everything true of Organizations
  ([[docs/product/organizations]]) is true of hubs.
- **A hub holds exactly one community, born with it.** Provisioning is atomic: the hub, its
  roles, its starter vocabulary, and its community exist together or not at all. The domain
  refuses both a second community and archiving the only one — the invariant is a backend
  rule, not a hidden button.
- **Editing the community renames the hub.** A hub community's name and description are the
  hub's public identity.
  Editing them updates the Organization's own name and the hub's own card - its tagline, the
  description cut to the card's length - and the identity provider's display name, in the
  same transaction.
  The community edit fails entirely if any of the three can't follow.
  A name beyond the creation-time cap (80 chars) is refused (`HUB_NAME_TOO_LONG`); a
  public hub's address, set once from the name at creation, never changes with a later rename,
  and the tenant's opaque identity never changes at all.
  The community's **look & feel flows the same way**: changing its badge or accent colour
  carries the hub's own card along in the same act, so the card can never show a stale mark.
  The hero image stays inside the community - it is not a card fact.
  Enterprise organizations are untouched: a community rename or restyle there is just that.
- **Two sanctioned cross-tenant reads, no more.** The product deliberately reads across
  organizations in exactly two places, and both surface only a community's card-level facts —
  name, tagline, member count, mark (badge + accent). **Discovery** is the open one: it can only
  ever reach *public* communities, for anyone including the anonymous. An **invite link** is the
  narrow one: a *valid* code is the key that reveals one community's card — a private one
  included — plus the inviter's name, to whoever holds it, logged out or not. That is the whole
  of what a code buys; the community's inner structure is never a card fact, a private community
  is invisible to everyone without a live code, and the open discovery listing is never widened to
  include it. Anything short of a valid code reveals nothing at all.
- **A dead invite is indistinguishable from one that never existed.** Preview and accept apply the
  same validity test — a link is usable only while it is unexpired and its hub still exists — and
  every failure (an expired link, an unknown code, a vanished or reclaimed address) is the same
  blank refusal, with no detail that would confirm a community is there. Accepting one already held
  simply takes the person in and grants nothing twice. An invite minted before a hub is deleted can
  never open the address afterwards: deletion purges every link, so a reclaimed address starts with
  none.
- **A company has one live link, or none.** Making, resetting, switching and removing somebody wait for each other per company, so two people pressing at once end up with the same single link.
  A link into a company whose links are off, or that is suspended, is as dead as an expired one.
- **A link that names a community not open there still opens the company.** An unknown and an archived community are left out alike, so the link does not tell which it was.
- **A removed person stays out.** A company link refuses them as every other way in does.
- **The limit on owned spaces is exact.** Opening two at the same moment never ends in eleven. Communities and companies count, provisioned ones too, wherever the person holds the Owner role directly.
- **Names may repeat.** Two companies, or two private communities, can carry the same name, and neither opening nor renaming one tells that another has it.
- **A failed opening leaves nothing.** The identity provider is told first, and what it already made is removed again when the rest fails, at once or within minutes.
- **A conversion happens as a whole or not at all.** When the identity provider cannot say who belongs, or anything fails on the way, the community is as it was.
- **Nobody comes along unseen.** When somebody belongs to the community whom the Owner had not been shown, nothing changes and the Owner gets the new list.
  Somebody who left in the meantime is no reason to stop.
- **Nobody gets in by a trace.** Whoever only the identity provider still lists has left, and becomes no member of the company.
- **A conversion and everything else that changes the community wait for each other.** A join, an invite, a new link or a deletion that comes second finds a company, and is answered as if the community had never been there.
  A removal that comes second removes from the company.
  Leaving the community that comes second leaves the community alone, as in any company.
- **The company's name is its own.** Renaming the community changes the community, also when both happen at once.
  Renaming the company leaves its communities and its company login as they are.
  The identity provider is told afterwards, and a failure there undoes nothing.
- **A converted community counts as opened by a person.** Its Owner can delete the company, and owns as many spaces as before.
- **An old link and an old public address answer like ones that never existed.**
- **The identity provider follows a conversion.** It is told the name and who is out once everything is saved.
  What it misses undoes nothing, and whoever is out is taken off there by the sweep that runs every 15 minutes.
- **A conversion notice is there until it is seen.** Leaving, being removed, being switched off by the directory and being erased take it away, and somebody who joins later has none.
- **A company is deleted here first.** It is gone for everybody when the deletion is committed, and from the list of whoever belonged to it. The identity provider follows, and is asked again until it has.
  Only the current company, only by an Owner, only one that somebody opened, and only without a connection of any status. What a directory pushed goes with the company.
- **An account goes along only when nothing else is left of it.** Somebody who exists only through the login of that company loses their account and ring with it. A login of their own, a password or another membership keeps it, and when that cannot be read nothing is deleted.
- **Identity confirms before the hub exists.** Creation is recorded with the identity provider first, and local state exists only once the identity side has confirmed.
  Joining is the other way round: the hub decides first, so that a refused joiner is never enrolled at the identity provider, and a second step that failed is repeated when the person joins again, or by the sweep that runs every 15 minutes.
  When many people follow one link at once, a few are added there at a time and the rest wait for up to ten seconds.
  Whoever is still waiting then reads that the membership is saved and that signing in is not ready yet; trying again a moment later on that same page lets them in.
  That also holds when their own accept took the last use of a community's link, and no further use is counted.
  Opened anew, a link whose uses are all taken answers everybody like an unknown one.
  A hub or company deleted in between is not created there again, and its link answers like any dead one.
- **The creator is Owner and Organizer; a joiner is Member — on both planes, in one act.**
  Standings are seeded by the system at create/join time — consistent with the rule that
  access derives solely from role bindings ([[docs/product/access]]) — and joining a hub
  enrolls the person in its single community in the same transaction: the two membership
  planes (organization standing, community membership) can never diverge on the way in.
- **Leaving mirrors joining, and can only fail safe.** A hub-kind departure cascades: the
  community membership, the organization standing, and the member count fall together in one
  act, and the identity provider is told only after the local departure is committed —
  best-effort, so a failure can only leave the harmless shape joining already tolerates (an
  identity-side membership with nothing behind it, healed by rejoining or deletion). In an
  enterprise organization the same gesture removes exactly one community membership and
  nothing else.
- **Landing is decided by kind, and the lobby is org-less only.** A session scoped to a hub-kind
  organization always lands on the community page; an enterprise session lands on its communities
  list. Switching between them is one uniform gesture — the destination sorts itself out. Discover
  is not merely that default landing but a standing boundary: an enterprise-scoped session has no
  place in the org-less lobby, so it is returned to its communities list whenever it reaches for
  Discover, by whatever route it arrived. The boundary keys on the active session, not the person:
  the same human, acting org-less or switched into a hub, still reaches the lobby freely.
- **A member who belongs somewhere is landed there, and not in the lobby.**
  Sign-in never names an organization, so every session arrives org-less and reaches the lobby first; membership is what decides where it goes from there.
  Whoever signed in to start a guild is asked that first, and what follows applies once they give it up.
  One membership is entered outright, since there is no choice to present.
  So are several whenever one of them is an enterprise organization, the first of those by name: the lobby is a place to discover and create communities, which is not what an employee signs in to do, and it is the very screen that same session is turned back from a moment later, once its token names an organization.
  A person whose memberships are all hubs is the one who is genuinely being asked to choose, and a person who belongs nowhere is the newcomer the lobby was written for; both stay.
- **Entering an organization ends inside it, never back where the gesture was made.**
  Entering is a re-authorization round trip, because the scope that names an organization can only be asked for at sign-in, and the page it returns to is the destination rather than the page it left.
  Opening a community from the lobby therefore takes one press: returning to the lobby would put the member back in front of the button they just pressed.
- **Member count is a card fact.** It counts people who joined through this context, rises on
  join and falls on leave (never below zero); display metadata, not an access decision.
- **Enterprise's answer is the default everywhere; a hub answers several questions about
  itself differently.** A hub's permission catalogue excludes what only makes sense for an
  enterprise tenant - the SSO/SCIM identity wiring, the community-kind catalogue, starting a
  community, and the whole-Organization data export.
  A hub's community count is fixed at founding, the same strict 1:1 shape that refuses a
  second community and refuses archiving the only one.
  A hub produces no roundup: it has no provisioned directory to address one to, so the setting
  is never offered to its administrators.
  A hub's members exercise their own data rights individually - each can export what the hub
  holds about them and erase their own account - rather than through a whole-Organization
  export, because an Owner already gets everything the hub holds simply by leaving it.
  A hub's own data-export package is labelled with its public address wherever it has one, so
  two archives from two hubs are told apart at a glance.
- **Deletion is the Owner's organization-level act.** It is held by the hub Owner (the
  *delete the organization* capability), never opened through the community's management
  policy — though an Owner may delegate it deliberately through role design. Enterprise
  organizations cannot be deleted at all; their lifecycle remains archive-per-community.
- **Deletion purges first, then tells identity — and can only fail safe.** Everything local
  goes in one act (every context erases its own rows; the public card last), then the
  identity-provider record. A failure can only ever leave the harmless shape creation
  already tolerates — an identity-side record with nothing behind it — never a half-dead
  hub; reclaiming the address heals any such leftover, replacing the stale record so old
  members can never ride into the new community. A person still holding a session scoped
  to a deleted hub sees nothing and provisions nothing: the tenant cannot be resurrected
  by stale credentials.

## Boundaries

This context owns **hub lifecycle (create, join, accept-an-invite), discovery, the public
preview, the hub's own public card, and the invite links themselves** - the self-serve doors
into the product, including its first own aggregate, the invite link.
It also owns **opening and deleting a company, turning a community into one, and the company's link**, which share those doors.
It deliberately does **not** own:

- **What an Organization *is*** - the registry, the isolation boundary, and kind as facts:
  [[docs/product/organizations]].
  Visibility itself is this context's own card fact, held for hubs alone; an enterprise
  Organization is simply always private by virtue of not being one, never by carrying a
  private-shaped value of its own.
- **What a community *is*** — the community aggregate, membership, and the rules that close
  creation and archiving inside hubs are owned and enforced by
  [[docs/product/communities-and-membership]]; this context only asks it to provision the
  hub's single community at birth. **Who may invite** is likewise not this context's to decide:
  the *invite people* capability is an axis of that context's management policy, which this
  context reads through a port before minting a link. This context owns the link and
  the door; the community owns the delegation switch that says who may open it.
- **Who a person is, and social sign-in itself** — [[docs/product/identity]].
- **What Owner and Member may do** — roles, permissions, and the authorization gate:
  [[docs/product/access]]. This context only asks access to seed the standings.
- **Everything inside the community** — sessions, knowledge, recognition, health are the same
  contexts they are in an enterprise Organization; a hub changes who may show up, not what
  the product is.
- **A member erasing their whole account** - deleting one hub ends that hub; erasing an account
  ends the person's standing in every Organization they belong to and removes the person themselves.
  That orchestration, the guards around it, and what survives anonymised live in
  [[docs/product/privacy]], which drives this context's own membership-departure step once per
  hub rather than duplicating it.

Deliberately not built (flagged, awaiting need): **moderation** of creation (rate-limits,
review) — including **invite abuse controls** (there is no rate limit on minting or accepting
links, and no manual revoke; the 7-day expiry is the passive safety). The product does not
*send* invites itself — it surfaces one link to copy or hand to the device's own share sheet,
and the sharer carries it from there. Also not built: **personal→enterprise
graduation** (today a person simply belongs to both and switches), the remaining **hub settings**
(visibility change, ownership transfer — rename and tenant deletion have shipped: rename rides the
community edit, deletion is the Owner's hard-confirmed exit), and **owner-leave** (deletion
answers "I'm done with this experiment"; "I'm done but the community should live on" still needs
ownership transfer — leaving itself has shipped for everyone but a hub's last organizer).
