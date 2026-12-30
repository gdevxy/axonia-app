# Product: Agent

- **Status:** Live - a member's own AI agent can act as them across a slice of member actions
  (discover communities and sessions, search the library, read and curate a session's
  attached artifacts, contribute to the library, propose a topic, sign up to present, signal
  attendance, join a community, say what they want to learn), authenticated by a connection the member approves in the
  browser or by a personal access token, and bounded by a three-layer trust model. Every call is scope-checked and audited. An agent whose owner
  grants it can also **shape a community's schedule** - create a session, section it, record a
  slot, say who presented it and what it was about, import the feedback its old forms collected - and **credit the work to the people who
  did it**, which is what lets a member's agent carry a community's history in from the tool it
  practised in before axonia and have that history count for the right people.
  The surface is open to **every member of every organization**.
- **Context:** `dev.axonia.agent` (backend) · `src/features/agent` (frontend)
- **Roadmap:** [[docs/roadmap/0024-bring-your-own-agent]] ·
  [[docs/roadmap/0029-session-backfill-and-migration]] ·
  [[docs/roadmap/0030-attribution-and-subject]] · [[docs/roadmap/0043-rate-limits-that-are-actually-per-client]] ·
  [[docs/roadmap/0092-what-i-want-to-learn]] ·
  [[docs/roadmap/0103-how-the-hour-felt]]
- **Decision:** [[docs/adr/0020-rate-limit-state-is-shared-across-instances]] ·
  [[docs/adr/0047-axonia-is-the-mcp-authorization-server]] ·
  [[docs/adr/0048-learning-is-its-own-bounded-context]] ·
  [[docs/adr/0066-axonia-online-is-free-and-collects-nothing]]
- **Updated:** 2026-12-29

## Purpose

Engineers increasingly work *through* AI agents. Axonia used to be a closed destination:
every capability sat behind the interactive web app and a human session, so a member whose
instinct is "have my agent add this to the guild library" or "sign me up for next week's
talk" had no door in. This context is that door. It lets a member's **own** agent act as
them inside their community, without axonia building a bespoke integration for every
assistant first - the member brings the agent they already use and points it at a single,
discoverable surface.

The load-bearing promise is one of **bounded delegation**: "acts as you" always means
*"...only through the doors we build for agents"*, never *"...through every door your
account has"*. This context exists to make that promise structurally true, so a member (and
their community's leaders) can hand an agent a credential without fear it becomes a skeleton
key.

## Ubiquitous language

- **Connected agent** - a member's external AI assistant that points at axonia's agent surface
  to act on the member's behalf, holding either a connection or a personal access token. Not a
  first-party bot: the member chooses and runs it.
- **Connection** - the standing consent a member gives one agent client, in one organization,
  for a chosen set of scopes.
  The member gives it in the browser, on a consent page that names the client, the organization
  and the permissions, and the client then holds short-lived secrets it renews on its own.
  It is the everyday way to connect an interactive agent; a personal access token remains the
  way for scripts and for clients that cannot ask a browser.
- **Trusted client** - an agent client axonia agrees to connect, known by the published
  description it serves about itself (its name and where it may return the browser).
  Only clients from hosts an operator lists are trusted; today that is Claude, both the installed
  Claude Code, which returns the browser to the member's own machine, and Claude Desktop and
  claude.ai, which return it to claude.ai.
  A client that registers itself on the fly is not supported.
- **Connected apps** - the member's own list of their live connections, beside their personal
  access tokens, where any of them can be disconnected at once.
- **Agent surface** - the single, self-describing door an agent talks to. It advertises the
  catalog of actions available and accepts calls against them, authenticated by a connection or
  a personal access token. It is separate from the human web surface: those credentials open
  this door and no other, and a human web session cannot drive it. A client that arrives with
  no credential is told where to ask for one.
- **Agent access** - who may connect an agent: any member, in any organization they belong to.
  Membership is the only condition, and there is nothing to buy and no setting to ask for.
