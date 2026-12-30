import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";

import {
  formatStamp,
  StepVerdict,
} from "@/cloud/features/sso/ui/steps/StepVerdict";

describe("StepVerdict", () => {
  it("states the fact and when it was established", () => {
    render(
      <StepVerdict
        tone="success"
        label="Answered"
        detail="A provider answered at this issuer."
        stampedAt="2026-09-05T09:30:00Z"
      />,
    );

    expect(screen.getByText("Answered")).toBeVisible();
    expect(
      screen.getByText("A provider answered at this issuer."),
    ).toBeVisible();
    expect(screen.getByText(/^Checked /)).toBeVisible();
  });

  // A step nobody has run has nothing to stamp, and inventing a time for it would report a
  // check that never happened - the one thing this walk exists to stop doing.
  it("stamps nothing when the fact was never established", () => {
    render(
      <StepVerdict
        tone="neutral"
        label="Not checked yet"
        detail="The issuer has not been checked yet."
        stampedAt={null}
      />,
    );

    expect(screen.queryByText(/^Checked /)).not.toBeInTheDocument();
  });

  // A diagnostic names an alias or a config key: the fastest way to find a fault and the worst
  // way to say what it is. It sits beside the sentence, never in place of it. The string is one
  // BrokerConfigAssertions.requirePresent reaches, not one merely shaped like it.
  it("shows a machine-written diagnostic without displacing the sentence", () => {
    render(
      <StepVerdict
        tone="danger"
        label="Broker out of sync"
        detail="Saving the connection again rewrites it."
        stampedAt={null}
        diagnostic="identity provider acme-saml config signingCertificate is not set"
      />,
    );

    expect(
      screen.getByText("Saving the connection again rewrites it."),
    ).toBeVisible();
    expect(screen.getByText("Diagnostic")).toBeVisible();
    expect(
      screen.getByText(
        "identity provider acme-saml config signingCertificate is not set",
      ).tagName,
    ).toBe("CODE");
  });

  it("draws no diagnostic slot when there is nothing to put in it", () => {
    render(
      <StepVerdict
        tone="success"
        label="Answered"
        detail="A provider answered."
        stampedAt={null}
      />,
    );

    expect(screen.queryByText("Diagnostic")).not.toBeInTheDocument();
  });

  it("takes the caller's word for what the stamp is called", () => {
    render(
      <StepVerdict
        tone="danger"
        label="Failed"
        detail="The sign-in was declined at the provider."
        stampedAt="2026-09-05T09:30:00Z"
        stampLabel="Last tested"
      />,
    );

    expect(screen.getByText(/^Last tested /)).toBeVisible();
  });
});

describe("formatStamp", () => {
  it("renders an instant as a date and a time", () => {
    expect(formatStamp("2026-09-05T09:30:00Z")).toMatch(/2026/);
  });

  // The stamp comes off a JSON field. A value that is not a date must not render as
  // "Invalid Date" beside a verdict an administrator is about to act on.
  it("hands back anything that is not an instant untouched", () => {
    expect(formatStamp("not-a-date")).toBe("not-a-date");
  });
});
