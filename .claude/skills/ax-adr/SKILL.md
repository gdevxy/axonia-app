---
name: ax-adr
description: >-
  Author a new Architecture Decision Record for the axonia monorepo, following
  the conventions established in docs/adr/0001-documentation-structure.md. Use
  this whenever the user wants to record, capture, or document an architectural
  or technical decision — phrases like "write an ADR", "create an ADR", "let's
  record this decision", "capture this as a decision record", "document why we
  chose X", or "supersede ADR-N". Also use when a discussion has just settled a
  design/tech/tooling choice and it should be written down, even if the user
  doesn't say the word "ADR". Handles picking the correct adr/ folder (root vs
  backend vs frontend), numbering, file naming, section structure, and
  supersession.
---

# Writing an ADR (axonia)

This repo records architectural decisions as ADRs. The conventions are defined
in `docs/adr/0001-documentation-structure.md` — that file is both the rulebook
and the canonical example of a well-formed ADR. Read it before writing a new one
so you match its structure and tone exactly; everything below is a working
summary, but 0001 is the source of truth. If anything here ever conflicts with
0001, 0001 wins.

## What an ADR is for

An ADR captures a decision that should outlive any single contributor and
explain *why* a choice was made. It is not a task list, a spec, or a status
report. If the thing being written down is "what we're going to build" it
belongs in `docs/roadmap/`; if it's "the current state of a feature" it belongs
in `docs/product/`; if it's "how to run/build the app" it belongs in a
`dev/` folder. An ADR is specifically the *reasoning behind a choice*. When in
doubt, ask whether someone six months from now would read it to understand "why
did we do it this way?" — if yes, it's an ADR.

## Step 1 — Determine scope, which fixes the folder

The scope of the decision determines which `adr/` folder it lives in. Each
folder has its **own independent number sequence**.

| The decision affects…                           | Folder               | Scope label                          |
| ----------------------------------------------- | -------------------- | ------------------------------------ |
| The whole repo, or both applications            | `docs/adr/`          | `Repository-wide (the axonia monorepo)` |
| Only the backend (Java / Spring Boot / Maven)   | `backend/docs/adr/`  | `Backend`                            |
| Only the frontend (Vite / React / TS)           | `frontend/docs/adr/` | `Frontend`                           |

If it isn't obvious from the decision which one applies, ask. A common
borderline case is a decision with both repo-wide and app-local facets — put it
where its *primary* impact lands and cross-reference it from the other folder
rather than duplicating it.

## Step 2 — Find the next number

List the chosen folder and find the highest existing `NNNN-*.md`, then add one.
Numbers are zero-padded to four digits and never reused, even if an ADR is later
superseded.

```sh
ls <folder> | grep -E '^[0-9]{4}-' | sort | tail -1
```

If the folder has no ADRs yet, the first one is `0001`. (Note `docs/adr/0001`
already exists — the documentation-structure ADR.)

## Step 3 — Gather the content

If the conversation already contains the decision (e.g. the user just worked
through a design choice with you), draft straight from that context — don't make
them repeat themselves. Otherwise, interview the user for what you're missing.
An ADR needs, at minimum:

- **The decision itself** — what was chosen, concretely enough to act on.
- **The context** — the forces and constraints that made this decision
  necessary, and what problem it solves.
- **The consequences** — what becomes true once this is adopted.
- *(optional)* **Trade-offs** — the costs, risks, and judgement calls accepted.

Lead the user toward the *why*, not just the *what* — the context and trade-offs
are what make an ADR worth keeping. If they only give you the decision, ask what
problem it solves and what it costs.

Pick the **status**:
- `Accepted` — the decision is made and in effect (the usual case when writing
  one up after the fact).
- `Proposed` — written to drive a discussion that hasn't concluded.
- `Superseded by ADR-NNNN` — only set on an *old* ADR being replaced (see Step 5).

Use the real current date (run `date +%Y-%m-%d`); never guess or hardcode it.

## Step 4 — Write the file

Name the file `NNNN-kebab-case-title.md` (lowercase, hyphen-separated, derived
from the title). Use this structure — **Decision comes first** so the reader
gets the answer before the reasoning, which is the deliberate choice 0001 makes:

```markdown
# ADR-NNNN: Title in sentence case

- **Status:** Accepted
- **Date:** YYYY-MM-DD
- **Scope:** <scope label from Step 1>

## Decision

<Lead with the answer. State what was decided, concretely. Use tables, file
trees, or examples where they make the decision unambiguous.>

## Context

<The forces, constraints, and problem that made this decision necessary. This is
the "why". Explain what would go wrong without a decision here.>

## Consequences

<What becomes true once this is adopted — the resulting properties, good and
neutral. Bullet points are fine.>

## Trade-offs

<Optional. The costs, risks, and judgement calls accepted. Include this whenever
the decision has non-trivial downsides — honesty here is what makes the record
trustworthy. Omit the whole section if there genuinely aren't meaningful
trade-offs.>
```

Match the prose style of 0001: explain reasoning rather than issuing rules,
write in full sentences, and keep it concise. Read the new file back after
writing to confirm the header fields and section order are correct.

## Step 5 — Supersession (only when replacing a decision)

ADRs are immutable once `Accepted`. You do **not** edit an old decision to change
it — you write a new ADR and link the two:

1. Write the new ADR normally (Steps 1–4). In its Context, reference the ADR it
   replaces (e.g. "This supersedes ADR-0003, which …").
2. Edit the *old* ADR's status line to `Superseded by ADR-NNNN` (and nothing
   else — leave its content as the historical record).

Correcting a typo or broken link in an existing ADR is fine; changing the
*substance* of an accepted decision is not — that's a new ADR.

## Common mistakes to avoid

- Writing roadmap items or feature specs as ADRs (see "What an ADR is for").
- Reusing or renumbering existing numbers, or sharing a sequence across folders.
- Putting Context before Decision — 0001 deliberately leads with the Decision.
- Editing an accepted ADR to change the decision instead of superseding it.
- Hardcoding the date instead of reading the system date.
