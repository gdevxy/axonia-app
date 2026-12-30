# Roadmap: A place to be, and a time that means something

- **Status:** Shipped
- **Follows:** [[docs/roadmap/0058-a-place-in-the-week-and-a-room-to-join]]
- **Stakeholders:** CoP Leader (primary, who records where and when the community meets) · Member (secondary, who has to find both)
- **Theme:** Meetings & cadence (secondary: Communication & reach)
- **Date:** 2026-08-16

## Problem / Opportunity

0058 gave a session a "where" and gave a series a zone.
Using them revealed that both stop short of what a community actually needs to say.

The where is a single URL, refused unless it starts with `http`.
A community that meets in a building cannot record the building, and a community whose guests need a meeting ID and a passcode has nowhere to put them.
The field is labelled "Meeting room", which promises more than the column can hold.

The when is worse, because it is quietly wrong in three places.
A session with no time is stored as midnight and then read back inconsistently: the timeline hides it, the session card renders it as 02:00, and the calendar feed publishes it as a real hour.
A typed time has no stated zone outside the series form, so an organizer working from another country moves a community's session by an offset nobody sees.
And the two ways to reschedule are not the same operation, with the calendar offering a date where the session page offers a date, a time and a room.

## Why it matters

The room half is straightforward capability: communities that meet in person, or that admit guests, currently cannot describe their own sessions.

The time half is a correctness problem, and one of the three defects is a regression this repo shipped.
The timeline decides an occurrence is untimed by testing for midnight UTC.
That was true until 0058 let a series carry a zone, and it is false the moment an organizer picks one, at which point the timeline starts printing an hour that nobody chose.
No gate can see it, because every series in the test suite either has a preferred time or sits in UTC.

The unifying claim is smaller than a feature and worth stating plainly: a schedule that renders a time nobody set, or accepts a time without saying what it means, is not a schedule anyone should plan a week around.

## Sketch

The room becomes a place with three parts, in one order everywhere: a location, a join link, and free-text joining details.
The three travel together, so an occurrence either inherits the series' place entire or defines its own entire, and a passcode can never outlive the link it belonged to.
Only the join link is validated as a URL.

A session records whether its time was chosen, rather than encoding the absence as midnight, so every reader agrees about an occurrence with no hour and an untimed session can stay untimed.
Wherever a time is typed the governing zone is stated, and for an occurrence of a series that zone is the community's rather than the browser's.

One themed date-and-time control replaces the last three native inputs, and one reschedule dialog sits behind both the session page and the calendar, so neither path can do less than the other.

## Open questions

None outstanding.
The four decisions this needed, on inheritance, on how an untimed occurrence is modelled, on whose clock a typed time means, and on whether joining details reach the public feed, are settled in the design.

## Success signal

Communities that record a location, which is the capability that did not exist: the share of active communities whose sessions carry one, and whether any of them are in-person only.

Alongside it, the absence signal that matters more: no session anywhere rendering a clock time that no organizer set.
