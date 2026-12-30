# ADR-0026: Personal-data categories are a second axis on the footprint

- **Status:** Accepted
- **Date:** 2026-07-31
- **Scope:** Repository-wide (the `axonia` monorepo)
- **Extends:** [[docs/adr/0017-personal-data-footprint-is-a-hard-gate.md]]
- **Roadmap:** [[docs/roadmap/0046-the-public-trust-surface.md]]

## Decision

**Every `TableFootprint` carries a `DataCategory`, and it is a required component of the record.**
The category sits beside the table name in the constructor, so a table added next year cannot compile without one.
The compact constructor closes the remaining dodge with `Objects.requireNonNull(category, "'" + table + "' declares no DataCategory")`, because a required component is only required against omission, not against somebody passing `null` to get past the compiler.

**This is a second axis over the same declaration, not a second registry.**
That distinction is the whole reason the mechanism holds.
ADR-0017's `Classification` and `Disposition` answer what happens to a column when somebody exercises a right: identifier versus content, deleted versus anonymised versus cleared versus retained.
Article 13 asks a different question, one those two cannot answer: what categories of personal data are held, in terms a person reading a notice recognises.
`SUBJECT` versus `PERSONAL_CONTENT` is not "who you are" versus "what you contributed"; a member's display name on a topic row is `SUBJECT` and belongs under what they contribute, and the two axes cut across each other everywhere.

The alternative considered was a separate list of tables, or of categories, kept beside the footprints and maintained by hand.
It was rejected because it could drift, and drift is precisely what ADR-0017 exists to make impossible.
Because the category hangs off `TableFootprint` itself, it is validated by the same totality check that already reads `information_schema`: the set of tables is proven complete by ADR-0017's Layer 1, and every one of those tables now necessarily names a category.
A second list would have had no such proof behind it and would have gone stale the first time a table was added by somebody who did not know it existed.

**A category names something a person recognises, never a column.**
ADR-0017 forbids any document restating footprint contents as prose, because a column list copied into prose is a second copy that drifts silently.
The categories are written to obey that: `WHO_YOU_ARE`, `WHAT_YOU_CONTRIBUTE`, `HOW_YOU_TAKE_PART`, `WHAT_YOU_KNOW`, `WHAT_YOU_SAVED`, `WHEN_YOU_CONTACT_US`, `ACCESS_AND_SECURITY`, `RIGHTS_YOU_EXERCISED`.
The privacy notice speaks in these and only these, so it can be complete without ever naming a column, and adding a column to an already-categorised table changes nothing it says.

**`personal-data-categories.json` at the repository root is the one place the categories are named**, and it is gated from both sides.

- The backend half is `DataCategoryManifestTest`.
  `everyDeclaredCategoryHasASectionInTheManifest` collects the `section()` of every `DataCategory` any autowired `PersonalDataFootprint` declares and asserts each one appears in the manifest, failing with a message that names the missing section and points at `frontend/src/features/legal/content/privacy.mdx`.
  `theManifestNamesNoSectionNoTableUses` asserts the converse, that no manifest entry lacks a declaring table, so the two together pin the manifest's section set to be exactly the categories in use rather than a superset of them.
  A stale entry is a notice section describing data the platform no longer holds, which is its own kind of untruth.
  The manifest is located by walking up from the JVM's working directory to the first ancestor holding `CLAUDE.md`, rather than by counting `..` segments, and a third test asserts that walk fails with a clear message when run from outside the repository.
- The frontend half is `privacy-notice-sections.test.ts`.
  It reads the same manifest and `privacy.mdx`, extracts every `##` heading, slugifies it with the same `slugify` the rendered anchors use, and asserts per entry that the slug set contains the entry's `section` and that the notice text contains its `title`.
  A final case asserts at least one heading was found, so a heading regex broken by a future MDX change fails loudly instead of passing vacuously.

Between them: a category cannot be declared without an entry, an entry cannot exist without a section in the notice, and a section cannot be removed while a table still declares it.

## Context

