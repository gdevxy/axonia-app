import { describe, expect, it } from "vitest";

import type {
  ConnectionStepView,
  StepId,
  StepState,
} from "@/cloud/features/sso/domain/connection-steps";
import {
  connectionSteps,
  firstFailedStepId,
  resumeStepId,
  stepStates,
} from "@/cloud/features/sso/domain/connection-steps";
import type { SsoConnection } from "@/cloud/features/sso/domain/sso-connection";
import { baseSsoConnection } from "@/cloud/features/sso/domain/sso-connection.test-helpers";

function connection(overrides: Partial<SsoConnection>): SsoConnection {
  return { ...baseSsoConnection, ...overrides };
}

/** One step's state, or undefined where this connection has no such step at all. */
function stateOf(
  views: readonly ConnectionStepView[],
  id: StepId,
): StepState | undefined {
  return views.find((view) => view.id === id)?.state;
}

function statesOf(views: readonly ConnectionStepView[]): StepState[] {
  return views.map((view) => view.state);
}

describe("connectionSteps", () => {
  // Domains is a step again, and it sits before the sign-in test: a test cannot pass until a
  // domain is declared, proved and routing, which is what made the old last step's Finish
  // disabled under a sentence pointing back at the step before it.
  it("gives an OIDC connection five setup steps, in dependency order", () => {
    expect(
      connectionSteps(connection({ protocol: "OIDC" })).map((s) => s.id),
    ).toEqual(["provider", "credentials", "connect", "domains", "test"]);
  });

  // SAML has no credential at all: its issuer fact and its handover fact are the same predicate
  // over the same stored metadata, so the step drew a second tick for something the Connect step
  // had already reported, over a panel with nothing on it.
  it("leaves Credentials out of a SAML connection, which has none", () => {
    expect(
      connectionSteps(connection({ protocol: "SAML" })).map((s) => s.id),
    ).toEqual(["provider", "connect", "domains", "test"]);
  });
});

describe("stepStates", () => {
  /**
   * The reported defect, at the field level.
   *
   * A SAML connection created from an Entra application ID has its metadata before anybody has
   * touched the enterprise application: `SsoConnectionService.create` derives the address and
   * fetches it, so `callbackHandedOver` is true a second after the row exists. Ticking Connect on
   * that fact opened the walk on Test sign-in with nothing registered anywhere.
   */
  it("holds Connect unproved on a SAML connection whose metadata arrived before any sign-in", () => {
    const justCreated = connection({
      protocol: "SAML",
      callbackHandedOver: true,
      lastTestOutcome: null,
      routedDomains: [],
    });

    const states = stepStates(justCreated);

    expect(stateOf(states, "connect")).toBe("unproved");
    expect(resumeStepId(states)).toBe("connect");
  });

  it("ticks Connect once a sign-in proved the registration", () => {
    expect(
      stateOf(
        stepStates(
          connection({ callbackHandedOver: true, lastTestOutcome: "PASSED" }),
        ),
        "connect",
      ),
    ).toBe("done");
  });

  it("leaves Connect open while nothing has been handed over at all", () => {
    expect(
      stateOf(stepStates(connection({ callbackHandedOver: false })), "connect"),
    ).toBe("open");
  });

  // One routed domain is enough. Ticking only on all of them would drag a live connection back
  // into the walk the day a second domain is declared, over work on that domain's own row.
  it("ticks Domains on one routed domain rather than on every declared one", () => {
    const secondDeclaredButUnproved = connection({
      emailDomains: ["acme.example", "acme.test"],
      routedDomains: ["acme.example"],
    });

    expect(stateOf(stepStates(secondDeclaredButUnproved), "domains")).toBe(
      "done",
    );
    expect(
      stateOf(stepStates(connection({ routedDomains: [] })), "domains"),
    ).toBe("open");
  });

  // Finish sits on Test sign-in, and a connection routing nobody has nothing to finish.
  it("keeps Test sign-in open while a passed test routes nobody", () => {
    const states = stepStates(
      connection({ lastTestOutcome: "PASSED", routedDomains: [] }),
    );

    expect(stateOf(states, "test")).toBe("open");
  });

  it("ticks Test sign-in once the test passed and a domain routes", () => {
    const states = stepStates(
      connection({
        lastTestOutcome: "PASSED",
        routedDomains: ["acme.example"],
      }),
    );

    expect(stateOf(states, "test")).toBe("done");
  });

  /**
   * Three answers, not two. A discovery that never ran is not a discovery that found nothing, and
   * the unchecked case has to say it has no passed test either, since a passed test is this step's
   * second ground: with one, an unchecked issuer is done rather than outstanding.
   */
  it("tells a checked provider from a refused one and from one nobody asked", () => {
    const credentials = (c: Partial<SsoConnection>) =>
      stateOf(stepStates(connection(c)), "credentials");

    expect(credentials({ issuerReachable: true })).toBe("done");
    expect(credentials({ issuerReachable: false })).toBe("failed");
    expect(credentials({ issuerReachable: null, lastTestOutcome: null })).toBe(
      "open",
    );
  });

  it("names a failed sign-in test rather than showing it as merely not run yet", () => {
    expect(
      stateOf(stepStates(connection({ lastTestOutcome: null })), "test"),
    ).toBe("open");
    expect(
      stateOf(stepStates(connection({ lastTestOutcome: "FAILED" })), "test"),
    ).toBe("failed");
  });

  /**
   * No step's state is decided by another step's, which is what dropping the positional pass
   * bought. A connection with a failed check early and real outstanding work later reports both,
   * rather than folding everything after the first stop into one indistinguishable state.
   */
  it("reports every step's own fact, whatever an earlier step found", () => {
    const preExistingLive = connection({
      issuerReachable: null,
      callbackHandedOver: false,
      lastTestOutcome: null,
      routedDomains: ["acme.example"],
    });

    expect(statesOf(stepStates(preExistingLive))).toEqual([
      "done",
      "open",
      "open",
      "done",
      "open",
    ]);
  });

  /**
   * The other half of the same seam. A pre-V89 row has no stored issuer, so `check-issuer` can
   * learn nothing and the verdict stays null forever; without this the connection could pass its
   * sign-in test, route people, and still be held at Credentials for a client secret the API
   * never returns.
   */
  it("takes a passed sign-in as the credentials fact when no check could ever run", () => {
    const states = stepStates(
      connection({ issuerReachable: null, lastTestOutcome: "PASSED" }),
    );

    expect(stateOf(states, "credentials")).toBe("done");
  });

  // Never over an explicit refusal: that is a check that ran and found nothing usable, which an
  // earlier passing test does not undo.
  it("leaves a refused issuer check failed however the sign-in test went", () => {
    const states = stepStates(
      connection({ issuerReachable: false, lastTestOutcome: "PASSED" }),
    );

    expect(stateOf(states, "credentials")).toBe("failed");
  });
});

