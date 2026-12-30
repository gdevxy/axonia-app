import type { SsoConnection } from "@/cloud/features/sso/domain/sso-connection";

export type StepId =
  "provider" | "credentials" | "connect" | "domains" | "test";

/**
 * What a step's own check found, and nothing about where the walk is.
 *
 * The two used to be one value, and that is the defect this type exists to close: a tick has to
 * mean axonia checked something, a position has to mean there is work here, and on a freshly
 * created Entra SAML connection those answers differ. One field saying both is what opened such a
 * connection on its last step with every earlier one ticked.
 *
 * Position is answered elsewhere and already was: {@link resumeStepId} decides where the walk
 * opens, and the rail's `viewing` prop decides what is on screen. So there is no `current` here
 * and no `upcoming` - neither is a fact about a step.
 *
 * `unproved` is the state the split buys. It is a step axonia checked as far as it can see, whose
 * subject is still not proved: a SAML connection whose metadata arrived has had nothing said about
 * whether axonia is registered at the provider. `ConnectStep` already drew that amber while this
 * module called it done, which is two modules disagreeing about one connection.
 */
export type StepState = "done" | "failed" | "unproved" | "open";

export interface ConnectionStep {
  id: StepId;
  label: string;
}

/**
 * A step this connection has, carrying its own state.
 *
 * One array rather than a list of steps beside a map of states, because the two were only ever
 * read together and keeping them apart made "every step on the rail has a state" a thing callers
 * had to assume. Now that the list varies by protocol, a lookup would have to answer for a step
 * that is not on this connection at all, and the honest type for that answer is `undefined` -
 * which every call site would then have to handle with a branch that cannot be taken.
 */
export interface ConnectionStepView extends ConnectionStep {
  state: StepState;
}

/**
 * Five at most, in the order the work depends on.
 *
 * Domains sits between Connect and Test sign-in because that is where it belongs to the chain: a
 * sign-in cannot pass before a domain is declared, proved and routing. It spent a slice folded
 * into the Connect card, on the ground that a domain is one more address the identity provider has
 * to be told. That ground survives and is served by the per-domain reply URL staying on the
 * domain's own row, where the address and its proof are read together. What did not survive is the
 * consequence: a last step whose Finish was disabled because of work living on the step before it,
 * under a sentence that sent the reader backwards.
 */
const ALL_STEPS: readonly ConnectionStep[] = [
  { id: "provider", label: "Provider" },
  { id: "credentials", label: "Credentials" },
  { id: "connect", label: "Connect" },
  { id: "domains", label: "Domains" },
  { id: "test", label: "Test sign-in" },
];

/**
 * Which steps this connection actually has, which is not the same list for both protocols.
 *
 * SAML has no credential. Its `issuerReachable` and its `callbackHandedOver` are the same
 * predicate over the same stored metadata, so the Credentials step drew a second tick for a fact
 * the Connect step had already reported, over a panel with no field and no control on it and a
 * sentence explaining that there was nothing there. A step whose whole content is an apology for
 * existing is one step, one more thing to click past, and one more place for the same fact to be
 * worded differently.
 *
 * Nothing is lost by dropping it: the metadata verdict and the control that re-asks the address
 * both live in the Connect step already.
 *
 * The shape mirrors {@link import("@/cloud/features/sso/domain/connection-sections").connectionSections},
 * for the reason recorded there: what a connection is made of is a fact about the connection, not
 * a decision the navigation control gets to make.
 */
export function connectionSteps(
  connection: SsoConnection,
): readonly ConnectionStep[] {
  return ALL_STEPS.filter(
    (step) => step.id !== "credentials" || connection.protocol === "OIDC",
  );
}

/**
 * OIDC only, now that SAML has no such step: on SAML this read the same stored metadata the
 * Connect step reads, which is what made that step a duplicate tick rather than a second check.
 *
 * A passed sign-in is stronger evidence than the discovery fetch, and counts here for the same
 * reason it counts for the handover: nobody signs in through a provider that is not there.
 *
 * It never overrides an explicit `false`. That value is a check that ran and found nothing usable,
 * which is a real fact about the issuer as it is configured now, and a test that passed earlier
 * does not undo it. What it does cover is `null`, which is a check that never ran: a connection
 * written before the issuer was recorded on the row cannot run one at all, so without this it
 * could pass its sign-in test, route people, and still be held at this step for a client secret
 * the API never returns.
 */
