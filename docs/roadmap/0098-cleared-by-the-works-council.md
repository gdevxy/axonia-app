# Roadmap: Cleared by the works council

- **Status:** Idea
- **Stakeholders:** Leadership / Sponsor (primary) · Member (secondary)
- **Theme:** Trust & compliance surface
- **Date:** 2026-09-24
- **Origin:** comparison with other mentoring and community tools (2026-09-24)
- **Follows:** [[docs/roadmap/0046-the-public-trust-surface]]

## Problem / Opportunity

In Germany, Austria and much of the DACH region, software that can show what employees do needs the works council's agreement before rollout.
Axonia's expertise graph is built from activity, shows members by default without opt-in, and draws faces on well-attended talks.
A works council may reasonably ask whether that is behaviour or performance monitoring, and today axonia has no document that answers the question, no organization-level switch that changes the default, and no statement of what it does not do.
A review can stall for months on this, whatever the product is worth.

## Why it matters

This is a precondition, not a feature: without it, a company with a works council cannot adopt axonia.
Axonia's design already carries most of the answers (no scores, no leaderboards, no person as a node, opt-out, hide, dismiss, aggregate-only health), and they are scattered across product documents a works council will never read.
Stating them once, and making the few defaults an organization might need to change changeable, turns a principle into something a company can sign.

## Sketch

A document a company can hand to their works council and data protection officer: what axonia records about people, what it derives, what it never does, who can see what, and how a member controls it.
Probably one or two organization-level switches where a council may insist, such as making the expertise graph opt-in instead of opt-out.
A plain position on AI features as they arrive, and a way for members to decline them.

## Open questions

- Which defaults do councils actually push back on? This needs one or two real conversations, not a guess.
- Does an opt-in expertise graph still work, or does it hollow out the cold-start fixes?
- Is a model works agreement (Betriebsvereinbarung template) worth offering?
- Does Switzerland, with a weaker co-determination regime, need anything different?
- Do ISO 27001 or SOC 2 come up in the same review, and when does that become its own item?

## Success signal

A company in the DACH region passes its works council without a bespoke exchange lasting months.