- **Tool** - one discrete action an agent can take, named for what it does (for example
  "search the library", "contribute to the library", "propose a topic", "sign up for a
  session"). A tool is either a **read** (discover what you need to act - communities, the
  schedule, a session, the library's content types and contents, a session's attached
  artifacts, a community's roster, what a community wants to learn and who, a community's tags,
  the merges it suggests and its named areas, what a tag is holding up) or a **write** (perform
  a member action).
  The catalog holds forty-seven tools: sixteen reads and thirty-one writes.
  The set of tools that exists *is* the entire reach of any agent.
- **Additive and destructive tools** - almost every write only ever *adds*: a second call
  creates another record or is refused, and nothing a member built is lost.
  Nine tools are **destructive**: removing an artifact from a session, removing an artifact from the library, removing an area the member said they want to learn, deleting a session that never took place, importing a session's earlier feedback, recording a session's audience, deleting a tag from a community, renaming a tag, and deleting a named area.
  Renaming counts because renaming a tag onto a name another tag already carries folds the two into one for good.
  Importing feedback counts because it replaces whatever an earlier import left on that session, and an empty list removes it.
  Recording an audience counts for the same reason: it replaces the session's whole audience, so a call naming fewer people removes the others' presence.
  Each tool declares which of the two it is, so a connected agent can tell its owner before it removes anything, rather than discovering the consequence afterwards.
  Tools also declare whether they are safe to repeat:
  attaching the same artifact to the same session twice changes nothing the second time, and naming a session twice leaves it with that name.
- **Scope** - a named capability a personal access token may carry ("read", "read the
  roster", "contribute to the library", "propose a topic", "sign up for a session", "signal
  attendance", "join a community", "attach artifacts to sessions", "remove artifacts from
  sessions", "create and shape sessions", "declare areas to learn", "delete sessions that never
  took place", "merge, rename and group tags in a community", "delete tags from a community",
  "remove artifacts from the library").
  Most reads share one low-risk `read` scope; each write has its own.
  "Declare areas to learn" is the one scope that covers both adding and removing: it reaches only the member's own statement about themselves, so taking it back is not a separate decision from making it.
  Two pairs are deliberately split rather than merged. Adding an artifact to
  a session and removing one are separate scopes, because letting an agent file a recording is
  a different decision from letting it strip a session bare. And reading the schedule and
  reading the roster are separate scopes, because reading what a community *does* and reading
  who a community *is* are different decisions, and a member must be able to grant one without
  the other. A token grants only the scopes its owner has ticked, at mint time or since: an
  active token's name and scope set can be changed in place, under the same secret, so
  widening or narrowing an agent's reach never means re-minting a credential and
  reconfiguring the agent. Scopes are the agent context's own vocabulary - deliberately
  *not* the same thing as the roles and permissions that govern the web app.
- **Shaping the schedule** - the scope that reaches beyond what a member does for *themselves*
  and into what an organizer does for the *community*: creating a session, giving it sections,
  recording a slot, and naming who presented it and what it was about. It is a single scope
  rather than four because a backfill is useless with only part of it. It grants nothing on
  its own: the community's contribution policy and organizer checks still decide, so a token
  carrying it, held by an ordinary member of a curated community, can do none of these things.
  Crediting a contribution or a proposal to another member is fenced the same way: the tool is the ordinary contribution or proposal tool under its ordinary scope.
  The community decides, not the scope: its *Credit contributions* right for a contribution, and its organizer check for a proposal.
