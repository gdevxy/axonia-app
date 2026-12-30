# Roadmap: The shape of a practitioner

- **Status:** Shipped
- **Decision:** [[docs/adr/0049-a-practitioners-shape-is-shown-only-to-that-practitioner]]
- **Stakeholders:** Member (primary) · CoP Leader (secondary)
- **Theme:** Discoverability
- **Date:** 2026-09-24
- **Origin:** comparison with other mentoring and community tools (2026-09-24)
- **Follows:** [[docs/roadmap/0082-skill-and-expertise-inventory]] · [[docs/roadmap/0090-the-areas-a-leader-can-name]]
- **Paired with:** [[docs/roadmap/0092-what-i-want-to-learn]]

> **Shipped.** A member sees their own shape in one community on their own expertise page, between the header and the toolbar.
> Its axes are the community's groups exactly as the map draws them; each axis reaches the tier the member holds there, after hidden areas, dismissed signals and an opt-out, and carries an *Open to questions* or *Want to learn* mark beside its name, never as geometry.
> It is self-only: no read returns another member's shape, and no view puts two side by side.
> The frontend assembles it from the self view, the map and learning's own public read; no new backend read of another member's data was added.
> The section is absent with no community in scope, an opt-out, fewer than three axes, nothing to show, or a failed map read, and it says so in one line rather than drawing when the map itself has nothing grouped.
> A leader-facing or shared view stays out, as ADR-0049 decided.

## Problem / Opportunity

A member's expertise profile is a list: areas grouped by tier, each with its evidence.
It answers "am I a practitioner in kafka?" but not "what kind of practitioner am I?".
Someone who is deep in streaming and shallow everywhere else, and someone who touches six neighbourhoods lightly, read as two lists of chips of similar length.
A radar answers the same question as one shape, which is easy to read and to remember.
Axonia has the better data behind such a shape (demonstrated practice, not a self-assessment) and no way to see it at a glance.

## Why it matters

A shape is read in a second and remembered, where a list is scanned and forgotten.
For a member it is a mirror of where their practice sits in this community, which supports competence without a score to grow.
For a leader looking at a "who knows X?" result it may say breadth versus depth faster than the evidence lines do.
The honest value is recognition and faster reading, not a measurement of how good anybody is.

## Sketch

One radar per member per community, its axes being the areas a leader named, or the detected neighbourhoods where nobody named any.
Each axis reaches as far as the member's tier there (interested, contributor, practitioner), drawn as rings rather than a number, so the drawing restates the evidence and invents nothing.
A declared area shows as a dashed outline and never as filled ground, the same rule the topic map follows, and what the member wants to learn could be a second overlay once that exists.

## Open questions

- Who sees it: the member alone, like My impact, or everybody who can already read the member's evidence in search?
- Two radars side by side are a comparison between people. Is that a leaderboard by another name, and does it need to stay self-only because of it?
- What happens with fewer than three axes, or with thirty? Does the shape need a minimum and maximum vocabulary like the neighbourhood rule?
- Should the axis reach only the tier, or also depth within a tier (how many talks), and would depth quietly become the score the product refuses?
- Does an organization-wide shape across communities make sense for one person, or does each community's vocabulary make that meaningless?

## Success signal

Members open their own shape and come back to it, and leaders mention it when choosing a speaker, while nobody describes it as being scored.
