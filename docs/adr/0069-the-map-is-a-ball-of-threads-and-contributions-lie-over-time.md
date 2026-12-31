# ADR-0069: The map is a ball of threads, and contributions lie over time

- **Status:** Accepted
- **Date:** 2026-12-31
- **Scope:** Repository-wide (the `expertise` bounded context)
- **Amends:** [[docs/adr/0045-the-map-draws-a-declaration-but-never-measures-it.md]] · [[docs/adr/0046-the-map-draws-contributions-and-a-face-belongs-to-the-contribution.md]]

## Decision

**The map draws tags and subjects as knots, and what they share as threads.**
A knot is one canonical tag or one subject a leader named.
A thread ties two knots that the same people know, a subject to the tags it holds, and two subjects whose tags are tied.
What shares people is pulled together, and so are a subject and its tags, so nearness on the picture means shared people or a shared subject.
The same graph always lies the same way.

It is one graph with two shapes, a ball and a plane, and the reader turns one into the other without losing what is picked.

**A contribution is drawn on one picture only, *Over time*.**
There the unit stays what ADR-0046 made it: one mark is one `expertise_signal` row with an author, a date, a title and a page to open.
A date is what a contribution has and a tag has not, so the picture that shows contributions is the one laid out by date.

**No picture draws a face.**
ADR-0046 allowed a face on a well attended talk, as a property of the event.
That permission is withdrawn: a contribution's author is named in the strip that opens for it, and nowhere on the drawing.
What ADR-0046 forbids stays forbidden: nothing is sized by a person's output and nobody is ordered.

**An offer is a dashed ring round a tag's knot.**
The rule of ADR-0045 is unchanged: a declaration is drawn and never measured, and a tag carried only by declarations is on the map and in no reading.

**The knots are page elements, and only the threads are painted.**
Every knot is a button with a name, reachable by keyboard and by a screen reader, placed on each frame where the threads meet.
Without a graphics card the threads are missing and nothing else is.

## Context

The terrain of ADR-0046 answered a real shortage: a few dozen circles were too thin a picture.
It paid for it with a second visual language, seas, coasts and summits, that no other page of the product speaks.
Since then every page shows a subject as a coloured thread, and the map was the one place where the same subject was a landmass.

Density no longer needs a mark per contribution.
Threads carry it, because what a community shares grows with its people and its tags.

The terrain also could not say what its shapes meant without a legend.
A thread between two knots says that they belong together before anything is read.

## Alternatives considered

**Restyling the terrain in the colours of the threads.**
Rejected because the metaphor was the problem: height, coast and open water still had to be explained.

**Dropping the picture over time.**
Rejected because it is the only place where one can see when a subject arrived and open the talk that brought it.

**Drawing the names and knots in WebGL as well.**
Rejected because a painted knot has no name, no focus and no text size of its own, and a page that then repeats every knot invisibly for the keyboard has two pictures to keep equal.

## Consequences

- The projection exists twice, in the shader for threads and in TypeScript for knots, and both must change together.
- three.js is loaded only for *Over time*; the ball has its own small painter.
- At most 900 links are drawn, the strongest first, with at most about 5,000 fibres, and the more there are the less light each gives.
- Attendance is no longer read for the map: it decided on faces and on nothing else.
- The contributions are still fetched with the map, because a term also matches their titles and authors.

## Trade-offs

A reader who wants to see how much a community did now has to choose *Over time*; the ball does not show it.
A community with few overlapping people gets a ball with few threads, which is true and looks sparse.
