import { describe, expect, it } from "vitest";

import {
  issuerVerdict,
  issuerVerdictView,
} from "@/cloud/features/sso/domain/issuer-verdict";
import { ssoConnection } from "@/cloud/features/sso/domain/sso-connection.test-helpers";

describe("issuerVerdict", () => {
  // The one collapse the backend's boxed Boolean exists to prevent, refused here too: a
  // connection nobody ever asked about is not a connection that failed.
  it("keeps never-checked apart from checked-and-refused", () => {
    expect(issuerVerdict(null)).toBe("unchecked");
    expect(issuerVerdict(false)).toBe("refused");
    expect(issuerVerdict(true)).toBe("answered");
  });
});

describe("issuerVerdictView", () => {
  // Never checked is not a failure: every connection predating this check carries null and has
  // simply never been asked. The label says so on its own now, so nothing sits under it.
  it("reports an unchecked connection neutrally, and without a sentence", () => {
    const view = issuerVerdictView(ssoConnection({ issuerReachable: null }));

    expect(view).toEqual({ tone: "neutral", label: "Not checked yet" });
  });

  // The check fetches a discovery document and compares an issuer. It never presents the client
  // ID or secret to anything, so a passing one says the credentials are stored and nothing more.
  it("calls a passing OIDC check stored, not proved", () => {
    const view = issuerVerdictView(
      ssoConnection({
        protocol: "OIDC",
        issuerReachable: true,
        lastTestOutcome: null,
      }),
    );

    expect(view).toEqual({ tone: "neutral", label: "Saved" });
  });

  // The sign-in test is the only thing in the product that exchanges a real authorization code,
  // so a passing one is the first evidence these credentials work.
  it("calls the credentials validated once a sign-in has used them", () => {
    const view = issuerVerdictView(
      ssoConnection({
        protocol: "OIDC",
        issuerReachable: true,
        lastTestOutcome: "PASSED",
      }),
    );

    expect(view).toEqual({ tone: "success", label: "Validated" });
  });

  // Nothing in the schema separates a wrong secret from a person pressing Cancel at the provider,
  // and no column holds an expiry: roadmap 0076 is the item that would add one. A verdict naming
  // either would be the defect roadmap 0075 existed to remove.
  it("claims nothing about credentials a failed test cannot actually blame", () => {
    const view = issuerVerdictView(
      ssoConnection({
        protocol: "OIDC",
        issuerReachable: true,
        lastTestOutcome: "FAILED",
      }),
    );

    expect(view.label).toBe("Saved");
    expect(JSON.stringify(view)).not.toMatch(/invalid|expired/i);
  });

  it("names the common cause of an OIDC refusal", () => {
    const view = issuerVerdictView(
      ssoConnection({ protocol: "OIDC", issuerReachable: false }),
    );

    expect(view.tone).toBe("danger");
    expect(view.detail).toMatch(/typo/i);
  });

  // A Microsoft-directory connection's issuer is derived from the directory ID rather than typed,
  // so a typo in it is not a cause that exists any more. What a refusal means there is that
  // Microsoft holds no directory with that ID.
  it("blames the directory rather than a typo when the issuer was never typed", () => {
    const view = issuerVerdictView(
      ssoConnection({
        protocol: "OIDC",
        provider: "ENTRA",
        issuerReachable: false,
      }),
    );

    expect(view.tone).toBe("danger");
    expect(view.detail).not.toMatch(/typo/i);
    expect(view.detail).toMatch(/directory ID that names no directory/i);
  });

  // SAML fetches nothing, so wording borrowed from the OIDC branch would describe a network call
  // that never happens.
  // SAML has no client credentials to validate here: what this step reads is a document that was
  // already parsed, so the OIDC vocabulary does not reach it even after a passing test.
  it("names what a passing SAML check actually found, whatever the test says", () => {
    for (const lastTestOutcome of [null, "PASSED"] as const) {
      const view = issuerVerdictView(
        ssoConnection({
          protocol: "SAML",
          issuerReachable: true,
          lastTestOutcome,
        }),
      );

      expect(view).toEqual({ tone: "success", label: "Metadata parsed" });
    }
  });

  it("sends a SAML refusal to the step that actually fixes it", () => {
    const view = issuerVerdictView(
      ssoConnection({ protocol: "SAML", issuerReachable: false }),
    );

    expect(view.detail).toMatch(/connect step/i);
    expect(view.detail).not.toMatch(/issuer/i);
  });

  /**
   * Never checked and could not be checked are different sentences, and the seam is real: a
   * connection written before the issuer was recorded on the row has nothing to ask, so pressing
   * the check learned nothing while the verdict beside it went on saying the check had never been
   * run. A button that appears to do nothing is worse than one that says why it cannot.
   */
  it("tells a check that could not run apart from one nobody has run", () => {
    const neverAsked = ssoConnection({
      issuerReachable: null,
      issuerCheckedAt: "2026-09-05T09:00:00Z",
    });
    const nothingToAsk = ssoConnection({
      issuerReachable: null,
      issuerCheckedAt: null,
      callbackHandedOver: false,
    });

    expect(issuerVerdictView(neverAsked).label).toBe("Not checked yet");
    expect(issuerVerdictView(nothingToAsk).label).toBe("Nothing to check yet");
    expect(issuerVerdictView(nothingToAsk).detail).toMatch(
      /no issuer recorded/i,
    );
  });

  // Neither reads as a failure: both are neutral, because a question nobody could ask is not a
  // question that was answered badly.
  it("draws neither unasked case as a refusal", () => {
    expect(
      issuerVerdictView(
        ssoConnection({ issuerReachable: null, issuerCheckedAt: null }),
      ).tone,
    ).toBe("neutral");
  });
});
