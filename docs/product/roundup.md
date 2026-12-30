# Product: The periodic roundup

- **Status:** Live - a quarterly, organization-wide letter assembled from a closed quarter's real activity and addressed to every present member of an enterprise directory.
  It is off until somebody who may manage communication turns it on, and they can read the real message before they decide.
  A quarter with nothing in it produces nothing at all.
- **Context:** `dev.axonia.roundup` (backend) · `src/features/admin` (frontend)
- **Roadmap:** [[docs/roadmap/0048-the-periodic-roundup]] · [[docs/roadmap/0054-a-roundup-worth-reading]]
- **Updated:** 2026-11-17

## Purpose

The person funding a community of practice sees nothing between budget reviews.
They pay for hours out of an engineering budget, and the evidence that the money bought anything gets reconstructed from memory, once a year, under pressure, at exactly the moment it is least believable.
axonia already holds the raw material - sessions held, talks given, who presented, what was written down, what is next - but it holds all of it behind a page, and a sponsor does not open pages in a tool they do not work in.

This context is the part of the product that carries that material out.
It owns one question and answers it four times a year: *what did this organization's communities actually do over the last quarter, and what is coming?*
The same letter serves the member who has drifted, for whom it is the only signal that the community they stopped attending is still alive.

It does not claim the community paid for itself, and it deliberately cannot: hard-dollar attribution for a community of practice is not defensible, and a roundup that argued one would be inventing.
What it does is make the community impossible to be invisible at budget time, which is the failure mode that actually kills them.
Twelve quarterly letters in an inbox are a stronger artefact than one retrospective slide, because they were written while the facts were still true.

## Ubiquitous language

- **The period** - the closed calendar quarter a roundup is always about, read in UTC.
  A roundup is one letter for a whole organization, landing in inboxes spread across as many time zones as the customer has offices, so a single fixed reckoning is the only way the same quarter means the same three months to everybody who reads it.
  The letter heads itself with the quarter and then spells out the months it covers, because a quarter number alone means four different things to four different people.
- **The settling lag** - the short wait, a couple of days, between a quarter ending and the roundup deciding what happened in it.
  A session held on the quarter's last day is routinely written up a day or two later, and the write-up carries the presenters the letter names, so reporting the instant the quarter ends would report a period before its own last week had been closed out.
  It buys nothing but accuracy, once a quarter.
- **The roundup** - one organization-wide letter about one period: what the communities got done, who did it, what was captured, and what is on the calendar next.
  Not a per-community message and not a per-member one; there is exactly one roundup per organization per quarter, and everybody who receives it receives the same one.
- **The activity floor** - the minimum a quarter must contain to be worth reporting at all: at least one session the letter can still name.
  A quarter below it produces nothing - not a suppression, not an empty letter - and is passed over once rather than reconsidered for as long as it stays the most recently closed quarter.
  "Still name" is the operative part: a session held in a community archived since is absent from everything the letter says, so a quarter that held plenty in a community that no longer exists is a quarter the letter has nothing to report about.
  What was captured is judged the same way, because it is counted against the sessions the letter can still name rather than against when it was written down, so a quarter with no nameable session has nothing captured either.
- **The community card** - one community's whole share of the letter: what it did in the quarter and what it does next, together rather than pages apart.
  Cards are ordered by how active the community was over the quarter, busiest first, so the communities that gave the quarter its shape lead the letter.
  A community that held nothing in the quarter has no card, however alive it still is.
- **The topic cloud** - the quarter's talk tags, sized by how often each was used and capped to the ones that mattered.
  It answers what the quarter was about at a glance, rather than asking a reader to skim a list.
- **The poster** - one session's share of a card, drawn as a poster rather than listed as a line.
  A band carries the session's recording with a play affordance, laid over a blurred, accent-tinted slice of the community's hero image.
  Below the band sit the talks as rows, each with the presenter's initials and one tag, then how many are going, then what was captured as counts by type with an "Open session" link.
  The band links to the recording when there is one, and to the session page when there is not.
