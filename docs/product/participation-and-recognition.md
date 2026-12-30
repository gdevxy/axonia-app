# Product: Participation & recognition

- **Status:** Live - two peer gestures on the same two things, a talk presented and an artifact captured.
  One-click **love** (a heart) credits every current contributor of the thing loved, is seen travelling to them, feeds the contributor's self-only **My impact** profile, and reaches the health context as a community-level aggregate.
  My impact replays the loves received since the member's last visit.
  **Reactions** are the second gesture and credit nobody: every member reacts with any standard emoji or with any custom reaction their organization has approved, and the organization curates that vocabulary through an approval queue.
- **Context:** `dev.axonia.recognition` (backend) · `src/features/recognition` (frontend)
- **Roadmap:** [[docs/roadmap/0004-participation-and-recognition]] · [[docs/roadmap/0017-my-impact-a-place-to-feel-appreciated]] · [[docs/roadmap/0065-the-words-a-hub-reacts-with]]
- **Decision:** [[docs/adr/0034-a-reaction-is-not-appreciation]]
- **Updated:** 2026-12-29

## Purpose

Most members of a Community of Practice stay peripheral, and the few who carry the
work go unseen - while the obvious fix (points, badges, leaderboards) backfires by
crowding out the intrinsic motivation engineers run on. This context exists to make
**genuine contribution visible and appreciated** in a way grounded in relatedness
and competence, *not* a score to optimise. It lets a Member acknowledge another
Member's specific contribution with a single gesture, and lets a contributor
privately see how their own contributions were received. It is deliberately the
**recognition** half of the motivation theme; *lowering the bar to contribute*
belongs to the sessions & sign-up work, not here.

It also owns the words a community reacts *with*.
A practice says things a heart cannot: that a talk was funny, that an artifact is the thing everyone kept getting wrong, that a proposal should ship.
Those belong to the community that says them, so a reaction is a gesture with no credit behind it, and the vocabulary of custom reactions is something each organization approves for itself.

## Ubiquitous language

- **Contribution** - an act worth recognising, owned by another context and referred
  to here only by reference: a **talk presented** (a slot within a session, however many
  members gave it together) or an **artifact captured**. Topics are *not* recognised
  here - their signal is the vote, owned by events.
- **Love** - one Member's one-click heart on a specific contribution, the thing itself,
  not one person's share of it.
  It carries no note; it is personal and toggleable - a Member gives it, and can take it back.
- **Credit** - who a love recognises: every *current* contributor of the loved thing,
  as the owning context names them today.
  Credit is read live, never frozen: a presenter who joins a talk later inherits the
  love it already drew, and one who steps off loses it.
- **Recognised contribution** - the record of a contribution that has drawn at least
  one love, holding a **snapshot** of what that contribution was when first loved (its
  title and when it happened). The snapshot keeps the *what*; the *who is credited*
  stays live with the owning context.
- **Reaction** - one Member's placement of a word on a contribution: either a standard
  emoji or one of the organization's approved custom reactions.
  It is a thing to feel rather than a thing to count, it credits nobody, and like a love
  it is one per member per word per contribution and stays until withdrawn.
- **Custom reaction** - a word an organization made its own: a name and an image,
  usable by every member of that organization once approved.
  It belongs to the organization, never to the member who proposed it, and never crosses
  an organization boundary.
- **Reaction proposal** - a custom reaction offered but not yet published.
  It is visible to its proposer and to whoever curates the vocabulary, usable by nobody
  including them, and becomes a custom reaction only when somebody accountable approves it.
  Declining one discards it; a rejection is not a record the product keeps.
- **Reaction vocabulary** - an organization's approved set, curated beside the other
  vocabularies it maintains, and bounded so the picker's first group stays readable.
- **My impact** - a Member's private profile of their *own* contributions and how each
  was appreciated: a personal standing, and each contribution shown with the
  appreciation it drew, linking back to the original session or artifact. It reads as
  recognition from people, never a score. Only the contributor can see it; there is no
  view of anyone else's, by design.
- **Sessions attended** - the held sessions whose recorded audience includes the Member, listed on My impact beside their contributions: community, session title and date, newest first, with a count.
  The audience is owned by [[docs/product/events]]; this is only the Member's own reading of it, for instance to write their own brag document.
  A presenter finds the sessions they presented here too, since presenters count as present.
- **Love trail** - the comet of hearts a love sends from the heart into each credited contributor's avatar, so the gesture is seen reaching the people it recognises.
- **Last visit** - the moment a Member last viewed their My impact in a community, kept per Member per community.
  It is personal data, and it is the line that separates new loves from the ones already seen.
- **New loves** - the loves a Member's contributions received from others since their last visit in that community, looked back no further than 30 days.
- **Replay** - My impact playing back the new loves on opening: trails leave each newly loved contribution and land in the Member's own avatar, the counts rise to their present value, and a short line says how many arrived.
  It is the love trail seen from the receiving side.
- **Appreciation** - how the My impact profile frames the loves a contribution drew:
  warm and human ("appreciated by N people"), grounded in relatedness rather than a
  running total to grow.

