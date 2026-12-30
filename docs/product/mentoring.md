# Product: Mentoring

- **Status:** Live - an organizer switches mentoring on for a community, members open one or both doors, either side proposes a pairing, the community sees who mentors whom while a pairing is ongoing and who its mentors are, today's and past ones, the pair keeps one private journal of topics and meetings, and once the pairing ends the mentee can send the mentor a postcard
- **Context:** `dev.axonia.mentoring` (backend) · `src/features/mentoring` (frontend)
- **Roadmap:** [[docs/roadmap/0104-a-mentor-who-stays]]
- **Decision:** [[docs/adr/0060-mentoring-is-its-own-bounded-context-and-a-journal-is-private-to-two-people]] · [[docs/adr/0059-willingness-is-shown-and-never-ranked-as-evidence]] · [[docs/adr/0061-a-name-is-read-only-through-a-declared-pattern]] · [[docs/adr/0062-an-ongoing-pairing-is-seen-by-its-community]] · [[docs/adr/0063-a-mentor-is-listed-among-the-mentors-and-a-mentee-never-is]]
- **Updated:** 2026-11-24

## Purpose

axonia knows who can be asked about an area and who wants to learn one, and both stop at a name.
Mentoring is the same two people meeting for months, working through a sequence of topics.
This context holds that relationship.
A **Member** who wants a mentor finds one willing to stay, a mentor finds someone to take on, and the two keep one shared journal that tells the story of the pairing: the topics they walk through, the meetings they held and the ones they plan.
When the pairing ends and the mentee wishes, they send the mentor a few words as a postcard, which reaches the mentor's My impact and nobody else.
The fact of a pairing is seen by the community; everything inside it is private to the two.
It is deliberately small: it is not a programme a leader runs, and nothing in it is scored.

## Ubiquitous language

- **Mentoring community** - a community whose organizers have switched mentoring on.
  Any kind (Guild, Chapter, Community of Practice) can be one.
- **Mentor** - a member of a mentoring community who is taking mentees.
- **Mentee** - a member of a mentoring community who is looking for a mentor.
- **Can mentor on** - the areas a member has declared open to questions in that community, read in mentoring words.
- **Wants to grow in** - the member's learning intents in that community, read in mentoring words.
- **Availability** - a member's own statement, in one mentoring community, of whether they are taking mentees, looking for a mentor, both, or neither for now.
  A mentor may add how many mentees they take at most, up to 10.
  It is off until the member sets it.
- **Door** - one side of availability on the Mentoring page, **Taking mentees** or **Looking for a mentor**, showing what the member brings through it.
- **Guided start** - the three steps (areas, switch on, propose) a member sees instead of the doors before taking any part in a community's mentoring.
- **Proposal** - one member's invitation to another to form a pairing, carrying topics and a short message.
  Either a mentee or a mentor can send one.
- **Shown** - a pairing's visibility when the community sees it on the Mentoring page; every pairing from a proposal sent since the change starts here.
- **Asking** - a pairing's visibility while it is not shown yet and its two people are asked; each has said yes or not yet.
  Every pairing from before the change, and from an older proposal, starts here.
- **Private** - a pairing's visibility once either person chose Keep private: not shown, for good.
- **Pairing** - one mentor and one mentee in one mentoring community, from the day a proposal is accepted until either of them ends it.
- **Journal** - the pairing's shared record: its trail, its board, its logbook and, once ended, its finale.
- **Topic** - a short phrase in the pair's own words, optionally linked to an area of the community's vocabulary, with a state: To do, In progress or Done.
- **Trail** - the top of a journal: its topics as stops along a path, done ones flagged, with the two people standing where they are and the notes as footprints behind them.
- **Board** - the journal's topics as stickers in three columns, To do, In progress and Done, in an order the pair keeps.
- **Pointer** - a link held by a topic or a note to a session or an artifact in the organization, or to an outside address.
- **Note** - an entry by either person about one meeting, naming the day of that meeting and, if the author wishes, the topics it touched.
- **Meeting** - a day the pair met, known by the notes written about it.
- **Planned meeting** - a day the pair plans to meet, with up to five topics of its board, planned by either person.
  It is a plan, not a calendar entry: no time, place or invitation.
