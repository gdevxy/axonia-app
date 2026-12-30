---
name: ax-roadmap-status
description: >-
  Show where the axonia product roadmap stands and what to pick up next — the
  epic-level "where did we leave off" view. Use whenever the user asks what's
  shipped vs. in flight vs. next, wants the roadmap portfolio at a glance, says
  things like "what's next", "where are we on the roadmap", "what's the status of
  the epics", "what should we work on", or after a feature lands and the roadmap
  picture may have shifted. It reads the per-file Status of every docs/roadmap
  item, regenerates the compact docs/roadmap/roadmap.md index, cross-checks each
  status against what actually shipped (docs/product/ + git) to flag stale ones,
  and prints a grouped Shipped / In flight / Not started view with a suggested
  next pick. Read-mostly: it never silently changes an item's status. Distinct
  from ax-brainstorm (frames a NEW roadmap idea) and ax-product-update (records
  what a context IS after a feature lands).
---

# Axonia Roadmap Status

Answer two questions cheaply and honestly: **where are we across the roadmap, and
what should we pick up next?** The roadmap is nine-plus `docs/roadmap/NNNN-*.md`
files; reading them all every time just to get the lay of the land is wasteful, and
their `Status:` fields tend to rot (an epic ships but its status still says
`Exploring`). This skill is the single place that renders the portfolio and keeps
it honest.

## The one principle that makes this trustworthy

**The per-file `Status:` field in each roadmap item is the source of truth. The
`docs/roadmap/roadmap.md` index is a derived cache — never hand-edit it.** As long
as every status change is followed by a regenerate, the index cannot drift. That is
the whole reason this skill exists rather than a hand-maintained "what's next" file:
a second hand-typed source of truth would rot exactly the way the statuses already
did.

## The status lifecycle (canonical definition)

Four states, deliberately coarse — this is an *epic-level* portfolio view, not a
task tracker. This is the canonical definition; `ax-brainstorm` and
`ax-product-update` point here rather than redefining the vocabulary.

| Status | Meaning | Who sets it |
|--------|---------|-------------|
| `Idea` | Captured and parked, unexamined. Not being worked. | `ax-brainstorm`, when a new item is born (and the resting state of anything deferred). |
| `Exploring` | Actively being shaped, designed, or built right now; open questions outstanding. | A human, by hand, when work genuinely starts. It signals intent, so no skill can infer it for you. |
| `Ready-to-plan` | Problem and value are sharp enough to hand to the superpowers design/plan flow. Framing done, build not yet started. | `ax-brainstorm`, when a brief is sharp. |
| `Shipped` | Delivered; the product docs reflect it. | `ax-product-update`, when the feature lands. |

There is intentionally **no** `Designed`/`Building` split between `Ready-to-plan`
and `Shipped`: those transitions happen inside the generic superpowers
`brainstorming`/`writing-plans` skills, which axonia does not own, and at epic
altitude one "in flight" state is honest enough. If the coarse grain ever genuinely
hurts, that's a deliberate change to make later — don't add states speculatively.

## Procedure

### 1. Regenerate the index and read the current picture

```sh
python3 .claude/skills/ax-roadmap-status/scripts/generate.py
```

The script reads every item's `Status:`, rewrites `docs/roadmap/roadmap.md` (compact
table + "In flight" / "Next up" pointers), and prints a grouped **Shipped / In
flight / Not started** summary. That printed summary is your read of where things
stand; the rewritten file is the cheap cache for next time.

### 2. Staleness cross-check (the high-value part — needs your judgment)

The statuses lie when an epic ships but nobody flips the field. The script can't
catch this because it only reads the statuses themselves. You can, by comparing each
**not-yet-`Shipped`** item against what actually exists:

- For each `Idea`/`Exploring` item, ask: *has the work it describes actually
  landed?* Signal lives in `docs/product/` (a product doc for that context exists or
  was recently updated) and in `git log`.
- **Mapping is fuzzy on purpose — do not auto-resolve it.** Roadmap items don't map
  one-to-one to product docs: e.g. both `0002` (events) and `0009` (sessions) belong
  to the **events** bounded context and share `docs/product/events.md`. So a product
  doc existing means "this *area* has shipped *something*", not "this exact epic is
  done". Treat it as a prompt to look, never as proof.
- When an item looks shipped but isn't marked so, **flag it for the user to
  confirm** — e.g. `⚠ 0002 looks Shipped (docs/product/events.md exists) — confirm?`
  Do not flip it yourself off a heuristic.

### 3. Report, and only change status on confirmation

Present the grouped view and any staleness flags. If the user confirms a flag (or
otherwise tells you a status is wrong), edit that item's `Status:` field in its
`docs/roadmap/NNNN-*.md` — the source of truth — and then **rerun the script from
step 1** so the index reflects it. Never edit `roadmap.md` directly.

This is the only circumstance under which this skill writes a status: an explicit,
confirmed correction. Routine `→ Shipped` transitions are `ax-product-update`'s job
at the moment a feature lands; routine `→ Exploring` is a human marking that work
has started. Keeping those out of here is what makes this the safe, read-mostly
"just tell me where we are" entry point.

## Output shape

End with a short, skimmable answer, not a wall of text:

- the groups (Shipped / In flight / Ready to plan / Not started) in number order,
- the suggested **next pick** — the lowest-numbered `Ready-to-plan` item if any
  (most prepared to start), else the lowest-numbered `Idea`; and if something is
  `Exploring`, name that as the current focus first,
- any staleness flags as explicit questions.

The point is that the user gets "here's where we are, here's what's next" in a
glance — and the regenerated `roadmap.md` means next time the answer is one cheap
file read away.
