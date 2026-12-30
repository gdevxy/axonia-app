# Roadmap: Bot as interface

- **Status:** Idea
- **Stakeholders:** Member (primary), CoP Leader (secondary)
- **Theme:** Enterprise / platform (integration, toward a *Community intelligence* surface)
- **Date:** 2026-06-06

## Problem / Opportunity

Members live in Teams and Slack all day; a separate web app is one more tab they
forget to open, and the activation energy to "go to Axonia and propose a topic"
is exactly the friction that keeps lurkers lurking. The community's surface should
meet engineers where they already are. Today every interaction requires leaving the
conversation, which quietly caps participation to the people already motivated
enough to visit.

## Why it matters

This is the first concrete step from a *destination* product toward the
*intelligence-layer-on-top* positioning, taken at low risk: a bot that acts as an
**interface** to capabilities the product already has (propose a topic, see what's
upcoming, volunteer to host, ask who knows X). It is *not* a bot that analyses
conversations. It lowers the activation energy for the Member triangle-corner and
starts normalizing Axonia inside the tools that matter, without touching the
trust-sensitive question of reading channel content. Value is reduced friction and
wider reach (a leading indicator), not a new capability.

## Sketch

A Teams/Slack bot exposing the existing member loop through chat commands (e.g.
`@axonia suggest topic`, `@axonia upcoming`, `@axonia volunteer`, `@axonia who knows
Kafka?`) as another **adapter over the existing ports**, so the domain doesn't
change. It only *writes intent the user explicitly types*; it does **not** read or
mine ambient conversation (that is the deferred signal-extraction bet, kept firmly
out of scope here).

## Open questions

- Teams first or Slack first: which does the first real customer live in?
- How does bot identity map to an Axonia user before the identity/SSO epic
  ([[docs/roadmap/0006-enterprise-foundation]]) lands? Does this need it first?
- Which two or three commands are worth shipping before the rest is noise?
- Where do replies link back to the web app vs. stay fully in-chat?
- Does a write-only bot pull enough weight, or will people expect it to "listen"
  (and how do we hold that line on trust)?

## Success signal

A meaningful share of topic proposals, volunteer signals, and "who knows X" lookups
arrive through the bot rather than the web app, and Members who never opened the app
participate through chat.
