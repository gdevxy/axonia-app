---
name: ax-brainstorm
description: >-
  Shape a raw idea for the axonia product — a SaaS for Software Engineering
  Communities of Practice (CoPs) — into a small, high-level roadmap item in
  docs/roadmap/. This is the FIRST step in the product funnel: idea discovery and
  framing, not implementation design. Use whenever the user is exploring,
  floating, or trying to pin down a new feature, capability, or opportunity for
  the product, or is unsure what they want and needs help discovering directions.
  Domain-loaded: it knows Community-of-Practice theory, the three stakeholders
  (CoP Leader, Member, Leadership), and patterns for value/ROI, motivation,
  knowledge sharing, events, and enterprise integration. Converges on a
  problem-first "opportunity brief", then hands off to the superpowers
  brainstorming/writing-plans skills later — it does not design solutions or write
  code itself.
---

# Axonia Brainstorm

Turn a half-formed product idea into a **small, high-level roadmap item** for
axonia — a SaaS for **Software Engineering Communities of Practice (CoPs)**. The
output is a problem-first *opportunity brief* in `docs/roadmap/` — a seed, not a
spec. When the user later wants to actually build it, the superpowers
`brainstorming` → `writing-plans` skills expand that seed into a design and an
implementation plan. Your job ends at a sharp, well-framed seed.

A note on naming: a Community of Practice is the umbrella concept; organizations
brand them differently — **Guild**, **Chapter**, craft circle, etc. Use
"Community of Practice (CoP)" as the neutral term and don't assume any one label.

## What this skill is (and is not)

This sits at the **very front of the funnel**: a user has a fuzzy thought about the
product and needs help discovering and framing it. The whole point of the domain
primer is that the user often *doesn't know what they want yet* — so you bring
knowledge to the table, not just a blank questionnaire.

- **It IS:** collaborative idea-shaping that ends with one concise roadmap file
  capturing *what problem, for whom, why it matters, and what's still unknown*.
- **It is NOT:** solution design, architecture, data models, UI, or code. The
  moment you feel the urge to specify *how* it's built, you've gone too deep —
  that's the superpowers brainstorming skill's job, in a later session.

Resist the pull toward detail. The value of a roadmap item is **altitude**: a
sponsor or future-you can read it in 60 seconds and understand the bet. A roadmap
item that reads like a spec has failed.

## The stakeholders (always keep these three in view)

Every CoP feature serves some mix of three personas whose needs pull in different
directions — naming *which* one a feature is really for is half the work of a good
roadmap item:

- **CoP Leader** — organizes the community, runs meetings, drives engagement (a.k.a.
  Guild Lead, Chapter Lead, coordinator). Drowning in invisible labor; fears
  burnout; must justify the community to sponsors.
- **Member** — participates, learns, contributes — in scarce time between sprint
  commitments. Mostly peripheral by design; easily becomes a passive lurker.
- **Leadership / Sponsor** — funds the community with paid hours; wants visible
  value (ROI, reuse, retention) it can defend in a budget review.

The recurring product tension: the Leader needs *low effort*, the Member needs
*low-friction value*, Leadership needs *hard evidence*. A feature usually trades
against this triangle — surface the trade-off rather than pretending it's free.

## The theme catalog

Ideas usually land in one of these areas. Use them to orient, and as a vocabulary
for the brief's `Theme` field:

- **Value capture / ROI** — making the community's worth visible to Leadership.
- **Motivation & participation** — getting Members to show up and contribute.
- **Knowledge sharing & content** — talks, RFCs, dojos; capturing and *reusing* it.
- **Discoverability** — finding past events, recordings, artifacts again.
- **Meetings & cadence** — prep, agendas, async pre-reads, rhythm, follow-up.
- **CoP operations** — formats, roles, succession, health, lifecycle.
- **Enterprise / platform** — SSO/SAML/SCIM, multi-tenancy, org-boundary mapping.