- **Held** - a planned meeting while a note of the pairing, by either person, names its day; it then reads as an ordinary meeting.
  Held is read from the notes, never stored: a meeting whose only note is removed or moved to another day comes back as passed and owed notes, or as upcoming.
- **Upcoming** - a planned meeting not held whose day is today or later.
- **Passed** - a planned meeting not held whose day is before today; it is **owed notes** until a note names its day or someone removes it.
- **Next meeting** - the planned meeting a glance leads with: the earliest passed one owed notes, else the soonest upcoming one.
- **Logbook** - the journal's meetings split at a **Today** marker: the upcoming planned meetings above it, the passed ones owed notes and the held meetings below, newest first, each held one showing the mentor's notes beside the mentee's.
- **Listed among the mentors** - a member's own switch, per community, with three states: Default, On and Off.
  Default and On list the mentor through a Shown pairing; an ended pairing that was never Shown lists them only on On.
- **Mentoring now** - a listed mentor with an ongoing counting pairing.
- **Mentored here** - a listed mentor whose counting pairings have all ended.
- **Finale** - what an ended pairing shows at the end of its trail: the final flag, its dates, and the topics done, meetings and notes.
- **Words** - what a mentee writes to their mentor about the pairing: at most one piece per pairing, which the mentee can change or take back.
- **Postcard** - the words as the mentee writes them, from the finale.
- **Envelope** - the words as the mentor receives them on My impact, sealed until the mentor opens them.
- **Not this time** - the neutral answer a sender receives when a proposal is declined, with no reason and no message.
- **Reopen** - the person who declined a proposal putting it back to open, within 30 days of declining.

## Capabilities

- An organizer can **switch mentoring on or off** for a community.
  Off, the mentoring page disappears and new proposals are refused; existing pairings carry on and nothing is deleted.
- A member can **open the doors**, Taking mentees and Looking for a mentor, with an optional limit on mentees, in each mentoring community they belong to.
  Each switch and each change of the limit takes effect at once.
  Each door shows the areas the member brings through it, and with none, points to My expertise or Learning to add some.
- A member who has not yet switched anything on and has no proposal or pairing in the community is **guided to start**: add areas, switch a door on, then propose.
- A member of a mentoring community sees its **Mentoring page**: the doors or the guided start, then the mentors with what they can mentor on and the mentees with what they want to grow in, each in order of name, with an *Ask for mentoring* action on a mentor's card and *Offer mentoring* on a mentee's.
  The mentors are listed to a member looking for a mentor, and the mentees to a member taking mentees; the other side says only why it is closed and how many people are in it.
  Areas show in one stable colour per area, and an area the viewer shares is marked and counted on the card, never used to order anyone.
  A mentor at their limit reads as not taking mentees, without the limit being shown.
  Someone with an open proposal reads as *Proposal sent* when the member sent it, and offers *Answer proposal*, leading to My mentoring, when they received it.
  Someone who declined the member's proposal shows last, faded and without an action, with the day proposals open again.
- The Mentoring page has two tabs: **Find**, holding the doors or the guided start and both lists, and **Who's helping whom**, holding the ongoing pairs.
  Find opens by default, and *?view=pairs* opens the other tab directly.
- A member sees **Who's helping whom**: every ongoing, shown pairing of the community as a mentor, a mentee and the month it began (with the year when not this year), by mentor name then mentee name.
  Its tab carries the number of shown pairings, and reads *No ongoing pairing.* when there is none.
  It stays for a member with both doors off, in the guided start and in an archived community, and shows nothing of any journal.
- A member can **propose a pairing** to someone listed on the other side, naming at least one topic and carrying a short message.
- The receiver can **accept or decline**.
  Accepting starts the pairing today with the proposal's topics as its first topics, in To do; declining tells the sender *not this time*, under the proposal's first topic.
- The person who declined can **reopen** the proposal for 30 days, from My mentoring or by undoing the decline right away.
  It is open again with a fresh 30 days to be answered, and the sender is told it was reopened.
  Accepting it is still a separate step.
- A member sees **My mentoring** across every community.
  A proposal received and still open arrives as a sealed letter to accept or decline; every other proposal is a quiet slip, with the days left before a sent one lapses.
  Ongoing pairings are grouped under **My mentors** and **My mentees**, each a strip of its trail showing the next meeting and how many more are planned, the topic in progress and how far the pair has come, soonest meeting first with a passed one owed notes leading, and opening its journal.
  Ended pairings stand as **Summits**, one per partner and role, stacked when the same pair walked more than once.
  It appears in the navigation once the member sits in a mentoring community or has a proposal or pairing of any state, which the app asks with one small read that carries nothing else.
