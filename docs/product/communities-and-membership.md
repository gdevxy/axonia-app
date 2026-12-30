# Product: Communities & membership

- **Status:** Live
- **Context:** `dev.axonia.community` (backend) · `src/features/community` (frontend)
- **Roadmap:** [[docs/roadmap/0001-communities-and-membership]] · [[docs/roadmap/0030-attribution-and-subject]] · [[docs/roadmap/0082-skill-and-expertise-inventory]]
- **Updated:** 2026-12-30

## Purpose

Communities & membership is the foundational context of the product: it gives a Community of Practice a home.
A Leader can stand up a community with its own identity: a name, a description, and a **kind** chosen from the organisation's own vocabulary (Guild, Chapter, Community of Practice).
Engineers can discover it through a directory and self-join.
It is the source of truth for **what a community is**, **who belongs to it and in what role**, and **what its members are trusted to do**.
Every other context in the product attaches to something defined here.

Because it owns membership and can see what the people in it are called, it is also the context that answers **"which person is called Gabriel Dinant"** when a community credits somebody.
Any context that needs to name a person, to credit a talk to its speaker, a library item to its contributor, a topic to its proposer, asks that question here rather than guessing at the answer on its own.

## Ubiquitous language

- **Community** - a Community of Practice with an identity and a lifecycle.
  It is *active* while it operates and *archived* once retired.
  It is addressed by a human-readable **slug** derived from its name.
  Every community belongs to exactly one **organization**, and everything hanging off it belongs to that organization through it.
- **Kind** - what an organisation calls a given community (Guild, Chapter, …).
  Every community has exactly one, chosen from its organisation's **kind vocabulary**, a controlled set, not free text.
- **Kind vocabulary** - the organisation's curated set of kinds.
  Every new organisation starts with a single seeded kind, Community of Practice, as a starting point rather than a fixed set, and an enterprise organisation tailors it from there.
- **Membership** - the link between a person and a community, carrying a **role**.
- **Role** - *Organizer* (runs the community) or *Member* (belongs and participates).
  Joining is follow-style and self-serve; there is no approval gate.
- **My membership** - the standing a person holds in a community: none, Member, or Organizer.
  The community answers this directly for whoever is asking, so no surface has to infer someone's standing by hunting for them in the member list.
  It is the question every affordance on the community's front door turns on.
- **Community actions** - the community's single control surface: one quiet menu holding everything a member may do *to* this community (whatever the management policy opens for them, plus its retirement) and, set apart at the bottom, the one act that concerns only themselves, leaving.
  Belonging is never framed as an invitation to leave.
- **Organizer** - a member with the Organizer role.
  An organizer holds every management capability, and only an organizer changes the management policy or grants and removes the organizer role, apart from an Owner, directly or through a directory group, appointing one where none is left.
- **Member reference** - how another context names a person it wants to credit, in whatever form it has them: a display name, an email, or a user id.
  It is a *question*, not an answer, and the community is what turns it into one.
- **Resolution** - answering a member reference.
  It has exactly three outcomes: **matched** (one person in the organization, named beyond doubt), **nobody** (nobody fits), or **ambiguous** (several fit, so none is chosen, and the caller is told how many).
  Members of the community come first: of several people with exactly the name typed, a single member is the one meant, and a member who alone partly matches keeps the match over namesakes elsewhere in the organization.
  Crediting somebody who is not a member makes them no member: joining stays a choice the person makes.
  A reference is never *guessed*: a person is either identified or they are not.
- **Roster** - the community's members, listed a page at a time, each shown by the name people know them by.
  It carries display names and never emails.
- **Member search** - finding members of one community by name, for a picker.
  It matches display names only, never emails, and returns at most 25 members.
- **Directory** - the paged listing of active communities in the current organization, filterable by name.
  Each community is listed with the caller's role in it, and the listing can be narrowed to the communities the caller has joined or has not joined.
- **Lobby**: the communities page of an organization.
  It opens on the **strands**, then a search field (beside the title, or under the strands on a phone), then **shelves** of communities.
