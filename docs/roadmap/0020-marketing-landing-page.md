# Roadmap: Marketing landing page

- **Status:** Shipped
- **Stakeholders:** CoP Leader and engineering leadership looking for a tool (primary) · Leadership / Sponsor
- **Theme:** Go-to-market
- **Date:** 2026-07-03

> **Priority note (2026-07-03):** this is the **immediate next piece of work**, ahead of
> [[docs/roadmap/0019-enterprise-go-live-production-keycloak-and-live-entra]]. Before investing
> in the enterprise go-live wiring, we want a public front door for the product.

## Problem / Opportunity

axonia has a real product behind an authenticated wall but **no public face**. There is no
marketing/landing page - nothing a stranger can land on to understand what axonia is,
who it's for, and why it matters, before ever signing in. Every other epic has been about the
logged-in product; this is the first outward-facing surface. Without it there is no way
to explain the value or to give somebody evaluating axonia a credible first impression.

## Why it matters

People decide whether to try a product before they sign in. A landing page turns "a demo behind a login"
into "a product a stranger can evaluate." It also sets the brand and tone that the rest of the
product's look & feel ([[docs/roadmap/0014-community-look-and-feel]]) should cohere with. The
value is being understood, not end-user functionality.

## Sketch

A public, unauthenticated marketing page for axonia (the SaaS for Software Engineering
Communities of Practice). Likely lives as a public route in `frontend/` (or a distinct static
surface — an open question below), outside the authenticated app shell. Content probably
covers: what a CoP is and the problem axonia solves, the core capabilities (communities,
sessions, knowledge capture, health & value, recognition), who it's for, and a clear
call-to-action. Design should reuse the existing frontend design language where it makes
sense, but a marketing page has different rules from the in-app UI — it's persuasive, not
operational.

**This roadmap entry only records the intent and priority.** The actual scope, structure, and
copy should come out of a dedicated brainstorm before any build — this is a fresh, outward-
facing surface with real product-positioning decisions, not a mechanical add.

## Open questions

- **Where does it live?** A public route in the existing Vite/React frontend (shares the
  build, the design system, deploys together) vs. a separate static site (independent deploy
  cadence, lighter, but a second surface to maintain). Leaning toward a public route in the
  existing frontend unless there's a reason not to.
- What is the actual **positioning and message** - who is it speaking to
  (CoP leader? eng leadership/sponsor?), and what's the single most important thing to say?
- How much of the **real product** do we show (screenshots, live demo, video) vs. tell?
- Is there a **call-to-action** beyond "learn more" yet - a waitlist, a
  self-serve sign-up? (Ties to whether self-serve onboarding exists.)
- Does this need its own **brand/visual identity** work, or does it inherit the in-app look &
  feel directly?

## Success signal

A stranger can land on axonia's public page, understand within a minute what the product is
and whether it's for them, and have a clear next step to take — and it reads as a credible,
real product rather than an internal tool with the login removed.
