# Roadmap: Smart scheduling with timezone smarts

- **Status:** Shipped
- **Follows:** [[docs/roadmap/0011-flexible-visible-schedule]] · [[docs/roadmap/0059-a-place-to-be-and-a-time-that-means-something]]
- **Paired with:** [[docs/roadmap/0002-events-and-meetings]]
- **Stakeholders:** Organizer (primary, they pick the hour) · Member (primary, they are the one it lands on) · CoP Leader (secondary)
- **Theme:** Meetings & cadence
- **Date:** 2026-09-12
- **Shipped:** 2026-09-13

## Problem / Opportunity

Distributed communities struggle to find meeting times.
A 10am PT session is 6pm in Europe and 11:30pm in India.
Organizers make manual trade-offs; members in unfavorable zones attend less.
axonia showed a calendar but had no way to see who an hour actually falls on.

Underneath that gap sat a defect.
0059 gave a series a clock and taught every screen to read it, but the messages that leave the product were never part of that work.
Every session email said its hour in **UTC**, to everybody, including the people the hour was chosen for.

## Why it matters

Attendance is community.
A session at an inaccessible time is half-attended by design.

The mail half is worse than a missing feature.
A member reading "Thursday 16:00 UTC" has to do arithmetic the product already had everything it needed to do for them, and a member who does not know what UTC is reads a time that is simply wrong for them.
The product knew the session's zone and could have known the reader's, and used neither.

## What shipped

Three things, in the order they depend on each other.

**A member has a clock.**
`identity_user` gained two columns, an **observed** zone and a **declared** one, and `COALESCE(declared, observed)` is the answer everywhere.
The browser reports what it reads on mount and again whenever it changes, so somebody who moves country is followed rather than left on last year's answer; the report is sent only on drift, so the ordinary case is one comparison and no request.
A member can declare a zone of their own in their account settings and clear it again, and while a declaration stands the browser's answer is recorded underneath it and never allowed to win.
Both columns are personal data, registered as such in `IdentityPersonalDataFootprint` and therefore in the export and the erasure alike.

**Every message states its hour on the clock of the person reading it.**
`MomentLine` is the one renderer, and `MailRenderer.render` is the one place it is called, so a preview and the send it previews cannot drift: both put `scheduledAtLabel` on the context from the same facts.
A timed session reads "Thursday, 1 October 2026, 18:00 in Paris", with "(16:00 in UTC)" beside it only where the session's own zone and the reader's resolve to different offsets **at that instant** - so a Paris reader is never told that a Berlin session is "18:00 in Paris (18:00 in Berlin)".
A reader with no clock gets the session's own, which is a fact rather than a guess.
An untimed occurrence renders as a date with no zone at all, because a day does not have one.
`grep -rn UTC backend/src/main/resources/templates/mail/` now finds one comment and no copy.

**An organizer sees where an hour lands while they are still choosing it.**
`GET /communities/{slug}/member-zones` answers with the zones a community's roster reads and how many read each, counts only and no ids, carrying no candidate time - which is what makes it one request per roster rather than one per keystroke, and the same answer for every member.
The three surfaces that pick an hour (the series form, the one-off form, the reschedule dialog) each project that histogram locally onto the instant currently in the fields, on the clock that governs them: the series' own zone, the viewer's for a session belonging to none, the occurrence's governing zone in the dialog.
Shut, it is one line naming the two ends: "09:00 in Los Angeles to 23:00 in Kolkata across 3 zones".
Open, it is one row per zone, ordered west to east, each with its local hours, its head-count and a bar showing where in that zone's own day the session sits.

**A one-off now carries the zone it was typed in.** `community_session.time_zone`, filled at creation from the request's own zone, which is what the reader-clock rendering falls back to for a session that belongs to no series.
Before it, such a session had nothing but an instant, and a reader on another clock could only be told UTC.

## What this deliberately does not do

The original sketch asked for more than this, and most of it was cut on purpose rather than deferred for want of time.

- **No suggested times.** The product states the spread and lets the organizer decide. An "optimal" hour is a value judgement about whose evening is worth spending, and axonia is not the party that gets to make it.
- **No "timezone-friendly" badge, and no penalty.** An evening slot is what a good many communities meet in deliberately, often to include the very region a badge would score them down for. Marking it would be the product second-guessing a decision the community already made with more information than the product has.
- **No attendance-by-timezone tracking, and no no-show rates by region.** That is a surveillance surface aimed at regions rather than a scheduling aid, and the counts it needs are per person where everything here is per zone.
- **Nothing in the public directory.** The spread is a roster fact. It is visible to a member of the community and to nobody else, which the endpoint enforces rather than the UI.

## The open questions, answered

- **How do we handle members with flexible availability vs. fixed schedules?** **Availability is not modelled at all.** A zone is measurable from the browser and a member can correct it; an availability calendar is a second product, and every version of it asks members to maintain something they will not maintain.
- **Should the system penalize sessions at "bad" times for large regions, or just inform?** **Inform, and grade nothing.** See above.
- **Do we surface this in the public directory?** **No.** Member-only, enforced server-side.
- **How does this interact with recording and async attendance?** **It does not, and that is the honest answer today.** Neither exists yet. When they do, the spread is the input that says which regions most need them.

## Still owed

- **The in-app notification panel reads the session's clock, not the reader's own.** `JdbcNotificationCentre` and `NotificationEntryBuilders` render from the same frozen facts as the mail, and they now say "at 16:00 in Paris" where they used to print a bare hour that was silently UTC - a strict improvement, and not the full one. The panel is per person and could take that person's clock exactly as a send does; the design named mail and chat, so it was not widened here.
- **Neither new surface has been seen in a browser.** The account timezone card and the spread panel are covered by unit tests and by a static mockup rendered at two widths; nothing has driven the real stack end to end.
- **Nothing reports a community whose roster has no clocks at all.** A community whose members have never opened the product in a browser gets no spread and no explanation, which reads identically to a community that spans one zone. It is the right silence for the common case and the wrong one for a brand-new community, and telling the two apart needs a count of members without a clock, which the endpoint deliberately does not return.
- **A zone is never inferred from anything but a browser.** A member provisioned by SCIM who has not yet signed in has no clock, so they are absent from the spread their organizer is reading. The directory often knows where they sit; reading it was out of scope.
