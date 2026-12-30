# Product: Community health & value

- **Status:** In progress - the live view is a per-community dashboard (viewable by organizers, by members where the community delegates it, and by anyone holding the organization-wide `health:read` permission): a one or two sentence summary as its headline, the window drawn as one figure under its four readings, then one question at a time, each carrying a **status**, one strong figure, its **findings** beside the evidence for them and, where the app has the means, the one action that helps.
  *Is it paying off* reads two things side by side: whether the Library's knowledge is reused, and, **in the room**, how much attendees say they learned and enjoyed.
  Retention/churn, qualitative value stories, and the sponsor rollup are later slices.
- **Context:** `dev.axonia.health` (backend) · `src/features/health` (frontend)
- **Roadmap:** [[docs/roadmap/0005-community-health-and-value]] · [[docs/roadmap/0018-deeper-community-health]] · [[docs/roadmap/0060-the-click-nobody-had-to-make]] · [[docs/roadmap/0103-how-the-hour-felt]]
- **Updated:** 2026-12-30

## Purpose

Leadership funds Communities of Practice with paid engineering hours and, at budget time, asks "what did we get for this?", and the Leader has nothing beyond anecdotes.
This context gives a community's organizers an honest, evidence-based read of the community's **vitality**, by *interpreting* signals the other contexts already produce.
It deliberately trades in **leading indicators**, never fabricated dollars, and its load-bearing signal measures the product's north star, **Distributed Community Ownership**: how few people the community's stage leans on.
It exists to let a Leader walk into a budget review with a credible picture, not a guessed ROI number.

## Ubiquitous language

- **Health snapshot** - the computed, point-in-time read of a community's vitality over a window; assembled on demand and persisted nowhere.
  A *panel* of independent readings, never a single composite score.
- **Window** - the rolling period a snapshot covers (30, 90 or 180 days, default 90), compared against the immediately prior window of equal length for trend.
- **The three questions** - the panels the dashboard answers, each gathering the evidence that bears on it and the findings that evidence supports: *who carries it* (how fragile is this?), *is it alive* (is anything actually happening?), and *is it paying off* (did anything the community produced get used?).
  They map onto the context's three readers - the Organizer, the Member and the Sponsor - which is why the same surface serves all of them without asking anyone to classify themselves first.
- **Status** - each question's state, a **level** and a **word** ("Shared stage", "On rhythm", "Saved, not confirmed").
  The level is one of **WORRY**, **WATCH**, **GOOD**, **GREAT**, or **QUIET** for "not enough to judge"; the word is what the reader sees, the level only colours it.
  A state, never a sentence and never a score.
- **Summary** - one or two plain sentences at the top of the page, composed deterministically from the three statuses and their headline facts ("Meeting about monthly, with 9 different speakers from 7 teams. Library knowledge is being opened but has not paid off yet.").
- **Talk** - one presenter credited on one slot of a past session in the window, dated by the session.
  Talks are what *carrying* a community means here: being on its stage.
- **Speaker** - a person who gave at least one talk in the window.
- **Speakers giving half the talks** - the smallest number of speakers whose talks together reach at least half of all talks; the headline fragility reading, low means fragile.
- **On stage** - the anonymous spread of talks across speakers, widest first.
- **Curation** *(behind the scenes)* - the organizing acts that keep a community's material in order: topics proposed and artifacts captured into the Library.
  Read separately from talks, so doing the admin is never mistaken for carrying the community; summarised as the number of curation acts and the share made by the top curator.
- **People involved** - the distinct people who did anything in the window: gave a talk, made a curation act, voted on a topic, or was **present** in a held session's recorded audience.
  Presence is dated by the session's start, not by when the audience was recorded, and "I'm going" no longer counts here nor towards engagement.
  A count, never a share of membership, since speakers and attendees need not have joined; it says how many of them are current members beside it.
- **Presence** - being in the recorded audience of a held session ("I was there"), the fact that people involved reads; the audience is owned by [[docs/product/events]].
  A held session whose audience was never recorded contributes no presence, and the *is it alive* panel says the audience was not recorded rather than reading as nobody came.
  For the same reason, fading momentum is not read from fewer people involved while a session held in the window has no recorded audience.