## Capabilities

- **Love a contribution.** A Member of a community gives a one-click heart to a
  presented talk or a captured artifact - no form, no note.
  The love is for the thing itself: a co-presented talk carries **one** heart, not one per presenter, and loving it appreciates everyone who gave it.
- **See the appreciation on own work.** Whoever gave a talk or captured an artifact, alone or together, sees its heart greyed out with the number others gave, and cannot press it.
  A love given before joining a talk can still be taken back.
- **See a love travel.** Giving a love sends a trail from the heart into the avatar of each credited contributor on screen, never into the giver's own.
  With no such avatar in view the heart bursts in place instead, and under reduced motion nothing flies at all.
- **Unlove.** A Member can take their love back; the contribution and everyone else's
  loves remain.
- **See loves in context.** Anyone viewing a presented talk or artifact sees how many
  members loved it and whether they themselves have.
- **React with a word.** Any Member of any organization places a standard emoji, or any
  reaction their organization has approved, in front of the heart on the same talk or artifact.
  A chip shows the reaction, with the word itself in its label and tooltip, and how many
  placed it once that is more than one; pressing a placed one again withdraws it.
  A contribution that has drawn more reactions than the row holds keeps the first eight and
  puts the rest behind one control that opens them, so a card's height stays its own.
  Reacting to one's own contribution is allowed, because there is no credit for it to flow to.
- **Reach for the right word.** The picker opens on the organization's own reactions under
  the organization's own name, then a common handful, then whatever this Member reached for
  lately, then the standard groups; search matches a custom reaction's name as well as a
  standard emoji's name.
  The heart is deliberately absent from the common handful: love is the gesture that credits,
  and a second one a chip away from it would be the split ADR-0034 exists to prevent.
- **Propose a word for the community.** Any Member offers a name and an image to their
  organization's vocabulary.
  The proposal states before the press that it joins the organization once an organizer
  approves it.
  Above the form sit whatever proposals that Member already has waiting, how many of the
  allowed ones are open, and a Withdraw on each, so the cap that refuses a fourth names
  the three holding it and taking one back frees the slot at once.
  Nothing is drawn there for a Member with nothing waiting.
- **Curate the vocabulary.** An organizer entitled to it clears the proposal queue,
  approving or declining each with the proposer in view, and removes a reaction from the
  approved set with its usage count and the organization's remaining headroom shown, so a
  removal is an informed one.
- **See your impact.** A Member opens a private profile - **My impact** - that gathers
  the contributions they're credited with, opens with a personal standing, frames how
  each was appreciated by peers, and links each one back to the session or artifact it
  came from. It is deliberately a mirror to feel appreciated in, not a scoreboard.
- **Catch up on what arrived.** Opening My impact replays the loves received since the last visit: each newly loved contribution sends trails into the Member's avatar, its count ticks up, it wears a "+N" mark, and a summary line follows ("N new loves since the last visit").
  When the last visit is older than 30 days, or there is none, only the last 30 days replay and the line says so ("N loves in the last 30 days").
  Contributions out of view take their new count without a trail, under reduced motion everything settles at once, and changing filters or sort never replays.
  Opening My impact is what moves the last visit forward, so a reload after a replay shows nothing new.
- **See the sessions you attended.** My impact carries a **Sessions attended** block with the count and the list, in the global view and in the per-community one, so presence is recognised beside what the Member contributed.
  It is a plain record of presence, never ranked, scored or compared, and only the Member sees it; it takes no part in the replay of new loves.
  A session whose audience was never recorded lists nobody, so the block reflects what organizers recorded rather than what happened.
- **Find your way through a growing body of work.** As a Member contributes more, the
  profile stays navigable: they can search their contributions by title or type, narrow
  to a single community or to one kind (talks vs. captured artifacts), keep only the ones
  that drew appreciation, and reorder by most recent, oldest, most loved, or title. The
  list loads incrementally rather than all at once. All of this filters the *list* only -
  the personal standing above it still reflects the Member's whole body of work, so the
  view scales without ever turning into a scoreboard.
- **See your impact inside one community.** On `/communities/:slug/me/impact` My impact shows that community's contributions alone.
  Its standing is read from them and names no count of communities, and the community filter is gone.
  `/me/impact` keeps spanning every community.
  Each view replays and advances the last visit only for the communities it covers.

## Model & rules

- **Recognition is peer-to-peer.** Anyone who is a member of the contribution's
  community can love; there is no organizer or leadership privilege in this context.
- **A love targets the contribution and credits all its current contributors.**
  Who is credited is read from the owning context at the moment it matters, so credit follows the talk's real presenters: joining late inherits, stepping off forfeits.
- **Recognition flows between people, never to oneself.** No contributor can love their own work, whether they made it alone or together.
  A love given before joining a talk stays, and never counts toward what the giver received.
  A contribution nobody made (an open slot) cannot be loved at all.
- **One love per Member per contribution** - re-loving is never a counter to inflate;
  it simply stays given until withdrawn.