[[docs/roadmap/0046-the-public-trust-surface.md]] required axonia to publish a privacy notice, and a privacy notice is the one document whose falseness is a regulatory matter rather than an embarrassment.
GDPR Article 13 requires the categories of personal data processed to be disclosed.
The obligation is continuous, not a one-time drafting exercise: a feature shipped a year from now that starts holding a new kind of personal data makes the published notice incomplete on the day it deploys, silently, with nothing failing.

That is the same failure shape ADR-0017 already addressed for the exporter and the eraser, and the same argument applies: a convention that says "remember to update the privacy notice" degrades the moment nobody remembers, and only an auditor or a data subject discovers the gap.
ADR-0017 had already made the set of tables a build-checked fact.
What it had not made checkable was whether a published document mentioned them, because nothing in the footprint said anything about how a table would be described to a person.

The design work is recorded in the public trust surface design, under "The staleness gate".

## Consequences

- **The gate proves the notice mentions every kind of personal data the database holds, and nothing more.**
  It says nothing about whether the stated purposes are the real purposes, whether the legal bases are the right ones, whether the retention periods match what the platform actually does, or whether the sub-processor list is current.
  Those are prose a human keeps true, and no gate here touches them.
  Describing this gate as covering them would be worse than having no gate at all, because a claimed completeness stops people looking.
  That limit is stated in the class javadoc of `DataCategoryManifestTest` and in the header comment of `privacy-notice-sections.test.ts`, not only here, so it is in front of whoever next edits either half.
  It also inherits every limit ADR-0017 states: the categories are derived from Postgres, so personal data that only ever reaches a log line, a trace, or a third party is invisible to this gate exactly as it is to that one.
- **This introduces the repository's first cross-application shared artifact.**
  `personal-data-categories.json` at the repository root is read by a Java test and by a vitest test, neither of which owns it.
  Until now the only cross-directory coupling in the repo was the edge Worker reading `frontend/dist`, which is a build output rather than a hand-edited source file.
  A root-level file that both applications read is a new category of thing, and it is worth naming as such: it is justified here because the alternative is two lists that agree only by luck, but it should not become a habit.
- Adding a kind of personal data now fails the build twice, in the backend and in the frontend, with messages that name the section that has to be written rather than merely reporting a mismatch.
- Removing the last table under a category also fails, until the manifest entry and the notice section go with it.
  This is deliberate: a notice section describing data no longer held is a smaller harm than an omission, but it is still false.

### The eighth category

`RIGHTS_YOU_EXERCISED` is declared by exactly one table, `erasure_receipt`, and that table holds no personal column at all.
It names nobody: no subject, no display name, no email, only an unlinkable surrogate, and `PrivacyPersonalDataFootprintTest` enforces that its `personal()` list stays empty so a future column can only ever be declared non-personal.

A reviewer argued the category should therefore not exist, on the grounds that it makes the notice claim to hold data it does not hold, which is its own small untruth in a document whose entire value is that it is true.
The objection is a fair one and is recorded here because the next reader will have it too.

It was kept deliberately.
The receipt is retained on purpose, past an erasure, so the fact that the erasure happened survives it, and that retention is a thing a reader is entitled to know about.
A notice that says an erasure receipt is kept and names nobody in it is more transparent than one that stays silent about it, and silence is the failure mode that actually harms a reader.
The category's javadoc carries the same caveat, so whoever writes the section describes it accurately rather than by analogy with the other seven.

## Trade-offs

- The declaration got more verbose: 43 `TableFootprint` declarations across 13 footprint classes each gained a value, and every future table gains one.
  That is the same bargain ADR-0017 struck when it chose column-by-column classification over bulk rules, for the same reason.
  A category inferred from a module name or a table-name prefix would be shorter and would be wrong the first time a module holds two kinds of data, which several already do.
- Eight categories is a judgement call that no test defends.
  The build proves every category has a section and every section has a category; it cannot prove the categories are the right cut of the data, that they are neither too coarse to be informative nor so fine that the notice becomes a schema dump in disguise.
  Redrawing them later is a mechanical change - the enum, the manifest, the notice sections - but it is a change nothing will prompt.
- The category is per table, not per column, so a table whose columns genuinely span two categories has to pick one.
  None does today.
  If one ever does, the choice is between splitting the footprint or moving the category down to `ColumnFootprint`, and this decision does not pre-judge it.