- **Wrapping up a session** - the agent's side of the *After the session* dialog: stating that a past session took place, with the link to its recording, its note and its audience, in one step that either lands whole or not at all.
  It is the organizer's close from the session page, under the same organizer check, so it sits inside shaping the schedule rather than behind a scope of its own.
  It serves a session that has just happened as much as the last step of a backfill.
  It only ever says *held*: a session that never took place is not history to record, so an agent deletes it instead, and answering *no* for a series occurrence stays on the session page.
  An agent's close sends **no wrap-up** unless it asks for one: an import is the community's history arriving, not news, and nothing an agent carries in should mail every member hours later.
  A session is closed once; its recording link, note and audience stay editable afterwards, as they are in the dialog, through a separate wrap-up edit that keeps whatever part it is not given and never mails anyone.
  The session's own recording link is the one recording of the whole session, shown on it as *Recording*; a recording of one talk is a library contribution credited to its presenter and filed against that talk, and the two are never copied into each other.
  Agents asked to "add the recording and notes" of a session tend to reach for the library, so the surface routes them: its instructions, the library tools and a held session's read all name the wrap-up instead, and a second close names the edit.
  The note's description also carries the recap shape a note written from a transcript should take: a headline, a few labelled outcomes and one action, in about 80 words.
  An organizer can ask for that recap directly through the surface's *session recap* prompt: given a transcript, the agent writes the recap in chat, and given the session too, it offers to save it as the session's note and does so only once the organizer agrees.
  The prompt reads and writes nothing on its own, so it needs no scope; saving goes through the wrap-up under the usual organizer check.
- **Recording who was there** - the audience of a held session, read by the agent from the meeting transcript and passed as people references (a display name, an email or a user id) plus a count of guests it could not match.
  It rides on closing a session or on editing its wrap-up, in the same step, or is set alone for a session already held; all three sit inside shaping the schedule and run as the organizer action under the community's organizer check, so a token holding only that scope records an audience without being able to read the roster.
  References resolve on the server exactly as a presenter's do, and if any does not resolve to exactly one person nothing is stored and the unresolved ones are listed, so the agent retries with them moved into the guest count; an unmatched name is never stored as text.
  Writing an audience replaces the whole of it, so the same call twice leaves the same state, and the result echoes the stored people and guests so the agent can report what it recorded (see [[docs/product/events]]).
- **Importing earlier feedback** - the feedback step of a backfill: carrying in the answers a past session's old form collected, how much attendees enjoyed it and how much they learned, so [[docs/product/community-health-and-value]] shows a trend from the first day rather than from zero.
  It sits inside shaping the schedule, because a backfill is useless with only part of it, and runs as the organizer action under the community's organizer check, like wrapping up a session.
  The agent names the session, the scale the form used (1 to 5 or 1 to 10), a short label for where the answers came from, and the answers; nothing that identifies a respondent is accepted, so an agent working from a form export drops the name, email and timestamp columns first.
  Only a held session that never had member feedback accepts one, so live and imported answers never mix on one session (see [[docs/product/events]]).
  An import replaces the session's earlier import whole and an empty list removes it, so the same call twice leaves the same state; the agent is told how many answers were stored for each question and whether the session is now revealed.
  It is the only feedback act an agent has: it neither gives feedback nor reads anybody's.
- **Undoing a backfill** - deleting a session that was recorded by mistake, as if it had never been scheduled: its sections, slots and attendance go, its topics return to the backlog, its talks stop counting toward anyone's expertise, and the artifacts attached to it stay in the library with nothing pointing back at it.
  Only an organizer may, and only for a one-off session that was never held: a held session is history, and an occurrence of a series is skipped or cancelled instead.
  It sits behind its own scope rather than inside shaping the schedule, because an agent trusted to write a community's history is not thereby trusted to erase it.
  Removing an artifact from the library is the contributor's or an organizer's delete from [[docs/product/knowledge-capture-and-discovery]], for a link backfilled by mistake or one that only points at what a session already holds: it leaves every session it was on, every member's saves of it, and its contributor's expertise.
  It sits behind its own scope rather than inside contributing, because an agent trusted to add to the library is not thereby trusted to empty it.
  Deleting a tag is the curator's delete from [[docs/product/expertise]], behind its own scope, and an agent can count what the tag is holding up first, as the curation page does before it confirms.
