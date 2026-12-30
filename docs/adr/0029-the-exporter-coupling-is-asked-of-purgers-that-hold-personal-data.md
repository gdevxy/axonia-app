# ADR-0029: The exporter coupling is asked of purgers that hold personal data

- **Status:** Accepted
- **Date:** 2026-08-06
- **Scope:** Repository-wide (the `axonia` monorepo)
- **Amends:** [[docs/adr/0017-personal-data-footprint-is-a-hard-gate.md]]
- **Roadmap:** [[docs/roadmap/0048-the-periodic-roundup.md]]

## Decision

**`OrganizationDataPurgerCouplingTest`'s export half is asked only of the modules whose footprint declares a personal column an export can carry.**
The footprint half is unchanged and unconditional: every module implementing `OrganizationDataPurger` still declares a `PersonalDataFootprint`, so nothing is purged that has not been classified.
What is now conditional is the second assertion, that the same module also implements `PersonalDataExporter`.

The condition is read from each footprint's own declaration rather than kept as a list of exempt modules.
A module that gains a personal column next year is required to export it from that moment, without anybody remembering to come back and edit an exemption.

**The condition is the one `PersonalDataFootprintTest` uses, `ColumnFootprint.reachesAnExport()`, and both read that one predicate so they cannot drift apart.**
`everyPersonalColumnAppearsInItsModulesExportFragment` returns early when a footprint declares no personal column that reaches an export, because there is nothing for a fragment to be missing.
The classpath test now computes the same set.
A `RETAIN` column is personal but not the member's - `organization.closed_by` names the axonia operator who closed a tenant, and Art. 15(4) is explicit that answering one person's access request must not hand over another's - so `TableFootprint.exportedColumns()` guarantees no export carries it.
A module whose only personal columns were `RETAIN` would otherwise have been required to ship an exporter that the manifest itself guarantees can emit nothing.
No module implementing `OrganizationDataPurger` is in that state today, so aligning the two conditions changes nothing any module must currently do.
It stops the weaker gate contradicting the stronger one the first time a module is.
A `WITHHELD` column counts the same way: it is the member's and erased with them, but no export prints it, so a module whose personal columns are all `RETAIN` or `WITHHELD` purges them and ships no exporter.
`impersonation` is that module.

**A module that purges no personal data ships no exporter, and that is the point rather than a gap.**
`ExportPackageWriter` writes one archive entry per fragment unconditionally.
An exporter that has nothing to export therefore puts an empty JSON file into every member's subject access request and into every whole-organization export, listed in `manifest.json` and rendered in `index.html`, telling a person axonia holds something about them under that module when it holds nothing.
The class's only reason to exist would be the assertion, and its own test could assert nothing but that it exports nothing.
Answering a data-subject request with a file that says nothing is worse than not having the file, so the gate does not ask for one.

**The defect the export half was meant to catch is caught, harder, by the per-column check.**
"Purges it but forgets to export it" is a claim about what a fragment emits, and `everyPersonalColumnAppearsInItsModulesExportFragment` asserts exactly that against a seeded row per personal table: every personal column that reaches an export appears as a key in that module's fragment.
The classpath assertion only ever proved that a class implementing the interface existed somewhere in the package, which a fragment missing half its columns would satisfy.
Narrowing the weaker of the two to the condition the stronger one already uses removes an inconsistency; it does not remove a check.

Nothing else in ADR-0017 changes.
Its four layers, its disposition vocabulary, its rule that no document may restate footprint contents as prose, and its explicitly bounded guarantee ("it sees Postgres and nothing else") all stand as written.

## Context

ADR-0017 records the coupling as unconditional: "every module implementing `OrganizationDataPurger` also implements `PersonalDataFootprint` and `PersonalDataExporter`".
That was true of every module ADR-0017 described, and it still holds for twelve of the thirteen modules implementing `OrganizationDataPurger` today: each of those twelve owns at least one column naming a person, and they are exactly the twelve that implement `PersonalDataExporter`.

[[docs/roadmap/0048-the-periodic-roundup.md]] introduced the thirteenth, and the first for which it is not true.
`roundup` owns exactly one table, `roundup_settings`: one boolean per organization, keyed on the organization, naming nobody.
It must still be purged when a tenant closes, for the same reason `communication_production_watermark` and `role` are - organization-scoped bookkeeping must not outlive the tenant it belongs to - so `roundup` implements `OrganizationDataPurger`, and the unconditional assertion failed.

The two ways out were to make the module produce an empty export, or to make the assertion say what ADR-0017's own prose says: that this is about modules purging *a member's rows*.
The first was rejected on the export-package reasoning above.

A circularity worry is worth naming and dismissing, because it is the obvious objection: if the exemption is read from the footprint, can a module hide a personal column by declaring it non-personal?
No, and not because of anything decided here.
ADR-0017's Layer 2 checks each footprint's *completeness* against `information_schema`, so a column cannot be absent; Layer 4's erasure sweep and `ExportLeakTest` check *behaviour* against the live database without consulting any declaration at all.
Mis-declaring a column was already the failure those layers exist to catch, and it is neither easier nor harder now.

## Consequences

- A bounded context whose only table is tenant configuration can be a first-class module: it declares its footprint, purges on close, and does not have to fabricate an export.
- Two gates that answer overlapping questions now read one predicate, `ColumnFootprint.reachesAnExport()`, which `TableFootprint.exportedColumns()` reads as well, so the condition cannot drift between them.
- ADR-0017's Layer 3 paragraph must be read together with this document.
  Its statement of the classpath test is now the stronger of two readings, and this ADR is the weaker, accurate one.
- A future reviewer who finds a purger module with no exporter has one question to ask, and it is answerable from the code: does that module's footprint declare a personal column that reaches an export?
  If it does, the build is already failing.

## Trade-offs

- The export half of the classpath test now proves less than its name suggests, for the modules it exempts.
  That is acceptable only because the per-column check proves more, for exactly the modules that matter, and this document exists so nobody has to rediscover why.
- Reading the condition from the footprints means instantiating them reflectively in a test, which pins a property nothing else states: a `PersonalDataFootprint` is a declaration with no collaborators.
  All fifteen `PersonalDataFootprint` implementations satisfy it today and the test fails loudly with that sentence if one ever does not, but it is a constraint the interface does not express.
