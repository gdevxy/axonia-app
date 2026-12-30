# Product: Knowledge capture & discovery

- **Status:** Live
- **Context:** `dev.axonia.knowledge` (backend) · `src/features/knowledge` (frontend)
- **Roadmap:** [[docs/roadmap/0003-knowledge-capture-and-discovery]] · [[docs/roadmap/0030-attribution-and-subject]] · [[docs/roadmap/0060-the-click-nobody-had-to-make]] · [[docs/roadmap/0082-skill-and-expertise-inventory]]
- **Updated:** 2026-11-09

## Purpose

A Community of Practice's most valuable, most perishable asset is its accumulated repertoire: the talks, recordings, RFCs, decisions, and dojo notes it produces.
Left alone, that knowledge scatters into chat scrollback, personal drives, and people's heads, and six months later a Member re-asks a question the community already answered.
This context exists so a Member can **re-find and reopen** a past artifact **without having to ask a human**.
Its whole emphasis is *re-finding*, not merely storing: a library nobody can search is just a junk drawer.
It is the rich, searchable record that the Events context deliberately leaves to it: a held session keeps only a recording link and a few notes, while the durable, findable account of what was shared lives here.

Because re-finding is the job, the library also keeps count of how often it is actually reached for.
Every other thing the product knows about knowledge is something a member chose to tell it: a capture, a save, an answer to "did this help?".
An opening is the one act nobody had to volunteer, and it is the one that describes how far the community's output travelled.

A community's repertoire also does not begin on the day it arrives in the product.
History carried in from wherever it used to live is part of the same library, and the library records it as the work of the people who actually did it, not of the person who moved it.

## Ubiquitous language

- **Artifact** - a captured unit of community knowledge: a piece of metadata plus a **link** to where the content already lives (a recording host, a doc, a repo).
  It belongs to exactly one community.
  It is *active* while it surfaces in the library and *archived* once retired.
- **Library** - a community's searchable, browsable collection of its active artifacts; the thing a Member searches to re-find past knowledge.
- **Artifact type** - what kind of thing an artifact is (Recording, Slides, RFC, ADR, Notes, Article, Repo…), chosen from a curated, per-organisation vocabulary rather than typed freely.
  It is the controlled spine the library filters on.
- **Tag** - a free-text topical label on an artifact; the flexible, member-driven axis (alongside type) for narrowing and full-text search.
- **Contributor** - the member whose work an artifact is.
  Usually that is the member who captured it, but not necessarily: a community bringing its past in credits the people who gave the talks and wrote the documents, not whoever is doing the filing.
  Every artifact has exactly one contributor at a time: set at capture, and never re-assigned implicitly, only corrected by an explicit act afterwards.
- **Contributor reference** - how a caller names somebody other than themselves as the contributor: a display name, an email, or the member's own identifier, spelled as the system being migrated away from happened to spell it.
  It is an answer to "who is this, among the members of this community?", and it is only meaningful if it points at exactly one of them.
- **Provenance** - an optional record of the session (and segment) an artifact came from, kept as a snapshot of *what that source was at capture time*: a back-link for context, not a live tie to the event.
  It also places the artifact on that session's resources; its contributor or an organizer can clear it by removing the artifact from that session.
- **Attachment** - a live, mutable binding that places an artifact on a specific talk's slot within an event session.
  Distinct from provenance: provenance is the origin snapshot, changed only by being cleared when the artifact is removed from the session it names; an attachment is the live *membership* ("this artifact is shown on this talk"), which can be created and removed, and the same artifact can be attached to several talks independently.
- **Archive / restore** - retiring an artifact hides it from the library without destroying it (and restoring brings it back); the curation lever that keeps the library from rotting into noise while preserving history.
- **Opening** - a member following an artifact's link out to the content itself, on a given day.
  One member opening the same artifact eleven times in an afternoon is one opening: the unit is an occasion of use, not a click.