- **Strands**: the organization's history as one nerve, a strand per community that has held a session, over what they add up to (`52 sessions, 4 communities, one memory`).
  Each strand's name stands at its end with its number of sessions and opens the community.
  Past sixteen communities (eleven or six in a lower window, four on a phone, where every name is a full touch target), the ones that met least run together in one last strand, `7 more`, which leads to the shelves.
- **Rhythm**: how many sessions a community held in each month, counted in UTC, which is what its strand is drawn from.
  Every active community of the organization has one, joined or not, and a community that never met has an empty one.
- **Shelf**: a labelled row of community cards, in a fixed order: **Joined**, **Sessions this week**, **Growing fast**, **Every other community**.
  A community the person has not joined sits on at most one of the last three, in that order of precedence, and an empty shelf is not shown.
  An organization with six active communities or fewer has only two shelves, **Joined** and one **Explore** grid, so a small organization never shows near-empty rows.
- **Showcase item**: what the lobby knows about one community: its identity, look, kind, member count and the person's role, plus its next session, latest held session, joins in the last 30 days, up to twelve newest faces, sessions held, things shared, and the latest artifact and proposed topic.
  Faces travel as member ids only; names and avatars are resolved on the person's side.
- **Threshold**: the overlay the card of a community not joined opens over the lobby.
  It shows the community's hero, description, three stats (members, sessions held, things shared), what happened lately inside, who is here, and the next session, with Join as its one strong action.
- **Visiting**: the standing of a person inside a community they do not belong to.
  It is shown as a slim bar above every page of the community, naming the community and carrying the one Join.
- **Contribution policy** - a community-level governance setting that controls which contribution actions are open to all members rather than organizers only.
  It has four independent axes: who may **start a series**, who may **edit a series**, who may **queue a backlog topic as an open slot**, and who may **manage the schedule** (edit or delete any slot and remove any presenter).
  Every new community defaults to *curated* (organizers only); the community opens each axis as it matures.
- **Management policy** - the contribution policy's twin for *running* the community rather than contributing to it: a community-level governance setting, **organizer-only to change**, that decides which **management capabilities** are open to all members rather than organizers only.
  It has eleven independent axes: who may **edit the community** (name, kind, description), **manage look & feel**, **manage members & roles**, **manage the contribution policy**, **archive the community**, **curate the expertise taxonomy**, **view community health**, **invite people**, **manage communication**, **credit contributions**, and **see who attended**.
  *Manage communication* covers this context's own communication settings and chat destinations and, on the same axis, a session's own reminder and wrap-up, which the events context gates.
  *Credit contributions* covers naming somebody else as an artifact's contributor, at capture and afterwards, which the knowledge context gates.
  Every new community defaults to *curated* (all eleven organizers-only); organizers open capabilities as trust grows.
- **Chat destination** - one place a community's session reminders and wrap-ups are posted, alongside the mail that goes to members individually.
  A community holds a list of them rather than a single slot, so a guild working across two Slack channels, or across Slack and Teams at once, is served.
  Each destination carries a leader-typed **name**, the webhook the chat product issued, and what became of the last attempt to post, so an address that stops working is discovered rather than failing quietly.
  The name is the leader's own label and cannot be verified: neither platform reveals the room a webhook points at, so `#platform-guild` naming a webhook for `#random` is a mistake only a test post can catch.
  Two destinations in one community cannot share a name, and a community holds at most ten.
  A destination is an address, not an audience: everyone who can see that room sees what is posted there, member or not.
  Managing them rides on the *manage communication* axis, with no separate permission.
  A webhook is a credential for a room, so it is never shown back once saved, only masked well enough for a leader to recognise which one they pasted.
- **Destination health** - what became of the last attempt to post to one destination, kept per destination rather than per community, so one revoked webhook never costs the destination beside it its posts and never masks its own failure behind another's.
  A revoked webhook is unambiguous and breaks that destination on the first refusal; ordinary weather (a rate limit, an outage, a timeout) has to happen three times in a row.
  Any success clears it, and so does a leader pasting a new address, because the failures recorded were about a webhook the community no longer uses.
