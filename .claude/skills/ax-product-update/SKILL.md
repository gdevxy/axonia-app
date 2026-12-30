---
name: ax-product-update
description: >-
  Capture or refresh the current state of a bounded context in docs/product/
  for the axonia monorepo, by reading the latest git history to learn what just
  landed. Use this at the END of a feature implementation — phrases like "update
  the product docs", "capture what we just built", "document the current state of
  this context", "the feature's done, record it", or "refresh docs/product". Also
  use whenever a bounded context has just gained or changed capabilities and the
  product view should be brought back in sync. It reads recent commits + the
  design spec + the code, then writes a HIGH-LEVEL, DDD/business-focused
  current-state doc (ubiquitous language, capabilities, model & rules, boundaries)
  — one file per bounded context, NOT a changelog and NOT a technical spec.
  Distinct from ax-adr (records a decision) and ax-brainstorm (frames a future
  roadmap idea); this records what EXISTS today.
---

# Axonia Product Update

Bring `docs/product/` back in sync with reality after a feature lands. The output
is a **current-state, business-level view of one bounded context** — what it *is*,
the language it speaks, what it lets people do, and where its boundaries sit.

This skill closes the product funnel:

```
roadmap/ (the idea)  →  superpowers spec/plan (the design)  →  implementation
                                                                    │
                                                      ax-product-update ←── you are here
                                                                    ↓
                                              docs/product/<context>.md (what exists now)
```

Read `docs/adr/0001-documentation-structure.md` if you haven't — it is the rule
for what `docs/product/` is. The load-bearing line: **`product/` is a living
current-state view of every bounded context — NOT an append-only log of changes.**
Internalise that, because it dictates everything below.

## Two principles that define this skill

**1. Current state, not a changelog.** You are not narrating "what changed in this
commit". You are rendering "what this context *is*, today". The git history is your
*signal* for what to revisit; the code and design spec are your *source of truth*
for the present. After a feature lands you update the doc so it describes the new
present — old statements that are no longer true get rewritten or removed, not
appended to. If you catch yourself writing "Added…", "Now supports…", or a date-
stamped entry, stop: that's a changelog, and it belongs in git, not here.

**2. Altitude — business & DDD concepts, not technical detail.** This doc is for
someone who wants to understand the *domain*, not read the code. Surface the
**ubiquitous language**, the **business capabilities**, the **invariants that
always hold**, and the **context boundaries**. Leave out schemas, column types,
class names, REST routes, framework choices, and file layout — those live in the
design spec and the code. The test: would this sentence still be true and
meaningful if the team rewrote the implementation in a different language? If not,
it's probably too low-altitude for a product doc.

The honest tension: a commit is full of technical detail, and it's tempting to
transcribe it. Resist. Your job is to *distil the domain meaning out of* the
technical work — to resurface the business concepts the implementation encodes.

## Process

Work through these in order. Most of the thinking is in steps 2–4.

### 1. See what just landed

Read the recent history to learn what work to reflect. Default to the commits on
the current feature branch (or, if that's unclear, the latest commit and any
siblings that are clearly part of the same feature):

```sh
git log --oneline -10
git show --stat HEAD        # or the range covering the feature
```

Read the commit *messages* for intent and the *diffstat* for which paths changed —
but treat both as a lead, not gospel. Commit messages narrate change; you need the
present state, so corroborate against the actual code and the design spec in the
next steps.

### 2. Identify the bounded context(s)

The changed paths tell you which context the work belongs to. axonia names product
docs **by bounded context**, matching the code's own names:

| Changed paths under…                                 | Bounded context | Product doc                  |
| ---------------------------------------------------- | --------------- | ---------------------------- |
| `backend/{core,cloud}/src/.../dev/axonia/<context>/` | `<context>`     | `docs/product/<context>.md`  |
| `frontend/src/features/<context>/`                   | `<context>`     | `docs/product/<context>.md`  |

