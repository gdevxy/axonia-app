# ADR-0017: Personal-data footprint declaration is a hard gate

- **Status:** Accepted (amended by ADR-0029)
- **Date:** 2026-07-28
- **Scope:** Repository-wide (the `axonia` monorepo)

## Decision

Every table in the schema must be claimed by exactly one bounded context's `PersonalDataFootprint`, and every column of a claimed table must be classified as `SUBJECT`, `PERSONAL_CONTENT`, or affirmatively not personal.
Each personal column carries a `Disposition`: `DELETE_ROW`, `ANONYMISE`, `CLEAR`, `EXPORT_ONLY`, or `RETAIN`.
This is enforced by the build, not by review or convention.

The enforcement has four layers, each catching a different way the declaration could drift from reality.

1. **Every table is claimed.**
   A test reads `information_schema.tables` and fails if any table in `public` is not claimed by exactly one module's `PersonalDataFootprint`.
   A migration that adds a table fails the build until some module claims it.
2. **Every column is classified.**
   The same test reads `information_schema.columns` for each claimed table and fails on any column not declared personal-with-a-disposition or explicitly not personal.
   A migration that adds a column fails the build until it is classified.
   Classifying a column as not personal is not the same as putting it in an export: a third, narrower bucket, `exportedContext`, names the non-personal columns an export actually carries, and is validated as a subset of the not-personal ones.
   The default is therefore exclusion - a column added next year satisfies this layer and is still absent from every export package until somebody separately decides it belongs there.
3. **Declaration and behaviour agree, in both directions.**
   Every column declared `SUBJECT` or `PERSONAL_CONTENT`, except `RETAIN`, must appear in that module's `PersonalDataExporter` fragment - a test-enforced check, run against a seeded row per personal table.
   Symmetrically, no fragment may carry a column the footprint withholds: an exporter's projection is built from `TableFootprint.exportedColumns()`, and a test asserts that what a fragment emits is a subset of it.
   A `SELECT *` fails that by construction, whichever column it happens to pick up - a credential digest, or an axonia operator's address on a row about a member.
   A second, independent test scans the classpath directly and enforces that every module implementing `OrganizationDataPurger` also implements `PersonalDataFootprint` and `PersonalDataExporter`, so a module cannot purge a member's rows on Organization Close without having already declared what is personal in them and being able to export it.
   This catches a column classified correctly but never actually exported, and a module that purges without having declared or export-covered what it purges.
4. **The sweep, and its export mirror.**
   An integration test seeds one member with a row in every table the schema has, erases them, then scans every text-typed column in the database asserting their subject, display name, email and directory id appear nowhere - by substring, so an identifier denormalised into a longer value is not invisible.
   A second hub naming the same Keycloak subject is seeded outside the erasure's reach, and its rows must survive: the sweep runs as the Testcontainers superuser with RLS inert, which makes it the one place an eraser missing its `organization_id` predicate can surface.
   The export side has the same backstop in `ExportLeakTest`: two members of one hub, the real ZIP assembled and decompressed, and the neighbour's subject, name, email and directory id looked for in the bytes.
   Neither needs a manifest or any knowledge of which columns are supposed to matter, which is what makes them the backstop for the other three rather than a fourth restatement of the same declaration.

Twelve modules implement `PersonalDataFootprint` today: `access`, `agent`, `bookmarks`, `community`, `events`, `expertise`, `hub`, `identity`, `knowledge`, `organization`, `privacy`, and `recognition`.
The union of their declarations is the platform's record of processing, generated from the schema rather than maintained in a document that goes stale the week it is written.

