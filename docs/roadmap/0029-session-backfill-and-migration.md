# Roadmap: Session backfill (bring your history with you)

- **Status:** Shipped
- **Stakeholders:** CoP Leader (primary), Member (secondary), Leadership (secondary)
- **Theme:** Adoption / enterprise integration
- **Date:** 2026-07-11
- **Origin:** Extends [[docs/roadmap/0024-bring-your-own-agent]] from "act as yourself" to
  "carry your community's past in", and unblocks the value that
  [[docs/roadmap/0003-knowledge-capture-and-discovery]],
  [[docs/roadmap/0004-participation-and-recognition]] and
  [[docs/roadmap/0017-my-impact-a-place-to-feel-appreciated]] can only pay out once a
  community has history.

> **Shipped 2026-07-11.** Delivered as an editable past session in
> [[docs/product/events]] plus five new tools on the agent surface in
> [[docs/product/agent]].
>
> The load-bearing decision: the rule "a held session's shape is frozen" was **moved out of
> the domain and into the interface**. It protected against an accidental rewrite, which is a
> property of the UI, not of the model, and holding it in the domain also forbade things an
> organizer legitimately needs (correcting a past talk's title, adding the lightning talk
> that happened but nobody recorded). A past session now renders as a closed record until
> someone entitled to edit it deliberately opens it.
>
> The second decision: a slot can **record who presented** it, distinct from someone
> volunteering to present it. `addSlot` always meant "I will present this" and hard-coded the
> caller; recording a slot names the people who actually gave the talk, resolved against the
> community's real members. A name matching nobody, or several people, attributes the slot to
> **nobody** and is reported back, because crediting the wrong person is worse than crediting
> no one, and nobody would ever notice the error.
>
> Deliberately **not** built: an `externalId` or import ledger (an agent dedupes by reading
> the schedule for the window it is working on, the way a person would, which keeps a
> migration-shaped concept out of the domain forever); backfill into an existing series
> (imported history is one-off sessions, so it sits beside a series rather than inside it);
> and agent-side creation of the section-type or artifact-type vocabularies (an agent maps a
> foreign vocabulary onto what exists; a genuinely new type is a human's call).

## Problem / Opportunity

A community that already runs its practice somewhere else (Confluence, Notion, a wiki, a
spreadsheet) cannot bring its history with it.
Axonia could only be adopted going forward, so the day a guild switched over, two years of
talks, presenters and recordings were left behind.

That is an adoption wall, and a sharp one, because axonia's value *compounds with history*.
The library, the expertise graph, community health and "my impact" all read the past.
A community that arrives empty sees none of it, and is asked to believe the payoff will come
in a year.

## Why it matters

This is the difference between "start using axonia" and "move your community to axonia".
The first asks for faith; the second shows a leader their guild's last two years on day one,
with the library populated, the recognition earned, and the members who have been carrying
the practice already visible as the people who carried it.

It also makes [[docs/roadmap/0024-bring-your-own-agent]] pay for itself. Backfill is a long,
mechanical, error-tolerant loop over a foreign tool: precisely the work a person will never
do by hand and an agent will do gladly. The migration path *is* the agent, which is a far
stronger argument for the agent surface than any single member convenience.

## Tracked follow-ups

Real gaps, all recorded honestly rather than quietly dropped:

- **~~Backfilled talks feed no expertise.~~** *Closed by
  [[docs/roadmap/0030-attribution-and-subject]].* A recorded slot carries no backlog topic, and
  the expertise graph is learned from the tags on topics. So an imported history populates the
  library and a member's impact, but contributes nothing to [[docs/product/expertise]]. This
  is the one place the feature's own pitch (history compounds value) is not yet fully
  redeemed, and it is the most valuable thing to fix next.
  *A slot now carries its own tags when it was never proposed. Investigating this also turned
  up the worse defect it was hiding: `library.contribute` and `topic.propose` hard-coded the
  caller, so a backfilling organizer was credited with the speakers' expertise.*
- **~~An agent cannot look a member up.~~** *Closed by
  [[docs/roadmap/0030-attribution-and-subject]], which reverses the call recorded here.* When a
  presenter's name matches nobody or several people, the agent is told, but has no way to
  resolve it: there is deliberately no member-directory tool, since it would hand every
  connected agent a roster. Today an unplaced name is a question for the agent's owner. A
  narrower "resolve this one name" tool would close the loop without exposing the roster.
  *The roster tool was built after all, behind its own `members:read` scope and returning no
  emails: a member already sees that list in the web app, so it was never a secret from the
  token's owner, and the agent is the thing best placed to know that "Gaby Dinant" is Gabriel
  Dinant.*
- **Presenter assignment is one-way on the agent surface.** An agent can record a presenter
  but not remove one; a human can. The REST endpoint exists, so this is a scope decision.
- **No audit trail for a human editing a past session.** The agent path is audited; the REST
  path is not. This matters more now that the domain no longer refuses the edit, and the UI
  toggle is the only thing between an organizer and an accidental rewrite.
- **The presenter picker shows the first 100 members and offers no search**, because the app
  has no combobox primitive to build a proper one on.
- **Imported history sits beside a series, not inside it.** A community migrating two years
  of a weekly guild gets sixty one-off sessions next to the guild's series, rather than as
  its past occurrences.