- **Interest** - a separate, secondary reading: the distinct people who said "I'm going" to a session in the window, dated by the session's start, with its trend.
  It is intent, worded "said they would go", and it is never blended into people involved, never weighted into a score and never compared person by person with presence.
- **Attended** - the seats filled at held sessions with a recorded audience: for each such session, the people in its audience plus its guests, summed over the sessions held in the window, dated by the session's start, with its trend.
  Guests are counted here and nowhere else in Health, since no account was matched to them.
  A person counts once per session they attended, so someone at three sessions fills three seats.
  It is distinct from people involved, which counts each person once in the window whatever they did; a session whose audience was never recorded fills no seat.
- **Engagement** - acts that show the community is *alive* (loves given), as opposed to talks, which show someone is *carrying* it.
- **Past session** - a session that is not cancelled and not skipped and whose time has passed, whether or not an organizer has closed it yet.
  It is wider than a **held session**, which only an organizer's answer makes one, in [[docs/product/events]] and everywhere else.
  Health counts past sessions, so its number can be higher than the sessions held shown on the lobby and beside the subjects.
- **Last session** - the most recent past session of the community, at any time; it tells a community that has never met from one that has gone quiet, and gives "days since the last session" when there is no past session in the window.
- **Next session** - the earliest upcoming session that is neither cancelled nor skipped, if any.
- **Occasion** - past sessions less than a day apart, read as one gathering (a double-header, a morning and an afternoon), so a zero-day gap never sets the rhythm.
- **Cadence** - the rhythm of past sessions over the window: on rhythm, slowing, stalled, or dormant, and worded for the reader as "About weekly", "About every 2 weeks", "About monthly" or "Every few months".
- **Typical gap** - the median number of days between occasions in the window.
- **Membership growth** - joins over the window and the net member-count trend.
  The dashboard words joins as **new members**, so they are never misread as people who came to a session.
- **Trend** - a reading's movement against the prior window, stated neutrally as "up from", "down from" or "same as before"; up is not always good, so the status, not the trend, does the judging.
- **Series** - the window's shape in twelve equal buckets whatever its length, drawn as one figure over real dates: talks, people involved and new members, with attended read out beside them.
  A series is a companion to a reading's value, never a replacement for it.
- **Cross-team reach** - how far across the org structure a community's *stage* is drawn from, read as the distinct **teams**, **departments** and **business units** of its speakers in the window ("teams on stage").
  The org-level companion to the speaker spread: reported as counts, never as unit names.
- **Coverage** - the share of speakers for whom an org-unit is synced; cross-team reach is honest about its own completeness, and reads **unavailable** when no directory is synced rather than a misleading zero.
- **Reuse** - whether captured knowledge is reached for, wanted, and used, read as three distinct readings, widest first.
  **Openings**: how often the community's artifacts were followed out to, a contributor's own opens excluded, read from [[docs/product/knowledge-capture-and-discovery]].
  **Demand**: how often artifacts were privately saved, a contributor's own saves excluded, read from [[docs/product/bookmarks]].
  **Applied value**: how many savers confirmed an artifact *helped*, read from the same place.
  Presented as an honest funnel from being reached for, through being wanted, to confirmed payoff, never conflating the three and never adding them together.
  *Reach* is not a synonym for openings here: this context already spends that word on cross-team reach, so the widest reading of the funnel keeps its own name.
- **In the room** - what attendees themselves say about the sessions in the window an organizer confirmed held: how much they **learned** and how much they **enjoyed** them, each as the average of every answer in a revealed session, on a 1 to 10 range.
  The answers are the session feedback of [[docs/product/events]], given in axonia or imported from the forms a community used before; only revealed sessions count, so a session held near the end of a window counts once its feedback window has closed.
  It is self-reported: evidence of perceived value, never proof of skill gained.