- **Curating tags** - the rest of a curator's hold on a community's vocabulary from [[docs/product/expertise]], so an agent that imports a community's history can keep its tags small and consistent rather than inventing a new one on every import.
  An agent reads the vocabulary (each canonical tag, the spellings merged into it, who can be asked about it and the named area it sits in), the named areas, and the suggested look-alike pairs, each side of a pair carrying what it holds up so the agent can tell a duplicate from two distinct things.
  It merges one or several spellings into a tag in one call, splits a merge back apart, renames a tag, parks a suggestion or brings it back, and creates, renames, fills and deletes named areas, several tags at a time.
  A tag sits in at most one named area, so filling one says which tags it moved out of another.
  Every write answers with the state it left: the tag with its spellings, both tags after a split, the named area with its tags.
  These share one scope, separate from deleting a tag: each keeps the content and the tag's history, and a merge is undone by a split, while a delete erases both.
  The scope opens the door only; the community's own curation right decides, so a token carrying it, held by a member the community does not let curate, changes nothing.
- **Reusing tags** - any member's agent can list the tags a community already uses, by their canonical names, so an import reuses them rather than inventing near-duplicates; the curator's fuller vocabulary is not needed for that.
  The list holds only what members can see: tags on the community's content and in declarations nobody hid, by members who are neither opted out nor paused.
  Every tool that tags what it creates (a library contribution, a topic, an action item, a recorded slot) tells the agent to list the tags first, and answers with the tags the call actually stored that the community did not carry before, and any it used that a curator had merged into another.
  That report is read against the same visible tags, so a tag only a hidden or paused declaration carries reads as new rather than revealing that someone declared it.
  Content keeps the spelling it was tagged with, as it does on the web, so a merge stays undoable: a merged spelling reads as its tag everywhere the vocabulary is read.
  Deleting a session is reachable from the agent surface only, for now: the web app has no control for it yet.
- **Naming the actor** - an agent recording *the person whose work this actually was* rather
  than its own owner. It applies to all three things a migration carries in: who presented a
  talk, whose library contribution a piece of material is, and whose proposal a topic is. The
  name is a **member reference** - a display name, an email, or a user id - resolved against
  the community's real members by [[docs/product/communities-and-membership]]. An agent never
  invents an address from a name.
  Naming somebody other than yourself as a contributor needs the community's *Credit contributions* right, and as a proposer needs an organizer.
- **The roster** - the list of a community's members, with their display names and never their
  emails. It is what an agent reads when a name it carried in from another tool could not be
  placed: an agent is genuinely good at knowing that "Gaby Dinant" is Gabriel Dinant, and it
  can propose that match to its owner, who is an organizer and knows these people. It sits
  behind its own scope.
  Who wants to learn an area names people too, so it sits behind the same scope.
- **A talk's subject** - what a recorded talk was *about*, carried as its tags. A talk that was
  proposed takes its subject from the topic it was filled from; a talk that was never proposed
  carries its own. This is what lets a backfilled history count toward the expertise of the
  people who earned it, rather than being a list of titles nobody learns anything from.
- **The three-layer trust model** - how bounded delegation is guaranteed, outermost first:
  the **surface** (an agent can only ever reach the tools that exist - administrative acts
  are absent, so there is simply no verb for them, and each destructive act is one an
  ordinary member may already perform by hand); the **scope ceiling** (among the tools that
  exist, only the ones the member granted); and the **domain floor** (every tool runs the
  real member action *as the member*, so the same membership and permission checks a human
  would hit still run). Because the floor always runs as the member, a token can never exceed
  its owner; scope only ever narrows further. The capabilities that reach furthest - reading the
  roster, shaping a schedule, crediting work to another member - move none of these three layers:
  each is a real member action, run as the member, behind a scope its owner ticked.
- **Acting member** - the person a connected agent is acting as. Established from the
  connection or the personal access token, it is the identity every tool call carries; the backing member actions see
  exactly the acting member, not a service account.
- **Agent activity** - the record of what connected agents have done: for each tool call, who
  acted, through which connection or token, which tool, and whether it succeeded, was refused for lack of scope, or was refused
  by the underlying member action. This is the provenance trail that answers "what have
  agents been doing in my community?".

## Capabilities