**This catalog is a map, not a fence.** It reflects the areas surfaced so far — it
is certainly incomplete, and the most valuable ideas may live in a blank spot on
it. Stay alert to themes it doesn't name: onboarding and discovery of *new*
members, mentorship and skill growth, cross-community or cross-company
collaboration, governance and moderation, integrations with the tools engineers
already live in (Slack, calendar, repos, wikis), accessibility, notifications,
privacy, AI assistance, and whatever else the user gestures at. When an idea
doesn't fit a listed theme, that's a signal to *name a new theme*, not to bend the
idea to fit. Periodically ask yourself: "what about this user's world are these
themes blind to?" — and follow that thread.

## The domain primer is your secret weapon

`references/domain-primer.md` is a cited, idea-generative reference covering the
themes above in depth — CoP theory, the Spotify-model caveat, value-creation
cycles, Self-Determination Theory and why naive gamification backfires, event
formats, meeting practice, enterprise identity, and the known failure modes of
communities. Every section ends with **"Brainstorm hooks"** — provocative angles to
pull on.

**Read it whenever** the conversation touches its subject matter and you want to
bring real substance — especially when the user is stuck, asks for ideas, or floats
something you want to deepen. It's what makes this brainstorm better than a generic
one. Don't dump it on the user; metabolize it and offer the one or two hooks that
fit. Note where its evidence is contested (gamification, ROI attribution) so the
brief targets real problems honestly instead of repeating folklore. But the primer,
like the theme catalog, is a starting point — don't let it cap the conversation to
only what it happens to cover.

## Process

Follow these as steps, adapting to how formed the idea already is. A crisp idea may
fly through; a vague one lingers in steps 2–4. Work conversationally — **one
question at a time**, never a wall of questions.

### 1. Get context

Read `docs/adr/0001-documentation-structure.md` (the rule for what `docs/roadmap/`
is for and how files are named) and skim existing `docs/roadmap/` and
`docs/product/` so the new idea builds on what's already captured or current, and
you don't duplicate an existing item. Mention anything relevant you find.

### 2. Frame the idea

Pin down the essentials, asking only for what's missing — pull what you can from
what the user already said:

- **Who is it for?** Which of the three stakeholders, primarily? (A feature that
  claims to serve all three equally is usually unfocused — push for the *primary*.)
- **What problem or opportunity?** What's painful, missing, or possible today?
- **Which theme** does it touch — or is it a theme the catalog doesn't yet name?

Prefer multiple-choice or "is it more A or B?" framings — they're easier to answer
than open-ended ones and help an unsure user commit.

### 3. Diverge when the user is unsure (the balanced move)

