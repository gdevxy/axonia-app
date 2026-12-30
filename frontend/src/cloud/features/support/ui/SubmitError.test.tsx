import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";

import { ApiError } from "@/lib/api-client";

import { SubmitError } from "./SubmitError";

describe("SubmitError", () => {
  /** The address is the one thing on this banner a member acts on, so it has to open their mail app. */
  it("offers the support address as a mail link", () => {
    render(
      <SubmitError error={new ApiError(502, "nope", "REPORT_UNDELIVERABLE")} />,
    );

    expect(
      screen.getByRole("link", { name: "support@axonia.dev" }),
    ).toHaveAttribute("href", "mailto:support@axonia.dev");
  });

  it("reads as one sentence, with the address in the middle of it", () => {
    render(
      <SubmitError error={new ApiError(502, "nope", "REPORT_UNDELIVERABLE")} />,
    );

    expect(screen.getByRole("alert")).toHaveTextContent(
      "Could not send that. Try again, or reach support@axonia.dev.",
    );
  });

  /** Retrying into a spent budget will not help, so that case must not tell anyone to try again. */
  it("tells a rate-limited reporter to wait rather than retry", () => {
    render(
      <SubmitError
        error={new ApiError(429, "slow down", "REPORT_RATE_LIMITED")}
      />,
    );

    const alert = screen.getByRole("alert");
    expect(alert).toHaveTextContent("Wait a little");
    expect(alert).not.toHaveTextContent("Try again");
  });
});