function credentialsFact(connection: SsoConnection): StepState {
  if (connection.issuerReachable === true) return "done";
  if (connection.issuerReachable === false) return "failed";
  return connection.lastTestOutcome === "PASSED" ? "done" : "open";
}

/**
 * Three grounds, because handing a connection over and proving it was handed over are two facts.
 *
 * `callbackHandedOver` says a document arrived (SAML) or an administrator once asserted the
 * callback was registered (OIDC). Neither observes the inside of the customer's identity provider,
 * which is where the work actually happens: pasting axonia's entity ID and reply URL into their
 * application. On Entra over SAML the metadata address is derived from the application ID typed
 * when the connection was created, so this flag is true before the connection is a second old, and
 * calling that done ticked a step where nothing had been done at all.
 *
 * What settles it is the sign-in. An identity provider refuses an unregistered reply URL before it
 * issues anything, so a brokered test that came back with an identity could not have happened
 * unless the registration is real. `ConnectionHandover` already records that reasoning for OIDC;
 * this applies it to both protocols, which is the only honest reading of a tick that is supposed
 * to mean axonia checked something.
 */
function connectFact(connection: SsoConnection): StepState {
  if (!connection.callbackHandedOver) return "open";
  return connection.lastTestOutcome === "PASSED" ? "done" : "unproved";
}

/**
 * One domain routing is enough, and deliberately not every declared domain.
 *
 * A connection that routes one domain can sign somebody in, which is what the walk exists to
 * reach. Ticking only on all of them would drag a live connection back into the walk the day a
 * second domain is declared, years later, over work that belongs on that domain's own row - which
 * is where it is reported either way.
 */
function domainsFact(connection: SsoConnection): StepState {
  return connection.routedDomains.length > 0 ? "done" : "open";
}

/**
 * The last step, and the one Finish sits on: a passed test on a connection routing nobody is a
 * connection that signs nobody in, so it stays open until a domain routes. `isGraduated` reads the
 * same fact through `resumeStepId`, which is why a passed test alone never graduates a connection.
 */
function testFact(connection: SsoConnection): StepState {
  if (connection.lastTestOutcome === "FAILED") return "failed";
  if (
    connection.lastTestOutcome === "PASSED" &&
    connection.routedDomains.length > 0
  ) {
    return "done";
  }
  return "open";
}

/** Each step reads only its own column - no step's fact is derived from its position in the list. */
function ownFact(id: StepId, connection: SsoConnection): StepState {
  switch (id) {
    case "provider":
      return "done";
    case "credentials":
      return credentialsFact(connection);
    case "connect":
      return connectFact(connection);
    case "domains":
      return domainsFact(connection);
    case "test":
      return testFact(connection);
  }
}

/**
 * Every step this connection has, each carrying what its own check found.
 *
 * There is no second pass deciding which step is current and which are upcoming, and its absence
 * is the design: a step's state stopped answering where the walk is, so a step that is outstanding
 * says so whether or not an earlier one is outstanding too. A rail drawing this shows the truth
 * about all five at once, and the one accent it draws comes from what the administrator is
 * reading, not from what this function thinks they should be.
 */
export function stepStates(
  connection: SsoConnection,
): readonly ConnectionStepView[] {
  return connectionSteps(connection).map((step) => ({
    ...step,
    state: ownFact(step.id, connection),
  }));
}

/**
 * Where the walk opens: the first step that is not done.
 *
 * `unproved` stops it as surely as `open` does, and that is the whole landing fix. A newly created
 * Entra SAML connection has its metadata already, so Connect is `unproved` rather than `open`, and
 * a rule that skipped it would send an administrator to Test sign-in on a connection nobody has
 * registered anywhere.
 */
export function resumeStepId(
  views: readonly ConnectionStepView[],
): StepId | undefined {
  return views.find((view) => view.state !== "done")?.id;
}

/**
 * The first step that actually failed, which is not always the step the walk is at.
 *
 * `resumeStepId` stops at the first step that is not done, so an open step earlier in the order
 * hides a later failure from it: an OIDC connection whose callback was never acknowledged and
 * whose sign-in test then failed resumes at Connect while Test sign-in is the thing that broke.
 * Asking that question separately is what lets the failure be reported at all, and it invents no
 * position - it names a state `stepStates` already published.
 */
export function firstFailedStepId(
  views: readonly ConnectionStepView[],
): StepId | undefined {
  return views.find((view) => view.state === "failed")?.id;
}