- Either person can **read the pairing at a glance** on the trail: the topics reached, the meetings, the notes of each person, the links shared and the next meeting with how many more are planned, and dive from any stop into its topic on the board.
  A topic an upcoming meeting names shows that meeting's short day on its stop and its sticker, the soonest when several do.
- Either person can **move topics on the board** between To do, In progress and Done, and reorder them, by dragging or with a three-way switch on each sticker.
  Reaching Done stamps the sticker with a short celebration for the person who moved it.
  Either person can also add, rename, relink and remove topics and add pointers.
- Either person can **write notes in the logbook**, each about a meeting day from the pairing's first day to today, naming the topics it touched.
  The Today marker holds *Write a note*, dated today, with the topics of a meeting planned for today already ticked.
  A meeting with no note from one person invites that person to add theirs.
  A note is changed or removed only by its author.
- Either person can **plan several meetings** ahead, each a day with the board topics it means to cover, and move, re-topic or remove an upcoming one.
  The soonest upcoming meeting stands as the next meeting above the Today marker, the later ones as slim rows under *Then*.
  Planning or moving a meeting tells the partner; changing only its topics or removing it tells nobody.
  Both people are reminded of each upcoming meeting the day before, by mail and in the panel.
- A **passed meeting owed notes** shows below the Today marker with a *Passed* tag, its topics and who planned it.
  Either person can add a note for it, dated that day with its topics ticked, or remove it when it did not happen; its day and topics no longer change.
- Both people of an **Asking** pairing that is ongoing are asked at the top of the journal, *Show this pairing on the Mentoring page?*, and answer **Show it** or **Keep private**.
  A person who said yes sees *Waiting for* their partner and can **Change my mind** until the partner answers.
  The proposal dialog and the letter say that an accepted pairing shows on the Mentoring page.
- Either person can **end the pairing** at any time without giving a reason; the other is told.
  The journal then closes on its finale.
- A mentee can **send a postcard** to their mentor once the pairing has ended, and up to a year after, and change or take it back at any time.
  The postcard and the finale greet the partner by given name when the organization's name pattern yields one, else by the full name.
  A mentee who ends the pairing is offered the postcard right away and may leave it for later; a mentee whose mentor ended it is invited by the ending notice.
- A mentor sees **words from their mentees** on My impact as envelopes, beside appreciation, under the community, the mentee's name and the pairing's dates.
  An envelope opens once, and stays open until the words change.
- A member sees **Other mentors here** in the Taking mentees door on the Find tab: up to five overlapping faces with a hover card, a remainder, and *See all*, a paginated list of every listed mentor of the community.
  Each reads Mentoring now or Mentored here, Mentoring now first, then by name; no mentee, pairing, date or count is shown, and the viewer is not listed to themselves.
  With nobody listed, the heading does not render.
- A mentor can **switch off being listed** among the mentors in their own Taking mentees door, and back on; it takes effect for every viewer at once.
- A mentor whose only reason to be listed is an ended pairing never Shown is **asked once**, by panel and mail and in the door, to Show or Keep private; no answer lists them only through Shown pairings.
- A mentor listed by default is **told once**, in the panel, that they are listed and where to switch it off; a proposal says it before anyone accepts.

## Model & rules

- **An ongoing pairing is seen by its community; its journal is private to its two people.**
  A member of the community sees on the Mentoring page that a mentor mentors a mentee and since when, while the pairing is ongoing and Shown.
  Organizers and owners see the section only as members of the community.
  Agents see none of mentoring, the section included.
  The journal, its topics, notes, plan, finale and words are for the two only.
  The mentors of the community, current and past, may be listed; a mentee, an ended pairing, any pairing history and any count of pairings per person appear nowhere.
- **A pairing is shown only as agreed.**
  A pairing from a proposal sent since the change is Shown from its first day.
  A pairing from before it, or from an older proposal, is Asking: Shown once both say yes, Private for good as soon as either says Keep private.
  Shown and Private are final, only an ongoing pairing can be answered, and a pairing with a side cleared by erasure is never listed.