- **Learning** - the status of the room's reading, taken from the learned average alone.
- **Payoff** - the status *is it paying off* shows: whichever of reuse and learning reads stronger, because knowledge reused **or** people learning are both a community paying off.
- **Activity trace** - a community's raw signs of life over the last 90 days: how many sessions were held, artifacts added to the Library and members joined on each day, oldest first.
  A day is a rolling 24-hour span and the last one ends now, so "today" means the last 24 hours, not the calendar day.
  Only artifacts still active in the Library are counted, since archived ones are no longer visible to members.
  Counts only, nothing that names a member, and no reading of them: no status or finding is drawn from it.
  It is what the ambient field behind the community's hero card is drawn from, one light per act.
- **Diagnosis** - a synthesized, plain-language reading over the whole snapshot: an ordered list of **findings**, most pressing first.
  It is a spoken reading a Leader can repeat, deliberately **not** a single score, grade, or composite number.
  It is not a place on the page: each finding is stated under the question whose evidence supports it, beside that evidence.
- **Finding** - one line of the diagnosis, tagged a **strength**, a **risk**, or a **gap**.
  Findings name recognizable failure shapes, a stage or a Library that leans on one person, fading momentum, a drift toward a "social club" (busy but producing little), interest without confirmed payoff, narrow reach, each at the community level, never pointing at a person.
- **Next move** - the single action offered to a dormant community, stating what is true and the one thing that changes it.
  There is at most one on the page at a time, because two competing invitations are the same as none.

## Capabilities

- **Read a community's health at a glance.** An organizer, a member the community's management policy has granted the `canViewHealth` capability, or anyone holding the organization-wide `health:read` permission, member or not, opens a per-community dashboard that leads with a plain summary and the window's four readings: people involved with how many of them are members, past sessions, talks and new members.
  Speakers, the rhythm in words and Library openings stand under the question each one answers, and the *is it paying off* status is the combined payoff, so a community whose Library is quiet but whose sessions teach does not read "Nothing opened yet".
  Each figure carries its change against the previous window.
- **See the window's shape.** One figure draws the window over real dates: people involved swell above a line, past sessions are points on it at their dates with the next one ahead of today, their talks hang below and new members grow from the axis, each on a scale of its own.
  Each of the window's twelve buckets can be focused, hovered or touched to read its date range and its counts, in this order: talks, people involved, attended and new members.
  Attended is read in the tooltip only and is not drawn as a mark.
- **See who carries the stage.** *Who carries it* states how many speakers give half the talks and how many teams are on stage, and draws the talks as anonymous ribbons running from each speaker into one stage, the ribbons that reach half in the strong tone and the rest muted.
  When there were curation acts, a thin *behind the scenes* bar shows the top curator's share against everyone else's, so a community whose stage is shared but whose Library is kept by one person reads as exactly that.
  When an org directory is synced, reach counts teams, departments and business units of the speakers; with no directory it reads **unavailable**, and with partial sync it states its coverage.
- **See whether it is alive.** The *is it alive* panel states the typical gap between sessions and the next session (or that none is scheduled), or the days since the last session when there is none in the window, and draws the time between past sessions as arcs over their real dates, the last one still open up to the next session or to today, so a steady community reads as even arcs and a fading one as arcs that grow.
  New members and loves sit beside it with their trends.
  Below the presence figures, Interest states how many people said they would go, and Attended beside it states the seats filled, each with its trend.
  Where the window holds held sessions but none with a recorded audience, the panel says the audience was not recorded.
- **See whether knowledge is being reused.** The *is it paying off* panel holds two readings, **what happens to the Library** and **In the room**, one above the other.
  The Library block draws the reuse reading as an actual narrowing, widest first: how often the community's captured knowledge was opened, how much of it somebody thought worth saving, and how much of it people confirmed actually helped.
  Openings and saves each carry their own trend, because the question worth asking of the funnel is how they move relative to each other: knowledge opened far more often than it is saved is the ordinary, healthy shape, while "lots of interest, little confirmed payoff" is a real, speakable state.
- **Hear what the room said.** The In the room block states *Learned* and *Enjoyed*, each as its average to one decimal, drawn as the same row of ten rising bars members answer with, filled to the average, with its trend against the previous window ("up from 7.1").
  A quiet line beneath says how many answers across how many sessions it rests on.
  With no revealed session in the window it reads "No feedback yet", or "Too few answers to show" when sessions closed with too few answers to be read.