- **The letter head** - the quarter as "Q3.2026" followed by one sentence of figures.
  The subject reads "<period> across the communities".
- **The sender** - the organization itself, carried as content the way a community is on a session message: its name and its monogram at the head of the letter, the axonia wordmark at the foot as the host.
  A roundup is about every community at once, so no single community could sign it.
- **The recipient list** - every person the organization's directory currently reports as present.
  Nobody opted in by joining anything; belonging to the organization is the whole qualification, which is exactly what makes the letter reach the sponsor who belongs to no community.
- **The switch** - the organization's one control over the roundup: on, or off.
  There is no cadence to choose, no audience to pick, and no per-community exception - one predictable rhythm for the account rather than a matrix of schedules.
- **The preview** - the real message, rendered on demand, for the one administrator deciding whether to switch it on.
  A decision to mail an entire organization should be made against the message rather than against a description of it.
  It applies no activity floor, so a quiet quarter previews as a complete letter saying nothing was held and nothing was captured, even though no such letter would ever be sent.
  That is deliberate: the quarter an administrator previews has almost always already gone unsent because the switch was off, so refusing to render a quiet one would single out one of the two reasons a quarter goes unsent and act on only that one.
- **A fact, not a reading** - the standard every figure in the letter is held to.
  The roundup states what the organization did; whether that was good, improving, or worrying is the reader's to decide and another context's to argue.

## Capabilities

- **An organization turns the roundup on, or off.** One switch, off from birth, held by whoever has been granted the right to manage communication ([[docs/product/access]]).
  It never starts on its own: the letter reaches people who joined no community and asked axonia for nothing, so somebody has to decide that it should.
- **An administrator reads the real message before deciding.** The preview renders the most recently closed quarter, through the same assembly and the same renderer a send uses.
  Where a quarter's letter has already been queued, the preview shows that exact letter rather than a fresh reading of the same period, because from the moment it is queued that is the message in every sense a recipient cares about.
- **Everyone in the organization hears about the quarter, once.** Present members of the directory each receive one copy, whether or not they belong to a community, and whether or not they attended anything.
- **A quiet quarter says nothing.** Below the activity floor nothing is queued, and nobody is told that there was nothing to tell them.
- **The letter reports the quarter in nouns, one card per community, one poster per session.** Session titles, talk titles and counts of what was captured stand beside the figures, ordered by how active each community was, so a reader can point at what actually happened rather than take a number's word for it.
- **A poster shows the session as it was.** The recording is the band when one exists, the talks are rows with the presenter's initials and a single tag, attendance reads "N going", and what was captured is a count per type with an "Open session" link.
  Feedback averages are deliberately absent: they are a reading of the session, not a fact about it.
- **The poster's backdrop is the community's own look, composed once.** A blurred, accent-tinted slice of the community's hero image is composed on the server, stored per community, and purged with the organization.
  The thumbnail is owned by the media capability and shared with the session wrap-up, which draws the same backdrop behind its own recording band.
- **Every link in the letter carries its organization.** A member who opens it while signed in to another organization lands in the right one ([[docs/product/communication]]).
- **A community's card carries its own next session.** What's coming is no longer a section of its own; each card states its next session and how many more sit behind it, so a reader meets a community's name once rather than twice.
- **Presenters are shown as badges in the letter people open, and named in full in the copy that carries no images.** Both come from the same list, so a reader who only sees the plain-text copy is looking at the same people the badges stood in for.
- **The letter asks one open question about what's ahead: how many of the coming quarter's talks have nobody presenting them yet.** It is one organization-wide count, not a nudge aimed at anybody in particular.
- **A member opts out of the roundup like any other message.** It appears as its own switch among a member's notification preferences, so somebody who wants everything else axonia sends but not this can have exactly that.
- **The letter tells the reader what to do next, once.** A single call to action - browse the organization's communities - with the figures around it standing on their own.