- **Only members are listed, and only when they said so or their mentoring was already shown.**
  A non-member and an anonymous Hub preview see no mentoring page.
  Joining lists nobody, and the doors list only who opened them.
  A mentor of a Shown pairing, ongoing or ended, is listed among the mentors by default and can switch it off; a mentor whose pairings ended never shown is listed only after saying Show.
  A mentee is never listed.
- **Willingness is shown and never ranked.**
  Mentors and mentees appear in order of name, with no level, no count of past mentees and no ordering by how much anyone mentors.
- **Proposals limit themselves per pair of people.**
  Two people hold at most one open proposal between them at a time, whoever is mentor.
  A proposal unanswered for 30 days lapses quietly.
  After a decline, its sender waits 30 days before proposing to that person again, in any role; the person who declined may propose at any time, which lifts the wait.
- **A decline can be taken back.**
  Only the person who declined reopens, within 30 days, and only while proposing would still be allowed: no other open proposal or ongoing pairing between the two, both still members, and mentoring on.
  The declined proposal must also still be the newest between the two, with no pairing of theirs started since the decline, so a later decline or pairing is never undone by reopening an older one.
- **Two people have at most one ongoing pairing in a community.**
  A member can have any number of pairings, as mentor in some and mentee in others.
  A mentor at their limit of ongoing pairings is not offered new proposals.
- **A pairing outlives its community's mentoring.**
  A switched-off or archived community refuses new proposals only; its pairings and journals keep working.
- **A pairing ends once.**
  By choice, by one of them leaving the community, or by being no longer an active member of the organization; the other is told, except when the cause is erasure.
  An ended pairing stays readable to both, frozen, and starting again is a new proposal and a new pairing.
  A journal write racing the end is decided one at a time: it lands before the end, or it is refused.
  A person who left the community still reads their frozen journals and can still write words within the year.
- **A topic holds its current state and its place on the board, and no history, and belongs to the pair.**
  A new topic starts last in To do.
  The trail runs through the done topics first, then those in progress, then those to do, each in board order.
  Notes and words carry their author.
  A topic links only to the community's own vocabulary; a pointer can reach content in any community.
  A pointer to a session or an artifact opens it in the community it lives in today, whatever address was pasted.
  A pointer to something deleted reads as unavailable, and an outside address is shown and never fetched.
- **A journal has room, not pages.**
  A pairing holds at most 30 topics and 200 notes, and a topic or a note holds at most 10 pointers.
  A write past a cap is refused with *This journal is full. Remove something first.*, and concurrent writes are counted one at a time.
- **A plan is a short list of days.**
  A pairing plans at most one meeting a day and at most 12 upcoming meetings, each naming at most five topics of its own board.
  A meeting is planned or moved onto today or a later day, at most 366 days ahead.
  Who planned a meeting is whoever added it or last moved its day; a topic change keeps it.
  A topic removed from the board drops out of every meeting, and a topic moved to Done stays in its meetings.
- **A note moves the plan on.**
  A planned meeting is held as soon as a note names its day, today included, so the next one leads at once.
  Held is read from the notes each time: removing a meeting's only note, or moving it to another day, brings the meeting back as passed and owed notes, or as upcoming.
  A day that already has notes is never planned or moved onto, refused with *That day already has its notes.*
  A topic no longer on the board is refused with *A topic of this meeting is no longer on the board.*
  A held meeting leaves the plan and stays as the record of what was planned.
- **Each person's day is their own.**
  Today, a meeting day, upcoming and passed, and the day before a meeting are read in each person's own time zone, so each is reminded at 09:00 their time, whatever the partner's zone.
  A meeting planned or moved onto today or tomorrow is reminded of by nobody, a moved meeting is reminded of for its new day only, and a held or passed meeting never.
  When a rule reads today for the pairing rather than for a reader, it is the day of the person acting or the event is about, and UTC when none is known.
- **An ended pairing has no plan.**
  Ending removes its upcoming meetings in the day of whoever ended it, left or was deactivated, keeps the passed and held ones, and no reminder follows.
- **Nothing in the journal scores the two people.**
  The trail and the logbook show who wrote what, and never rank or compare how much either did.