So work in `dev.axonia.community` and `src/features/community` both map to
`docs/product/communities-and-membership.md`. One file per bounded context — the backend module and
its matching frontend slice are two halves of the *same* context and share one doc.

If a feature genuinely touched **more than one** context, handle each one's doc
separately. If the work was pure shared infrastructure or tooling with no bounded
context of its own (e.g. build config, a cross-cutting error contract), there may
be no product doc to write — `product/` is per bounded context. Say so rather than
inventing an entry.

If you can't confidently map the work to a context, ask.

### 3. Gather the present truth

Before writing, assemble what's *true now* for this context — not just what the
commit changed:

- **The existing product doc**, if `docs/product/<context>.md` already exists — you
  are updating it, so start from it and reconcile, don't blank-slate it.
- **The design spec** for this context if there is one, and the matching
  `docs/roadmap/` item. The spec is written at roughly the right altitude
  already — it's your richest source of ubiquitous language, invariants, scope, and
  deliberate boundaries. Lean on it.
- **The code itself**, lightly — enough to confirm what's actually implemented
  versus merely designed. A product doc should describe what *exists*, so if the
  spec promised something the feature didn't land yet, don't claim it.

### 4. Write (or update) the product doc

Create `docs/product/<context>.md` if it's missing, otherwise edit it in place to
reflect the new current state. Use this template — keep every section tight; this
is a 2-minute read of a domain, not a spec:

```markdown
# Product: <Bounded context name>

- **Status:** <one phrase: e.g. Live · In progress · Skeleton>
- **Context:** `dev.axonia.<context>` (backend) · `src/features/<context>` (frontend)
- **Roadmap:** [[docs/roadmap/NNNN-...]]
- **Updated:** YYYY-MM-DD

## Purpose

<One short paragraph: what slice of the product domain this context owns, and why
it exists. Business framing — the job it does for a CoP Leader / Member /
Leadership — not "a Spring module that…".>

## Ubiquitous language

<The domain terms that matter, each one line. This is the load-bearing section: the
shared vocabulary the team and the code speak. Define the words a newcomer must know
to talk about this context — e.g. what "membership" actually means here, what an
"organizer" is, what "archive" does. Prefer the term's *meaning*, not its data type.>

## Capabilities

<What people can do in this context today, as business capabilities — bullet list.
Phrase them from the actor's side ("A leader can archive a community; its history is
kept"), not as endpoints or method names. This is the "what works now" section, so
only list what's actually implemented.>

## Model & rules

<The core concepts/aggregates at a conceptual level, and the invariants and business
rules that always hold. E.g. "A community is public. An active community always has
at least one organizer." NOT tables, columns, or enforcement mechanics — the *rule*,
not *how it's coded*.>

## Boundaries

<What this context owns and — just as important — what it deliberately does NOT,
naming the context that does. How it relates to or integrates with neighbouring
contexts. This is what keeps bounded-context boundaries honest as the product grows.>
```

Notes on the fields:

- **Status** is a maturity phrase, not a date or a version. `Skeleton` (seams/shell
  only), `In progress` (some capabilities live), `Live` (the context does its job).
- **Updated** is the real current date — run `date +%Y-%m-%d`, never guess. It
  records when the doc was last synced to reality; it does **not** turn the doc into
  a log.
- Use `[[wiki-links]]` to the roadmap item and design spec, matching how the rest of
  `docs/` cross-references (see CLAUDE.md, ADR-0001).
- Drop any section that genuinely has nothing to say for a young context, rather
  than padding it with filler — but `Purpose` and `Ubiquitous language` should
  essentially always be present.

### 5. Self-review with fresh eyes

Reread the file and fix inline:

- **Altitude check** (the important one): does any sentence describe *how it's
  built* — a table, column, class, route, framework, file path? Lift it to the
  domain meaning or cut it. If a reader couldn't tell this is axonia's *community*
  context versus a generic CRUD module, you've described the mechanism, not the
  domain.