- **Do the one thing that helps.** Under a question stands one fact the app can help with: the next session while it has a free place; the past sessions still open, else that nothing is ahead; the recent held sessions that had a talk and left nothing in the Library.
  Everyone who may read the dashboard reads the fact, and its action is offered only to who may do it: any member takes a place or adds to the Library, an organizer closes a session, and an organizer or a member the contribution policy lets start a series schedules one.
  A member is asked for a talk when no place is free.
  A question with nothing to act on shows none, and a dormant community shows only its single next move, scheduling a session, to a reader who may schedule.
- **Read the diagnosis where its evidence is.** The community's strengths, risks and gaps are stated in plain language beside the evidence that produced them, so a Leader can *say out loud* what's good, fragile and missing, and never reads the same sentence twice.
- **Frame the window.** The organizer chooses 30, 90 or 180 days; every reading is compared with the immediately prior window of equal length.
- **See honest emptiness, and a way out of it.** A dormant community reads as exactly that and is offered the one action that changes it, stated as a moment rather than a defect.
  A brand-new community with its first session booked reads "Starting up", never "Stalled".
- **Feel the community is alive before reading anything.** The community home's hero card carries an ambient field of light, one rising mote per session held, Library addition or join in the last 90 days, today on the right, fresher acts brighter.
  It states nothing in words and ranks nothing; a quiet community shows a few lights and a dormant one only dust.

## Model & rules

- **A snapshot is a panel, never a score.** The readings are reported side by side and are never multiplied into one fabricated number, a grade, a percentage or a ring that fills up: that composite is the false precision this context exists to avoid.
- **Speaking carries a community; curation is read beside it.** Who carries it is read from talks alone.
  Proposing topics and filing artifacts are real work, but they are curation, and a person who does all of it is surfaced as *curation leans on one person*, never as the one person the community rests on.
- **People involved reads presence, not intent.** A person counts for a held session only when its recorded audience names them; the activity chart's people involved series follows the same definition.
- **Interest stays beside, never inside.** Health never blends signals into a weighted score, so "I'm going" is its own reading rather than a down-weighted part of people involved.
- **Existing numbers changed, on purpose.** Because attendance used to be read from "I'm going", every community's people involved, engagement credits and the findings built on them now read presence, and a community that has not recorded audiences reads lower than before.
- **People involved is never a share of members.** Speakers and attendees need not have joined, so dividing everyone who took part by formal membership would read over 100%; the count stands alone, with how many are members stated beside it.
- **Rhythm is read from past sessions, never from plans.** A community that meets through one-off sessions is read by its own rhythm, never as dormant for lacking a recurring series.
  The expected gap is the shortest cadence among live recurring series; with none, it is the typical gap between the window's own occasions.
  - **Dormant**: no past session in the window, no live series, and nothing scheduled.
  - **Stalled**: no past session in the window, but a live series exists or a session is scheduled.
  - **On rhythm**: with an expected gap, the typical gap and the days since the last session both stay within one and a half times it; with only one occasion and no series, the last session was within 45 days or the next one is within 45 days.
  - **Slowing**: anything else with at least one past session.
    It is about the time between sessions, never their number, so the page words it as long gaps and its headline names the gap.