- **Openings** - the community-level count of openings over a window, with a contributor's own opens left out.
  It is what [[docs/product/community-health-and-value]] reads, and it is a count and nothing else: never who, never how often a named person, never a figure attached to one artifact or one contributor.
  The word *reach* is deliberately not used for it, because health already means something else by that word (how far across the org structure a community's contribution is drawn from), and one term inside one product cannot carry two meanings.

## Capabilities

A member works a community's knowledge through its **Library**: today the product surfaces **capture, search & browse** (full-text, narrowed by type), **open**, **save-from-a-held-session**, and **attach/detach an artifact to a talk**.
Editing, removing and changing the contributor are reached from a library card, and the artifact-type vocabulary from its own page.
Archiving and restoring exist but have no screen yet.

- **Capture an artifact.** Any member of a community adds an artifact: a title, a link, a type, an optional description, and topical tags, optionally noting the session it came from.
  It enters the library immediately, contributed by them.
  The tag field suggests the community's existing tags while typing, and adding a tag the community does not have yet asks first.
- **Credit a contribution to the member who earned it.** Whoever holds the community's *Credit contributions* right, an organizer by default and a member where the community opens it, can name someone else as the contributor when capturing, picking anybody in the organization by name, members of the community first; crediting somebody makes them no member.
  A community moving two years of talks and write-ups into the product therefore credits the people who did that work rather than whoever does the move.
  Anybody else captures only their own contributions.
- **Correct whose contribution it is.** The same people can change an artifact's contributor afterwards, from its library card.
  It is its own act, never part of editing, so revising an artifact cannot move its credit.
  Everything that reads the contributor follows: loves, a member's impact, the community's health counts, the expertise graph, and the rights to edit and remove the artifact.
- **Save from a session.** A member captures an artifact directly from a talk's slot; the artifact enters the library and is simultaneously attached to that slot, so the resource appears under that talk without a separate step.
  This works both before a session happens and after it is held, subject to the same permission as attaching.
  When somebody who may credit contributions captures a resource onto a talk, it is credited to the person who gave that talk, not to whoever files it; where the talk had several presenters, they say which of them it belongs to.
- **Attach an artifact to a talk.** A member attaches an existing library artifact to a **filled** talk slot, surfacing it there for the community; a slot with no presenter yet carries no resources.
  On a held session attaching is open to every member; while the session is still being scheduled it is a schedule-management act, open only where the community lets members manage the schedule (organizers always).
  Attaching an archived artifact is not permitted.
- **Detach an artifact from a talk.** The attacher, or an organizer, removes an attachment; an artifact shown on a talk only because it was captured there is removed by its contributor or an organizer.
  When its contributor or an organizer removes it, the artifact also stops naming that session as its origin, so it reappears on none of the session's talks and its library card no longer links back.
  The artifact itself stays in the library either way, with its contributor, loves and expertise.
- **Browse a session's resources.** Anyone can see the active artifacts on a session's talks, both before it happens and after it is held, grouped by slot, plus a fallback group for orphaned resources that cannot be matched to a specific slot.
  Viewing is open to all; archived artifacts are excluded from this view and reappear if restored.
- **Search and browse a community's library.** Anyone can full-text search a community's artifacts and narrow the results by type, tag, contributor, and date range.
  A member can also narrow the same search to the artifacts they saved, with every other filter still applying; each saved card then carries the "did this help?" answer.
  Every filter, the sort and the page run on the server, a page at a time, so the library reads the same at ten artifacts as at ten thousand.
  The whole of that state lives in the address, so a reload, the back button or a shared link lands on exactly the list that was on screen.
  This is the core re-finding job the context exists for.
- **See what the community shares about lately.** The community home shows the tags most carried by the artifacts captured in the last 90 days, counted over the whole library.
  It is a content signal, never a ranking of members.
- **Open an artifact.** Anyone can view an artifact's details and follow its link out to the actual content.
  Wherever that link is rendered, in the library, on a session's talk, or from a member's own saved list, following it is the same act and is counted the same way.
- **Say how often the library was reached for.** The context exposes an anonymous, community-level count of openings over a window, alongside how many distinct artifacts they landed on, for the health context to read.
  Nothing about it is shown inside the library itself: an artifact never carries a view count and a contributor is never told how often their work was opened.
- **Edit an artifact.** The contributor, or an organizer, can revise an artifact's title, link, type, description, and tags.
- **Remove an artifact.** The contributor, or an organizer, can delete a mistaken or dead entry outright.
  It leaves every talk it was attached to, and every member who saved it stops seeing it in their saved library (see [[docs/product/bookmarks]]).
- **Archive and restore.** An organizer can retire a stale-but-historical artifact from the library, and bring it back later: curation without loss.
- **Curate the artifact-type vocabulary.** The organisation lists, adds, and removes the artifact types its libraries offer; removing a type still in use reassigns the affected artifacts in the same move, so none is ever left untyped.

## Model & rules

- An **artifact belongs to one community** and is always classified by exactly one **artifact type** drawn from its own organisation's vocabulary: never another organisation's, and never nothing.
- The **library is what's findable**: search returns only active artifacts of the community in question, never archived ones, and never another community's or organisation's.
- **An artifact records who contributed it, not who typed it in.** The two are the same in the ordinary, live case, and saying nothing about the contributor means exactly that: the caller contributed it.
  They come apart the moment a community records work that was done before, or elsewhere, and the model exists so that history can still be credited correctly.
- **Naming another member as the contributor is an act the community has to allow.** It is an organizer's by default, and a member's where the community opens its *Credit contributions* axis.
  Without that fence any member could put words in a colleague's mouth.
  Without the right, a member may still name themselves, and any other reference is refused the same way whether it matches one member, several or nobody, so the field cannot be used to probe the roster or members' emails.
- **A contributor who cannot be placed refuses the contribution.** A reference that matches nobody in the community, or that matches several people, creates nothing at all: no artifact, no half-written entry, and above all no fallback to the person who made the call.
  Crediting the wrong person is worse than crediting no one, because a wrong credit looks exactly like a right one and nobody would ever notice the error.
  A name that cannot be placed is, by contrast, recoverable in a moment: whoever is filing looks the member up and tries again.
- **Attribution never drifts implicitly.** Editing an artifact, archiving it, or restoring it does not re-attribute it; only the explicit change of contributor does.
  A change names somebody present in the organization or is refused exactly as capture refuses an unplaceable name, and naming the contributor it already has changes nothing.
  An archived artifact can be corrected too; its expertise signals, withdrawn while it is archived, return under the corrected contributor once restored.
  It is the recorded contributor, alongside the community's organizers, who may afterwards tend the artifact.
- **Contributing is open to members; curation is the organizer's.** Any member of a community can capture artifacts and tend their own; editing or removing someone else's, and archiving or restoring anything, is an organizer's call.
  Crediting someone else follows the *Credit contributions* axis instead.
- **Knowledge is retired, not destroyed.** Archiving hides an artifact from the library while keeping it; the community's history compounds rather than erodes.
- **An artifact links out; it does not hold the content.** The product records where knowledge lives, not the bytes themselves.
- **An opening is an occasion of use, and the day is the unit.** A member who opens the same artifact repeatedly in a day has opened it once, however many times they clicked.
  That grain is a property of the record itself rather than a convention each caller has to remember, so no way of arriving at the link can turn one afternoon's reading into a stream of openings.
- **An opening says the knowledge was reached for, never that it was any use.** It widens the top of the reuse funnel and deepens nothing.
  *Helped*, which only the member who saved a thing can answer and which lives in [[docs/product/bookmarks]], remains the single claim of applied value the product makes, and an opening may never be dressed up as one.
- **A member's opening counts; a stranger's does not.** Only somebody who belongs to the artifact's community adds to its count, because otherwise anybody who came by an artifact's identity could inflate a community's number, and the whole point of the figure is that a Leader can say it out loud.
  The honest cost is an undercount: a person outside the community reading its library leaves no trace in the number.
- **A contributor's own opening is recorded, then left out of the count.** Reading one's own work is not demand for it.
  It is still written down rather than discarded at the door, because the member's own copy of their data has to show everything that was recorded about them, and that copy is what the product offers in place of a switch.
- **An opening is observed rather than performed, and there is no way to turn it off.** It is the only thing the product notices that nobody chose to tell it, and what stands in for consent is transparency: the kind of data is declared, so the published privacy notice names it; a member's own data export contains their openings, including the self-opens the community count leaves out; and the count itself is community-level and never names anybody.
  A toggle was refused deliberately, and not only for consistency with every other signal: an opt-out biases the sample, and for a number read as a trend a biased sample is worse than a stable undercount.
- **The count belongs to the community, never to a person or a document.** No artifact carries a public tally, and no contributor is shown how often their work was opened.
  A per-artifact score would make the library a leaderboard and push search toward whatever was already popular; a per-contributor one would hand [[docs/product/expertise]] and a member's own impact view exactly the countable number they were built to avoid.
- **A retired artifact still counts when it is opened.** Somebody reaching a stale-but-archived document genuinely used it, so archiving hides an artifact from the library without making its use invisible.
- **An opening is an event, never revised, and never outlives its artifact.** It is written once and never edited; deleting an artifact takes its openings with it, and erasing a member deletes theirs outright rather than leaving an unnamed trace behind.
- **Provenance is a snapshot, not a tether.** An artifact's link back to its originating session reflects that session as it was when captured; later changes to the session never rewrite or unravel the artifact.
  Only the topic is frozen: the series and the day the session was held on are read from the session each time the library is shown, so a session that is gone leaves just the topic behind.
- **Provenance is a claim about this community's own past, and is only accepted as one.** Naming a session is not a private annotation: the artifact then shows on that session's resources and rides into its wrap-up, so the claim is a write on a page somebody else owns.
  An artifact therefore takes its provenance, and the attachment that comes with it, only from a session of the community it is being captured into, and a segment only from that session.
  Session ids are visible right across an Organization by design, so the id was never the thing keeping other communities out; the check is.
  The reading side is bounded the same way - a session shows only the artifacts its own community owns - so a claim made before this rule existed surfaces nowhere it should not.
- **Attachment is the live membership; provenance is the origin.** An artifact can be attached to several talks independently; each attachment is its own relationship with its own lifecycle.
  Saving from a held session creates both the artifact and its first attachment in one move.
  Removing an attachment is the attacher's or an organizer's call; anyone else is refused and nothing changes.
  Removing it also clears the artifact's provenance there when the caller is its contributor or an organizer, whichever of that session's talks the attachment was on.
  An attacher who is neither leaves the provenance standing, and the artifact can still be found on its origin talk, removable there by its contributor or an organizer.
  Where no attachment stands and only the provenance names the session, its contributor or an organizer removes the artifact from it and clears the provenance in the same move; anyone else is refused and nothing changes.
  A provenance naming another session is untouched.
  Filing a resource onto a talk and being credited with it are separate facts: an organizer can place a recording on a talk that is not theirs, and the credit still belongs to the speaker.
- **Attaching requires an active artifact.** An archived artifact cannot be attached to a talk; it must be restored first.
  An archived artifact also drops out of every session's resource view automatically and returns when restored.
- **Resources live on filled talks, across the session's whole life.** A talk can carry resources both while its session is being scheduled and after it is held; an **open** slot (no presenter yet) carries none.
  Seeing a talk's resources is open to everyone in either phase.
- **When attaching is open depends on the session's phase.** On a **held** session any member may attach or capture-and-attach; while a session is still **scheduled**, doing so is a schedule-management act, open to members only where the community's schedule-management policy allows, and to organizers always.
  Detaching is the attacher's or an organizer's call, and for an artifact shown only through its provenance, its contributor's or an organizer's.
- An **artifact type in use cannot simply vanish**: retiring one reassigns every artifact that still references it, so the library is never left with untyped entries.
  Type names are unique within an organisation.
- Every artifact, type, and tag **belongs to one organisation** and never leaks across organisational boundaries.
- **A tag has one name, everywhere.** Whatever spelling a contributor types is stored in one normalized form, the same form the backlog and the expertise graph hold, so `Spring Boot` and `spring-boot` are one tag and not two.
- **The library's tags are curated from the expertise context, and the library follows.** When a curator renames or retires a tag, the chips on these artifacts change with it and the search follows: the old spelling stops matching and the new one starts.
  A tag stamped on an artifact is not a private copy the library keeps; it is the community's vocabulary, and the community can correct it.

## Boundaries

This context owns the **durable, findable record of community knowledge**: the artifact, its classification, who contributed it, and the search over it.
It deliberately does **not** own:

- **Who may participate, who may credit, and who a name refers to** - membership, the organizer role, the *Credit contributions* switch, the roster and the people search a contributor picker asks all belong to [[docs/product/communities-and-membership]].
  Knowledge consults it through a single read-only seam ("is this user a member or an organizer here?", "may they credit contributions?", "which member of this community is this name?", "does this name identify the caller exactly?") and never reaches into its internals.
  That context decides who holds the right and whether a name is placeable; knowledge enforces the right on every write that names a contributor, and treats an unplaceable name as fatal to the write.
- **What a contribution says about a person's standing** - the expertise graph belongs to [[docs/product/expertise]].
  Knowledge states who contributed each artifact and what it was about, again whenever the contributor is corrected; expertise reads that and draws its own conclusions.
  A member's declared areas are expertise's alone and never touch an artifact.
  This is what makes the attribution rule load-bearing rather than cosmetic: because the contributor an artifact records is the person the graph counts, a library migrated in from elsewhere builds the standing of the people who actually did the work, and none at all for the person who moved it.
- **The event that produced the knowledge** - sessions, segments, and their lightweight follow-up belong to the [[docs/product/events]] context.
  Knowledge keeps an optional provenance snapshot back to a session and owns the **attachment** relationship that places artifacts on a session's talk slots; the session's event page composes that resource view at the surface, in both its scheduling and held phases, so Events stores no artifact data and the two contexts stay independent.
- **Hosting the content** - artifacts point at where content already lives (drives, recording hosts, repos); the product stores links, not uploaded files.
  File storage is a deliberately deferred extension.
- **Making sense of the corpus** - AI-assisted semantic search and summarisation are a deliberately deferred, cross-cutting bet, not part of this context today.
- **Saving, and whether a thing helped** - a member privately *saving* an artifact for later, the optional "did this help?" answer, and the anonymous demand and applied-value counts that fall out of them are owned by the [[docs/product/bookmarks]] context, not knowledge.
  An artifact is one of the things that context can save; knowledge never records who saved what.
  To narrow the library to a member's own saves it asks a port it declares itself, which bookmarks answers with that member's saved artifact ids in the community, so the module graph keeps pointing from bookmarks to knowledge.
  (Not to be confused with this context's own *save from a session*, which *captures* a new artifact: a different act.)
  Openings do not follow the signal to that context, they follow the thing being observed: an opening happens to an artifact and its link, both of which this context owns, while a save is a member's private relationship to something and belongs with the rest of their saves.
  That split has one visible consequence worth stating: because knowledge owns the artifact as well as the opening, it can tell a contributor's own opens apart without ever writing down a second time whose work an artifact was, which bookmarks, reaching across a context boundary, cannot.
- **Reading the counts as a verdict on the community** - openings, demand and applied value are raw counts here; assembling them into a funnel and saying what they mean about a community belongs to [[docs/product/community-health-and-value]].
  This context states how often the library was reached for and interprets nothing.
- **Identity and tenancy** - the acting user and active organisation enter through the same seams the other contexts use, backed by authentication owned by [[docs/product/identity]].