- **Current-state check:** does anything read like a changelog ("added", "now",
  "previously")? Rewrite it as a standing statement of what *is*. And does every
  claim describe something that actually *exists*, not just something the spec
  hoped for?
- **Reconciliation:** if you updated an existing doc, did you remove or rewrite the
  statements the feature made untrue, or did you only bolt new text on top?
- **Ubiquitous language present:** would a newcomer learn the words this context
  speaks? That section earns its keep more than any other.
- **Header fields:** Status, Context, links, and Updated all filled and sensible.

### 6. Flip the roadmap status to Shipped

A product doc existing means the epic has *landed* — so its `docs/roadmap/` item
should no longer read `Idea`/`Exploring`. Update the matching roadmap item(s)'
`Status:` field to `Shipped`, then regenerate the roadmap index so the portfolio
view stays honest:

```sh
python3 .claude/skills/ax-roadmap-status/scripts/generate.py
```

(The `Status:` lifecycle — `Idea → Exploring → Shipped` — is defined in the
`ax-roadmap-status` skill; this is its `→ Shipped` transition.)

Two cautions:

- **Map carefully.** Roadmap items don't map one-to-one to bounded contexts: more
  than one item can belong to the same context (e.g. several events epics → the
  `events` context). Flip only the item(s) the *landed work* actually delivered, not
  every item that touches the context. If which item(s) shipped is ambiguous, ask —
  same as you would for an ambiguous context mapping.
- **Don't over-claim.** If the feature only delivered *part* of an epic, leave the
  item `Exploring` rather than marking the whole epic `Shipped`.

### 7. Hand off (don't auto-commit)

Tell the user the doc is written, point at it, and stop:

> "Updated `docs/product/communities-and-membership.md` to its current state and marked roadmap item
> 000N as Shipped (index regenerated). It's a high-level domain view — ubiquitous
> language, capabilities, rules, and boundaries — not a changelog. Want me to commit
> it?"

Committing is the user's call — offer, don't assume.

## Worked altitude examples

These are the kind of judgement calls that make or break the doc. Source material on
the left (the sort of thing in a commit or spec), product-doc framing on the right:

| Too low (leave it out / lift it)                                  | Right altitude (what to write)                                            |
| ----------------------------------------------------------------- | ------------------------------------------------------------------------- |
| `memberships` has `UNIQUE(tenant_id, community_id, user_id)`      | A person can hold only one membership per community.                      |
| Last-organizer guard in `MembershipService.leave()` returns 409   | An active community always has at least one organizer.                    |
| `status VARCHAR(20)`, `ACTIVE`/`ARCHIVED`, no hard delete         | A community is archived softly — it's retired but its history is kept.    |
| `tenant_id` column on every table, fed by a `TenantContext` seam  | Every community belongs to one tenant; the product is multi-tenant aware. |
| `POST /communities/{slug}/members` joins the current user         | Joining a community is a lightweight *follow* that records your role.     |
| `CurrentUser` port stubbed; real auth deferred to epic 6          | (Usually omit — that's a design seam, not a domain fact. Note it under Boundaries only if it limits what the context can claim today.) |

The pattern: name the **domain rule or concept**, not the **mechanism that enforces
it**. The mechanism is in the spec and the code; the meaning is what `product/` adds.

## Principles

- **Current state, never a changelog** — describe what *is*, rewrite what's no
  longer true, and let git hold the history.
- **Altitude over detail** — resurface business and DDD concepts; leave schemas,
  routes, and class names to the spec and the code.
- **Ubiquitous language is the payload** — if a newcomer leaves knowing the words
  this context speaks, the doc did its job.
- **One file per bounded context** — backend module + frontend slice are one
  context; describe what *exists*, not what was merely designed.
- **Honest boundaries** — say what the context does *not* own and who does; that's
  what keeps the contexts from blurring as the product grows.
- **Hand off, don't commit** — writing the doc is the outcome; committing is the
  user's call.