- **Repairing a destination** - replacing a rotated webhook in place rather than removing the destination and adding it back, so the destination keeps its name and its posting history.
  A leader fixing a broken room is fixing a thing that exists, not replacing it.
- **Community policy (control room)** - the single surface that presents both policies together, grouped by the part of the community each switch governs rather than by which policy owns it: *Cadence & events* (the contribution axes), *Identity & looks*, *People & knowledge*, *Communication* and *Danger zone* (the management axes).
  Under the view-community-health switch the page notes that organization roles with health access also see the dashboard.
  *People & knowledge* gathers the community's human dimension (managing members & roles, inviting people, curating the expertise taxonomy, crediting contributions, viewing community health, and seeing who attended), since all concern the people, who joins them, what they collectively know, and how they are doing.
  *See who attended* decides whether members read the named audience of a held session (see [[docs/product/events]]) or only its count; organizers always see it, each person always sees their own presence, and it is closed by default because a named attendance list can read as monitoring.
  The **invite-people** switch renders there only in a self-serve (hub-kind) community, where invite links exist; an enterprise community, governed by its directory, never shows it.
  *Communication* holds the single **manage-communication** switch, named to match the group of the same name on the organization roles page.
  It is deliberately **not** in the Danger zone, which holds only what escalates or destroys: the self-referential "manage the contribution policy" and "archive" switches.
  Handing communication to a member does neither: the worst outcome is that session mail stops, which is one switch back.
  A delegated member sees only the groups they may edit.
  It is a composed view over the two policies, not a third policy.
- **Focal point** - which part of an uploaded image survives the frame it is shown in, chosen by whoever manages look & feel and kept for that image alone.
  An image with no chosen point is centred, not because centring is the right answer but because nobody has said otherwise yet; the two are recorded differently so a real choice is never mistaken for a default nobody made.
- **Community home** - the front door of a community: the page every member lands on.
  It does four jobs, in order: present the guild (identity), catch a reader up on the community's rhythm (session catch-up), show what it has made (the Library feed), and quantify its signs of life (community pulse).
  It is a *composed* view, not a new aggregate; the context owns the framing, not the underlying data.
- **Session catch-up** - the home's answer to "what did I miss": the last session the community actually *held*, stated full width above everything else.
  It carries what the session was about, who presented, the organizer's own note, the talks it ran, what it left behind (a recording, library resources, open action points), and closes by stating the next session and the spots still open on it.
  A session further back than six weeks drops the surface's gradient: the page's loudest object announcing a session from months ago tells a visitor the opposite of the truth.
  *Held* is asked for rather than inferred from the clock, so an occurrence the community skipped or never answered is never presented as one that happened.
- **From the Library** - the home's feed of the most recently captured library artifacts, each credited to its contributor by name.
  Recognition here is by **attribution only**: there is no ranking.
