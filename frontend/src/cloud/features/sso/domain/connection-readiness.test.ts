import { describe, expect, it } from "vitest";

import { readinessView } from "@/cloud/features/sso/domain/connection-readiness";
import { ssoConnection as connection } from "@/cloud/features/sso/domain/sso-connection.test-helpers";

describe("readinessView", () => {
  it("names a live connection", () => {
    expect(readinessView(connection({ readiness: "LIVE" })).label).toBe("Live");
  });

  it("renders live for a draft that is still routing sign-in, since status never special-cases readiness", () => {
    expect(
      readinessView(connection({ status: "DRAFT", readiness: "LIVE" })).label,
    ).toBe("Live");
  });

  // Named for the piece that is missing rather than for what the connection is doing to nobody.
  // The state is reached only by a connection whose sign-in test passed, so a label an
  // administrator reads as a failure would send them back to a step that already has its tick.
  it("names a connection that reaches its provider but routes nobody", () => {
    expect(
      readinessView(connection({ readiness: "REACHABLE_ROUTING_NOBODY" })),
    ).toMatchObject({ tone: "warning", label: "No domains yet" });
  });

  // "No domains yet" alone reads as a connection that failed, and the fact that its sign-in test
  // passed is otherwise visible only four steps down the page.
  it("pairs the one label naming an absence with the good news beside it", () => {
    expect(
      readinessView(connection({ readiness: "REACHABLE_ROUTING_NOBODY" }))
        .companion,
    ).toEqual({ tone: "success", label: "Sign-in verified" });
  });

  // A companion on any other state would be a chip repeating its neighbour: LIVE says it
  // outright, and the two failing states have no good news to carry.
  it("gives every other state no companion at all", () => {
    for (const readiness of ["LIVE", "NOT_REACHABLE", "DISABLED"] as const) {
      expect(readinessView(connection({ readiness })).companion).toBeNull();
    }
  });

  it("says nothing under a connection routing nobody, which the chips now carry", () => {
    expect(
      readinessView(connection({ readiness: "REACHABLE_ROUTING_NOBODY" }))
        .detail,
    ).toBeNull();
  });

  it("renders a known failure code as its own sentence, not the raw code", () => {
    expect(
      readinessView(
        connection({
          readiness: "NOT_REACHABLE",
          lastTestOutcome: "FAILED",
          lastTestDetail: "ACCESS_DENIED",
        }),
      ).detail,
    ).toBe(
      "Somebody declined the sign-in at the provider, or the provider refused it.",
    );
  });

  it("falls back to a generic sentence for a failure code axonia does not recognize", () => {
    expect(
      readinessView(
        connection({
          readiness: "NOT_REACHABLE",
          lastTestOutcome: "FAILED",
          lastTestDetail: "SOME_FUTURE_CODE",
        }),
      ).detail,
    ).toBe("The sign-in test failed for a reason not recognized yet.");
  });

  // The chip carries it now. "Not reachable" over "Not tested yet." named a failure nobody had
  // measured, in the tone the eye reads before either sentence.
  it("says a connection was never tested rather than calling it unreachable", () => {
    expect(
      readinessView(
        connection({ readiness: "NOT_REACHABLE", lastTestOutcome: null }),
      ),
    ).toMatchObject({
      tone: "neutral",
      label: "Not tested yet",
      detail: null,
    });
  });

  it("keeps the failing half of the same readiness in the danger tone", () => {
    expect(
      readinessView(
        connection({
          readiness: "NOT_REACHABLE",
          lastTestOutcome: "FAILED",
          lastTestDetail: "ACCESS_DENIED",
        }),
      ),
    ).toMatchObject({ tone: "danger", label: "Not reachable" });
  });

  // The token came back verified, from this connection, but through a different one of its
  // aliases than the ticket named: the domain under test is still unproved, and the sentence has
  // to say the sign-in landed somewhere real rather than nowhere.
  it("names a sign-in that came back through another of the connection's routes", () => {
    expect(
      readinessView(
        connection({
          readiness: "NOT_REACHABLE",
          lastTestOutcome: "FAILED",
          lastTestDetail: "NOT_THIS_ROUTE",
        }),
      ).detail,
    ).toBe(
      "The sign-in came back through another of this connection's routes.",
    );
  });
});
