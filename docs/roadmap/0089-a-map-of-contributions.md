# Roadmap: A map of contributions

- **Status:** Shipped
- **Stakeholders:** Member (primary, orienting in a practice they are new to); CoP Leader (secondary, seeing the shape of what their community has actually done)
- **Theme:** Discoverability
- **Date:** 2026-09-21
- **Follows:** [[docs/roadmap/0066-the-shape-of-what-a-community-knows]]
- **Decision:** [[docs/adr/0046-the-map-draws-contributions-and-a-face-belongs-to-the-contribution]]

> **Shipped.** The Expertise map's unit is no longer a tag, it is a contribution: one real record
> with an author, a date, a title and a page to open.
> Contributions raise the ground into a terrain, readable as a globe or flat, and the same
> contributions read a second way as a stream over time.
> A talk that filled a room carries its presenter's face.

## Problem / Opportunity

[[docs/roadmap/0066-the-shape-of-what-a-community-knows]] shipped a map of areas and the links between them, and it did what it set out to do: it made relationships visible where the topic cloud could not.
What it could not do is feel like a place.

The reason is structural rather than cosmetic.
An area is already an aggregate, and a community has a few dozen of them however much it has done.
So the picture can never be dense, and density is what separates a territory from a diagram.
Nothing on it could be opened, because an area has no page of its own.
Nothing on it had a date, an author or a title, because the aggregate discarded all three before anything was drawn.

The rest of the page was not thin: the readings carry every fact, the search reaches a practitioner, the evidence trail names the talk and links to the session.
The map was the one surface showing the least while taking the most room.

## Why it matters

A community with twenty-three areas has thousands of contributions, and they were already in the database.
Drawing those instead turns a diagram of a summary into a record of what the community actually did, at a density where scale becomes legible and any single mark can be opened.

The honest value is the same as 0066's and no larger: faster orientation, and reaching a practitioner through a topic the Member would never have typed.
What is new is that the map now answers a second question, *when*, which the areas view structurally could not, and that a Member who sees something interesting can click it and read the thing itself.

There is a second reason this was worth building well.
A map of a community's practice, dense and alive, is the most persuasive single artefact this product can show someone who has never used it, which makes it the natural candidate for the live vignette on the front door ([[docs/product/marketing]]).
That placement is not built here, but the readings take data as props and know nothing about the Expertise page, and the renderer is behind a dynamic import, so it is a placement decision rather than a rewrite.

## Shipped

**The unit is a contribution.**
One mark is one surviving `expertise_signal` row.
Areas remain, as the regions contributions land in, so what sits next to what is unchanged: the terrain is built on the old map's own force layout.

**Two readings, on two axes of control.**
The *terrain* reads space as adjacency, with contribution density raised into a heightfield, and toggles between a globe and a flat plane that are one layout under two projections.
The *stream* reads space as time, with one stacked density band per neighbourhood, and names the first and last day of the window it covers.
Neither touches the readings panel, which still carries every fact and is what the map remains decorative to.

**Four glyphs, with an honest level of detail.**
A microphone for a talk, a page for an artifact, a question mark for an offered topic, a check for a closed action item.
Below seven pixels no icon survives, so the map stops pretending and falls back to four shapes chosen for staying distinguishable rather than for meaning anything.
Zoom is what carries a mark back over that line, on the wheel and on two buttons, so the real icon is reachable without a mouse.

**Faces, kept scarce on purpose.**
A well-attended talk carries its presenter's face.
The gate is the contribution's reach, never the person's record, and it is a percentile of the community's own attendance so a small guild is not ruled out in advance.
[[docs/adr/0046-the-map-draws-contributions-and-a-face-belongs-to-the-contribution]] records why that is not the people-leaderboard 0066 rules out, and what would make it one.

**An offer is a halo.**
[[docs/adr/0045-the-map-draws-a-declaration-but-never-measures-it]]'s rule survives the change of unit: an area carried only by declarations is an outline on open water, and a declaration is never a mark, because nothing happened at a time and there is nothing to open.

**Two defects fixed on the way.**
The client's zod enums listed three members each where the backend emits four, so a closed action item broke the evidence parse outright; and once it stopped throwing, a `Record` keyed by the same enum rendered `undefined` and took the render down with it.

## What it costs

- The map needs WebGL2. Without it, and below the `md` breakpoint, the readings panel stands alone, which it is complete enough to do.
- The payload is capped at 5,000 contributions, newest first. No number the page states comes from it, so the cap never changes a fact, but past it the map is a window on recent history rather than the whole record, and it says so.
- The globe permanently hides a hemisphere. That is what the flat reading is for.

## Not in this item

- The marketing vignette placement.
- Real-time updates: the payload is as fresh as any other read on the page.
- Search or filter inside the map itself. The readings panel already filters, and a second filter surface before anyone has used the first is a guess.
