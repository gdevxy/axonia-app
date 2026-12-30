# Roadmap: How the hour felt

- **Status:** Shipped
- **Stakeholders:** CoP Leader (primary); Leadership / Sponsor reading it through health (secondary); Member as the one who answers
- **Theme:** Value capture / ROI
- **Date:** 2026-11-10
- **Revisits:** [[docs/roadmap/0005-community-health-and-value]]

> **Shipped.** For seven days after a session is closed as held, the members who were in the room
> say how much they enjoyed it and how much they learned, each with one gesture on a rising row of
> ten bars, anonymously.
> A session's answers are read only once its window has closed with at least three of them, and
> health's *is it paying off* gains an **In the room** block, a learning status and three findings.
> A community's earlier feedback can be carried in through the agent, so the trend starts on day one.

## Shipped

**Session feedback** lives in events beside attendance: one answer per member per held session, *enjoyed* and *learned* from 1 to 10, given or changed while the **feedback window** is open.
The window opens when an organizer confirms the session held and closes seven days later; a session closed beyond the wrap-up window gets none, and reopening for correction never extends it.
Any current member or presenter of the session may answer; "I'm going" is not required, because it is intent rather than presence.
A session is **revealed** once its window has closed with at least three answers, and nothing about it is readable before that, not even a count; a session that closes with fewer stays unrevealed for good.

The held session page leads with the feedback card: two **rising rows**, "Enjoyed it" and "Learned something", each answered by a tap or a scrub, read back as a word and never as a digit, drawn in the community's own colour.
There is no Send: the answer saves on its own once both rows hold one, and a later visit finds a "Feedback saved" line that shows the author their answers and offers "Change" until the window closes.
Once revealed, organizers, members holding `canViewHealth` and the session's presenters, members or not, see "How it landed" with the two averages; nobody else does.

The wrap-up mail and its chat post ask "How was it?" while the window is open, with a link to the session page; no answer is ever given inside a message, because link scanners would cast it.

Health's *is it paying off* panel splits into a **Library** block and an **In the room** block, which reads *Learned* and *Enjoyed* over every revealed session held in the window, with their trends.
The new *learning* status reads from the learned average, and the panel's pill shows whichever of reuse and learning reads stronger, so a community whose sessions teach no longer reads "Nothing opened yet".
Three findings, each needing at least five answers, name a room that learns a lot, sessions enjoyed more than they teach, and sessions that are not landing.

The agent's `session.importFeedback`, under the schedule scope and the organizer check, carries a past session's old form answers in, on a 1 to 5 or 1 to 10 scale with a source label and nothing that identifies a respondent.
An import is replaced whole on the next call, an empty list removes it, and a session that ever had member answers refuses one, so a session's result always has one origin.
An imported session is revealed at once from three answers.
Member answers are personal data, exported to their author and kept without a name on erasure, so a revealed result never moves; imported answers belong to no one.

## Deferred (open for a product decision)

- **A wrap-up released after the window closed still asks.** The ask is settled when the wrap-up is produced; one whose release is pushed past the window's close carries an ask that leads to a closed card.
- **A live answer and an import can meet at the instant a window closes.** An answer given in the last millisecond of the window and an import run at its close could both land on one session; a lock on the session would close it.
- **The two blocks of the payoff panel sit side by side only on a wide screen.** The reuse funnel's three columns crush at half width, so the panel stacks below that; reshaping the funnel into compact rows would let the split start earlier.

## Problem / Opportunity

Before axonia, the Leader ran a form at the end of every session asking attendees whether they liked it and whether they learned something, each on a 1 to 10 scale.
The third question, ideas for the future, now lives in the backlog, but the first two were lost in the move.
The health dashboard reads only objective traces: sessions held, people involved, loves given, knowledge opened, saved and confirmed helpful.
Loves do not fill the gap: they recognise a person for a contribution, and most attendees never give one, so a silent room and a room that loved the hour look the same.
The Leader can no longer tell whether sessions as a whole are landing, and *is it paying off* has no reading of whether anyone actually learned anything.

## Why it matters

Self-reported learning is the most direct answer to the sponsor's question that a community can honestly give, and it is the one reading that does not depend on knowledge being captured and reused later.
A trend in how sessions feel is a leading indicator for the Leader: a slide is visible sessions before attendance drops.
It is subjective and self-reported, so it is evidence of perceived value, not proof of skill gained, and the brief must not claim more.

## Sketch

After a session is held, the people who were there are invited to give a quick **pulse** on the whole session, not on any one talk: how much they liked it and how much they learned, each on a 1 to 10 range.
The range was chosen in practice: a wider range felt less harsh to judge with than 1 to 5.
The answer is never typed as a number: it is a playful, visual gesture, so giving it feels like a small pleasure rather than filling in a survey.
Answers are anonymous and shown only in aggregate, and they feed health: *learned* enriches *is it paying off*, *liked* shows whether the sessions themselves are performing.

## Open questions

- Who can answer: members who said "I'm going", anyone who opens the held session, or only people with some proof of presence, given that "I'm going" is intent and not attendance?
- Where and when the invitation appears: the session page once it is held, the follow-up mail, a nudge on next visit, and how long the window stays open.
- The minimum number of answers before anything is shown, so a single answer in a small room cannot be traced to its author; and whether the works council needs to approve it, see [[docs/roadmap/0098-cleared-by-the-works-council]].
- Does *liked* belong in *is it paying off*, in *is it alive*, or in a reading of its own?
- Whether health shows an average, a distribution or a trend, given that 1 to 10 answers tend to cluster around 7 and 8.
- Whether the speakers of the session ever see the result, and in what form.
- Whether the old form results can be imported so the trend does not start from zero, see [[docs/roadmap/0029-session-backfill-and-migration]].
- An optional one-line "what I am taking away" would be the qualitative value story the health epic already lists as a later slice: in scope here or separate?

## Success signal

A steady share of attendees answer session after session, without anyone chasing them, and the Leader uses the trend to change a format or a cadence.
In a budget review the sponsor is shown how much attendees say they learned, beside the reuse reading, and does not ask for the old form back.