## Model & rules

- **The roundup is organization-scoped, and that is what fixes its governance.** A session's messages concern exactly one community, so a community owns their settings.
  A roundup concerns every community in the organization at once, so no community's policy could own it and none is given an escape hatch from it.
  The only two ways to not receive one are the organization's own switch and a member's own preference.
- **Only an enterprise organization has a roundup.** A Community Hub has no provisioned directory to address, so there is no recipient list to build; a hub produces nothing and is not offered the control at all, rather than being offered it and refused.
- **Off by default, always.** An absent decision reads as off.
  This is the opposite of a member's own notification preference, where absence reads as on - and deliberately so: a member's preferences govern mail about things they chose to join, while a roundup arrives unasked and organization-wide.
- **The period is a closed quarter, and it is reported once it has settled.** Nothing is reported while it is still being written into, and once a quarter is reported it is never reported again.
- **The activity floor is decided from the letter itself.** The message is assembled first, and the decision to send it is then taken on the very figures it states, so the two can never disagree about what the quarter contained.
  Deciding it any earlier would let a letter opening "No sessions were held over the quarter" be sent to an entire organization, because a quarter can be busy in the records and empty in the letter whenever the community that held everything has since been archived.
- **A quarter is claimed exactly once, whatever becomes of it.** Whether it produced a letter, fell below the floor, or reached nobody at all, the organization is done with it; a dead quarter is passed over once and permanently rather than reconsidered for the three months it remains the most recent one.
- **Presenters are recognised, not spelled out, in the letter most people open.** Somebody who stood up and gave a talk to their peers already did so publicly, and the talk is already attributed to them on a page anyone in the organization can open, so naming them discloses nothing new and is the recognition the product exists to give.
  The HTML letter carries that recognition as badges rather than a name list; the plain-text copy, which has no badges to draw, names everyone in full as it always did.
  Both come from the same reading, so the two copies of the same letter can never disagree about who presented, and a reader who forwards the plain-text copy to somebody whose mail client stripped the images is still looking at the same people.
  First-time contributors stay a bare count, never a list, in both copies.
  "X presented for the first time" is a different statement: it is about a person's trajectory rather than their work, and landing in a manager's inbox it reads as a performance signal, which is how voluntary participation curdles.
  Nothing in the letter can turn that count back into names.
- **Names are recognition, so they are ordered alphabetically.** Any order by frequency or recency would be a ranking nobody agreed to be in.
  Somebody who has since been erased is dropped rather than rendered as an absence, because an organization-wide letter is the wrong place to broadcast that a colleague left.
- **Every figure is a fact.** No health dial, no diagnosis, no comparison against the quarter before, no verdict.
  Interpretation is [[docs/product/community-health-and-value]]'s job, and mixing the two would turn a factual record into an argument the reader never asked for.
- **A figure never claims to be a share of another figure it is not drawn from.** Most of what the letter says is scoped to the communities that are still live; two figures - how many people presented for the first time, and how many of the coming quarter's talks have nobody presenting them yet - are organization-wide questions with no community in them at all.
  The two kinds are stated as standalone facts side by side, never as "N of them", because a community archived or a person erased between the quarter closing and the letter sending would otherwise make the arithmetic contradict itself.
- **A figure the letter cannot account for is not stated at all.** Where the letter reports no sessions, it does not go on to count the people who presented for the first time.
  That figure is organization-wide and unfiltered by which sessions survived, so it would otherwise print truthfully underneath a sentence saying none were held, and counting first-time presenters there is not something a reader can reconcile.
  Staying silent there is what keeps the figure a fact rather than turning it into a correction of the sentence above it.
  How many of the coming quarter's talks have nobody presenting them yet is not held to the same rule, because it asks about a different period entirely: a quarter that just closed quietly is no reason to hide what is still open in the one ahead.
