# Roadmap: Community look & feel

- **Status:** Shipped
- **Stakeholders:** CoP Leader / Organizer (primary); Member (secondary, as audience)
- **Theme:** Motivation & participation (community identity & belonging)
- **Date:** 2026-06-15

## Problem / Opportunity

Every community in axonia looks the same. The community home presents a real
identity (kind, description, member count, a Join call-to-action), but it is
purely textual: no badge, no banner, nothing that makes a community feel like
*this* community. An Organizer who has invested in their Guild has no way to give
it a face, and a Member arriving at yet another identical page gets no signal that
this is a distinct, living, cared-for space. Visual identity is the cheapest,
most visible expression of ownership a Leader has, and today it's missing.

## Why it matters

Identity and belonging are participation levers, not decoration: people show up
for and contribute to spaces that feel like *theirs*. Letting an Organizer brand
their community (a badge, a hero banner, an accent color) is low effort for them
and a clear "this is a real, owned community" signal for Members. The honest
caveat: branding won't revive a dead community, and we shouldn't claim a hard
engagement or ROI number from it. The defensible value is a better first
impression and a sense of ownership for the Leader: a leading indicator of
investment, not a business outcome.

## Sketch

Let an Organizer customize a community's look & feel: a **badge** (small logo/mark),
a **hero image** (banner behind the existing identity text), and a single **accent
color** that tints the community's UI. Uploaded media lives in CloudFlare R2
(S3-compatible), served publicly via `cf.axonia.dev`. Branding is per-community and
self-serve: each Organizer sets their own, no org approval gate. Communities with
no custom look & feel fall back to today's clean default. A future, separate layer
adds **tenant-level** branding (a company logo at minimum) sitting above the
per-community customization, explicitly out of scope for this item.

## Open questions

- **Tenant guardrails (deferred but real):** when org-level look & feel arrives,
  does it merely *add* a company logo, or also *constrain* what communities may do
  (approved palette, required contrast)? Shipping per-community freedom now is a
  bet that we won't need to retrofit hard constraints.
- **Accessibility:** a free accent color can produce unreadable contrast. Do we
  constrain the picker, auto-derive accessible shades, or only tint
  contrast-safe surfaces?
- **Where the accent actually shows:** which surfaces does it tint (buttons,
  highlights, the hero) without fighting the product's own design system?
- **Image handling:** uploads need size/aspect/format limits and likely server-side
  processing (resize/crop for badge vs. wide hero). Plus the unglamorous bits:
  who can upload, replacing/removing media, and moderation of inappropriate images.
- **Scope creep watch:** does "accent color" stay one color, or pull in secondary
  colors, taglines, and typography (i.e. drift toward a full theme)?

## Success signal

A meaningful share of active communities set at least a badge or hero within the
first weeks (Organizers reach for it unprompted) and the customized homes are
visibly distinct from the default. A behavior change (Leaders branding their
space) over a fabricated engagement metric.