- **Point your own agent at your community.** A member adds axonia to a trusted client such as
  Claude Code, Claude Desktop or claude.ai, signs in when the client opens a browser, picks the organization and the
  permissions, and allows it; the agent then discovers the catalog of available tools and acts
  as the member. Any other agent that speaks the surface's protocol connects with a personal
  access token instead.
- **Discover before acting.** An agent can list the communities in the member's Organization
  (flagged with whether the member already belongs), read a community's schedule over any
  window, past or future, read a session's structure, and list the vocabularies a session and
  the library are built from - the reads that let it find the arguments a write needs, and
  that let it see what it has already carried in before creating it twice.
- **Search a community's library.** An agent can query a community's artifacts by free text,
  content type, tag, contributor, when they were captured, or the session they belong to, and
  order them by newest or most appreciated. Results come back a page at a time.
- **Answer questions about a session's material.** An agent can list the artifacts attached to
  a session, which is what lets it settle "is there a recording of last week's talk?" without
  the member opening the app.
- **Look somebody up.** Given the scope for it, an agent can page through a community's roster
  and read its members' display names, so a name it could not place becomes a match it can
  propose to its owner rather than a dead end. Emails are never returned.
- **Contribute knowledge as yourself.** An agent can add a link to a community's library and
  propose a topic for discussion, attributed to the member.
- **Credit the work to whoever did it.** An agent whose owner holds the community's *Credit contributions* right can name somebody else as the contributor of a library item, and an organizer's agent can name somebody else as the proposer of a topic.
  Material carried in from another tool then lands under the name of the person whose work it is rather than the person running the migration.
- **Curate a session's material as yourself.** An agent can attach an existing artifact to a
  session - filing a recording against the talk it belongs to - and, under a separate
  capability, remove it, following knowledge's own rule for who may
  ([[docs/product/knowledge-capture-and-discovery]]): the attachment's owner or an organizer,
  or, where the artifact shows only through where it was captured, its contributor or an
  organizer.
  Attaching the same artifact twice is harmless; the existing attachment is returned rather
  than duplicated.
- **Engage with sessions as yourself.** An agent can sign the member up to present in a
  session slot and signal that the member is attending.
- **Join a community as yourself.** An agent can join a community on the member's behalf.
- **Say what you want to learn, and see who else does.** An agent can read which areas a community's members want to learn, with how many want each, how many can be asked about it, and which the member holds themselves.
  Given the roster scope, it can read who wants an area and since when.
  Under its own scope it can add an area to the member's list or remove one, with the same cap, membership and archived rules the web applies ([[docs/product/learning]]).
- **Carry a community's history in, and have it count.** Given the scope to shape a schedule,
  an agent can read the vocabulary a session is built from, create a session dated in the past,
  give it sections, record each talk with the people who actually presented it *and what it was
  about*, contribute the material those talks left behind *in the name of whoever produced it*,
  and file each artifact against the talk it belongs to, then close the session, record who attended it, and import the feedback its old form collected. This is the migration path for a
  community adopting axonia after years of practice elsewhere: the work is a long, mechanical
  loop, which is exactly what an agent is for and exactly what a person will not do by hand.
  Because a recorded talk carries a subject and every act names its real actor, the history
  an agent carries in feeds [[docs/product/expertise]] for the people who earned it: a guild
  arrives with its practitioners already recognised, rather than with two years of talks
  credited to whoever ran the import.
- **Stay in control of the credential.** From their own account a member sees their connected
  apps and their tokens, mints a new token choosing exactly which capabilities it may exercise,
  and disconnects or revokes any of them at once.
  (Minting and revoking the credential itself is the [[docs/product/identity]] context; this
  context validates the requested capabilities against the catalog of scopes that actually
  exist.)

## Model & rules

- **A connection is given, never assumed.** A trusted client can only ask; the member decides,
  on a page that names the client, the organization it will act in and the permissions it will
  carry, and may narrow those permissions or deny outright.
  A client that is not trusted, or asks to return the browser anywhere its own description does
  not list, is refused on the page itself and the browser is never sent back to it.
  An approval binds the organization the page showed: if the member's active organization changed in the meantime, the approval is refused and nothing is issued.
