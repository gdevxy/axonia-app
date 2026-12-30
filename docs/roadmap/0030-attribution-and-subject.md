# Roadmap: Attribution and subject (credit the people who earned it)

- **Status:** Shipped
- **Stakeholders:** Member (primary, the person whose work was being credited to someone else), CoP Leader (primary, the person doing the backfill), Leadership (secondary, the person reading the graph)
- **Theme:** Adoption / recognition integrity
- **Date:** 2026-07-12
- **Origin:** Extends [[docs/roadmap/0029-session-backfill-and-migration]], closing two of its
  tracked follow-ups: "backfilled talks feed no expertise" and "an agent cannot look a member up".

> **Shipped 2026-07-12.** Delivered as slot tags and named actors in [[docs/product/events]]
> and [[docs/product/knowledge-capture-and-discovery]], a member directory in
> [[docs/product/communities-and-membership]], and a nineteenth tool on the agent surface in
> [[docs/product/agent]].
> [[docs/product/expertise]] is the beneficiary and was not touched: the graph starts counting
> backfilled history the moment the events carry the right actor and the right tags.
>
> The first load-bearing decision: **a talk that was never proposed carries its own subject.**
> Any slot may carry tags; a slot filled from a topic still takes its subject from that topic,
> and a slot with no topic carries its own. The rejected alternative was to have backfill
> fabricate a backlog topic, which was tempting because it preserved the old rule ("the topic is
> the single source of subject") verbatim. It is wrong because a topic is a *proposal*, and its
> kind is either "I want to learn this" or "I will present this". A talk given in 2023 in
> another tool was never proposed here, so whichever kind you pick asserts something false about
> history, and the "I will present this" path additionally credits the migrating organizer with
> expertise for the proposal.
>
> The second: **an act may name its actor, and an actor nobody can place refuses the write.**
> Contributing an artifact or proposing a topic on someone else's behalf is an organizer's act.
> A name that matches nobody, or several people, refuses the write and says why, rather than
> falling back to the caller, because falling back to the caller *is* the bug. Crediting the
> wrong person is worse than crediting no one, precisely because nobody would ever notice. (A
> slot presenter stays different on purpose: a talk with nobody on it is a legitimate state, so
> an unplaceable presenter is reported and the talk is still recorded.)
>
> The third: **the backend stopped guessing badly, and the agent stopped being blind.** The
> responsibility was inverted. The backend resolved fuzzily and could silently mis-credit, while
> the agent could do nothing at all about a name it could not place. Now the backend resolves
> strictly, and a roster tool lets the agent, which is genuinely good at knowing that "Gaby
> Dinant" is Gabriel Dinant, propose the match to its owner, who is an organizer and knows these
> people. This **reverses** a deliberate call recorded in 0029 ("there is deliberately no
> member-directory tool, since it would hand every connected agent a roster"). The reversal is
> worth stating rather than burying: a member already sees that exact list in the web app, and
> the presenter picker already shows it to them, so the roster was never a secret from the
> token's owner. The real concern was bulk export of names to a third-party model, and the
> answer to that is an informed grant, not an absent verb. So it sits behind its own
> `members:read` scope, a separate tick at mint time, and it never returns emails.
>
> Deliberately **not** built: unifying the tag-cleaning rules across contexts (`knowledge` and
> `events` still disagree, see below); propagating a topic re-tag to the talks it already filled;
> and a member combobox with search, so the picker still shows the first 100 members.

## Problem / Opportunity

Session backfill shipped and left a follow-up saying that a backfilled talk *feeds no
expertise*, because the graph is learned from tags on backlog topics and a recorded slot carried
no topic.
That was true, and it was a gap.
Investigating it turned up something worse.

`library.contribute` and `topic.propose` hard-coded the caller as the actor, with no way to say
otherwise.
So an organizer backfilling two years of their guild's recordings did not merely fail to credit
the speakers.
They credited **themselves**, one `CONTRIBUTED` expertise signal per tag per artifact, across
the whole of their guild's subject matter.
That is not a gap, it is false data, it was live, and nobody would ever have noticed it: the
graph would simply have said the migrating organizer was the guild's expert in everything, which
is exactly the shape a real organizer's history plausibly has.

The unifying defect, and the reason the same bug had already been found and fixed on slots at
the end of 0029:

> Every write path in axonia assumed the caller is the actor.
> Backfill is the act of recording things other people did.

## Why it matters

0029's pitch was that history compounds value, and the expertise graph is the largest part of
that compounding.
A migration that populates the library and leaves the graph empty under-delivers.
A migration that populates the graph *with the wrong person* is worse than not migrating at all,
because it is a confident, plausible, unfalsifiable lie about who knows what, sitting in the one
place a leader goes to find out who knows what.

Recognition is the product's promise to the member, and attribution is the whole of it.
The fix is what lets a leader hand their guild two years of earned credit on day one and mean
it.

## Tracked follow-ups

Real gaps, all recorded honestly rather than quietly dropped:

- **Re-tagging a backlog topic does not reach the talks it already filled.** A slot filled from
  a topic resolves its subject from that topic at publish time, but nothing republishes the slot
  when the topic is re-tagged, so the corrected subject only lands on the next write to that
  slot. The correction is true of the talk and not yet true of the graph. Closing it is a
  separate design call, and `SlotEventPublisher` says so in its own words.
- **The frontend scope list and the backend scope catalog are two hand-maintained lists, and
  nothing checks that they agree.** A scope added to `AgentScope` alone silently fails to appear
  in the token dialog, so it can never be granted. The frontend has a test, but it pins the list
  against a third hardcoded copy of itself, which cannot catch this.
- **A refusal reaches an agent as prose, not as a code it can branch on.** The domain computes
  `CONTRIBUTOR_NOT_FOUND` and friends, the REST path returns the code, and the MCP path throws
  the message away and hands the agent free text. An agent that wants to retry a refused write
  with a corrected name has to string-match English.
- **`knowledge` cleans tags differently from `events`.** It lowercases what it stores and does
  not cap the count, where `events` preserves the caller's spelling and caps at ten. Harmless to
  expertise, which normalizes anyway, but the same tag typed in two places is stored two ways
  and a human reader sees it. A shared cleaning rule across contexts is the real fix.
- **The community roster is readable over the web API by any authenticated member of the
  organization, without being a member of that community.** The agent tool enforces community
  membership; `GET /communities/{slug}/members` does not. The agent surface is stricter than the
  human surface it was justified against, which means the justification is sound but the human
  surface is the one that needs the check.
- **The presenter picker still shows the first 100 members and offers no search**, because the
  app still has no combobox primitive to build a proper one on. This is why "on behalf of" on
  the artifact and topic forms stays agent-only: a second consumer of a picker known to be weak
  should wait until it is fixed.

Standing from [[docs/roadmap/0029-session-backfill-and-migration]], and **not** closed here:

- An agent can record a presenter but not remove one; a human can.
- Editing a past session over the web API is not audited, while the agent path is.
- Imported history sits beside a series rather than inside it.
