# Roadmap: Communities and membership

- **Status:** Shipped
- **Stakeholders:** CoP Leader (primary), Member (secondary)
- **Theme:** CoP operations
- **Date:** 2026-05-31

## Problem / Opportunity

Today a CoP has no home. A Leader spinning up a Guild, Chapter, or craft circle
has nowhere to define what it is, state its purpose, or let engineers find and
join it. Membership lives in scattered Slack channels and spreadsheets, so there
is no source of truth for who belongs, who leads, or what the community is even
about. This is the foundational gap: until a community and its members exist as
first-class things, none of the other epics have anything to attach to.

## Why it matters

This is the enabler the whole product stands on — every other epic assumes "a
community exists and has members." On its own it also removes real pain: it gives
new engineers a way to *discover* communities to join, and gives the Leader a
legitimacy and identity anchor for the group. The value here is an enabler plus a
better joining experience, not a standalone ROI story — don't oversell it.

## Sketch

Create a community with an identity (name, purpose/charter, and the label the org
actually uses — Guild, Chapter, etc.), roles (at least Leader and Member), and a
join/leave flow. Add a directory so engineers can browse and self-join existing
communities. This is the core bounded context every other context integrates
with.

## Open questions

- Open self-serve join vs. approval/invite — and who decides?
- Who can create a community: any engineer, or only with Leadership sanction?
- How does a community map to org structure (team/department) — and does that
  mapping belong here or in the Enterprise epic?
- What is the minimum useful "charter" that helps without becoming bureaucracy?
- One person clearly belongs to many communities — anything that complicates?

## Success signal

A Leader can stand up a community and have members join without manually chasing
people, and a new engineer can discover an existing community and self-join
without an introduction.
