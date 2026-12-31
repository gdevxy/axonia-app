# Product: Events & meetings

- **Status:** Live - the full contribution loop runs on the Session → Section → Slot model; a community's **contribution policy** controls which axes are open to all members (starting a series, editing structure, queuing a backlog topic) versus organizer-only; the default is curated (organizers only), and a leader unlocks axes as the community matures.
  A session's **own structure** is editable in place - sections can be added, reshaped, reordered, and (while empty) removed - so a session that arrives without a shape is no longer a dead end.
  A **past** session is editable too, behind an explicit opening act, so a community can correct what happened or **carry its history in** from the tool it used before axonia; a slot can record **who actually presented it**, not merely who typed it in, and every talk **says what it was about** whether or not it was ever proposed, so a carried-in history credits the people who earned it.
  The schedule is **visible** as a month calendar + rolling timeline, with future dates projected as virtual occurrences from each series' cadence and materialized into real sessions only on first action.
  The Timeline reads as **one strip through a community's life**: past sessions sit above today as **memories** carrying what they left behind, upcoming ones glow as they near, and the next session counts down live; a **time ribbon** scrubs across the whole history.
  **Presenter membership works the same way in every phase**: a member joins a talk (open or already claimed) as a presenter, a talk's presenter invites a co-presenter, whoever manages the schedule corrects anyone, and a presenter withdraws - one gesture, on the talk itself, whether the session is upcoming or being corrected after the fact.
  Series governance (pause, resume, end), slot reordering, reschedule/skip of a single occurrence, and removing another member's presenter spot remain organizer-only regardless of policy.
  A session's **being held is a fact an organizer states**, not an inference from the clock: once a past session is answered, axonia can reach out to the community on its own - a reminder before a session, a held session's wrap-up, and a nudge to whoever has not yet answered - through [[docs/product/communication]].
  Both member-facing messages are **decisions rather than timers**: each carries a release instant an organizer can bring forward, push back, or clear entirely, each reports what actually became of it, and each can be read exactly as it will arrive before it goes anywhere.
  A session also says **where** it meets and **what its time means**: a **place** with three parts (a location, a join link, and the joining details a guest needs), inherited from a series entire or replaced entire; and an hour that is either chosen or plainly absent, always read in the **community's own clock** rather than in whichever one a browser happens to sit in.
  An hour, once chosen, carries the zone it was typed in even where no series governs it, so a one-off means the same instant to everybody however they read it.
  And an organizer choosing that hour is shown **where it lands for the people expected to attend**: the zones the community's members actually read, each with the local hours this candidate time would run between, beside the field while it is still being picked.
  It states the spread and grades none of it, because an evening slot is what a good many communities meet in on purpose.
  A community's schedule is **subscribable**: a member follows it from the calendar their week is actually planned in, and that feed carries the place while withholding the credentials that get somebody into it.
  A held session also hears back **how the hour felt**: for a week after it is closed, the members who were in the room say how much they enjoyed it and how much they learned, anonymously and in two gestures, and the answers are only ever read as an aggregate of enough of them; a community's earlier feedback, kept in the forms it used before axonia, can be carried in through the agent.
- **Context:** `dev.axonia.events` (backend) · `src/features/events` (frontend)
- **Roadmap:** [[docs/roadmap/0002-events-and-meetings]] · [[docs/roadmap/0009-sessions-and-segment-sign-up]] · [[docs/roadmap/0010-configurable-contribution-policy]] · [[docs/roadmap/0011-flexible-visible-schedule]] · [[docs/roadmap/0029-session-backfill-and-migration]] · [[docs/roadmap/0030-attribution-and-subject]] · [[docs/roadmap/0036-operational-work-items-tasks-a-community-tracks-to-done]] · [[docs/roadmap/0047-a-voice-for-the-session]] · [[docs/roadmap/0050-a-wrap-up-worth-opening]] · [[docs/roadmap/0051-an-upcoming-notice-you-control]] · [[docs/roadmap/0058-a-place-in-the-week-and-a-room-to-join]] · [[docs/roadmap/0059-a-place-to-be-and-a-time-that-means-something]] · [[docs/roadmap/0084-smart-scheduling-with-timezones]] · [[docs/roadmap/0087-the-promise-the-room-hears-back]] · [[docs/roadmap/0103-how-the-hour-felt]]
- **Updated:** 2026-12-10

## Purpose

Events & meetings keeps a Community of Practice's heartbeat beating.
Its whole reason to exist is to stop the organizing energy from concentrating in one person: instead of a Leader privately deciding what happens next and chasing people, the system makes **"the next session happens"** its default state, and makes the unit of contribution small enough that a peripheral member can say yes.
A lightweight recurring **series** keeps the cadence; a member-fed **topic backlog** supplies the content; a session is built from **sections** holding **slots**, and a member signs up to present *one slot* rather than owning a whole event.
The job it does is to *distribute the organizing labor* across the membership and *lower the activation energy* for any one person to contribute - no hero required.

## Ubiquitous language

- **Series** - a recurring rhythm within a community ("Frontend Dojo"), with a **cadence**, a start date, an optional preferred time and the **zone** that time is read in, an optional default session length, a standing **meeting place**, and a **default structure**.
  It is `ACTIVE` while it keeps a session pending, `PAUSED` when it stops, and `ENDED` once retired.
- **Cadence** - a *hint* the system computes the next date from: a recurring interval read as "every N days, weeks, months, or years", anchored on the series' start date and optional preferred time - a suggestion, not an authoritative recurrence rule.
  A monthly cadence also says which day it lands on: the same weekday at the same position as the start date ("the second Wednesday", a fifth one reading as the last), which is what a new series picks, or the same day number, which is what every monthly series made before the choice existed keeps.
  Every occurrence is measured from the start date, so a 31st clamped into a short month returns to the 31st afterwards.
  Every series carries a concrete interval; there is no "no rhythm" option, so an active series always has a next date the system can find.
- **Default structure** - the organizer-defined blueprint a series stamps onto each new session: an **ordered** list of **section templates**, each naming a section type and carrying an optional title and an optional time budget (minutes).
  It is what lets a session arrive already shaped instead of empty.
- **Session** - one real occurrence of a series, or a stand-alone **one-off** that belongs to no series.
  A series session arrives pre-shaped from the series' default structure.
  A one-off carries a required **title**.
  A session lives as `SCHEDULED`, becomes `HELD` once an organizer **closes** it and confirms it took place, can be `CANCELLED` (before its date, or as the "no, it did not happen" answer to closing a past one), or can be `SKIPPED` - a stored "will not happen" marker distinct from `CANCELLED` (which means a session that *was* real got called off).
  Sessions have an optional `occurrenceDate` anchor and an optional `title`.
- **Session name** - what a session is called wherever it is shown: its page heading and breadcrumb, its cards, the calendar, saved items, its mails and what an agent reads.
  It is the session's own title when it has one, else its first titled talk, else its series' title, else "Session".
  The server resolves it once, so every surface and every mail names a session the same way.
  The name without the session's own title is its **automatic name**, the one clearing a title goes back to.
  A session also carries **its own length** in minutes, seeded from its series' default when the occurrence is materialized and its own from that moment on.
  One occurrence may run longer or shorter than the rhythm it belongs to, and changing a series' length never rewrites the occurrences already on the calendar.
- **Meeting place** - where a session meets, as one value with three parts in one order everywhere: a **location** (the building, floor or room a community gathers in), a **join link** (the conferencing room a remote community meets in), and free-text **joining details** (a meeting ID, a passcode, a dial-in number).
  A series carries a standing place; an occurrence that names any part of a place is stating its own, and the parts it left blank stay blank rather than being filled in from the series.
  Only the join link is an address, refused unless it is one, because it is handed on verbatim to somewhere a person clicks; the location and the joining details are free text of bounded length that is never rendered as a link.
- **Community clock** - the zone a series' preferred time is read and written in.
  A wall-clock time and the zone it means are one value, so the zone belongs to the series rather than to the community or the organisation: a community that deliberately alternates an early and a late session to cover two regions needs two answers, not one.
  A time typed for an occurrence of that series means that zone, whichever zone the person typing it sits in, and the equivalent in the reader's own zone is stated alongside whenever the two differ.
  A session that belongs to no series records the zone it was **typed** in, which is the same rule rather than an exception to it: the hour and the zone it means travel together, and a one-off with only an instant behind it had nothing to say to a reader on another clock but UTC.
- **Member clock** - the zone one member reads hours on, owned by [[docs/product/identity]] and read here through a port.
  It is what turns a stored instant into the hour that person is actually being asked to attend, and it is a fact about them rather than about the session: two members reading the same session read two different hours, and both are right.
  A member the product has no clock for is not guessed at - they are simply absent from every count and every projection that reads clocks, because a zone nobody measured is not a zone somebody is in.
- **Zone spread** - how far apart a community's members sit in time, as the hours one candidate instant comes to in each zone the roster spans.
  It is counts by zone and never who, so it is the same answer for every reader of a community, which is what lets an organizer move an hour in a form and see the consequence without asking the server again.
  Fewer than two zones is no spread at all and says nothing, rather than stating a single hour twice.
- **Untimed occurrence** - an occurrence of a series whose hour nobody chose.
  Whether a time was chosen is a fact the session states, not something inferred from an instant that happens to look like midnight, so every reader answers the same way: it renders as a date alone with its time still to be confirmed, and it reaches a subscriber's calendar as an all-day entry rather than a fabricated hour.
  A one-off always has a time, which keeps the untimed case confined to occurrences of a series - the only sessions that have a zone to be untimed *in*.
- **Close** - the organizer's deliberate answer, once a session's date has passed, to the one question that decides everything downstream: did this happen?
  Answering "yes" moves the session to `HELD`, and starts the clock on when its wrap-up goes out.
  Answering "no" runs through the same call-it-off path as cancelling an upcoming session, so a session that fizzled with nobody having said anything reads, after the fact, exactly like one that was called off in advance was always going to.
  A session cannot be closed before its own date, and cannot be closed twice.
- **Awaiting close** - the state of a session whose date has passed but which nobody has yet closed: still `SCHEDULED`, distinguishable only by the date being behind it.
  It is not a stored status - it is true for as long as the question goes unanswered - and it is what prompts the reminder that reaches the session's facilitator and the community's organizers through [[docs/product/communication]].