- **A community that held nothing in the period is not in the letter.** However live it still is, it was not active in the quarter the roundup is about.
- **The named communities are capped, and the remainder is stated honestly.** The letter names at most five communities, and says how many more were active, rather than a list nobody finishes - and a list nobody finishes names nobody.
- **Each card shows its two newest sessions as posters, and each poster at most three talks.** The newest session leads.
  A session with more talks, and a community with more sessions, is reached through the community rather than made longer in the letter.
- **The topic cloud is weighted by how often each tag was used over the quarter, and capped to keep it a glance rather than a scroll.**
- **A community's presenters are capped on the card, honestly, with the remainder stated.** The talk rows name the rest.
- **A poster never carries feedback.** Ratings and averages are left out on purpose, in both copies.
- **A community's card names its own next session and states the remainder, rather than the letter carrying a separate forward calendar.** A card that meets its readers once, past and future together, is easier to place than the same community's name appearing twice, hundreds of pixels apart.
- **What was captured is counted by what it documents, not by when it was written down.** A resource counts toward the quarter of the session it was captured for, not the quarter someone got around to attaching it, and a resource attached to no session counts toward no quarter at all.
- **A resource an organizer has taken down is neither counted nor linked.**
  The letter names resources and links to them, and it goes out unretractably to everybody.
  So a resource archived between the session and the send is absent from the letter entirely, rather than appearing as a title pointing at something no one in the organization can still open.
- **What the letter says is fixed when it is queued; whether it goes out is decided when it leaves.** The figures are settled at assembly and every recipient reads the same account of the quarter; the organization's switch, its kill switch, the member's preference, and whether that person is still in the directory are all re-asked at the moment each copy is sent.
  An administrator switching the roundup off part way through a send stops the rest of the organization from receiving it.

## Boundaries

This context owns **the period, the decision that an organization owes a letter about it, what that letter says, and the one switch that governs it**.
It deliberately does **not** own:

- **Any of the activity it reports.** Sessions, talks, and who presented belong to [[docs/product/events]]; what was captured belongs to [[docs/product/knowledge-capture-and-discovery]]; which communities are live belongs to [[docs/product/communities-and-membership]].
  Each of those three answers a narrow, read-only question this context asks, and the dependency runs their way: they know about the roundup, the roundup knows nothing about them.
  The recipient list is read the other way round - this context reads the organization's directory from [[docs/product/identity]] directly, the way any context that needs to know who is present does, and identity knows nothing of the roundup.
  Either way nothing is originated here and nothing is recomputed here: a figure the roundup prints is the same figure the context that owns it would print.
- **Any per-person or per-community signal.** Deliberately, the questions it may ask carry no attendance, no engagement, and no per-member counts.
  Session titles, talk titles and the titles of what was captured are nouns the letter names, not signals about a person or a community's standing, and the boundary is drawn at the second, not the first.
  A roundup is one organization-wide letter, so a signal it could not print has no business crossing the boundary, and reaching an inbox is not a reason to widen what personal data leaves another context.
- **Interpreting any of it.** Trend, health, and value are [[docs/product/community-health-and-value]]'s.
  The roundup is the cheaper, factual delivery of the same intent, and it stops at the facts on purpose.
- **Delivery, consent, or the shape of the message on the page.** [[docs/product/communication]] owns the outbox, governance, rendering, retries, pacing, and unsubscribe; this context hands it a period's facts and a list of recipients and its own job stops there.
  It resolves no addresses and sends nothing itself.
- **Any schedule of its own beyond the quarter.** It does not decide when work runs or how often; it answers, whenever it is asked, whether the organization owes a letter about the quarter that has just closed.
  The rhythm the reader experiences is the quarter, not a timer this context holds.
- **Who may switch it on.** The right to manage an organization's communication is a permission in [[docs/product/access]]'s catalog, granted through a role; this context reads the answer and never decides it.