- **Statuses are fixed rules, first match wins.** Each question's rules always reach a row.
  - *Who carries it*: fewer than 3 talks is **Too few talks** (QUIET); one speaker is **One voice** (WORRY); a top speaker with more than half the talks is **Leans on one** (WATCH); one or two speakers giving half is **Shared** (GOOD); three or more is **Shared stage** (GREAT).
    Exactly half is shared, not leaning.
  - *Is it alive*: **Dormant** (WORRY); stalled with no past session at all and one booked is **Starting up** (QUIET); otherwise stalled is **Stalled** (WORRY); **Slowing** (WATCH); on rhythm with people involved rising is **Picking up** (GREAT); otherwise **On rhythm** (GOOD).
  - *Reuse*, deepest first, since the three readings can coexist in any combination: 3 or more confirmed helpful is **Paying off** (GREAT); 1 or 2 is **Starting to pay off** (GOOD); saved with none confirmed is **Saved, not confirmed** (WATCH); opened with nothing saved is **No payoff yet** (QUIET); nothing opened is **Nothing opened yet** (QUIET).
  - *Learning*: fewer than 5 learned answers in the window is **Too few answers** (QUIET); a learned average of 8 or more is **Learning a lot** (GREAT); 6.5 or more is **Learning** (GOOD); otherwise **Little learned** (WATCH).
    The level is read from the average as shown, to one decimal, so the number and the pill never disagree.
  - *Is it paying off* shows whichever of reuse and learning reads stronger, ordered QUIET, WATCH, GOOD, GREAT, with that reading's word; a tie keeps reuse.
    The summary's payoff clause follows the same choice, naming learning ("Attendees report learning a lot.") when it is the reading shown.
- **The diagnosis is a reading, never a rating.** Findings are produced by fixed, evidence-based rules, deterministic, reproducible, unable to overclaim, never generated prose, and each fires only when the signals support it.

  | Finding | Kind | Fires when | Panel |
  |---|---|---|---|
  | Every talk came from one person | Risk | one speaker, at least 3 talks | Who carries it |
  | One speaker gave most of the talks | Risk | several speakers, the top one gave more than half, at least 3 talks | Who carries it |
  | Curation leans on one person | Risk | at least 5 curation acts, the top curator made at least 75% | Who carries it |
  | Every speaker comes from one team | Gap | reach available, several speakers, one team | Who carries it |
  | The stage is shared | Strength | three or more speakers give half the talks | Who carries it |
  | No past session and none scheduled | Risk | dormant | Is it alive |
  | Fewer sessions and fewer people | Risk | slowing or stalled (not starting up) and people involved down | Is it alive |
  | Engagement without talks or payoff | Gap | loves given, no talks, nothing confirmed helpful, not dormant | Is it alive |
  | Sessions keep a steady rhythm | Strength | on rhythm | Is it alive |
  | Saved, none confirmed helpful | Gap | saves and nothing confirmed helpful | Is it paying off |
  | Knowledge is being reused | Strength | at least one confirmed helpful | Is it paying off |
  | Sessions are enjoyed more than they teach | Gap | enjoyed average 7.5 or more, learned average below 6, at least 5 answers to each | Is it paying off |
  | Sessions are not landing | Gap | enjoyed average below 5, at least 5 enjoyed answers | Is it paying off |
  | Attendees report learning a lot | Strength | learned average 8 or more, at least 5 learned answers | Is it paying off |

  The thresholds of at least 3 talks and at least 5 curation acts stop a two-session community being called fragile on noise, and the floor of 5 answers does the same for the room.
  *Sessions are enjoyed more than they teach* is the self-reported face of the social-club drift the diagnosis already watches for.
  The pill and the finding share their boundaries, so they never disagree.
- **Every finding is stated exactly once.** A finding belongs to one panel, the one showing its evidence, so it *cannot* be said twice; a figure states evidence and a finding states the reading of it.
- **Two colour systems, never mixed.** Judgement lives only on status pills and finding icons, on a fixed worry-to-great scale that means the same in every community, and every pill carries its word so colour is never the only signal.
  Data lives only on charts and bars, in three tones of the community's own hue, and is never coloured to mean good or bad.
  A green community's bars are not praise and an amber one's are not a warning: the status says what the data means.
- **A series is only drawn where it would be true.** Talks, people involved, attended and joins are flows and can be bucketed honestly.
  The speaker spread has no series, because the same statistic over one bucket would render an ordinary sparse week as fragility; membership has no size series, because a departure leaves no trace; cross-team reach has none, being slow-moving and coverage-dependent.
- **Reuse keeps its three readings apart, aggregates only.** Openings, saves and confirmed "helpful" are separate anonymous counts, read downward and never summed.
  A contributor's own opens and saves of their own artifact inflate nothing, and an unanswered "helpful" is left uncounted rather than guessed.