- **Words belong to the end of a pairing.**
  New words wait for the pairing to end, and then can be written for a year.
  Words that already exist on an ongoing pairing stay readable to the mentor, and the mentee can still change them while it is ongoing and for the year after it ends.
  Nobody asks for words.
- **Words are felt, not scored.**
  They are never counted, summarised, ranked or shown to anybody but the mentor, and they reach no health reading and no expertise tier.
  The mentor is told once when words first arrive, and a change sends nothing.
  When the mentor opened them is kept, and changed words are sealed again for the mentor to open the new version.
  That instant is the mentor's own data: it is in the mentor's export, never in the mentee's.
- **Mentoring is personal data in three categories**: availability with the listing switch, pairings with their journals and visibility, and words.
  A member's export carries what they wrote and the words written to them, never the other person's notes.
  It lists the meetings they planned, with the day, the topics by name and when.
  The listing switch is exported with when it was asked and when its holder was told, per community.
  Erasing one person deletes their availability, their listing switch with its asked and told markers, every proposal they are on whether sent or received and in any state, the notes they wrote, and the words of every pairing they were on, including words written to them as a mentor.
  The upcoming meetings the erased person planned are removed, today read in UTC, and so is every meeting only their notes held.
  The erased person's answer to showing the pairing is cleared, and the partner's stays.
  On every other meeting they planned, who planned it is cleared and reads as *Deleted member*.
  The partner keeps the pairing with the erased person shown as a deleted member, and is sent no notice.
  The organization's own export includes all of it, because the employer is the data controller.

## Boundaries

- This context **owns availability, proposals, pairings, journals and words**, and the mentoring page and My mentoring that show them.
  The switch itself is a community setting held in [[docs/product/communities-and-membership]], which also says whether a person belongs and announces a member leaving.
- **Declarations and the vocabulary belong to [[docs/product/expertise]].**
  This context reads who is open on which area, ignoring the questions pause since mentoring availability is its own switch, while opt-out and hidden areas are still respected.
  A curator's merge or rename of an area reaches linked topics through the same tag seam, and deleting an area unlinks the topic and keeps its words.
- **Learning intents belong to [[docs/product/learning]].**
  This context reads who wants to grow in which area; neither of those contexts reads mentoring.
- **Words reach My impact by composition.**
  [[docs/product/participation-and-recognition]] shows them in a section of its page by calling this context's own read in the frontend, and its backend neither stores nor reads them.
- **Messages belong to [[docs/product/communication]].**
  A proposal is mailed under its own preference, and a meeting's reminder is mailed under its own preference, on by default, and shown in the panel.
  The one-time question about the mentors list is mailed under its own preference, on by default, and shown in the panel.
  A decline, a reopened proposal, a meeting planned or moved, an ending, arriving words and the one-time notice that a mentor is listed among the mentors appear in the notification panel only.
  A meeting planned or moved reads *Meeting planned by Aurélia* or *Meeting moved by Aurélia*, over its day and first topic; both share the message type the next meeting used, so preferences and history stay valid.
  Removing or moving a meeting withdraws its notice while it still waits, so the partner never hears of a meeting already gone.
  A person who moves their own meeting before its *Meeting planned* notice left sends a single *Meeting planned* for the new day; moving the partner's meeting, or a meeting already announced, sends *Meeting moved*.
  Planned and moved notices are owed only while the meeting is upcoming, and a reminder only while the meeting keeps that day by that very planning, so a meeting moved away and back is reminded of again.
  A notice leads with what happened, then names the other person and carries topics or a date at most, never a note, a message or words.
  A proposal names its sender in full, since it can come from anyone in the guild; every other notice greets the partner by the given name the organization's name patterns read, as in *Meeting planned by Aurélia*.
  Every notice opens in the community it came from: My mentoring there for a proposal, a decline or a reopening, and the pairing's journal there for the rest.
- **Deactivation belongs to [[docs/product/identity]],** which announces a member deactivated so that their pairings end.
- **Privacy belongs to [[docs/product/privacy]],** which holds the three categories.
- **Not in this context today**: scheduling or hosting the meeting in a calendar (a planned meeting is a day the pair keeps, not an event), recurring meetings, a free-text agenda, group mentoring, a coordinator who assigns pairs or reads a journal, automatic matching ([[docs/roadmap/0094-introductions-nobody-had-to-arrange]]), mentor levels, any summary or score of a person, any signal into community health, and agent tools.