- **One live connection per member, organization and client.** Approving the same client again
  replaces the earlier connection rather than adding a second one.
- **A connection ends on its own.** It lasts at most 180 days, and it ends sooner when the member
  disconnects it, when the client stops renewing its secrets for 30 days, or when the client
  host stops being trusted.
- **A replayed secret ends the connection.** The one-time proof a client redeems after consent,
  and each renewal secret, can be used once. Presenting either a second time is treated as a
  stolen secret and ends the connection, with a short grace on renewal for a client that raced
  itself.
- **A connection is bound to its client.** Only the client the member approved can redeem or
  renew it, and only by proving it started the request.

- **Every member may connect an agent, and an organization is the only thing they need.**
  A credential opens one organization, so a person acting in none has nothing to connect an agent to and is told to open one first.
- **Seeing and withdrawing a credential is always possible.**
  A credential nobody can see is a credential nobody can retire.
- **Two abuse budgets, each spent only by the caller who spends it, and each one allowance no
  matter how many instances are running.** A token's tool calls are
  budgeted per token, so one member's runaway agent cannot slow another's. Failed
  authentications are budgeted per calling client instead, because a caller presenting a bad
  token has no identity to budget against yet. Neither budget is shared across customers: a
  misconfigured agent somewhere exhausts its own allowance and nobody else's. Both are held
  centrally rather than inside each running copy of the product, so scaling out does not quietly
  hand every caller a larger allowance. The failure
  budget is deliberately the looser of the two, because a company's whole agent fleet can reach
  axonia from a single address, and a refusal there would mask the 401 that tells them what is
  actually wrong.
- **A token's entire reach is the tool catalog.** Administrative operations (archiving or
  deleting a community, managing roles or SSO, curating the section-type or artifact-type
  vocabularies) are protected *by omission* - no tool exposes them, so no personal access token
  can perform them, regardless of what the owning member's account could do in the web app. An
  agent can *read* those vocabularies, because it needs them to shape a session; it cannot add
  to them, so a migration maps a foreign vocabulary onto what already exists rather than
  inventing terms nobody chose.
- **Reaching organizer acts does not mean holding organizer rights.** The scope to shape a
  schedule is the one place the catalog reaches past what a member does for themselves. It
  changes nothing about the trust model: the tool still runs the real action as the member, so
  the community's contribution policy and organizer check decide, exactly as they would for a
  human. The scope opens a door; it does not hand over a key.
- **An agent records who presented; it never quietly presents.** The tool that adds a talk to a
  session names its presenters explicitly and never signs its owner up. This is what keeps a
  migrated history truthful: the member running the migration is almost never the person who
  gave the talk, and the alternative would silently credit them with everything their community
  ever presented. The same holds for the material and the proposals that history left behind: an
  act may name its actor, so a recording is contributed in the speaker's name and a topic stands
  in the name of whoever proposed it.
- **Crediting the wrong person is worse than crediting nobody.** A member reference that matches
  no member, or several, **refuses the write**. Nothing is created and no fallback is taken, and
  in particular the caller is never credited by default. This is the load-bearing rule of
  attribution, and it is stricter than it looks on purpose: a refusal is loud and the agent can
  fix the name and retry, whereas a silent mis-credit is invisible forever - nobody audits work
  that was filed under their colleague's name. The one exception is a talk's presenter, where an
  unplaced name leaves the slot open and the talk is still recorded, because a talk with nobody
  on it is an honest state and a lost talk is not.
- **Naming somebody else is an act the community has to allow.** Crediting a contribution to another member needs the community's *Credit contributions* right, which is an organizer's by default and a member's where the community opens it.
  Crediting a proposal to another member needs an organizer.
  Omitting the actor means the caller, which is the ordinary path and is what every live, non-migration contribution does.
  A member may always name themselves as a contribution's contributor.
  Without the right, any other contributor reference is refused the same way whether it matches one member, several or nobody, so the field reveals nothing about the roster.
  An ordinary member's agent therefore cannot put words in a colleague's mouth.