This is the tailored heart of the skill. When the user genuinely doesn't know what
they want, or says "give me ideas", don't interrogate an empty idea — **generate**.
Pull 2-3 concrete directions from the relevant primer section's brainstorm hooks
(and from areas the catalog doesn't cover), frame them as a short menu with a
sentence each, and let the user react. Reacting to options is far easier than
inventing from nothing.

Lead with a recommendation and your reasoning when you have one. Then **converge**:
once the user leans toward a direction, stop offering more and sharpen that one.
Default to *asking first* and offering options when the user is stuck or asks for
them — that's the balance. Don't railroad an idea the user already holds.

### 4. Pressure-test, lightly

Before writing, sharpen three things without designing a solution:

- **Problem clarity** — can you state the pain in one sentence, for a named
  stakeholder? If it's still mushy, you're not ready to write.
- **Value hypothesis** — *why does this matter?* For ROI-flavored ideas, remember
  the primer's honest caveat: leading indicators and value *stories* are
  defensible; hard-dollar attribution usually isn't. Don't let the brief overclaim.
- **Open questions** — what's genuinely unknown? These are valuable; capturing them
  is what makes the brief a good seed. Don't paper over them.

Keep it proportional — a small idea needs a light touch, not an interrogation.

### 5. Reflect the brief back, then write it

Briefly play back the shape ("So: a brief for *X*, primarily for the *Leader*,
under *Meetings & cadence*, because *Y*") and get a nod. Then write the file.

**Numbering & filename.** Match the repo's ADR convention: roadmap items live at
`docs/roadmap/NNNN-kebab-case-title.md` with a zero-padded, four-digit, independent
sequence. Find the next number:

```sh
ls docs/roadmap | grep -E '^[0-9]{4}-' | sort | tail -1
```

If the folder has no numbered items yet, the first is `0001`.

**Date.** Use the real current date — run `date +%Y-%m-%d`, never guess.

**Template — the opportunity brief.** Keep every section short; this is the whole
file, not an outline to expand:

```markdown
# Roadmap: <Title in sentence case>

- **Status:** Idea | Exploring | Ready-to-plan
- **Stakeholders:** <primary, e.g. CoP Leader> (and any secondary)
- **Theme:** <from the theme catalog, or a new one you name>
- **Date:** YYYY-MM-DD

## Problem / Opportunity

<What's painful, missing, or newly possible — and for whom. One short paragraph.
Name the stakeholder's pain concretely. This is the load-bearing section.>

## Why it matters

<The value / ROI hypothesis — why this is worth doing. Be honest about whether the
value is a leading indicator / better experience vs a hard business outcome.>

## Sketch

<2-4 sentences of the rough idea or direction. High-level only — the shape of a
possible solution, NOT a design. It's fine for this to stay deliberately open.>

## Open questions

<Bulleted list of what's genuinely unknown or undecided — product, value, or
feasibility questions a later brainstorm/plan must resolve. Honest unknowns here
make the brief more useful, not less.>

## Success signal

<How we'd know it worked, in plain terms. Prefer a leading indicator or an
observable behaviour change over a fabricated metric.>
```

`Status` guidance: `Idea` (just captured, unexamined), `Exploring` (actively being
shaped, open questions outstanding), `Ready-to-plan` (problem and value are sharp
enough to hand to superpowers). These are the front-of-funnel values; a fourth,
`Shipped`, is set later by `ax-product-update` when the epic lands. The full
lifecycle and the portfolio view live in the `ax-roadmap-status` skill — new items
default to `Idea`.

### 6. Self-review with fresh eyes

After writing, reread the file and fix inline:

- **Altitude check** (the important one): did it drift into solution/spec detail?
  If a section reads like a design doc, cut it back to the *what* and *why*.
- **Placeholders:** any leftover `<...>`, "TBD", or vague filler? Resolve them.
- **Stakeholder focus:** is the primary stakeholder clear, or does it mush together?
- **Honesty:** does "Why it matters" overclaim ROI the primer says isn't
  defensible? Soften to what's true.
- **Header fields:** Status, Stakeholders, Theme, Date all filled and sensible.

Just fix and move on — no need to re-review.

### 7. Hand off (do not auto-invoke)

Tell the user the item is captured, e.g.:

> "Captured as `docs/roadmap/NNNN-title.md`. It's a high-level seed — when you're
> ready to actually design and build it, run the superpowers `brainstorming` skill
> on this item to expand it into a spec, then `writing-plans` for the
> implementation plan."

**Stop there.** Do not invoke superpowers, do not start designing, do not write
code. Capturing the seed and pointing at the next step *is* the finished outcome of
this skill. Committing the file to git is the user's call — offer, don't assume.

## Principles

- **Altitude over detail** — a roadmap item is a 60-second bet, not a spec. When in
  doubt, zoom out.
- **Bring knowledge, don't just extract it** — the primer is why this brainstorm is
  worth more than a blank page. Use it, especially when the user is unsure.
- **Don't be captured by the map** — the themes and primer are a starting frame, not
  the boundary of what's possible. Watch for what they're blind to.
- **One question at a time** — converge through dialogue, don't dump questionnaires.
- **Name the stakeholder** — "for everyone" is a smell; pick the primary one.
- **Honest value** — capture genuine unknowns and don't overclaim ROI; an honest
  seed beats an impressive-sounding one.
- **Stop at the seed** — handing off to superpowers is the terminal state.