- **Wrap-up release** - the instant, set the moment a session is closed as held, at which its wrap-up is due to reach the community.
  It defaults to the community's own grace period after closing, giving artefacts like slides and a recording time to be gathered, but an organizer can move it to any instant - sending it immediately, scheduling it for later, or clearing it to suppress that session's wrap-up altogether.
  A session closed more than the wrap-up window after it ran (30 days by default) gets no wrap-up by default: closing it records history rather than reporting news, so it reads as off rather than mailing the community weeks after the fact.
- **Reminder release** - the instant at which a scheduled session's reminder is due to reach the community, standing to the session's start as the wrap-up release stands to its close.
  It is decided when the session comes into existence, defaulting to the community's own lead time ahead of the session - but only when that instant is still in the future.
  A session arranged at shorter notice than its community's lead time, or carried in from a community's history, therefore starts with **no** reminder rather than one that could never arrive, and says so plainly instead of going quiet for a reason nobody chose.
  An organizer can move it anywhere strictly between now and the session's own start, send it immediately, or clear it.
- **Release status** - what an organizer actually sees when they ask whether one of these messages has gone out: off (no release instant is set), scheduled (a release instant is set but nothing has gone out yet), queued (delivery is under way), or sent (every recipient's outcome is settled).
  It is derived from [[docs/product/communication]]'s own outbox counts for that session and that kind of message, rather than read off the clock, so a release instant that has already passed but not yet drained correctly reads as scheduled, never as a false sent.
  The first two are **still answerable** and the last two are **settled**, which is the line the session page draws: a decision still open is a card that states the release in full and offers the answers, and a settled one is the header's badge, which names the state and opens the message.
- **Occurrence** - a *virtual*, projected future session for an active series: `(series, occurrenceDate, series' current default structure)`.
  It is **not persisted** - computed from cadence for the date window being viewed.
  It becomes a real `Session` row the first time someone acts on it.
  PAUSED or ENDED series project no occurrences; a real session at a given anchor (including one that is CANCELLED or SKIPPED) suppresses its ghost.
- **Occurrence anchor** (`occurrenceDate`) - the `LocalDate` that identifies which cadence slot a series session occupies.
  Immutable once created.
  A rescheduled session moves its `scheduledAt` but keeps the same anchor, so no ghost reappears.
  One-off sessions have no anchor.
- **Materialize-on-touch** - the rule that a projected occurrence becomes a real `Session` row only on the first action against it (such as "Open for sign-up"); the domain's `ensure(series, occurrenceDate)` operation is idempotent (find-or-create).
  There is still no background scheduler.
- **Skip** - an organizer decision to mark a single occurrence as `SKIPPED`: the date is recorded as a real row with that status, which suppresses the ghost, but no session content is created.
  Distinct from `CANCEL`, which applies to a fully materialized session.
- **One-off session** - a session with no series (`seriesId` null) and a required title, placed at a specific date outside any recurring cadence.
  Creation is gated by the same `canStartSeries` contribution-policy axis as starting a series.
- **Phase** - which part of its life a session is in, and therefore what its page is made of: **upcoming** while its hour is still to come, **awaiting** once that hour has passed and nobody has said whether it happened, **held** once an organizer has, and **closed** when it was cancelled or skipped.
  Distinct from what a reader may *do* to a session, which follows the contribution policy and the organizer's own decision to open a past session for correction.
  A session in progress says so rather than asking to be answered for, though the question is already waiting behind it.
- **Memory** - a session that has already happened, as the timeline remembers it: any session whose start has passed and that was neither cancelled nor skipped, whether an organizer confirmed it held or the question of whether it happened is still open.
  A session still running, or an untimed one on its own day, is not yet a memory, so each session is shown once, as either a memory or an upcoming entry.
- **Trace** - what a memory left behind, stated as counts and never as a verdict: the **loves** it drew, whether a **recording** exists, and how many **artifacts** were captured from it.
  A session's loves are the loves on its talks plus the loves on the artifacts captured from it.
  A memory still owed an answer carries no traces, because nothing has yet been confirmed to have happened.
- **Time ribbon** - the control laid over the timeline that scrubs through the community's whole life, from its first session to three years ahead: one tick per session, marked as memory, upcoming or projected, with a lens that follows the reader's place in the list and can be moved to scrub to any session.
  It shows a **rolling window** of twelve months that never widens: it rolls along as the lens nears either edge, keeps rolling while a held pointer rests on an edge, and offers **Back to today** once today has rolled out of it.
- **Run sheet** - a session's agenda read as a running order on a clock: each section placed at the hour it starts, accumulated from the ones before it, and given a height proportional to the time it takes.
  An occurrence with no hour reads in offsets from its own start, because no hour was ever chosen for it.
- **Planned end** - the single line a session's own time budget is drawn as, placed on the boundary between two sections rather than through the middle of one, and carrying how far past it the session ran.
  A block is never cut in half by it: the boundary is where a reader could actually act.
- **Section** - an ordered block within a session, carrying a **section type**, an optional title, and an optional **time budget** - a cap the durations of its slots are measured against; the skeleton a session is built from.
  A section with no slots is timed by its budget rather than by what is on it, because that budget is its length rather than a cap on it.
  A session's sections arrive stamped from the series' default structure (or chosen when a one-off is created), and while the session is still scheduled they can be reshaped in place - added, edited, reordered, and (while a section holds no slots) removed.
- **Slot** - the unit of contribution inside a section: a talk.
  It carries a **title**, a **duration** (the minutes it reserves), an optional **description** (a short abstract or context note, prefilled from the backlog topic when one is pulled in), zero-or-more **presenters**, and a **subject**.
  A slot is **open** when it has no presenters (an invitation) and **filled** once at least one member signs up.
  This small unit is the lever that lowers the bar to contribute.
- **Subject** - what a talk is *about*, expressed as tags, and distinct from its title.
  A slot filled from a backlog **topic** takes its subject from that topic and stays live-linked to it, so re-tagging the topic re-states what the talk is about.
  A slot that was never proposed - a talk carried in from a community's history, or one a member signed up to present without going through the backlog - carries tags of its own.
  A slot has a topic or its own tags, never both.
  The subject is how a talk reaches [[docs/product/expertise]]: a talk with no subject says nothing about who knows what.
- **Time budget** - a section's optional cap, in minutes.
  The section's *consumed* time is the sum of its slots' durations; consumption is shown against the cap, and going over is allowed but flagged - the budget advises, it does not enforce.
- **Presenter** - a member who presented, or will present, a slot.
  A slot can have several: co-presented talks are first-class, and a member may join a talk that already has a presenter rather than only claiming empty ones.
  Presenting rotates organically across the membership rather than sitting with one owner.
  A member usually becomes a presenter by *volunteering* (or being invited by a presenter), but on a past session someone with schedule-management rights can *record* who presented, which is how a talk given before axonia existed reaches the people who gave it.
- **Member reference** - how somebody is named when an act is recorded as *theirs* rather than performed by them: a display name, an email, or a member picked from the community, spelled however the tool a community is coming from spelled it.
  It is resolved against that community's actual members and never guessed at.
  Recording who *presented* a talk takes the same schedule-management rights that let a past session be corrected at all; naming somebody else as a topic's **proposer** is an organizer's act, because a proposal is a claim about what a colleague wanted and no member gets to make it on their behalf.
  Either way, a reference that matches nobody, or several people, is never settled by guessing: crediting the wrong person is worse than crediting nobody.
  What happens then differs by act, and deliberately.
  A topic whose proposer cannot be placed is **refused**: there is no such thing as a proposal nobody made, and falling back to the caller would quietly turn a colleague's offer into the organizer's own.
  A talk whose presenter cannot be placed is still **recorded**, with the slot left open and the name reported back unplaced: the talk did happen, "nobody presented this" is a legitimate state, and the gap stays visible instead of being filled with a wrong name.
- **Opening a past session** - the deliberate act of putting a held session into an editable state.
  Its shape is a closed record until someone entitled to edit it asks otherwise; there is no rule forbidding the correction, only a step that makes it intentional.
- **Backfill** - carrying a community's history in from the tool it practised in before axonia: the sessions it held, the talks inside them, who gave them, and the material they left behind.
  History is what makes the library, recognition, and a member's sense of their own impact worth having on day one instead of in a year.
- **Round-table section** - a section that legitimately holds zero slots: an open-discussion block with no named presenter, not an empty or error state.
- **Section type** - the kind-of-block applied to a section (Ice Breaker, Lightning Talk, Deep Dive, Round Table, Q&A…) that says what kind of block it is.
  It is chosen from a **per-organisation vocabulary** the organisation curates - not typed freely - each entry carrying a label, an icon and accent colour for visual identity, and an *expects-presenter* hint. Every new organisation starts with this same five-entry set, per ADR-0005 a starting point rather than a fixed one.
  A section carries exactly one; the slots inside it inherit it.
- **Topic** - a backlog item on the community, of one of two **kinds**: a **request** ("I'd like a session on X") or an **offer** ("someone will present Y").
  It names its **creator** (its **proposer**): whoever asked for it or offered it, normally whoever added it, but an organizer carrying a backlog in from elsewhere can name the person who actually proposed it, because a proposal credited to the wrong person is a claim they never made.
  It also names zero or more **speakers**, and its kind is **derived** from them, never chosen separately: a topic with no speakers is a request, one with at least one speaker is an offer, and only one of the two is ever shown.
  The creator never changes as speakers come and go, so turning a request into an offer never erases who asked for it.
  It is `PROPOSED` while wanted, becomes `SCHEDULED` once pulled into a slot, and `DONE` once the session that carries it is held.
  If it loses its slot before then it reverts to `PROPOSED` and rejoins the backlog.
  A scheduled topic also shows **where it is queued** - the date of the session and the series carrying it; a topic that somehow sits in more than one session resolves to its **soonest upcoming** one (or, failing that, its latest past one), so where a topic "is" has one answer.
  A scheduled topic is **upcoming** while that session is still in the future and **past** once its date has passed - so a topic on a session that already happened (whether or not its follow-up was recorded yet) leaves the upcoming list and is found among past topics.
  Operational work is a separate concept, not a kind of Topic: see **Action item** below.
- **Speaker** - a member who will present a topic.
  A topic can have several, exactly as a slot can have several presenters, and naming one needs no consent from them, as with a slot's presenters.
  Proposing an offer makes its creator the first speaker; removing the last speaker returns an offer to a request in its creator's name, including when that creator removes themselves.
  While a topic is on the backlog its speakers are its own; while it is scheduled, its speakers simply **are** its slot's presenters, so there is one answer to who will present it.
- **Action item** - a piece of operational work a community tracks to done, for a guild whose practice produces work rather than talks ("review service X's carbon footprint").
  It is its own aggregate: it never occupies a slot and never touches a session's schedule.
  It carries an **assignee** - the person the work is dispatched to, optional so it can sit unassigned, anybody in the organization with members of the community first, and never guessed at - and an optional **due date**, advisory like a section's time budget: shown as a target, tinted once it has passed, never enforced.
  An item raised from a held session's discussion (an "action point") remembers that **origin session** as history, set once at capture and never editable afterward.
  It carries an **outcome**: `OPEN` while it is being worked, `DONE` once explicitly closed (crediting the assignee), or `DROPPED` once abandoned - named "Won't do" everywhere a person reads it, because the record is a decision the community took rather than something that fell off the list on its own; either settled state can be **reopened** back to `OPEN` by the assignee or whoever manages topics, and a `DONE` item can be settled as `DROPPED` directly, which withdraws the credit closing it gave.
  Reopening keeps the checkpoint the item was answered at rather than clearing it, so an item settled by mistake returns to the same session it was settled on instead of silently floating away from the record that names it.
  Every action item also owes a **checkpoint** (below) - a separate "when" from its due date: the due date is when the work should land, the checkpoint is when its owner reports back.
- **Checkpoint** - the session an action item is answered at.
  A **pinned** checkpoint is one an organizer named specifically, and it keeps reading as that session even once it is in the past.
  An unpinned checkpoint **late-binds** to the community's soonest upcoming session - or, when none is scheduled, to no session at all - because a null checkpoint means "whichever session comes next", never "no checkpoint owed".
  Only an `OPEN` item late-binds: a settled one is waiting on nothing, so it binds to no session at all.
  Settling an item that was still late-bound therefore **pins it first**, to the session it is being answered at, so that it stays that session's record instead of leaving the list it was settled from the instant it settles.
  The moment a session is confirmed held, every open, unpinned item already waiting on it pins to it there, which is what gives that session's follow-up pass a fixed list to decide; a session that instead gets cancelled or skipped clears every pin it was holding, so those items simply float on to whichever session comes next.
- **Carry** - the outcome a checkpoint gives an item it is not ready to answer for: the item stays `OPEN`, its checkpoint unpins so it floats to whichever session comes next, and its **carry count** - how many times this has happened - goes up.
  A carry count reads as "Carried once" or "Carried N times", a visible warning rather than a silent drift, so a promise still being carried at its fourth checkpoint reads as a problem rather than as quiet neglect.
- **Vote** - a member's one-click endorsement of a topic; one per member per topic, toggled on and off.
  A member casts it by saying they **want** the talk, and the count reads as how many want it.
  The backlog is ordered by vote weight.
- **Attendance** - a member's "I'm going" signal on a session; one per member per session, toggled on and off.
  It drives the live "going" count while a session is upcoming.
  It is intent, never presence: recording an audience never creates, edits or removes it, and turning it off never touches an audience.
- **Audience** - the people recorded as actually present at one held session, set by the organizer as part of the follow-up or by an agent acting for one.
  It is the fact that "I'm going" only anticipates, and it is a positive list: nobody is recorded as absent.
  A session's audience is **recorded** once a follow-up or agent call has set it, even to empty; until then the session has no audience and every reading falls back to "I'm going".
  Its **presenters** are always part of it and count, because whoever gave a talk was there by definition; a wrong presenter is corrected on the slot, not in the audience.
  An audience member must be a person of the Organization but not necessarily a member of the community, since presenters and colleagues from elsewhere attend too.
- **Guests** - the number of present people who could not be matched to anyone in the Organization.
  An unmatched name from a transcript is never stored as text: only this count moves.
- **Calendar subscription** - one member's private following of one community's schedule, from whatever calendar their week is actually planned in.
  It is addressed by a secret URL: holding the URL is what authorizes the read, and resetting it is what takes that back, which kills every calendar still holding the old one.
  It answers while its member belongs to the community and is in the organization, and the same URL works again when they are back.
  It reports when it was last read and by which calendar, so a member who pasted the URL into the wrong box finds out rather than waiting on a feed that was never going to arrive.
- **Follow-up** - the lightweight record a held session carries: a **closing note** (the session's takeaways, in a small markdown subset), a link to a recording, the **audience** that was there, and, whenever the session owes any action items an answer, the checkpoint decision made on each one in the same save.
- **Closing note** - the organizer's account of a held session, which doubles as the wrap-up's **Takeaways**.
  It supports a small markdown subset (bold, italics, links, bullet and numbered lists): only http(s) links become links, everything else is literal text.
  It is rendered formatted on the session page, the community page, the wrap-up mail and the chat post, so a note written as plain lines keeps its lines.
- **Session feedback** - one member's answer about one held session as a whole: how much they **enjoyed** it and how much they **learned**, each from 1 to 10, both required.
  It is about the session, never about one talk or one speaker, and it is not appreciation: it credits nobody and is never shown as anyone's.
  A member holds at most one per session, and answering again replaces it while the window is open.
- **Feedback window** - the seven days after an organizer confirms a session held, during which its feedback can be given or changed.
  A session closed beyond the wrap-up window has **no** feedback window at all, because closing it records history and nobody remembers how a session from two months ago felt.
  Reopening a held session for correction neither reopens nor extends it.
- **Reveal** - the moment a session's feedback becomes readable: once its window has closed **and** it holds at least three answers.
  Before that nobody reads anything about it, not even how many have answered, because a live count would let somebody watching the page match an answer to the colleague who just left the room.
  A revealed result never changes again; a session that closes with one or two answers is **unrevealed for good**, its answers kept for their authors and counted nowhere.
- **Imported feedback** - answers carried in from the tool a community used before axonia, as the feedback step of a backfill.
  An imported answer belongs to a session and to its import, never to a person: it has no author and is not personal data.
  Each answer may lack one of the two questions, never both, because old forms sometimes skipped one; each import states the scale it was given on (1 to 5 or 1 to 10) and names its **source** ("Microsoft Forms"), and every average reads it on the 1 to 10 range without rewriting what people answered.
  A session holds at most one import, replaced whole, and an imported session is revealed as soon as it holds three answers, since its answers are history nobody has to wait for.

## Capabilities

- **Start a series.** Opens a recurring rhythm for the community, choosing its cadence and start date; it is born `ACTIVE` and keeps the next session reachable.
  Open to all members when the community's `canStartSeries` policy axis is on; organizer-only otherwise.
- **Shape a series' default structure.** When starting a series, lays out its sections - picking a section type and an optional title and time budget for each, and reordering them - so every session the series spawns is born with that shape.
  Reshaping a series' default *after* it has started is not yet surfaced (see Boundaries); the per-session editor below covers the day-to-day need.
- **Shape a session's structure.** While a session is `SCHEDULED`, lays out *its own* sections directly - adding, recategorizing, retitling, rebudgeting, reordering, and removing them - from a dialog on the session's page.
  This works for one-off sessions and series occurrences alike, so a session that arrived empty (a one-off, or an occurrence of a series with no default structure) can still be given a shape and hold content.
  The page itself offers the two additions people look for first: a session without a section shows an empty programme with **Add a talk**, which creates the section the talk belongs to on the way, and **Add a section** stays under the programme once it has one.
  A held session without a section offers the same, and records the talk rather than signing anybody up.
  A section can be removed only while it holds no slots; the change affects only that session, never the series or its other occurrences.
  Open to all members when `canEditStructure` is on; organizer-only otherwise.
- **Set a session's length.** From that same dialog, the budget the sections are measured against is the number in the meter itself, and the meter re-measures against it as it is typed.
  Clearing it says this session has no budget rather than a budget of nothing.
  The length is a session fact like its date and its place, so it stays organizer-only even where the structure beside it is open to contributors, and it is committed with the dialog's other session facts in a single write.
- **Curate the section-type vocabulary.** The organisation lists, adds, edits, and removes the section types its sessions can be built from, each with a label, icon, accent colour, and an *expects-presenter* hint.
  Managing the vocabulary is gated by the `section_type:write` permission (reading by `section_type:read`); deleting a type that is still in use requires reassigning the affected sections to another type.
- **Govern a series.** An organizer pauses, resumes, or ends a series - the community's rhythm is a governance decision that remains organizer-only regardless of policy.
- **View the session schedule.** Anyone sees the community's upcoming schedule as a **month calendar** and a **rolling timeline**: real sessions and projected virtual occurrences are merged into one view across a requested date window.
  The timeline is **anchored on today**: the next real session is visually emphasized and previews its content (the first talk and its presenter), every entry shows who is presenting and surfaces **open spots as sign-up invitations** while the session is still scheduled, and quiet stretches and month transitions are marked so the rhythm of the community is visible at a glance.
  The next session also keeps a **live countdown** (see below), and any upcoming session within 21 days of its date **glows**, more strongly the nearer it comes.
  Future dates from active series appear as ghosts until they become real - deliberately rendered as tentative, distinct from confirmed sessions - and the list loads further ahead on its own, ninety days at a time, as the reader nears its end or scrubs past it, up to three years ahead.
  A calendar chip states the hour its session starts, read on the reader's own clock, ahead of its title, and wears the colour of the subject the session is most about.
  It stays silent about time for an occurrence nobody set an hour for, rather than reading one off a stored midnight that would print a different hour for every reader.
  In the month that holds today, the next occurrence still to come is marked; another month states nothing of the kind, since "the next one" is not a fact any other month can answer.
  A session running right now shows a live pulse in place of its time, turning the instant its own phase does.
  Every timeline row opens straight through to the session as a destination of its own; a calendar chip opens a preview panel of the same occurrence first, and double-clicking the chip, or following the panel's own link, steps through to the session itself.
- **Scrub a community's timeline through its history.** The Timeline opens on today with the most recent memories just above it, and reaches back to the community's first session as the reader scrolls or scrubs; older history is brought in as it is approached.
  Each **memory** is drawn as a paper-toned card that fades gently with age, states how long ago it was, and shows its traces: the loves it drew, a recording, the artifacts captured from it, each only when there is something to say.
  An organizer sees a memory still owed an answer marked "Awaiting an answer", the same wording the session's own page uses, instead of traces.
  A memory opens its session page like any other entry.
  The **time ribbon** lets a reader jump to any month or session in one gesture instead of paging, and is operable from the keyboard session by session or month by month, naming the session it rests on.
  A community with no sessions shows no ribbon.
  The Calendar view and the subscribed feed are unaffected: they carry no traces.
- **Watch the next session count down.** The next upcoming session shows the time left to its start, then a countdown by the minute in its final hour, then "Running now" with the way in when the place is online, and once its window ends it settles in place into a memory while the following session takes over the countdown.
  Only the next session counts down.
  A reader who prefers reduced motion gets the same information as plain text without the breathing glow or the pulse, and a screen reader hears when the session starts rather than a ticking clock.
- **See where an hour lands before choosing it.** Picking a time - starting a series, arranging a one-off, or moving an occurrence - states in one line the two ends of the spread it would fall across: the earliest zone and the latest, and how many lie between.
  Opening it lists every zone the community's members read, the local hours the session would run between in each, how many members that is, and where in that zone's own day the hour sits.
  A zone whose local day is not the session's says which day it is, because an offset wide enough to cross midnight is exactly the one worth stating.
  Nothing here is a verdict: no zone is marked bad, no time is discouraged, and a community that meets in somebody's evening on purpose is told what it already decided rather than argued with.
  It says nothing at all about a community reading one clock, and nothing about an occurrence whose hour is still open.
- **Open a session as a page.** A scheduled session has a first-class, linkable **event page** reached straight from the schedule.
  What the page is made of follows the **phase** of the session's life, which is a different question from what a reader is allowed to do to it.
  A session still to come leads with the ask for its open spots and where it meets; one whose hour has passed with nobody answering leads with that question, because on that session the question *is* the page; a **held** one leads with what it left behind, its action points and its resources, rather than with the plan it no longer needs; and a cancelled or skipped one is read-only, with nothing to fill in and nothing to guard.
  Whatever the phase, the session states its **status in its header** and its hard facts once, in a single strip: the hours it runs between on the community's own clock, how many talks and presenters it has, how many spots are still open while they can still be taken, where it meets, and where its outgoing mail stands.
  That last one is **one badge, in the same place in every phase**: the reminder while the session is still ahead, the wrap-up once it is held, named in as few words as its state takes.
  It is also the only place that message is dealt with at all: pressing the badge states the release in full, when it goes out and to how many, offers the answers still open to it, and opens the exact message a send would produce.
  Once the message is sent, the same menu lists the community's current chat rooms under a **Rooms** heading, each with what became of it: **Sent** with the time, **Sending**, **Send now** for a room with no post yet, **Failed, send again** for a room whose post was stopped as broken or given up, and **Not sent** for a room that cannot be offered.
  Choosing a room that can be sent to queues the message for that room, which posts within a minute, from the same frozen facts as the email, and it never mails anyone again.
  A reminder is offered a room only while its session is still scheduled and has not started, and a message whose chat side was stopped by the organization's or the community's own switch is never offered a room.
  Nothing about a session's mail is stated anywhere else on the page, so the fact and the means to act on it are never separated.
  Only whoever governs the community's communication sees it at all; whether a notification went out is an operational fact, not a fact about the session, and the preview behind the badge refuses anybody else in any case.
  Opening a held session for correction never removes its record from the page.
- **Read a session's agenda as a run sheet.** The agenda is drawn on a clock rather than counted in numerals: every section states the hour it starts at, sits on one thread as a node carrying its type's icon and colour, and stands as tall as the time it takes, so the shape of an evening is visible before it is read.
  The thread leaves each section in that section's colour and reaches the next one in its own, talks sit on cards tinted the same way, and a light runs down a programme that is still to come.
  An occurrence nobody has set an hour for reads in offsets from its own start instead, because an hour derived from a stored date would show a different time to every reader.
  A **talk shows what it carries** on the card itself - the resources on it, and the reactions and love it has drawn - rather than behind a summary line costing a click to read; a talk carrying nothing at all, with no way to capture anything, draws no block rather than an empty one.
  A session of more than three sections offers a **map of itself** on a wide screen, naming every section and its length before a reader scrolls into it, and following them as they do.
  Each **filled** talk shows its attached **resources** (with a "From this session" fallback group for ones that match no slot) - visible to everyone in every phase, while *adding* a resource follows the schedule-management permission before the session and is open to any member once it is held.
  This is a knowledge-capture surface composed here; Events owns no artifacts.
  A ghost is reached through a read-only **occurrence preview** that materializes on the first contribution action and redirects to the now-real page.
- **See where a session's time went.** A **time budget is a guardrail on a plan**, so it is drawn while the plan can still be changed and silent once it cannot: a session being shaped states each section's consumed minutes against its budget, and a session being read simply states how long each section ran.
  The session's own budget is drawn once, as the **line the session crossed**: a single planned-end marker placed on a section boundary rather than through the middle of a block, saying how far past it the session ran.
  Going over is a soft signal rather than a block, and an overrun is drawn in proportion, so five minutes over and an hour over no longer look alike.
  A section with no talks is timed by the length somebody set for it and carries no meter, because a budget it can only ever meet exactly says nothing.
- **Preview a session from the calendar.** Clicking a calendar chip opens a panel for that occurrence without leaving the calendar: the weekday and date, the title, the hours it runs between with its duration and the reader's own clock they are read on, how many spots are still open, the way in, the agenda grouped by section with each section's own type and duration and each talk's presenters and tags, an unclaimed slot shown as an open spot rather than hidden, where the session meets, and a link through to the session itself.
  The way in is the same control the event page offers, under the same rules: shut until five minutes before the start, open through the session, and shut again once it has ended; for an occurrence with no hour set it is offered while the session is still to come and withheld once it no longer is.
  The panel differs from the card in one way: while the way in is shut it says so, showing the control alongside the hour it opens at, because a panel opened to ask about one session would otherwise read as a session nobody can get into rather than one whose door is not open yet.
  It says nothing at all for a session that has already run, been cancelled or been skipped, where there is no wait left to describe.
  A ghost opened this way gets the same panel: it states plainly that it is projected from the series' cadence and not yet opened, and offers a preview rather than a session that does not exist.
  On a page with room the panel stands beside the calendar rather than over it; on a narrower one it overlaps the last columns, which Escape undoes; on a phone it appears in flow beneath the selected day's list of sessions.
  The calendar sizes itself to the window it is read in: its weeks share whatever height is left once the page around them is taken out, so a month fills the window and stops there instead of running past the fold, and a month of four weeks fills it as completely as one of six.
  A day with more sessions than its share holds still grows rather than hiding them.
- **Manipulate the calendar directly** (organizer).
  On the month calendar an organizer **drags** a future occurrence onto another day to reschedule it (the cadence anchor stays put; the time of day, duration, place and facilitator are preserved), and **right-clicks** a day to drop a one-off there or a chip to reschedule, skip, or cancel it.
  The right-click menu is the same menu the session's own page offers, and its reschedule opens the same dialog, so the calendar can never do less than the session page.
  Dragging remains a direct gesture that commits on the drop: interrupting it with a dialog would remove the reason to drag.
  The keyboard-accessible "+ One-off session" control remains as a fallback.
- **Open a ghost for sign-up (materialize-on-touch).** When a member acts on a projected occurrence for the first time - for example by opening it for sign-up - the system materializes it into a real session pre-shaped from the series' default structure.
  The explicit "Open next session" gesture is gone; opening is now implicit and triggered by the first contribution action.
- **Reschedule an occurrence.** An organizer moves a single series occurrence to another date, another time, or another place: the occurrence anchor stays fixed, keeping the occurrence's identity and preventing a ghost from reappearing at the original date.
  One dialog serves both ways in - the session's own page and the calendar's context menu - and it states the clock it reads in: for an occurrence of a series that clock is the community's, so an organizer working from another country types the hour the community will actually meet at rather than moving it by an offset nobody sees.
  Leaving the time blank is a supported answer rather than an error: the occurrence keeps its date and says its hour is still to be confirmed.
  Leaving the place blank returns the occurrence to its series' standing place.
- **Skip an occurrence.** An organizer marks a single cadence slot as `SKIPPED` - the session will not happen, and the slot is suppressed from the projected schedule without removing the session from the series' history.
- **Create a one-off session.** A member creates a stand-alone session at any date, outside any series, by giving it a title and, optionally, an initial structure of sections.
  Gated by the `canStartSeries` contribution-policy axis.
- **Say where the community meets.** A series records the standing place its sessions are held in - a location, a join link, and the joining details a guest needs - and any single occurrence records a place of its own instead, for the week the usual room is booked or the one session held in a building.
  On a session the three fields sit empty until somebody fills one, and they say what is being inherited while they do, so an empty place reads as "the usual room" rather than as no room at all.
  A community that meets in person describes itself as fully as a remote one: the location stands alone, with no link required beside it.
- **Join the room from the session.** A session card carries a join control at every stage, so the card never changes shape, and the room opens only in the window it is meant for: shut while the session is still far off, and alive from a few minutes before the start until the session is due to end.
  A status chip carries the news that a session is starting soon or running now, while the control's own label stays a verb.
  One rule covers everyone, a facilitator included: nobody opens the room early from the card, and whoever needs to set up early takes the link from the series' own settings.
- **Follow a community's schedule from a calendar.** Any member subscribes a community's schedule into the calendar their week is actually decided in, one community at a time, and each subscription is that member's alone.
  The feed carries real sessions and projected occurrences alike over a rolling window, so a ghost blocks the hour before anybody has acted on it and updates in place rather than duplicating once it becomes real.
  A cancelled session is published as cancelled, because subscribers already hold it; a skipped one is never published at all, because it never existed.
  Each entry carries the name the schedule shows, and a description holding the join link, the agenda's titled slots and a link back to the session page (the community page for a ghost), because Outlook renders neither the conference nor the URL property.
  How fast a moved session shows up is the subscribing client's polling interval, which for Outlook can be several hours.
  A member who has left the community, or whose organization is no longer active, gets nothing rather than a feed that quietly empties.
  The subscription says when it was last read and by which calendar, and it can be reset at any time, which is what makes a URL somebody else got hold of recoverable.
- **Volunteer to present a slot.** A member takes an open slot ("I'll present this"), becoming its presenter - the small, first-yes act that replaces claiming a whole event.
  The same gesture lets a member **join a talk that already has a presenter** as a co-presenter, so sharing a talk needs no organizer.
- **Invite a co-presenter.** A talk's presenter (or anyone who manages the schedule) names a specific member onto the talk, and can take that back.
  Presenter membership is managed the same way on every session, upcoming or held: from the talk itself, not from a separate editing mode.
- **Add a slot.** A member adds a new slot to a section with a title, a **duration**, and an optional **description** (a short abstract or context note), signing up as its first presenter; the section's budget bar moves to reflect the time now reserved.
  When a topic is pulled from the backlog the description is prefilled from the topic's notes.
  When the talk was *not* pulled from the backlog, the member says what it is about by giving it its own tags, so signing up to present something nobody proposed still earns its presenter the expertise it demonstrates.
- **Edit a talk.** A slot's owner (its presenter or its topic's proposer), an organizer, or a member the community lets manage the schedule can change its title, duration, description, and - for a talk that carries its own subject - its tags.
  The section's consumed time moves with the duration, and going over the budget stays a flag rather than a refusal.
  An edit that says nothing about the subject leaves it alone, so fixing a typo in a title never quietly costs a presenter the expertise the talk earned them.
  The tag fields on topics and on a talk's own subject suggest the community's existing tags while typing, and adding a tag the community does not have yet asks first.
- **Rename a session.** An organizer, or a member the community lets manage the schedule, sets, changes or clears a session's own title in place on its page: a click opens the heading for editing, Enter or leaving the field saves, Escape drops the edit, and the field shows the automatic name it falls back to.
  It works on any session, one-off or series date, upcoming, held, cancelled or skipped, because a name changes nothing that was sent or decided and a history being backfilled needs naming too.
  A date of a series that nobody has opened yet cannot be named until it exists.
- **Correct a session that already happened.** Whoever may edit a session's structure can open a past session for editing and reshape it: add the talk that happened but nobody recorded, fix a title, add or remove a section.
  Outside that deliberate opening the session renders as a closed record, so history is never rewritten by accident.
- **Record who presented, and what about.** On a session being corrected or carried in from elsewhere, a member with schedule-management rights adds a slot naming *the people who actually gave it* - several at once when a talk was co-presented - rather than signing themselves up, and says what it was about.
  The presenters can be adjusted after the fact: one added, one removed.
  Both halves are what keep a migrated history honest: the person doing the data entry is rarely the person who gave the talk, and a talk nobody can say the subject of teaches the community nothing about who knows what.
- **Bring a community's history with it.** A community moving to axonia from another tool reconstructs its past sessions, their shape, who presented, and the material each talk left behind.
  This can be done by hand, or driven by a member's own AI agent through the [[docs/product/agent]] surface, which is what makes a years-long history tractable.
- **Manage the schedule as a member.** When a community's `canManageSchedule` contribution-policy axis is on, any member can edit or delete any slot - the same organizer-level slot control, without the full organizer role.
  A slot's owner (its presenter or the topic proposer) can always edit and delete their own slot regardless of policy, as long as they are a member: being credited with a talk makes nobody a member, so an owner who never joined holds no rights over it.
- **Pull a wanted topic into a session.** From any section, a member picks a backlog topic and gives it a duration: either presenting it themselves (a filled slot seeded from the topic) or queuing it as an **open slot** awaiting a volunteer.
  Either way the topic becomes `SCHEDULED` and leaves the active wanted-list; the request has found a home on the calendar.
  The topic's speakers join the slot's presenters, alongside the member who said "I'll present this", so an offer queued this way is not an open slot; attaching a topic only ever adds presenters, and detaching or swapping a topic away leaves the slot's presenters as they were.
  Queuing as an open slot is open to all members when `canQueueTopics` is on; organizer-only otherwise.
- **Withdraw.** A presenter steps back from a slot - the slot stays open, waiting for another volunteer; only **Delete slot** (an organizer or `canManageSchedule` member action) actually removes it.
  A slot that was seeded from a wanted topic is never lost just because a presenter withdrew.
- **Send a topic back to the backlog.** An organizer un-queues a scheduled topic directly from the backlog: the slot carrying it is removed and the topic returns to the wanted-list as `PROPOSED`.
  The same reversal happens implicitly whenever a topic loses its slot; this is the explicit, one-click way to do it.
  A topic sent back keeps as its speakers whoever was presenting its slot at that moment, never a member who has been erased, so a request that found a presenter returns as an offer.
- **Run the session's lifecycle.** An organizer edits a session, cancels it before it is held, deletes a one-off that never took place (from the agent surface, see [[docs/product/agent]]), removes a slot or another member's presenter, reorders the slots within a section, and records follow-up (notes + recording link) once it is held - which also marks the slots' topics done.
  An organizer (or any member with `canManageSchedule`) can delete any slot and remove any presenter from a slot.
- **Close a session.** Once a session's date has passed, an organizer answers whether it happened.
  Confirming it did moves the session to `HELD` and states, in the same moment, when the wrap-up will go out; saying it did not runs the same call-it-off path as cancelling, releasing the session's topics back to the backlog.
  A session already closed, or not yet due, cannot be closed again.
  An agent can close one too, with its recording link and notes in the same step, as the last step of a backfill; it sends no wrap-up unless it asks for one (see [[docs/product/agent]]).
  A session closed beyond the wrap-up window is not counted as a session held in the product's usage metrics, so importing a community's history does not read as a burst of activity.
- **Control when a wrap-up goes out.** Once a session is held, whoever governs the community's communication opens the facts strip's own badge wherever the wrap-up still admits an answer - it is off, or it is scheduled - and can send it immediately, reschedule it to any instant, or suppress it for that session entirely.
  Once the send is under way or done there is nothing left to decide, so the answers give way and the badge states the outcome alone, still opening the message that produced it.
  No state ever offers a standing send button alongside its statement of fact, and the statement, the answers and the preview all sit behind that one badge rather than being split between a badge and a card at the foot of the page.
- **Control when a session's reminder goes out.** While a session is still ahead, the same person gets the same badge and the same three answers for the reminder that announces it, with one difference: a reminder can only be scheduled before the session it announces, so an instant after the session starts is refused rather than quietly reinterpreted.
  A session that arrived too late for its community's lead time shows plainly that no reminder is going out, and sending one anyway is one action away - which is the whole point, since that session used to go silent with nobody told why.
  Each session deals with whichever of the two messages its own state makes relevant, never both.
- **A notice asks for whatever its agenda is missing.** An upcoming session with nothing on it invites a talk, one with an unclaimed slot invites somebody to take it, and a full one simply points at the session - one ask, chosen from what the agenda actually lacks, with the community's standing backlog offered alongside as a quieter second option.
  The gate is room on the agenda, never how close the session is: a message is written when it is queued and read whenever it arrives, so it can promise space but never a deadline.
- **A close-out nudge says how long it has been waiting and what is waiting behind it.** An organizer who has not yet said whether a session happened is told which overdue point they have reached and how much agenda is sitting unpublished behind the answer, so the cost of leaving it is visible rather than implied.
- **Browse upcoming sessions.** Anyone sees a community's upcoming sessions from the schedule and opens any one as its section → slot structure, each section showing how much of its time budget its slots consume, with sign-up affordances on each slot.
- **Look back at held sessions.** Beyond the upcoming reads, the context answers retrospective reads - the most recent held session, and how many sessions have been held since a given date - over the same Session read model.
  Cancelled sessions are excluded, and the held window is the source for community-home signals like last session's presenters and recent cadence.
- **Signal attendance.** A member toggles "I'm going" on a session; the attendee count moves with the signal.
- **Record who was there.** Recording a held session's follow-up also records its audience, in the same save as the closing note, the recording link and the checkpoint decisions.
  Until an audience is recorded the follow-up reads "Not recorded" with a **Record audience** action, and saving the follow-up without opening it leaves the audience alone, so fixing a note never turns intent into fact.
  Opening it suggests the session's presenters plus the people who said "I'm going", which the organizer confirms: each presenter is a fixed chip marked "Presenter" that counts and cannot be removed, everyone else is a removable chip, more people are added from the Organization's people, and a small field holds the guests.
  A save of the follow-up carries the audience only once the organizer started or changed it, so fixing a note never writes back an audience an agent replaced in the meantime.
  An organizer who is shown only the count of an audience reads it as recorded, never as "Not recorded", and is not offered to record it afresh.
  Saving replaces the audience as a whole, people and guests, so a correction is one more save of the follow-up, any time later.
  A person already in the audience who has since left the Organization or been erased is kept when named again, so a re-save never shrinks or rejects it.
  An agent records the same thing from the meeting transcript, either when closing the session or afterwards (see [[docs/product/agent]]).
- **See who was there.** A held session reads "14 attended", the audience plus its guests, once an audience is recorded, and keeps the "going" count before that.
  Organizers see the named audience on the held session page and in the follow-up.
  Members see the names only where the community has opened the **See who attended** axis of its management policy, closed by default; otherwise they read the count.
  Each person always reads "Attended" on a session they were in, and finds it again in their attended sessions on [[docs/product/participation-and-recognition]], whatever the axis.
  Once a session is held, the named "I'm going" list follows the same rule as the audience, so it never becomes a named near-copy of a closed audience.
  Everyone else, including holders of the health capability, reads counts only.
- **Say how a held session felt.** While the feedback window is open, a member of the community or a presenter of the session finds a card leading its held page: "How was it?", the day the window closes, and two questions, "Enjoyed it" and "Learned something".
  Each is a **rising row** of ten bars in the community's own colour, answered by a tap or by scrubbing across it, read back as a word rather than a number, so answering is a small gesture rather than a survey.
  There is no Send: once both rows hold an answer it saves on its own, a moment after the last tap so a run of quick changes is one save, and the rows stay open with "Saved" beneath them, so a change is just another tap.
  A later visit finds the card folded into a single "Feedback saved" line showing the two answers to their author, with a way to change them until the window closes, after which the line stays read-only.
  "I'm going" is not required, because it is intent rather than presence; a member who answers without having been there is accepted as noise the minimum keeps from moving a result alone.
  Presenters answer like anyone else, members or not, because a session carries several talks and a speaker has a view of the whole of it; nobody else sees anything there.
- **See how a session landed.** Once a session is revealed, its organizers, the members holding the community's `canViewHealth` capability, and its presenters, whether or not they are members, see a small "How it landed" block on its held page: how many answered and the two averages to one decimal, drawn as the same rows filled to them, with "Imported from {source}" when the answers were carried in.
  Presenters see it because a speaker learns how the hour they helped carry landed; nobody else sees it.
  A session whose window is still open shows them nothing, and one that closed or was carried in with too few answers reads "Too few answers to show".
- **Carry earlier feedback in.** As the last step of a backfill, a member's agent with schedule-shaping rights imports the answers a past session's old form collected, under the community's organizer check (see [[docs/product/agent]]).
  Only a held session that never had member feedback accepts one: one closed beyond the wrap-up window, or one whose window passed with nobody answering.
  Importing again replaces the earlier import whole, and an empty list removes it, so repeating a call changes nothing and correcting a mistake is one more call.
- **Propose and vote topics.** Any member adds a request or an offer to the backlog and toggles votes; the backlog surfaces the most-wanted first.
  Proposing an offer names its creator as its first speaker; proposing a request names nobody.
  A proposer or organizer can edit or remove a topic; editing never changes its kind, which only its speakers decide.
  An organizer carrying a backlog in from another tool can propose a topic **in another member's name**, so a standing offer stays the offer of the person who made it.
- **Name a topic's speakers.** While a topic is on the backlog, any member adds or removes themselves as its speaker; one of its speakers or its creator (while a member), an organizer, or a member where the community opens schedule management adds or removes anyone, the same rights a slot's presenters follow.
  A named speaker can be anybody in the organization, members of the community first, as for a talk's presenters.
  An organizer sees **suggested speakers** under a request, drawn from [[docs/product/expertise]], and one click on a suggestion makes that person its speaker; once a topic is scheduled, who presents it is managed on its slot instead.
- **Dispatch an action item.** A member raises an action item, naming a title and, optionally, an assignee, a due date, and the session it is answered at; left unnamed, the checkpoint late-binds to whichever session comes next.
  The assignee is resolved against the people of the organization, members of the community first, and never guessed at: a reference that matches nobody or several people refuses the write rather than crediting the wrong owner; a blank reference simply leaves it unassigned.
- **Close, drop, or reopen an action item.** Whoever may manage topics, or the assignee themselves while they are a member, explicitly closes an action item when the work is done, or drops it when it will not be.
  Closing marks it `DONE` and **credits the assignee** for the subjects it carried - the same expertise pipe a talk feeds, but triggered by the close rather than by a meeting; dropping marks it `DROPPED` and credits nobody.
  Either can be reopened back to `OPEN`, which keeps the checkpoint the item was settled at, so an undo lands where the settlement happened.
  Editing an item's own fields is manager-only and only while it is still `OPEN`, so a settled item's record - including which session actually answered it - is corrected only by reopening it first.
  One control on the row settles an item, and it cycles: a first press closes it, a second marks it won't do, a third reopens it.
  Settling a `DONE` item as won't do this way withdraws the credit closing it gave, so the cycle can be walked past a wrong answer without leaving the assignee credited for work the community abandoned.
  The cycle replaces a tick plus a separate drop affordance: three controls for one question made the row read as three decisions, and a settle that is one press and reversible in the next needs no confirm to be safe.
  Alongside it the row carries its own edit and delete, each shown only to whoever the server says may use it.
  The edit dialog offers the same status as a field, so a correction and the outcome it justifies save together; the correction lands first, because the server refuses an edit to an already-settled item.
  That field is three chips carrying the very marks the row draws - an empty box, a green tick, a crossed box - so the dialog and the list state an outcome the same way, and the chosen chip takes its outcome's own colour rather than the neutral grey a tab strip gives every choice alike.
  It is a radio group, not a segmented tab strip: the control changes the record rather than switching between views.
  Editing an item is also how it is retargeted, since the checkpoint is one of the fields the dialog offers, and it accepts only a session that is still upcoming.
- **Capture an action point from a held session.** On a held session's page a member captures an action point: a title, an assignee, and the session it is answered at are the only fields asked up front, with a description and a due date behind "More".
  The session's own action points then read there as a checklist by **origin**: the settle control is the same cycling one the backlog row carries, gated by the item's own rights, and a settled item stays visible, struck through and muted, rather than disappearing from the record.
- **Answer a session's checkpoint.** The session named as an item's checkpoint lists everything it owes an answer on under "To verify", ahead of its own agenda, so a carried-over promise is visible before the room gets to anything else.
  Recording that session's follow-up gives each open item a three-way choice - done, carry, or won't do - defaulted to carry, alongside the usual notes and recording link, and saves every choice in the same pass.
  A carried item goes back to floating on whichever session comes next and its carry count moves up; a done item closes and credits its assignee exactly as an explicit close would, through the same code path.
- **Filter the backlog by kind.** The backlog can be narrowed to just requests or offers, which is to say topics with no speakers or topics with some.
  Action items sit on their own **Action items** tab instead, grouped by the session they are answered at, soonest first, so an operational guild sees its work without wading through talk proposals or the session-bound agenda.
  Every checkpoint date is read on the clock that governs its session, not the reader's, so the same session is never named two different days on one screen.

The frontend surfaces the **member loop** inside the community detail page around two surfaces: the **event page** and the **Schedule**.
The **event page** is a per-session destination rendering the section → slot feed, **contribute-vs-capture by status**; a slot seeded from the backlog is tagged as such.
Each talk reads as its own small story: its real title (even while it still waits for a presenter), a byline naming who gives it, its description and subject tags, and **one** appreciation gesture for the talk as a whole.
Presenter membership lives on the talk's avatars in every phase: joining, inviting a co-presenter, withdrawing, and an organizer's corrections all happen there, with no separate assignment mode.
Hovering a presenter's avatar opens an **identity hover-card** with the presenter's name, organisation attributes (department, team, business unit), and a photo when the IdP `picture` claim is present (initials fallback until then).
Each filled slot also renders its attached resources inline - both while the session is being scheduled and after it is held - with a "From this session" fallback group for orphaned resources, composed from the Knowledge context, not stored here.
The **Schedule** view - a **month calendar** toggle and a **rolling timeline** that blends real sessions and projected occurrences - is the single place sessions are *found*: every timeline entry links to its event page, a calendar chip opens a preview panel of the same occurrence first, and the same view is where a member takes the community's schedule away into their own calendar.
Opening a session from the timeline, the next-up marquee or the calendar's preview panel carries that card into the session page, and going back carries it home; the title travels only when the card and the page name the session alike.
The timeline is today-anchored, joins memories above it to upcoming sessions below it, and respects a reader's reduced-motion preference and carries full session context (date, time, open spots, projected status) for assistive technology, not only visually.
Wherever a date and a time are typed - a one-off session, a reschedule, the instant a message is released - it is one control that names the zone it reads in, so a time is never entered into a field that declines to say what it means.
A **Backlog** view is **tabbed** and reads as the topic lifecycle: each tab carries a **live count** of its stage, so the community's momentum (ideas raised, sessions planned, work discussed) is visible before any tab is opened.
**Backlog** is the wanted-list, most-voted first.
Each card names its creator in a byline with their face, as a talk's byline and the library do, and shows its speakers as an avatar stack like a slot's presenters: a "+" opens a people picker, a face opens its own small manage menu, and on a request with no speakers the "+" is the accented invitation an open slot carries.
**Scheduled** renders as a **session-grouped agenda**: upcoming topics sit under the session that will host them, each session node showing its date, its series or title, and how soon it is ("today" and "tomorrow" are accented), with the community's **next** session visually alive; each queued topic shows its kind, its creator's byline with their face, and a **"Back to backlog"** control for organizers.
**Action items** groups action items by the session that answers them, soonest first, with a trailing group for the ones still late-bound to no session at all; each row shows its assignee as a face alone, its due date, whether its checkpoint session has passed without being reported, and its carry count once it has been carried at least once.
A due date always reads as "Due <date>", tinted once that date has passed but never called overdue: the date is the target the work aimed at, and it is the checkpoint, not the calendar, that says whether the community is still owed an answer.
The session a row is answered at is a link to that session, so the promise and the room that hears it back are one click apart.
A settled item stays listed under the session that answered it, struck through rather than gone, as that session's record: the press that settled it is undoable where it happened, instead of being hunted for by the date it was first raised.
Only an item settled with no session to name at all leaves the groups entirely; either way it also reads under **Past**.
**Past** shows requests and offers whose session has already happened - searchable and paginated - each entry carrying the date it was held, the session that held it, and the votes it had gathered when it was.
It also holds every settled action item, done and won't-do together, most recently settled first, each stating which outcome it reached.
A settled item carries no controls there: correcting one means reopening it first, which is what puts its record back under the tab that governs open work.
A persistent **"+ Add new"** action opens the propose form in a dialog from any tab.

**Series governance lives where the work is**, not on a separate surface.
The Schedule view is the entry point for **starting a series** (a button, or an organizer's calendar right-click "Start a series here" that pre-fills the date) and for **creating a one-off session** (a button or right-click), and it supports an organizer **dragging** a future occurrence to a new day.
**Editing a session's structure** is offered as a dialog on the event page of any scheduled session, one-off or series occurrence alike.
All of these follow the community's contribution policy - each affordance is simply absent when the acting user cannot trigger it (no disabled states).
(The standalone "Upcoming" view was retired once the event page and timeline subsumed it.)

## Model & rules

The aggregate is a **Session** that contains an ordered tree of **Sections**, each holding an ordered list of **Slots** with their presenters.
Alongside it sit **Series** (the cadence), **Topic** (the backlog), **Action item** (operational work bound to a checkpoint session), **Attendance** (the going signal), **Audience** (who was actually present at a held session, with its guest count), **Session feedback** (one member's answer about a held session) and its companion **feedback import** (a past session's carried-in answers), and **Calendar subscription** (one member's private following of one community's schedule), each with its own identity and lifecycle.
**Meeting place** is a value rather than an entity: a series and a session each hold one, and neither has an identity of its own.

Invariants the domain always upholds:

- **Containment is strict.** A slot belongs to exactly one section, a section to exactly one session; order is preserved at both levels.
- **Open vs filled.** A slot with no presenters is an open invitation; one with a presenter is filled, and a filled talk is one appreciable contribution credited to all its presenters.
- **A talk is joinable.** Any member may join a filled talk as a co-presenter; a talk's presenter may bring a specific member on; removing somebody *else* stays a schedule-management act.
- **The withdraw rule.** Withdraw always keeps the slot open; only an explicit delete removes it.
  A wanted topic is never lost just because a volunteer stepped back.
- **A round-table is not empty.** A section may legitimately hold zero slots.
- **Every slot reserves time.** A slot's duration is required and positive; a section's consumed time is the sum of its slots, weighed against the section's optional budget.
  Exceeding the budget is permitted and merely flagged - it advises planning, it is not an enforced limit.
- **Membership is required to participate.** The labor split is by role and policy: creating a slot and signing oneself up are open to any **member**; editing or removing a slot requires a **presenter of that slot, its topic's proposer, or an organizer**; session governance (edit, cancel, record follow-up) and slot reordering require an **organizer**.
  Starting a series, editing structure (a series' default or a scheduled session's own sections), queuing a backlog topic as an open slot, and **managing the schedule** (edit/delete any slot, remove any presenter) are open to all members when the corresponding **contribution policy** axis is on, and organizer-only otherwise - these axes are configurable per community; the governance actions above are not.
  An axis governs the *act*, never one route to it: pulling a wanted topic onto the schedule answers to the backlog axis whether it is done from the backlog or by naming the topic while a slot is created or edited.
- **A reference never crosses out of the community it is made in.** Ids are visible across a whole Organization on purpose, so a request can perfectly well name a session, a talk, a topic or a person belonging to another community - and naming one confers nothing.
  Every id a request carries is resolved inside the community the request is acting in: an action point's origin session and a topic pulled onto the schedule against that community's own, the person a session is facilitated by against its membership, and the kind of block a section is against the Organization's own vocabulary of section types.
  A name that resolves nowhere in reach is refused rather than written down, and the reading side is bounded the same way, so a reference planted before this rule existed renders on nobody else's session or wrap-up.
  Who may write on a page is decided by the community that owns the page, never by the community the request came from.
- **The schedule is a virtual horizon, not a stored wall.** Future cadence dates are *projected* from each active series and shown as virtual occurrences - computed, not persisted.
  A session row is created only through **materialize-on-touch**: the first action on an occurrence (find-or-create, idempotent).
  There is still no background scheduler.
  PAUSED and ENDED series project no future occurrences.
- **Occurrence identity is the anchor, not the time.** A series session is uniquely identified within its tenant by `(tenant, series, occurrenceDate)`.
  Rescheduling moves `scheduledAt` but preserves `occurrenceDate`, so the occurrence keeps its identity and no ghost reappears.
  A series session must always have an `occurrenceDate`; a one-off session (`seriesId` null) must not.
- **A real row at an anchor suppresses its ghost.** Any stored session at a given `(series, occurrenceDate)` - whether `SCHEDULED`, `HELD`, `CANCELLED`, or `SKIPPED` - means no virtual occurrence is projected for that slot.
- **A place is inherited entire, or not at all.** A session meets in its own place when it names any part of one, and in its series' standing place otherwise.
  Per-field inheritance is refused deliberately: an occurrence that replaced only the link would resolve to the new room beside the series' old passcode, and a credential that outlives the room it belonged to is worse than no credential at all.
  The accepted cost is that a genuinely hybrid week retypes the link beside its new location.
  Clearing a field returns the occurrence to inheritance rather than recording an emptiness of its own, so "the usual room" and "no room" stay different answers.
- **Only the way in is an address.** The join link is refused unless it is one, because it is handed on verbatim to somewhere a person clicks and to the join button a subscriber's calendar draws.
  The location and the joining details assert no format at all, because a room number, a floor, a street and a dial-in block share no shape worth asserting; they are bounded in length so an over-long value is refused rather than quietly truncated, and they are never rendered as a link anywhere, so neither can carry a scheme.
- **An occurrence either has an hour or plainly has none.** Whether anybody chose a time is a fact the session states, never something read back out of an instant that happens to look like midnight.
  Every reader therefore answers the same way - the schedule, the session's own page, and a subscriber's calendar alike - so no session anywhere renders a clock time no organizer ever set.
  A projected occurrence answers exactly as the session it would become on being touched, which is what keeps a ghost and its real session reading identically.
- **A typed time means the community's clock, and the composition happens once.** A civil date and a wall-clock time become an instant in one place, in the zone that governs them.
  For an occurrence of a series that zone is the series' own, and a zone stated by the caller is ignored, so nobody can reschedule a community's session into a zone the community did not choose.
  A session belonging to no series falls back to the zone the caller states.
  The zone is an input to the projection rather than a second way of writing a time: a recurrence is a civil-time rule, not a moment, so freezing "18:00 Zurich" into an instant once would put the community an hour out every winter.
- **A session owns its structure once stamped.** Materialization copies the series' default structure onto the session (a one-off takes the structure chosen at creation); from then on the two are independent - editing a series' default shapes *future* sessions only, and editing a session's own sections touches only that session.
- **A session is named by what is on it, then by what it was called.** A session routinely carries no title of its own - a series occurrence is identified by its series and its date - so it takes the name of the first talk on its agenda, falling back to its own title only when nothing on it is named.
  One rule, applied everywhere a session is named: a session called one thing on its own page and another in the message linking to that page is the same session wearing two names, which is a defect rather than a variation.
- **A session is held because an organizer said so, not because its date has passed.** `HELD` is asserted, not derived: a session whose scheduled time has come and gone stays `SCHEDULED`, awaiting close, until someone answers whether it happened.
  A session can only be closed once its own date has passed, and only once.
  Answering "no" is not a separate outcome from cancelling - a session cancelled after the fact and one cancelled before it was ever due are the same state, distinguished only by whether the answer came before or after the date, which is enough to tell "called off in advance" apart from "nobody ever said".
  Once a session is confirmed held, it can no longer be cancelled.
- **Every member-facing message a session sends is a decision, not an arrival.** Both the reminder and the wrap-up exist as a stored instant somebody is answerable for, and no instant at all means the message will not be sent - a real answer, not an absent one.
  This is what makes their state reportable: a derived instant can only ever express that a moment arrived, never that somebody chose it.
- **Rescheduling moves an intent nobody touched and preserves one somebody chose.** A session that moves takes its reminder with it, unless an organizer had set that reminder themselves, in which case their choice stands.
  The two are told apart by whether the stored instant is still exactly what the community's lead time would have produced.
  The consequence is deliberate: an organizer who explicitly said "no reminder for this one" never has that reversed by somebody else moving the session, because turning a silenced message back on is the one direction this must not fail in.
- **A past session is a record by default, not by decree.** A held session's shape can still be corrected: the talk that happened but nobody wrote down can be added, a title fixed, a section reshaped.
  What protects history is not a refusal but an explicit act: the session reads as a closed record until whoever may edit its structure deliberately opens it for editing.
  So nothing is rewritten by reflex, and nothing true is unsayable.
  Cancelled and skipped sessions stay closed.
- **A section is removed only when empty.** A section that still holds slots cannot be removed; its content must be cleared first, so no contribution is silently discarded by a structure change.
- **A slot records who presented it, which is not always who added it.** Volunteering ("I will present this") and recording ("these people presented this") are different acts.
  The second is what lets a session be reconstructed faithfully, whether it is being corrected after the fact or carried in from the tool a community used before axonia.
  A presenter named this way must resolve to exactly one person in the organization, members of the community first, and being credited makes nobody a member; a name that matches nobody, or several people, attributes the slot to nobody and says so, because crediting the wrong person is worse than crediting no one.
- **A talk has a subject: the topic's, or its own, never both.** A slot filled from a backlog topic takes its subject from that topic and keeps reading it there, so re-tagging the topic re-states what the talk is about.
  A slot with no topic says for itself what it is about.
  Supplying both a topic and tags is refused rather than silently resolved in favour of one: two subjects and no rule for choosing between them is a caller's mistake, and discarding one of them is how the wrong thing gets learned about who knows what.
  A talk may also have no subject at all, which is simply a talk that tells the community nothing beyond having happened.
- **A topic names its proposer, and a proposer nobody can place refuses the write.** Proposing in somebody else's name is an **organizer's** act, never a plain member's: a proposal is a claim about what a colleague wanted, and no member gets to make it on their behalf.
  Unlike a talk, which may honestly have been given by nobody the community can name, a proposal nobody made does not exist - so a proposer reference that matches nobody, or several people, is refused outright rather than falling back to the caller.
  That fallback is precisely the failure the rule exists to prevent: it would let an organizer carrying two years of backlog in quietly accumulate everybody else's offers as their own, and it would look exactly like success.
- **Closed sessions are read-only.** A cancelled session accepts no new slots and no attendance.
- **One going signal per member per session**, and **one vote per member per topic**.
- **A held session's presenters are always part of its recorded audience.** Every reading counts and names them, including a presenter named on the agenda after the audience was recorded, so the session page, the follow-up, a member's attended sessions and the health signals always agree.
  A presenter named after the recording leaves the audience again if taken off the agenda; one already a presenter when the audience was recorded stays in it, as saved.
- **Only a held session has an audience.** A held session can be neither cancelled, skipped nor deleted, so an audience is removed only when its Organization or its person is.
- **Writing an audience replaces it.** People and guests are set together, and a follow-up that carries no audience leaves it as it is.
- **Only people added by a write must resolve.** An agent's references that do not resolve to exactly one person store nothing and are listed back, so they can be retried as guests.
- **Presence and intent never mix.** The audience is recorded only by an organizer or an agent acting for one, never by a member for themselves, and it does not change who may give session feedback.
- **The audience is personal data the organizer records.** It is shown only as described above, never in the wrap-up mail, the roundup or to management, and never ranked or rated per person; erasing a person anonymises their presence, it still counts as one in the audience.
- **A topic belongs to one community** and can only back a slot in that community; holding the session that carries it marks it done.
- **A topic's kind is its speakers.** No speakers is a request and at least one is an offer; there is no separate kind to drift out of step with them, and the creator is never overwritten by a speaker.
- **A scheduled topic's speakers are its slot's presenters.** Pulling a topic into a session adds its speakers to the slot's presenters and never removes one; sent back, it keeps whoever was presenting, never an erased member.
- **A topic's status tracks its slot.** Pulling a topic into a slot schedules it; if it then loses that slot - the slot is removed, its topic detached, or the carrying session cancelled - it returns to the backlog as `PROPOSED`, unless it was already marked done.
  A wanted request is never silently lost.
- **Holding a session settles its talks, never its action items.** Holding a session marks its requests and offers `DONE` - the talk happened - and does nothing to an action item's state, because an action item never occupied a slot to begin with.
- **A checkpoint pass decides only what it owes.** Recording a session's follow-up applies one outcome per open item pinned to it, refusing a repeated item within the same pass.
  `DONE` closes the item and credits its assignee through the same route an explicit close uses, so the two paths cannot diverge; `CARRIED` unpins it so it floats to whichever session comes next and its carry count goes up; `DROPPED` settles it with no credit.
  Either `DONE` route is authorized the same way - the assignee, or a member who may manage topics - never the stricter schedule-editing rule, so an owner can always answer for their own work without rights to edit the session that asks.
  Closing publishes the credit event that reaches [[docs/product/expertise]].
- **A checkpoint pins only once its session can actually answer for it.** The moment a session is confirmed held, every open, unpinned item raised before that session's own date pins to it, giving its follow-up pass a fixed list rather than a moving target.
  An item raised after that session already happened but before an organizer closed it was never waiting on it, and stays unpinned, floating to whichever session comes next instead.
  A session that will never answer anything - cancelled, or skipped in advance - clears every pin it was holding so each item floats again; unskipping never restores one, since the item may have floated on to a session moved in between.
- **A published schedule carries the place and withholds the way in.** A subscriber's calendar entry names where a session meets and offers its join link as the entry's conference address, but the joining details are never written into it: the entry points at the session's own page instead.
  A feed address is an unauthenticated bearer token that sits in a subscriber's calendar store indefinitely, so a passcode published into it would outlive every reset the product can perform.
  The cost is real and accepted: somebody dialling in from a phone opens the session page to read the number.
  An untimed occurrence is published as an all-day entry rather than as a fabricated hour, on the date it falls on in its series' zone.
- **A subscription is one member's, and a reset means a reset.** There is one feed per member per community, so a leak exposes one community rather than everything the person belongs to, and a member whose calendar has grown crowded can drop one rhythm without dropping the rest.
  The URL is the credential, since no calendar client can authenticate; it is never stored in a form anybody could read back, so a copy of the data yields no working feed.
  Resetting mints a new URL and invalidates the old one everywhere it was ever pasted, which is what a reset has to mean for this to be recoverable at all.
- **A session is a memory once its time has passed, and shown once.** Only a cancelled or skipped session is never remembered; a running session stays upcoming until its own window ends, so no session appears as both.
- **Only the room answers, and only while it remembers.** Feedback is given by a current member of the session's community or by one of its presenters, on a held session, while its window is open; anyone else, or a closed window, is refused.
  The reading is about the whole session, which carries several talks, so a speaker's view of it counts like any other.
- **Feedback is read only as an aggregate of enough answers.** No surface, export or read path returns another person's answer: a member reads their own, and everybody else reads only a revealed session's averages, which the reading itself refuses below three answers.
  An Organization's whole export carries no session feedback at all.
  Because a revealed result is fixed once its window has closed, no two readings can ever be differenced down to one person's answer.
  Erasing a member keeps their answers in a revealed result without their name, as for loves and attendance, so the result never moves after the fact.
- **A session's result has one origin.** Live and imported answers never mix: a session with an open window, or with any member answer, refuses an import, and a session holding an import accepts no member answers.
  An imported session is history, so it is read as soon as it holds three answers, and never below.
- **Traces are counted inside the organization.** Loves and captured artifacts counted toward a memory are those of the organization the reader acts in; another organization's never count.
- **Everything is tenant-scoped** - no session, series, slot, topic, vote, audience, or attendance ever leaks across tenants.

## Boundaries

This context owns the *organizing loop*: the cadence, the session structure and its slots, the topic backlog, the going signal, and the audience of a held session.
It deliberately does **not** own:

- **Recognition** - appreciating a talk belongs to [[docs/product/participation-and-recognition]].
  Events exposes a presented talk, and who its presenters currently are, as one appreciable contribution; the appreciation itself, and how it credits each presenter, live over there.
- **Who knows what** - this context owns what a talk is *about* and who gave it, and publishes both; closing an **action item** publishes the same kind of credit for its assignee.
  It does not own the map of demonstrated practice built from them: tiers, evidence, the canonical-tag vocabulary, and a member's control over how they appear all belong to [[docs/product/expertise]], which reads what happens here.
  How a *closed action item* weighs into that map is deliberately unsettled: the signal reaches the graph and shows as recent evidence, but it earns no summary count and does not lift a member's tier yet, and whether closed operational work appears on the [[docs/product/participation-and-recognition]] My-Impact profile is a still-open product decision.
  The vocabulary is the one thing that travels the other way: a curator there can rename or retire a tag, and the tags on these topics and talks change with it.
  Events decides what a talk is *about*; the community decides what that thing is *called*.
  A tag is stored in one normalized form - the same form the library and the graph hold - so a subject has one name across the product rather than one spelling per context.
- **What a community talks about over time** - this context publishes a community's **talk history**: its held and scheduled sessions, earliest first, with the tags of each talk and no person.
  A place nobody took is not a talk: before a session is held a talk needs a presenter, and afterwards a title or a topic is enough, because a talk carried in from elsewhere may not say who gave it.
  Sorting those talks into subjects belongs to [[docs/product/expertise]], and showing sessions held per month across an organization to [[docs/product/communities-and-membership]].
- **Who may participate** - membership, roles, and the **contribution policy** live in [[docs/product/communities-and-membership]]; events reads them only through a read-only port (`isOrganizer`, `isMember`, `contributionPolicy`) - never the internals.
  Destructive and governance actions remain organizer-only regardless of policy; the three configurable axes control only the contribution actions.
- **The knowledge artifact** - a held session keeps only a *link* to a recording and a closing note; capturing a rich, searchable record (and "save to library") is the [[docs/product/knowledge-capture-and-discovery]] context.
  The event page also *displays* those artifacts per filled talk - in both its scheduling and held phases - but only composes the view; it owns no artifacts, and the attachment lifecycle belongs entirely to Knowledge.
- **What the room's answers mean** - Events owns session feedback and decides who may give it, when it is revealed, and what a revealed session's averages are; reading those answers across a window as a community's *learning* belongs to [[docs/product/community-health-and-value]], which reads only the aggregate of revealed sessions and never a single answer.
  Feedback is deliberately not appreciation: it credits nobody, reaches nothing in [[docs/product/participation-and-recognition]], and appears on nobody's My impact.
- **What a memory carries** - the counts of loves and captured artifacts shown on a memory are asked of [[docs/product/participation-and-recognition]] and [[docs/product/knowledge-capture-and-discovery]] respectively; Events only composes them beside the session and owns neither the appreciation nor the artifact.
- **Saving a session for later** - a member can privately *bookmark* a session (upcoming or past) to return to it, but that saved-item relationship and the personal library it lives in are owned by the [[docs/product/bookmarks]] context.
  The Schedule's **Saved** view, beside the timeline and calendar, only hosts that list for the community at hand.
  Events simply lets that context read a session's summary through a read-only seam; it does not know a session is saveable and stores no bookmark data.
- **A session-level facilitator** - a session can name one, and it is who the awaiting-close nudge reaches alongside the community's organizers, but the role carries no governance rights of its own: session governance still rests with organizers.
- **Re-editing a series' default structure after it starts** - the default is set when a series is created and still governs every future occurrence, but there is no dedicated series-management surface to revise it afterward; that is a follow-up.
  The per-session structure editor covers the immediate need to reshape an individual upcoming session.
- **Reaching a member outside the app** - Events knows *who* should hear about a session and *what* to tell them, and assembles the facts an upcoming notice, a wrap-up or a nudge is built from - the sending community's own identity, the talks with what each is about (a short description, tags and links), the recording's duration, the next session as a dated chip, how long it runs and who is giving it, how much of the agenda nobody has claimed, the session's own resources alongside each talk's, its action points with their assignee and due date, the day its feedback window closes while that window is still open, and, for a nudge, which of the two overdue points produced it - but it owns none of the delivery: consent, the outbox, rendering, and sending all belong to [[docs/product/communication]], which Events depends on and knows nothing about in reverse.
  A member's calendar is reached differently, and deliberately: not by anything the product sends but by a feed the member subscribes to, which Events owns end to end and which the mail spine knows nothing about.
  A member who both subscribes and reads their mail therefore holds one session from one source, never the same hour twice from two that cannot see each other.
- **Provisioning the room** - a place is what an organizer records, never something the product creates.
  No conferencing room is booked here, no meeting is written into anybody's calendar, and no grant to do either is held: the subscription feed is read *by* a member's calendar rather than written *into* it, which is what lets it reach organizations that would never hand a calendar write scope to a vendor.
- **Identity and tenancy** - the acting user and active tenant enter through the same `CurrentUser` / `TenantContext` seams the community context uses, now backed by real authentication owned by [[docs/product/identity]]; only tenant data *isolation* remains deferred.