**One coupling is convention, not a gate, and this document says so rather than implying otherwise.**
`MemberDataEraser` is not required of every `OrganizationDataPurger` implementer: `community` purges and declares a footprint for `memberships`, but has no `CommunityMemberDataEraser`, because `MemberPurge` already deletes that row via `MembershipService#leaveForErasure` before any eraser runs, folding the count into the receipt directly.
A blanket "every purger has an eraser" check would be false, not merely unenforced, so none exists; the exception is recorded here, in `FootprintTestSupport`'s javadoc, and in the classpath test's javadoc instead.
Beyond that one documented exception, the per-module footprint, eraser, and exporter beans are wired into their respective test suites by two hand-maintained `@Import` lists (`PurgerTestSupport`, `FootprintTestSupport`).
Keeping those two lists in sync with each other, and with what actually exists, is convention: it has drifted once already (`HubInviteDataPurger` was missing from `PurgerTestSupport` until a design review, not a test, caught it), and nothing but review catches it drifting again.
The classpath-scanning coupling test above is deliberately independent of both lists for exactly that reason: it cannot be fooled by the two lists drifting in the same direction.

**The footprint beans are the only authoritative source for which column holds what.**
No document, including this one, should restate their contents as a column-by-column list: a list copied into prose is a second copy that can drift from the code silently, exactly the failure mode Layer 2 exists to prevent at the schema level.
The design work that preceded this decision copied such a list into prose and got it wrong five separate times as implementation proceeded, once badly enough to cause a real erasure miss that only Layer 4's sweep caught.
Anyone who needs to know what a module holds should read its `PersonalDataFootprint`, not a summary of it.

**The gate's limit, stated plainly: it sees Postgres and nothing else.**
Every layer above reads `information_schema` or scans database columns.
None of them can see log output, application traces, or anything a feature sends to a third party.
A future feature that writes a person's email into a log line, or forwards it to an external service, passes this gate cleanly while still leaking personal data.
This is deliberate scope, not an oversight to fix later: the gate proves the database is accounted for, and nothing more.
Documentation and review must never describe it as covering more than that, because a gate that implies a completeness it does not have is worse than no gate at all - it stops people looking.

## Context

axonia holds personal data about every member of every Organization, spread across roughly forty tables owned by a dozen bounded contexts.
[[docs/roadmap/0041-gdpr-right-to-be-forgotten-member-data-export-and-erasure]] required the platform to answer two GDPR obligations for one member at a time: export a copy of what is held about them, and erase them while leaving the Organization and everyone else in it intact.

Both obligations only hold if every table that ever gains a personal column is actually reached by both the exporter and the eraser.
A convention that says "remember to update the exporter and the eraser when you add a personal column" degrades the moment nobody remembers, and the failure is silent: the code compiles, the tests that exist keep passing, and only a real data-subject request - or an auditor - discovers the gap.
The design for closing an Organization had already established the pattern of a per-module port (`OrganizationDataPurger`) collected centrally and run under `OrganizationScope.runAs`; this decision extends that pattern from "erase everything on Organization close" to "know, table by table and column by column, what is personal and what happens to it."

