# Roadmap: A roundup worth reading

- **Status:** Shipped
- **Stakeholders:** Member (primary, they receive it) · CoP Leader (secondary, they decide whether it goes and answer for what it says)
- **Theme:** Communication & reach
- **Date:** 2026-08-07

> **Why this exists.** Found by driving the shipped feature end to end after
> [[docs/roadmap/0048-the-periodic-roundup]] landed.
> Everything below is a defect or a gap in what 0048 built, not a new capability.

## Problem / Opportunity

0048 gave the organization a quarterly letter.
Reading the mail it actually renders, against real data, three things are wrong at once.

**The one figure it prints about knowledge is measuring something nobody meant.**
"What was captured" counts rows whose `artifact.created_at` falls in the quarter, organization-wide, with no relation to sessions.
Knowledge written down in August about a session held in May is invisible to that quarter and will be counted in the next one, detached from the session it documents.
An artifact created in the quarter and attached to nothing counts as the quarter's output.
Local data carries both cases today.

**The letter renders the past as counts and the future as content.**
Six numbers describe what happened and not one noun.
Four talks were given and the letter never names one of them; meanwhile every upcoming session gets its title, its community and its date, printed as a flat list that repeats the same two guild names nine times.
The result is a quarterly that is mostly about next quarter.

**The two surfaces around it are wrong in smaller ways.**
The preview shows a 1400px email through a 620x450 porthole with two nested scrollbars.
The switch that decides whether an entire organization gets mailed sits on the page documented as "identity and switching", beside the button for changing which tenant you are in.

## Why it matters

A quarterly is the one message that asks for nothing and simply says the work was seen.
A quarterly that cannot name a single thing anyone did fails at the only job it has, and one that opens "No sessions were held over the quarter" while the sessions page shows three of them spends trust rather than building it.

The capture defect is the sharper half: it is not a matter of taste but a figure that is wrong, in a letter addressed to every member of the organization, and it will stay wrong every quarter until the port is changed.

## Scope

- Recount captured knowledge from `artifact_attachment` against sessions held in the quarter, not from `artifact.created_at`.
- Redraw the letter around one card per community, carrying that community's sessions and its own next session, so "What is coming" disappears as a section.
- Widen the session, artifact and community ports to carry the nouns the letter now prints, and add a tag port for the topic cloud.
- Make the preview a full-viewport takeover with a desktop/phone width toggle, shared with the session release preview.
- Give the organization a `Notifications` settings section, sibling to the account one, and return `general` to identity and switching.

Out of scope, decided rather than deferred: action points stay out of the quarterly, and library contributions unconnected to a session stop being counted at all.
The design records the reasoning for both.