- **The roster is readable, behind its own deliberate grant.** An agent may list a community's
  members with their display names, and only if its token carries the scope for it and its owner
  is a member of that community. Emails are never returned: an email is the one field that turns
  a roster into a phishing list, and an agent that already holds an email has no need of the
  roster anyway, because a reference that is an email resolves exactly.
- **An agent can find anybody it may credit.** Behind the same grant and the same membership floor, it may search the whole organization by name for somebody to credit from a community, members first and each marked as a member or not, so a presenter, a contributor or an assignee who never joined, or never signed in, can be named exactly.
  The search matches names only, never emails, and crediting somebody makes them no member.
- **Two tools destroy anything, and each is fenced by what it can reach.**
  Removing an area the member wants to learn takes back only the member's own statement about themselves: it touches nobody else's work, the member can do it by hand at any time, and adding the area again restores everything but its date.
  That is why it shares its scope with adding, rather than needing a scope of its own.
  Removing an artifact from a session is the other, and it is fenced twice, because it reaches community work.
  It requires its own scope, which
  is never implied by the scope that lets an agent *add* an artifact, and beneath that the
  member action still applies knowledge's own rule for who may remove what
  ([[docs/product/knowledge-capture-and-discovery]]): an attachment's owner or an organizer may
  remove it, and only the artifact's contributor or an organizer may clear where it was
  captured. An agent given the power to file recordings therefore
  cannot strip a session, and an agent given the power to remove them can still only reach what
  its owner could reach by hand.
- **The catalog announces its own risk.** Every tool declares whether it merely reads, whether
  it changes anything, and whether repeating it is safe. This is what lets a connected agent
  warn its owner before a destructive act, so the safety of the surface does not depend on an
  assistant guessing from a tool's name.
- **A tool refuses any capability its token was not granted.** Calling a tool the token lacks
  the scope for is turned away with a clear, actionable message, and the underlying member
  action is never invoked.
- **Every tool runs as the acting member, against the real rules.** A write goes through the
  exact same member action a human would trigger, so the genuine membership or permission
  check runs unchanged: if the member could not do it by hand, neither can their agent, even
  when the scope was granted.
- **An agent never sees more than its member would.** The reads return exactly what the
  acting member is entitled to see, and they surface compact answers rather than internal
  detail - for example, a session's open slots without revealing who already claimed the
  others.
- **Failures come back clean.** A refused or failed action returns a plain, agent-readable
  message, never an internal error or a stack trace, so nothing about how the product is
  built leaks through the surface.
- **Every call leaves an audit trail.** Each tool invocation records who acted, which tool,
  and the outcome - success, refused-for-scope, or refused-by-the-domain - as the provenance
  of what agents did. Recording the trail never interferes with the action itself.
- **Provenance lives with the credential, not stamped on the work.** A contribution or a
  sign-up made through an agent is an ordinary member act; that it arrived via an agent is
  recorded in the agent-activity trail, not branded onto the artifact or the sign-up itself.
- **Isolation is inherited, not re-invented.** Because a tool acts as the member in their one
  Organization, the same database-enforced Organization isolation that governs the web app
  governs the agent surface - a token scoped to one Organization can neither read nor write
  another's.

## Boundaries

This context owns the **agent-facing surface, the scope vocabulary and its enforcement, the
mapping from each tool to an existing member action, and the agent-activity audit trail**. It
is an inbound adapter: it writes almost no domain model of its own (only the activity trail),
and instead re-exposes actions the other contexts already own. It deliberately does **not**
own:

- **The credential itself** - minting, authenticating, revoking, and the "dies with its owner"
  guarantee of a personal access token, and the issuing, renewal, expiry and retirement of a
  connection's secrets, all live in [[docs/product/identity]]. This context holds the *meaning*
  of the scopes a credential carries, and decides whether a consent request may be shown at
  all: whether the client is trusted, where it may return the browser, and whether the person is
  an active member of the organization; identity holds the credential. Who the member is at the consent page is
  still Keycloak's sign-in, enterprise single sign-on included.
