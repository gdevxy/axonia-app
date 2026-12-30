# Roadmap: Soft-disable - suspend or archive an Organization

- **Status:** Shipped
- **Stakeholders:** axonia operator / support team (internal, vendor-side)
- **Theme:** Vendor operations / back-office
- **Date:** 2026-07-24

> **Since 2026-12-30** the back office that offered the switch is gone. The enforcement stays.
> See [[docs/adr/0067-axonia-online-has-no-back-office]].

> **Shipped 2026-07-27.** Suspension is enforced at axonia's own request edge across all four
> credential paths, a suspended member gets a named screen with a route to any other
> Organization they belong to, and suspending now passes a confirmation in the back-office.
> The archive tier and a minimum dwell time before Close were considered and dropped as
> unearned.

## Problem / Opportunity

An Organization has exactly one lifecycle today: it exists and is fully active from the moment it is provisioned.
There is no way to take a customer offline reversibly.
A customer who stops paying, pauses their contract, or is caught in a billing dispute keeps issuing tokens and keeps appearing on the active roster as if nothing happened, and the only tool an operator has is the irreversible teardown of [[docs/roadmap/0038-safe-teardown-deprovisioning-an-organization]].
That is far too blunt for a state that is meant to be temporary.

## Why it matters

Most account-lifecycle events are reversible in intent: a dispute gets resolved, a paused community resumes.
A reversible off switch is the safe, everyday tool that sits between "fully live" and "gone forever", and it is the state an operator should reach for first.
It also gives teardown a natural staging area: an Organization can be suspended, left cold for a grace period, and only then, if it never comes back, torn down.

## Sketch

Spun off from [[docs/roadmap/0038-safe-teardown-deprovisioning-an-organization]], and built on the same seam [[docs/roadmap/0037-operator-back-office-a-window-into-who-uses-axonia]] reserved: the computed `lifecycleState` already rendered in the roster and drill-down, and the append-only audit log.
Where teardown makes `lifecycleState` real by destroying rows, soft-disable makes it real by flipping a state and touching none of the roughly forty tables.
A suspended Organization stops being served (every request naming it is refused at axonia's own request edge), drops off the active roster into a suspended facet, and can be un-suspended back to fully active with a single reversible action, every transition audited.

## Open questions

- Where the switch is enforced: refusing token issuance at Keycloak (disable the Keycloak Organization or its members) versus refusing at the backend's JWT validation, and which of the two is the real off switch.
- Whether "suspend" and "archive" are one state or two (a short-term pause versus a long-term cold-storage state that is the antechamber to teardown).
- The relationship to teardown is settled: suspension is a **required** prior state, since [[docs/roadmap/0038-safe-teardown-deprovisioning-an-organization]] may only tear down an already-suspended Organization. Open here is only whether a minimum dwell time in suspended is enforced before teardown is allowed.
- What a member sees when their Organization is suspended: a clear "your account is suspended" message versus a generic sign-in failure.

## How the open questions were answered

One was settled by building, one by deciding what the state machine is allowed to grow into, and two by deciding what the product owes the person on the other end.

- **Where the switch is enforced** was settled at **axonia's own request edge**, not at token issuance. One filter on the seam every authenticated request already crosses refuses every request whose Organization is not `ACTIVE`, so the switch covers all four credential paths (member sign-in, impersonation session, agent token, directory sync) and bites on the next request rather than whenever a token expires. Refusing at Keycloak would have taken a customer's people offline while their sync and their agents kept running, and could not have been reversed cleanly. That is [[docs/adr/0016-the-off-switch-is-enforced-at-axonias-request-edge]], and the Sketch above has been corrected to match it: the identity provider keeps issuing tokens for a suspended account, and those tokens simply buy nothing.
- **Suspend versus archive** was decided as **one state, not two**. A colder tier below `SUSPENDED` doubles the state machine, every transition and every filter facet, and nothing calls for it: Close already requires suspension as its staging step. Billing is the thing that would create the case for an archive tier, and it does not exist yet.
- **A minimum dwell time before Close** is **not enforced**. Close is already guarded by suspended-first staging and a typed-slug confirmation, and a clock would be the only rule in the lifecycle that an operator who is genuinely certain cannot satisfy.
- **What a member sees** is a **named suspension screen**, not a generic sign-in failure. The refusal carries a machine-readable reason, so the app collapses to one honest full-page state that says the account is suspended, that nothing has been deleted, and who to ask. It also carries the way out: a member who belongs to another Organization can drop the suspended one and go there, which matters because the active Organization rides in the sign-in scope and would otherwise be re-requested forever.

## Success signal

An operator can take a customer offline and bring them back with a single reversible action from the back-office, with no data destroyed and a complete audit record of every transition.