A related risk, sharper for a per-member operation than for whole-Organization teardown: content that a departed member authored is read by everyone else in the community, so deleting it outright would silently change aggregate history other people rely on (love counts, vote totals, attendance).
The disposition vocabulary (`DELETE_ROW`, `ANONYMISE`, `CLEAR`) exists to make that distinction a declared, build-checked fact rather than a judgement call made once in a pull request and then forgotten.
`RETAIN` and `EXPORT_ONLY` are also part of that vocabulary but are not both in active use: `RETAIN` is load-bearing today (`organization.closed_by` names the axonia operator who closed a tenant, personal data that belongs to nobody's data-subject request), while `EXPORT_ONLY` is declared and enforced-if-used but no current column needs it, because every personal column today either belongs to the member themselves (exported and erased together) or sits on somebody else's row (withheld from export, anonymised at erasure - `bookmark.source_author_user_id` is that case).
The constant stays for a future column that might genuinely need it; no documentation should describe a column as carrying it today.

## Consequences

- Adding a table or a column that holds personal data without declaring it is not a review miss waiting to happen; it is a build failure, with a message that names the exact table or column and points at the fix.
- The platform's Article 30 record of processing is the union of the footprint beans, generated from the schema rather than a spreadsheet kept beside it.
  It cannot go stale without the build noticing.
- Documentation describing what a module holds must point at its `PersonalDataFootprint` rather than restating its contents, so the one place a column list can drift is also the one place the build checks it.
- The gate's guarantee is explicitly bounded to Postgres.
  Personal data that reaches logs, traces, or a third-party integration is outside every layer of it, and remains a code-review and design-time concern rather than a build-time one.
- A module that starts purging a member's rows without also declaring a footprint for them, or without being able to export them, fails a classpath-scanning test immediately - independent of the two hand-maintained lists that wire per-module beans into the rest of the test suite, which could in principle drift together and hide the same gap from each other.
- The one coupling this decision does not enforce (`OrganizationDataPurger` implies `MemberDataEraser`) has exactly one exception today, and that exception is named in this document rather than left for a future reader to rediscover by wondering why `community` has no eraser.

## Trade-offs

- The declaration is verbose: roughly forty tables' worth of column-by-column classification spread across twelve modules, and Layer 2 means that verbosity cannot be trimmed by grouping or wildcards.
  That cost is deliberate - a gate that lets a module classify columns in bulk is a gate a new column can slip past.
- The gate proves the schema is accounted for; it proves nothing about application behaviour that never touches the database, which means a class of leaks (logging, telemetry, outbound calls) is invisible to it.
  Closing that gap, if it is ever needed, requires a different mechanism entirely - this decision does not attempt one.
- `EXPORT_ONLY` exists in the code with no column exercising it, which means Layer 3's check of that arm is currently untested by real data.
  It stays because removing it would require a design conversation should a future column ever need it, and the alternative (adding it speculatively later) is no cheaper.

## Amendments

- **Amended 2026-09-21, an export of facts, not keys.**
  The declaration now governs what an export may **name**, not only what it may carry.
  Twelve of the eighteen footprints had set `exportedContext` to the whole of `notPersonal`, which reduced an opt-in list to `SELECT *`: surrogate keys, tenant ids, optimistic-lock versions, search vectors, object-storage keys and one live redeemable invite secret all reached a member's download.
  `TableFootprint` gains `exportedLabels`, a fourth bucket disjoint from every column name on the table, holding the readable aliases an exporter emits where a foreign key used to carry the meaning.
  A surviving `*_id` is now either joined into a label or absent.

  `ExportTreatment.WITHHELD` is the third way a personal column stays out of a projection, beside `RETAIN` and simply never being opted into `exportedContext`, and it is the only one that fits a column squarely belonging to the member.
  `identity_user.scim_id` and `external_id` are the keys a customer's directory and their identity provider file that person under, and the two avatar columns address object storage.
  All four are erased with the member exactly as before, so dropping them from the declaration was never available; `WITHHELD` says erased normally, never printed, and is the inverse of `EXPORT_ONLY`.
  It covers a second kind of column too: a snapshot of the member taken onto an operator-side record.
  `impersonation_session`'s target columns are the member's, erased with them, and printed in no export at any scope, because the row records what an operator did rather than anything the member did or asked for.

  The gate now has two altitudes.
  The footprint layer reads the declarations and fails on an `exportedContext` or `exportedLabel` naming an identifier, without needing a container.
  The package layer decompresses the assembled ZIP and asserts that no tenant id, Keycloak subject or SCIM id appears in it in either scope.
  The second exists because a declaration can be right while the writer is wrong: the manifest, the `index.html` header and the filename each used to name the subject independently of any footprint, and only a test reading the archive can see that.

  The trade-off above about `EXPORT_ONLY` being unexercised is unchanged; `communication_message.facts` now uses it, so Layer 3's check of that arm is no longer untested by real data.