- **Community pulse** - a handful of warm signs-of-life **vitals** about the community *as a whole* (backlog depth, library size, membership growth, last session's presenters, recent cadence), never individuals ranked against each other, and deliberately lighter than health analytics.
- **Vital** - one pulse measure: a large number, a label, and a one-line sub-detail (e.g. "+3 joined this month").
  Each vital is read independently, so a slow or failing neighbour degrades to a dash rather than blanking the page.
- **Birth** - the short full-screen ceremony the creator of a community or hub sees right after creating it.
  Sparks in the community's colour condense into its name, a glint crosses it, then the card settles onto the community home's hero.
- **Welcome** - the short ceremony a newcomer sees right after joining.
  Doors of light open onto the community, the newcomer's avatar takes its place at the front of the members facepile while the count rises by one, then it settles onto the hero.

## Capabilities

- **Create a community.** A person holding the *start communities* capability (held by every enterprise Owner, and grantable to any role from the roles matrix; see [[docs/product/access]]) creates a community within the **active organization**, choosing its **kind** from the organisation's vocabulary.
  It is born active, and the creator joins as its first organizer.
  The slug is generated from the name and made unique within the organization.
  This capability is **enterprise-only**: a self-serve (hub-kind) organization holds exactly one community, born with the organization itself, and creating another there is refused.
  The hub context provisions that single community through this context at hub birth (same name, the hub's address as its slug, the seeded *Community of Practice* kind, the creator as first organizer).
- **Browse the lobby.** Anyone can open the communities page of the current organization.
  Above the shelves, the page names the community that meets next with its day and title.
  Pointing at or focusing a strand's name lifts that strand out of the others; without a picture to draw, the names are a plain row of links.
  The shelves show what is alive in each community: a live mark for a session this week, and the person's role on the Joined shelf.
  Every card shows its kind, next session or "Nothing scheduled yet", faces, member count and, for a community not joined, Join; a pointer over it only lifts it a little.
  A joined community's card opens the community in one click, through the shared-element morph, and its threshold is never shown.
  Opening any other card shows the threshold, which closes on Escape, its close button or the backdrop and returns focus to what opened it.
  Peek inside on the threshold carries the community into its home through the shared-element morph.
  Nothing loads every community at once: a shelf brings its first eight with the lobby and its next page on reaching its end, and the last shelf or the Explore grid loads twenty at a time as the person scrolls.
  Ranking and shelf membership are decided over every active community of the organization, so a later page follows the earlier one; the signals are read for the shown page only.
  Searching hides the strands and the shelves and shows one paged grid of matching communities, joined and not, made of the same cards; clearing it restores the lobby.
  An organization with no community shows an invitation to start one in place of the strands and the shelves.
  The first screen ends short of the window, so the first shelf and the top of its cards show at its foot, and the same round button as on the community home, "All communities", leads down to them; a search takes it away, because its matches already show.
  The shelves stand in line with the strands and the bar, with one card beside the other for as many as fit, up to eight.
  A community without a picture shows its own bundle of still threads in its accent, shaped by its slug, so it looks the same on every visit and unlike the others; its threshold shows the same one.
  Switching organization changes which communities appear.
- **See the people of a community.** Anyone who can open a community reads its people page: every member by name, with the subjects they gave talks on, what they take questions on, and whether they joined in the last 30 days.
  Each subject that was spoken on stands beside the members with how many spoke on it, joined to them by threads; choosing one keeps only its speakers.
  Past forty members the list is grouped under letters.
  A search matches names, teams, subjects and open areas, and the list narrows to the people who take questions or the newest ones.
  Whoever manages members reaches roles from here, and whoever may invite opens the invitation.
- **View one community.** Anyone can open a community by its slug, with its member count.
- **Land on the community home.** Every visitor arrives at a composed front door.
  The session on show tells its programme in short: its sections on one thread, each a node with its type's icon and colour and the hour it starts at, holding its talks and the places still free.
  The last session names its talks the same way.
  First comes the community's time, its sessions as one line standing at what comes next, then the community's own card, then what the last session left behind, the Library feeds, the tags and the newest members, and last the community pulse.
  The first screen ends short of the window, so the top of the card always shows at its foot, and a small round button on that edge, "More about {name}", leads down to it until the page has moved.
  Where a full next session pushes the card below the window, the button waits at the window's lower edge, above the bar of a phone, and settles on the card's edge as soon as that is in view.
  On a wide page the card is a low band, with the words on one side and the community's image thinning out towards them on the other; on a phone the image is a short strip above the words.
  Without an image the band warms into the community's own colour instead.
  Its name is set smaller than the session above it, and a long description is cut to three lines until its reader asks for the rest.
  A leader whose chat posting has stopped reads the warning right below the card.
  The card reads as one object rather than a photograph stapled to a panel: the image is positioned at its focal point, the kind, description and member count sit beside it, and a capped, overlapping glimpse of the community's newest people stands in for a bare number.
  Behind the name, an ambient field of light draws on health's activity trace, and an archived community shows none.
  When the next session is, and what is open on it, belongs to the line of sessions above rather than to the card: it is stated once, where a reader can act on it.
  A visitor's card carries no call to action: the one **Join** lives in the Visiting bar above every page.
  A member is instead *told what they are*: their standing, shown in the community's own colours, because membership is a state to be reflected, not an action to be urged.
  That colour follows a member through the whole community, marking the active section, a section heading, the badge's ring and the focus ring, and washing the top of the page, without ever becoming the ground the rest of the page is drawn on.
  Everything a member may do sits behind the single quiet **community actions** menu.
  New communities with no sessions or artifacts get warm, specific empty states rather than a collapsed page.
- **Visit before joining.** A person who does not belong can still read a community's pages, as every community read is visible across the organization (ADR-0009).
  Every page then sits under the Visiting bar, so the person always knows they are visiting and has Join at hand.
  The bar shows as soon as the person is known not to belong, also when that lookup fails, and stays out of the way while it is still being answered.
  After a Join it stays in place until the Welcome ends, then folds away, so the page never jumps under the ceremony.
  It keys on membership alone, so it never shows in a hub, where being inside already means belonging.
- **Reach the member's own pages from every community.** Every organization's community rail leads to the member's own impact, expertise and saved pages, narrowed to that community.
- **Edit a community.** Whoever may edit the community (an organizer, or a member where the management policy opens it) updates the name, description, and kind.
  Editing an archived community is refused.
- **Manage look & feel.** Whoever may manage look & feel gives the community a hero image, a badge, and an accent colour, each set and removed independently.
  A photograph rarely matches the frame it lands in, so for the hero and the badge alike, positioning it is a deliberate act: dragging the image inside its own frame, or nudging it with a keyboard-operable equivalent, decides which part of it is kept.
  That choice belongs to the image, not to the community: replacing or removing an image resets it, since a stale choice would be worse than none.
  An accent left unset is not corrected with a guess; the community instead takes its kind's own hue, drawn from the same palette the accent picker offers, so an uncustomised community still reads as deliberately coloured rather than blank.
  A "Preview welcome" button in the editor plays the Welcome with the viewer as newcomer and the member count unchanged.
- **Archive a community.** Whoever may archive the community retires it; archiving an already archived community is refused.
  In a self-serve (hub-kind) organization archiving is refused outright: the community *is* the tenant, and retiring it would strand the people inside it.
  The sanctioned end of a self-serve community is **deleting the whole hub**, the Owner's hard-confirmed exit owned by [[docs/product/hub]].
- **Curate the kind vocabulary.** In an enterprise organisation, whoever holds the community-kind permission lists, adds, renames and removes kinds.
  Removing a kind that communities still use is not destructive: those communities are reassigned to another kind in the same action, so none is ever left without a kind.
- **Join a community.** A person joins as a Member.
  Joining is refused if the community is archived or the person is already a member.
- **Be greeted by a ceremony.** Creating a community or a hub plays the Birth for its creator.
  Joining plays the Welcome, whether through the Visiting bar, a card or the threshold of the lobby, a hub join, or an invite acceptance that lands on the community.
  There are two ways in.
  Joining from the lobby plays the full-screen Welcome and lands on the community home.
  Joining from the Visiting bar on the community home brings the card into sight and plays the Welcome inside it; from any other page of the community it plays the full-screen Welcome and lands on the home.
  A ceremony plays once, in the tab that performed the act: a short-lived per-tab handoff of 60 seconds survives the sign-in redirect, while reloads, other tabs and other devices never replay it.
  A ceremony that arrives across the sign-in redirect opens on its dark stage from the first frame, so the page never shows before it.
  Leaving and rejoining plays the Welcome again.
  Nothing is stored server-side, and a join performed by the MCP agent plays nothing.
  Any click or key skips it, and under reduced motion no stage plays.
  A polite live region announces "Joined {name}" or "{name} created".
- **Leave a community.** A member removes their own membership, always from the quiet end of the community-actions menu, never from a call to action.
  What leaving *costs* decides how much ceremony it carries.
  In an enterprise organization it costs little: the departure removes that one membership, and with it the areas the member declared themselves open to questions on in that community, and since joining is self-serve the door is not locked behind the person who walked through it, so leaving is immediate and unconfirmed.
  In a self-serve (hub-kind) organization the community *is* the tenant, so leaving it ends the person's whole hub membership in the same act and signs them out; that is spelled out and confirmed before it happens.
  The context announces every departure either way, and the contexts that hold something per community member act on it.
- **List members.** Anyone can page through a community's members.
  The **roster** presents them by display name rather than by opaque id, so a caller that has to *show* the community's people, or place a name against them, sees what a member sees on the members page.
  A member the product has no name for yet, invited but never signed in, is still on the roster under their id rather than quietly missing from it.
- **Find a member by name.** A member of a community can search its members by name and get back at most 25, each by display name and never with an email.
  It is what a picker opens on before anything is typed, and it never names anybody outside the community.
- **People search** - what a picker asks once a name is typed: anybody in the organization who can be credited, members first, each marked as a member or not.
  It matches display names only, never emails, so it cannot be used to probe an address, and only a member of the community may ask it.
  Somebody who holds no subject yet, a directory row nobody has signed in as and no directory has named the subject of, is never offered: there is nothing to credit such a row under.
- **Resolve a person reference.** Given a name, an email or a user id, the community says which person in the organization that is, members first, or that it is nobody, or that it is ambiguous and how many people it fits.
  This is the single answer every "who did this" question in the product resolves against: who presented a talk, whose library contribution a recording is, whose proposal a topic is.
  A whole display name or a whole email matches outright; otherwise matching looks at the tokens of the person's name, never at pieces of an email, and tolerates the ways a name is really written (reordered, with a middle initial).
  A user id is honoured directly only while that person is still here: somebody who has left keeps their history, never new credit.
  It reaches everybody present in the organization who holds a subject, so a person the directory provisioned can be credited before they ever sign in, and a namesake elsewhere in the organization never takes a match a member would have had.
  It also answers, reading only the caller's own record, whether a reference names the caller exactly.
- **Manage members & roles.** Whoever may manage members works on a **people-first directory**: every member shown by name, avatar and team, filterable by role (everyone, organizers, members) and searchable by name or team.
  From it an organizer promotes a member to organizer or steps an organizer back to member; the last organizer cannot be demoted.
  A member granted member management cannot grant or remove the organizer role.
  An Owner, directly or through a directory group, may appoint an organizer in a community that has none left, and in no other case.
- **Manage the contribution policy.** Whoever may manage the contribution policy reads and updates it, toggling each of the four axes independently.
  The change takes effect immediately: every authorization check in the events surface reads the live policy at the moment of the action.
- **Manage the management policy.** An organizer reads and updates the community's management policy, toggling each of the eleven axes independently.
  Reading the policy is open to any member, so the product can show only the affordances each person holds; only an organizer may update it.
  The change takes effect immediately.
- **Reach a delegated Manage capability.** The community's *Manage* area lists only the capabilities the current person may exercise: an organizer sees them all, and a member sees an entry (e.g. expertise-tag curation, or the health dashboard) only where the management policy has opened its axis.
  A member granted just one such capability reaches that one and no other.
- **Point the community at every chat room its people already read.** Whoever may manage communication names a destination and pastes the webhook Slack or Teams issued, as many times as the community needs, and its session reminders and wrap-ups start arriving in all of them too.
  Reading a destination back shows its name, which platform it belongs to and enough of the address to recognise which one was pasted, never the address itself.
- **Confirm a destination works, repair it when it stops, and learn without looking.** A test post proves one destination immediately and says so on that destination's own row rather than in a notice that could belong to any of them.
  A destination that has stopped working states when it stopped and why, offers the same test as a visible action rather than a differently-named second one, and takes a replacement webhook in place while keeping its name and history.
  A community whose posting has stopped anywhere says so on its own overview, naming which destinations broke, rather than waiting to be found.

## Model & rules

The context holds two aggregates, **Community** and **Membership**, with the two policies attached to the community and the kind vocabulary as a reference set.

- **A community always keeps at least one organizer.**
  Its creator joins as organizer, so it is never born without one; the last organizer can neither leave nor be demoted.
  Opening member management to members does not weaken this.
- **Leaving forfeits the role; rejoining does not restore it.**
  Every join grants Member, so an organizer who walks out and comes back returns a plain member.
  The role is a standing the community confers, not a possession the person carries; it is recovered only the way it was granted, from another organizer.
- **Leaving ends what the member held in that community.**
  A member's declared areas there go with the membership, so nobody is found open to questions in a community they no longer belong to.
  Rejoining restores none of it.
- **A person's standing is a question the community answers, never one a surface guesses.**
  Whatever a member may see or do follows from the standing they actually hold, asked and answered directly.
  No affordance is decided by searching for someone among the members, so a community's size can never change who its organizers appear to be.
- **Every management capability passes for an organizer, or for a member where its axis is open.**
  That holds for the capabilities this context enforces itself and for the ones its neighbours enforce: curating tags, viewing health, inviting people, governing a session's reminder and wrap-up, and crediting contributions.
  The one exception to the policy being the whole story is the Organization permission `health:read` ([[docs/product/access]]), which lets its holder open any community's health dashboard without membership.
  It sits outside the management policy, no switch withdraws it, it grants no membership and no other management power, and it never widens the community's own view-health capability that other contexts reuse.
  Changing the management policy is never delegable, so members cannot grant themselves management access, and crossing the organizer boundary stays with organizers.
- **Policies are per community and take effect immediately.**
  There is no per-session snapshot; every check reads the live policy at the moment of the action.
  A new community starts *curated*: every axis of both policies closed.
- **A member reference resolves to exactly one member, or to nobody.**
  There is no third option and no benefit of the doubt.
  A reference that fits several people resolves to *nobody*, and reports how many it fit, so the caller can ask a better question.
  A name matched to the wrong person credits one member's work to another, and unlike a refusal, nobody would ever notice the error, so the community would rather answer "unknown" than answer wrongly.
- **An address is never synthesized from a name.**
  The community matches a reference against people who really are its members; it never constructs an email or an identity to fit a name that has none.
  A person who is not in the community cannot be conjured into it by being mentioned.
- **Resolution is bounded by membership, before anything else.**
  A reference is matched against *this community's* members, so a stranger elsewhere in the organization who happens to share a name can neither be returned nor crowd out the real member.
  Belonging is the first filter, not a check applied afterwards to whatever a name search happened to surface.
- **Ambiguity reports a count, never the candidates.**
  Being told that a name fits four people is what a caller needs in order to ask again more precisely.
  Being told *who* those four are is a roster read, and reading the roster is its own decision, answered by the roster.
- **A member search reveals names, never emails.**
  It is open only to members of the community and matches display names only, so a member cannot learn another member's email by trying fragments of it.
- **Every community belongs to exactly one organization, and nothing crosses it.**
  A community is created in the active organization, and the directory, community reads and membership operations all stay within it.
  What hangs off a community (events, knowledge, recognition, health) belongs to that organization through the community.
- **A self-serve (hub-kind) organization holds exactly one community, for the hub's whole life.**
  The community is provisioned together with the organization by the hub context; creating a second or archiving the only one is refused.
  The pair also *ends* together: deleting the hub erases the community, its memberships, and everything hanging off it in the same act.
  Enterprise organizations are unaffected: one organization, many communities.
- **In a hub, belonging moves as one.**
  Joining the hub enrolls the person in its single community in the same act, and a member's departure is announced by this context so the hub context can end the hub membership with it.
  The last-organizer invariant holds unchanged: in a hub it means the creator's exit is hub deletion, never a quiet leave.
- **A hub community's outward face follows its edits.**
  Because the single community *is* the hub's public identity, its name and description edits and its badge and accent changes (not the hero, which stays inside) carry the hub's public card along in the same act.
  In enterprise organizations the same edits are purely internal.
- **A focal point belongs to the image it positions, never to the community.**
  Replacing or removing an image clears whatever point was chosen for it, so a position can never survive the picture it was chosen for and silently describe a different one instead.
- **Slugs are unique within an organization**, and a person holds **one membership per community**.
- **Every community has exactly one kind, drawn from its own organization's vocabulary.**
  A kind in use cannot simply vanish: removing it reassigns its communities in the same act.
  Kind labels are unique within an organization.
- **Archived communities are read-only** for edits and joins.

## Boundaries

This context owns **communities, memberships and roles, the two policies, the roster, member search and resolution, chat destinations, and the community home's framing**.
It deliberately does **not** own:

- **What a delegated capability does.** The community owns the switches; the neighbour that gates the capability enforces it through its own seam.
  The events context enforces the contribution policy and *manage communication* for a session's reminder and wrap-up; this context enforces *manage communication* itself for its own settings and destinations.
  [[docs/product/expertise]] enforces *curate the expertise taxonomy*, [[docs/product/community-health-and-value]] *view community health*, [[docs/product/hub]] *invite people*, and [[docs/product/knowledge-capture-and-discovery]] *credit contributions*.
- **Across expertise, knowledge and community.** This context says who belongs, who may curate, who may credit, and which member a name means.
  [[docs/product/knowledge-capture-and-discovery]] owns artifacts and whose contribution each one is, and refuses a credit the community's switch does not allow.
  [[docs/product/expertise]] owns the signals, the tag vocabulary and each member's declared areas, and deletes a departed member's declarations when this context announces the departure.
- **What people are called.** Names, avatars, teams and emails are [[docs/product/identity]]'s.
  The members directory, the roster and resolution ask identity and keep no copy, so a person who is renamed is renamed everywhere at once.
  Answering "which person is called Gabriel Dinant" for a community needs both membership and names, because members come first, which is why it is answered *here*.
  What a caller then does with the answer is not this context's business: [[docs/product/events]] decides who may be recorded as having presented, [[docs/product/knowledge-capture-and-discovery]] decides whose contribution an artifact may be, and [[docs/product/agent]] decides whether a connected agent may ask for the roster at all.
- **The data on the home.** The catch-up, the Library feed and the pulse are composed from neighbouring contexts (the last held session, the next one and recent cadence from [[docs/product/events]], the library from [[docs/product/knowledge-capture-and-discovery]]) through their public reads only.
  The one exception is the hero's ambient field, which reads the activity trace owned by [[docs/product/community-health-and-value]]: ungated, raw daily counts of sessions held, Library additions and joins, with no score and no names.
  Recording a held session's follow-up is [[docs/product/events]]' own capability; the catch-up only offers an organizer the place to do it, beside the absence it fills.
  The pulse stays deliberately shy of the analytics owned by [[docs/product/community-health-and-value]], and kudos and appreciation remain with [[docs/product/participation-and-recognition]], whose no-ranking safeguard the home upholds by crediting contributors only by attribution.
- **What the lobby shows about sessions and the Library.** The lobby's next session, latest held session, sessions held and latest proposed topic come from [[docs/product/events]], and things shared and the latest artifact from [[docs/product/knowledge-capture-and-discovery]].
  This context declares what it needs as ports, and those contexts answer them for a page of communities at once, so this context never depends on them.
  The rhythm is asked of [[docs/product/events]] the same way, for every active community at once.
  It answers joins in the last 30 days and faces itself, and attendance, which stays member-gated, is never used.
- **The acting person and the active organization.** They come from [[docs/product/identity]] and [[docs/product/organizations]]; who may create communities or curate kinds comes from [[docs/product/access]].
- **Not offered at all:** approval-gated joining, private communities, and notifications of their own (session mail and chat posts belong to [[docs/product/communication]]).
- **Mentoring is a switch an organizer sets per community.**
  What it does once on belongs to [[docs/product/mentoring]]; this context holds the setting, answers whether a person belongs, and announces a member leaving.
