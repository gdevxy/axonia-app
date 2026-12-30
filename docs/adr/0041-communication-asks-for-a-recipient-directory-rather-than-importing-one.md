# ADR-0041: `communication` asks for a recipient directory rather than importing one

- **Status:** Accepted
- **Date:** 2026-09-07
- **Scope:** Repository-wide (the `axonia` monorepo)

## Decision

`dev.axonia.communication` no longer imports `dev.axonia.identity`.
The one file that did, `OutboxRowProcessor`, used `UserDirectory.byIds` and `UserDirectory.MemberStatus` to resolve a mail recipient's address and life-cycle state.
That edge is inverted: `communication` now declares `RecipientDirectory`, a port stated in its own vocabulary, and `identity` supplies `RecipientDirectoryAdapter`, which implements it over `UserDirectory`.

`RecipientDirectory` is deliberately small and total:

```java
public interface RecipientDirectory {
    List<Recipient> recipientsOf(String organizationId, List<String> userIds);

    enum Presence {
        PRESENT, DEACTIVATED, ERASED
    }

    record Recipient(String userId, String displayName, String email, Presence presence) {
    }
}
```

`Presence` is not a re-export of `UserDirectory.MemberStatus`.
It is `communication`'s own enum, naming exactly the three outcomes the drain needs to distinguish: a recipient it can write to, one who has left, and one whose row is gone.
`RecipientDirectoryAdapter`, which lives in `identity.adapter.out.communication`, is the only place that maps `UserDirectory.MemberStatus` onto `Presence`.

`recipientsOf` is total by construction: it returns one `Recipient` per requested id, always.
That was previously an observation a caller had to know about `UserDirectory.byIds`; on the port it is a stated contract, so a recipient the directory cannot see comes back as `Presence.ERASED` rather than as a missing entry the caller has to notice is missing.

With this change, `communication` imports no other module's domain at all.
Every dependency it has on another module's knowledge is a port it declares and someone else implements: `ChatDestinationsPort`, `MessageSubjectPolicy`, and now `RecipientDirectory`.

## Context

`ApplicationModules.verify()` is the backend's hard build gate for module boundaries (ADR-0002).
It fails the build on any cyclic dependency between Spring Modulith modules, with no escape hatch.

Before this change, `communication` imported `identity` in exactly one file.
That single edge meant `identity` could never import `communication`, on pain of the cycle `verify()` refuses.
This stopped being a hypothetical the moment the SSO credential lifecycle work needed `identity` to enqueue a message: the expiry warning for a lapsing SSO credential has to be produced by the module that owns SSO connections, which is `identity`, and producing a message means calling into `communication`.
An import already ran the other way, so that call was the forbidden cycle, and `identity` could not enqueue anything at all.

This was not a new kind of problem for `communication`.
The module already carries two ports declared for exactly this reason: `ChatDestinationsPort`, implemented by `events.adapter.out.communication` so that walking an opaque `subjectRef` back to a community's destinations stays inside the module that owns that kind of subject, and `MessageSubjectPolicy`, implemented by `events.adapter.out.communication` and `roundup.adapter.out.communication`, so that `communication` never has to learn what a subject is at all. Both already depend on `communication` to enqueue, so an adapter on their side adds no new edge; the reverse - `communication` importing either module's domain - would be the cycle this same design avoids. The recipient directory was the one remaining case where `communication` still imported outward instead of declaring what it needed, and it was the one that had just started to bite.

A general rule falls out of resolving this instance: a producer must live in the module that owns its subject.
Here that means the SSO credential expiry warning is produced by `identity`, because `identity` owns the `sso_connection` table the warning is about.
Any module boundary that stops the owning module from producing its own message has to be fixed at the boundary, not worked around by moving the producer somewhere the import already points.

## Alternatives considered

**A new module for the sweep, mirroring `roundup`.**
`roundup` already exists as a module built around its own scheduled sweep, so mirroring it for the SSO credential watch was the first idea.
It was rejected: it would put SSO connection knowledge in a module that does not own the `sso_connection` table, and it would need both a read and a write port on `identity` for a row that new module still does not own - all to avoid changing the one file, `OutboxRowProcessor`, that held the forbidden import.
Inverting that one edge is a smaller change than standing up a module whose only job would be to route around a boundary that could be fixed directly.

## Consequences

- `communication` has no outward dependency on any other module's domain model.
  Every fact it needs from elsewhere arrives through a port declared in its own vocabulary, matching the shape `ChatDestinationsPort` and `MessageSubjectPolicy` already established.
- `identity` can now enqueue messages through `communication` without creating a cycle, because the edge that used to run `communication -> identity` runs `identity -> communication` instead, in the same direction `identity` already needs for enqueueing.
- The SSO credential expiry warning is produced by `identity`, the module that owns the `sso_connection` table it is about, rather than by a module invented to route around the old boundary.
- A recipient the directory cannot see is a distinguishable state (`Presence.ERASED`), not a missing entry a caller must remember to check for, because the port's total-by-construction contract makes that impossible to skip.
- The next module that needs to answer a question `communication` currently imports outward for should be pushed to declare a port there too: this ADR closes the last known exception, and any new one reopens the pattern this record argues against.

## Trade-offs

- The mapping in `RecipientDirectoryAdapter` between `UserDirectory.MemberStatus` and `communication`'s `Presence` is one more seam to keep in sync if either enum grows a case; the alternative, re-exporting `identity`'s enum, would have been cheaper to write and wrong to keep, since it would tie `communication`'s vocabulary to a type it does not own.
- `identity` now carries a small adapter, `RecipientDirectoryAdapter`, whose only job is to satisfy another module's port.
  That is deliberate cost, not an oversight: it is the same shape `events.adapter.out.communication`'s `MessageSubjectPolicyAdapter` already carries for the same reason.