- **One gesture per thing, and only one of them credits.**
  A love and a reaction may sit on the same talk or artifact, and the heart is the only one that recognises anybody: a reaction creates no recognised contribution, credits nobody, never reaches the health aggregate or an expertise tier, and never appears on My impact.
  That is a decision rather than an oversight, recorded in [[docs/adr/0034-a-reaction-is-not-appreciation]], and anything that counts, ranks or aggregates reactions reverses it rather than extending it.
  A topic's signal remains its **vote**, owned by events; neither gesture touches topics.
- **Reacting to one's own work is allowed, loving it is not.**
  The prohibition exists to stop self-appreciation, and a gesture that credits nobody cannot be self-appreciation under a different name.
- **A reaction is nobody's business but the reactor's.**
  How many members placed a word is shown; who placed which is stored nowhere and shown nowhere.
- **Member-uploaded imagery is never visible without an approval behind it.**
  A proposal is unusable by everyone, its proposer included, until it is approved.
  Somebody already trusted to curate the vocabulary publishes their own upload directly, because uploading it is itself the accountable act.
- **A vocabulary belongs to its organization and outlives its proposers.**
  An approved reaction stays when the member who proposed it leaves, because removing a hub's words over one departure charges the wrong party.
  Removing a reaction removes its placements: a reaction is a thing somebody said, and there is no other word to move it to.
- **Everybody uses the vocabulary, and everybody may propose to it.**
  Proposals are bounded per person and rate-limited, so one Member cannot fill a queue somebody else has to clear.
- **The personal view is private to its owner.** There is no surface, anywhere, that
  ranks Members against each other or shows one Member's standing to another - that
  absence is the core design safeguard, not an omission.
- **Appreciation is felt, not scored.** The My impact profile frames a contribution's
  loves as appreciation from real people and deliberately withholds any aggregate
  total - there is no single number to grow. Its standing counts the Member's *acts*
  (talks, artifacts) and the communities they reached, never a summed love count.
  The one count this context computes at all is a reaction's usage, on the curation
  surface alone, and it exists to make a deletion informed rather than to rank anything.
- **The replay reveals how many and where, never who.**
  It names which contributions drew new loves and how many, and no lover appears anywhere in it.
  A Member's own love on a shared talk never counts as a new love for them.
- **The last visit belongs to its Member and only moves forward.**
  Only the Member themselves advances it.
  It never moves backwards, and it is exported, erased and purged with the rest of the Member's personal data.
  A love withdrawn and given again arrives as new.
- **Recognition is member-facing; only the aggregate crosses outward.** The community's
  total love count is exposed to the health context as an anonymous aggregate; an
  individual's loves are never shown to Leadership and the private "how it landed" view
  stays its owner's alone. No reaction of any kind crosses that boundary.
- **What a contribution *was* is snapshotted; who it credits is not.** Editing or
  deleting the original session or artifact never rewrites the recognition record of
  what was appreciated (its title, when it happened).
  Who shares in that appreciation stays live with the owning context's current contributors - the one deliberate exception to the keepsake.
  A custom reaction carries no snapshot at all: a placement points at the vocabulary entry,
  so removing that entry takes its placements with it rather than leaving a keepsake behind.
- **Everything is scoped to one tenant and community** - loves never leak across either,
  and a reaction vocabulary is invisible from any other organization.

## Boundaries

This context owns **the peer gestures, the words a community reacts with, and the contributor's private reflection on the love they drew**.
It deliberately does **not** own:

- **The contributions themselves** - presented slots (within sessions) belong to
  [[docs/product/events]]; artifacts belong to
  [[docs/product/knowledge-capture-and-discovery]]. Recognition refers to them by an
  opaque reference and never reaches into those contexts.
- **The topic signal** - proposing and voting on topics live in
  [[docs/product/events]]; recognition has stepped back from topics entirely so the
  vote is their single, unambiguous gesture.
- **Who may participate** - membership and roles live in
  [[docs/product/communities-and-membership]]; recognition consults it only to confirm
  a lover is a member, and to resolve a community's public identity so a contribution
  can link back to where it happened.
- **The permissions that gate curation** - who may read the queue and who may approve are
  entries in the authorization catalog owned by [[docs/product/access]], available to hubs
  and enterprise Organizations alike because both curate their own words.
- **Aggregate health and value** - "is contribution spreading across the community?"
  is an organizer-facing, anonymised read owned by
  [[docs/product/community-health-and-value]], which *consumes* the love aggregate
  rather than originating it. It is deliberately fed by love alone.
- **Lowering the bar to contribute** - calls for talks, volunteering, and per-slot
  sign-up belong to the sessions & sign-up work in [[docs/product/events]], not here.
- **Gamification** - points, badges, levels, streaks, and leaderboards are out of
  scope by deliberate choice, not deferral. The note a love used to carry is retired
  here, parked as the natural seed for the deferred value-stories work; and a public
  "X loved Y" feed is a possible later step held back until the safe core proves itself.
- **Words from mentees appear on My impact by frontend composition.**
  [[docs/product/mentoring]] owns them and this context's backend neither stores nor reads them; they are never counted, summarised or ranked, and take no part in the replay of new loves.