- **The member actions the tools perform** - capturing a library artifact, listing content
  types, searching the library, and attaching or detaching an artifact to a talk
  ([[docs/product/knowledge-capture-and-discovery]]); proposing a topic, reading the schedule
  and a session, signing up for a slot, signalling attendance, creating, shaping and naming a session,
  recording who presented a slot and what it was about ([[docs/product/events]]); joining a
  community, listing communities, and listing a community's members
  ([[docs/product/communities-and-membership]]); reading what a community wants to learn and who,
  and adding or removing the member's own areas to learn ([[docs/product/learning]]).
  Each tool calls those contexts' existing
  services as the member and maps the result; it never re-implements the rule. In particular,
  who may remove an artifact from a session is knowledge's rule, and resolving a member
  reference to a real person is the community's rule - the surface only decides whether the
  token was allowed to ask.
- **Who a name means** - an agent hands over a display name, an email or a user id and gets back
  a member or nothing. The matching, the refusal to guess, and the roster itself all belong to
  [[docs/product/communities-and-membership]], which owns membership and can therefore see both
  who belongs and what they are called. The agent surface neither matches names nor decides what
  counts as a match; it carries the reference in and the answer out.
- **Whether a session already exists** - there is no import ledger and no foreign identifier
  stamped on a session. An agent avoids importing the same session twice the way a person
  would: by reading the schedule for the window it is working on and creating only what is
  missing. Backfill is a supervised, one-time act, not an unattended sync, and the domain is
  kept free of a migration-shaped concept it would otherwise carry forever.
  A feedback import is not such a ledger either: it belongs to the session it was carried into and says nothing about where that session came from.
- **What a member may do in the first place** - roles, organizer status, and permissions are
  [[docs/product/access]] and [[docs/product/communities-and-membership]]. The agent surface
  never grants a capability; it can only ever let an agent exercise, within a member-chosen
  scope, what the member already has.

Deferred (named in the design, not built here): clients that register themselves on the fly,
such as OpenCode, which cannot connect without a personal access token; advertising only the
token's own tools rather than the full catalog; agent access to group-derived administrative
permissions; visibly stamping "added via agent" on the work itself; and a broader tool
catalog beyond this slice (expertise lookup, recognition, bookmarks, withdrawing a sign-up,
leaving a community). A small set of hardening follow-ups is tracked on the roadmap item.

One known edge of the library tools: a search answers with one page of results and no total,
so an agent cannot report how many artifacts match or reliably walk a large library. It is
recorded on the roadmap item.

**On the roster, and why an earlier call was reversed.** This context once held that there
should deliberately be *no* member-directory tool, on the grounds that it would hand every
connected agent a roster. That reasoning does not survive contact with what a roster actually
is. A member already sees this exact list in the web app, and the presenter picker already
shows it to them: the roster was never a secret from the token's owner, and withholding it from
their agent protected nobody while leaving the agent unable to place a name it had every right
to place. The real concern was always the *bulk export of names to a third-party model*, and the
answer to that is an informed grant, not an absent verb. So the roster exists and sits behind
its **own** scope, separate from the general read scope, because reading a community's schedule
and reading the people in it are different decisions and a member must be able to grant one
without the other. Emails are never returned, which is what keeps the concession narrow: an
email is the one field that turns a roster into a phishing list, and an agent that already holds
an email does not need the roster at all, because a reference that is an email resolves exactly.

Known edges of the schedule tools. An agent can record a presenter but not remove one, so on the
agent surface that act is still a one-way door (a human can undo it). When a name matches several
members the agent is told how many, but that count is a floor rather than a fact, because the
search stops counting once it has seen enough to know the name is ambiguous. And re-tagging a
backlog topic does not on its own update what a talk already recorded from it counts toward; the
talk's subject is refreshed on the next write to it. All are recorded on
[[docs/roadmap/0029-session-backfill-and-migration]] and
[[docs/roadmap/0030-attribution-and-subject]].