describe("resumeStepId", () => {
  it("resumes at a failed step rather than a later open one", () => {
    const states = stepStates(
      connection({
        issuerReachable: false,
        callbackHandedOver: false,
        lastTestOutcome: null,
        routedDomains: [],
      }),
    );

    expect(resumeStepId(states)).toBe("credentials");
  });

  it("resumes at the first open step when nothing has failed", () => {
    const states = stepStates(
      connection({ issuerReachable: true, callbackHandedOver: false }),
    );

    expect(resumeStepId(states)).toBe("connect");
  });

  it("resumes at Domains when the handover is proved and nothing routes", () => {
    const states = stepStates(
      connection({
        callbackHandedOver: true,
        lastTestOutcome: "PASSED",
        routedDomains: [],
      }),
    );

    expect(resumeStepId(states)).toBe("domains");
  });

  it("has nothing to resume once every step is done", () => {
    const states = stepStates(connection({}));

    expect(resumeStepId(states)).toBeUndefined();
  });

  /**
   * The connection the running stack found stuck: Live, a domain routing through it, and Connect
   * unticked forever because nobody pressed the optional attestation before running the test.
   *
   * The backend now carries the handover on the passed test itself, which is strictly stronger
   * evidence, so this is what that connection looks like on the wire. Asserted here because the
   * defect was never visible at the field level: it was the walk unable to finish.
   */
  it("leaves nothing outstanding on a connection whose test carried its handover", () => {
    const states = stepStates(
      connection({ callbackHandedOver: true, lastTestOutcome: "PASSED" }),
    );

    expect(stateOf(states, "connect")).toBe("done");
    expect(resumeStepId(states)).toBeUndefined();
  });
});

describe("firstFailedStepId", () => {
  // The ordinary shape `resumeStepId` cannot report: an OIDC administrator never acknowledged
  // the callback, ran the sign-in test from the rail anyway, and it failed. The walk is at
  // Connect; the thing that broke is one step further on.
  it("finds a failure an open step earlier in the order hides", () => {
    const states = stepStates(
      connection({
        issuerReachable: true,
        callbackHandedOver: false,
        lastTestOutcome: "FAILED",
      }),
    );

    expect(resumeStepId(states)).toBe("connect");
    expect(firstFailedStepId(states)).toBe("test");
  });

  it("takes the earlier failure when two steps failed", () => {
    const states = stepStates(
      connection({ issuerReachable: false, lastTestOutcome: "FAILED" }),
    );

    expect(firstFailedStepId(states)).toBe("credentials");
  });

  it("names no step when nothing failed", () => {
    const states = stepStates(connection({ lastTestOutcome: null }));

    expect(firstFailedStepId(states)).toBeUndefined();
  });
});
