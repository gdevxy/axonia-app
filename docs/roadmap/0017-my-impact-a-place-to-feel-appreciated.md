# Roadmap: My impact: a place to feel appreciated

- **Status:** Shipped
- **Stakeholders:** Member / contributor (primary)
- **Theme:** Motivation & participation
- **Date:** 2026-07-01

## Problem / Opportunity

A contributor's private "how it landed" view (`/me/contributions`) is a joyless,
utilitarian list: each slot or artifact shown as a title, a type badge, and a raw
love count. It records that people appreciated your work but does nothing to make
you *feel* it. For the one place in the product meant to reward the members who
carry the community, it is flat and forgettable: it neither reflects the person
back to themselves nor invites any pride. Meanwhile its sibling, `/me/expertise`,
was redesigned into a warm, polished profile, leaving the two self-views
mismatched in both name and care.

## Why it matters

Sustained contribution runs on intrinsic motivation, and *relatedness* (the sense
that real people valued what you shared) is one of its strongest, safest levers.
A private view that makes a contributor feel genuinely appreciated reinforces the
pull to contribute again, without the vanity-metric backfire that
[[docs/roadmap/0004-participation-and-recognition]] was carefully built to avoid.
The honest value is a *felt* experience (being seen, feeling it mattered), not a
measurable business outcome and explicitly not a score to climb. The value is also
fragile: framed as a running total, the same page would recreate the exact
leaderboard trap the recognition context exists to dodge.

## Sketch

Rename the page to **"My impact"** and rebuild it as the private sibling of
**"My expertise"**: same identity-header profile language, same evidence-row
drill-down that links each contribution back to its real session or artifact. Shift
the emotional center from a number to appreciation *from people*: loves become warm
acknowledgement ("appreciated by peers across your communities") rather than a
count to maximise. Keep the vanity-metric guardrails from the recognition context:
no totals-as-hero, no ranks, no comparison to others. Reach/ripple signals
(attendance, artifact reuse, being referenced) would deepen this but are out of
scope here; they live in other contexts and are currently unattributable (see Open
questions).

## Open questions

- How do we express appreciation *warmly* without turning it back into a countable
  score? Where exactly is the line between "your work mattered to people" and a
  vanity number?
- Peer likes are currently anonymous aggregate (`loveCount` only). Would naming or
  hinting at *who* appreciated a contribution deepen relatedness, or violate the
  peer-to-peer privacy model and add social pressure? Does the backend even expose
  contributor identity today, and should it?
- What makes the view feel rewarding for someone with *few or no* loves yet (the
  common early case) without ringing hollow or shaming?
- **Deferred datapoint:** reach/ripple (who attended, who reused an artifact) would
  be the richest source of felt impact, but attendance is unattributable since the
  "I'm going" RSVP was removed and participation lives in side calendars the product
  can't see. What minimal, non-creepy signal could ever reconnect people to the
  sessions they took part in? A separate brainstorm.

## Success signal

Contributors return to their impact view and come away feeling seen and
appreciated, and the page reads as a warm mirror, not a scoreboard. A leading
behavioural sign: people keep contributing after visiting it, and no one reports
chasing, comparing, or gaming their love counts.