- **Being opened is not payoff; only *helped* is.** An opening says the knowledge was reached for and nothing more.
- **The room is read only from revealed sessions.** A session's answers count once its feedback window has closed with at least three of them, or at once when they were imported; a session with fewer is counted nowhere and only makes the block say there were too few.
  A revealed result never changes, so two windows can never be differenced down to one person's answer.
  Imported answers given on a 1 to 5 scale are read on the 1 to 10 range, and each average counts only the answers that have that question.
  Answers carry no name, so an erased member's answers stay in the averages they were part of.
- **Aggregates only, never names.** The speaker spread and curation share resolve to numbers and anonymous shapes, never to *who*; cross-team reach resolves to counts of units, never to *which*.
  Where the spread is drawn, position is the only identity a ribbon has: no label, no hover, no tooltip, so anonymity is a property of the rendering rather than a promise about it.
  Member identity and unit labels enter the computation and never leave it.
- **Present people only.** A departed person's talks and curation acts leave every total, threshold and chart together, so each reading describes people who could still answer a question.
- **Health interprets; it originates nothing.** Every underlying signal stays in its home context; health reads them through read-only ports and writes nothing back.
- **Policy-gated, per community.** A community's organizers may view its health, as may members where the community has opened the `canViewHealth` axis of its management policy.
  A holder of the Organization permission `health:read` (enterprise only, held by the Owner by default and grantable to a role such as management) reads any community's dashboard without joining it; the check lives in health itself, beside the community's answer.
  `health:read` opens only the dashboard: it grants no membership, never appears in rosters, counts or cohorts, and deliberately does not open session feedback results, which keep to organizers, members the policy has opened them to, and presenters.
  The dashboard's "In the room" averages over the chosen window are visible to holders like any other reading, and only the per-session "How it landed" block is withheld.
  The per-community dashboard stays the only surface: there is no cross-community comparison surface, so no "which community wins".
  The activity trace is the one deliberate exception: raw, uninterpreted daily counts of what every member already sees on the community home, so anyone who can read the community may read it.
- **No hard-dollar ROI.** Leading indicators and evidence only.
- **Computed fresh, stored nowhere.** Every snapshot, series included, is assembled on request; the context persists no data of its own.

## Boundaries

This context owns the **interpretation** of signals: the readings, the statuses, the diagnosis and the dashboard.
It deliberately does **not** own:

- **The signals themselves** - talks, sessions, topics, votes, the going signal, the audience and session feedback live in [[docs/product/events]]; captured artifacts, and how often they were opened, in [[docs/product/knowledge-capture-and-discovery]]; the private saves and "helpful" answers in [[docs/product/bookmarks]]; loves in [[docs/product/participation-and-recognition]]; membership, joins, and organizer status in [[docs/product/communities-and-membership]].
  Health reads them all through read-only ports and originates none.
  The reuse funnel is assembled here out of two contexts' counts and lives in neither of them.
- **Who may answer, and when a session is revealed** - owned by [[docs/product/events]]; health reads only the aggregate of revealed sessions over a window, never one answer and never a session below the minimum.
- **The love gesture** - owned by [[docs/product/participation-and-recognition]]; health consumes only its anonymous community-level aggregate, never a per-person count.
- **Who may view health** - membership, roles, and the delegation switch live in [[docs/product/communities-and-membership]]; health asks the community whether the caller may view health, and separately admits a holder of the Organization permission `health:read` (owned by [[docs/product/access]]); the community's own capability is never widened by it.
- **Org-unit data** - the teams, departments and business units cross-team reach counts are owned by [[docs/product/identity]] and synced from the enterprise directory; health counts distinct units of its speakers and owns the *reach interpretation*, never the org structure.
- **Retention/churn and qualitative value stories** - later slices of this epic.
  A cross-community sponsor/leadership rollup was deliberately set aside: this context has no cross-community comparison surface.

Identity and tenancy enter through the same seams the other contexts use, backed by real authentication owned by [[docs/product/identity]], so every reading is written against distinct people.
Cross-team reach reads the org-unit directory delivered by [[docs/roadmap/0006-enterprise-foundation]]; it lights up for tenants with a synced directory and reads **unavailable** for self-serve tenants that have none.
