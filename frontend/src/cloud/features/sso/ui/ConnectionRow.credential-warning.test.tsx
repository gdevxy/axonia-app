import { screen } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { renderRow } from "@/cloud/features/sso/ui/ConnectionRow.test-helpers";

// Split out of ConnectionRow.test.tsx: everything about the chip a row grows when a connection is
// drawing attention. Telling the two metadata cases apart - an address that stopped answering and
// one that never answered at all - took that file over the 300-line cap.

describe("ConnectionRow, the credential warning", () => {
  beforeEach(() => {
    vi.useFakeTimers({ toFake: ["Date"] });
    vi.setSystemTime(new Date("2026-09-07T00:00:00Z"));
  });

  afterEach(() => vi.useRealTimers());

  it("shows a second chip beside readiness for a secret expiring soon", () => {
    renderRow({
      readiness: "LIVE",
      oidcSecretExpiry: "DATED",
      oidcSecretExpiresAt: "2026-09-20T00:00:00Z",
    });

    expect(screen.getByText("Live")).toBeInTheDocument();
    expect(screen.getByText("Secret expires soon")).toBeInTheDocument();
    expect(screen.getByText("Expires 20 September 2026")).toBeInTheDocument();
  });

  it("associates the warning chip with its own detail via aria-describedby", () => {
    renderRow({
      id: 9,
      oidcSecretExpiry: "DATED",
      oidcSecretExpiresAt: "2026-09-20T00:00:00Z",
    });

    const chip = screen.getByText("Secret expires soon");
    const detail = screen.getByText("Expires 20 September 2026");

    expect(chip).toHaveAttribute(
      "aria-describedby",
      "sso-credential-warning-detail-9",
    );
    expect(detail).toHaveAttribute("id", "sso-credential-warning-detail-9");
  });

  it("draws a secret still inside its window as warning, not as danger", () => {
    renderRow({
      oidcSecretExpiry: "DATED",
      oidcSecretExpiresAt: "2026-09-20T00:00:00Z",
    });

    expect(screen.getByText("Secret expires soon").className).toContain(
      "text-warning",
    );
  });

  it("shows a lapsed secret as expired, in danger, with what it costs", () => {
    renderRow({
      oidcSecretExpiry: "DATED",
      oidcSecretExpiresAt: "2026-08-01T00:00:00Z",
    });

    const chip = screen.getByText("Secret expired");
    expect(chip.className).toContain("text-danger");
    const detail = screen.getByText(
      "Expired 1 August 2026. Sign-in through this connection fails until the secret is replaced.",
    );
    expect(detail.className).toContain("text-danger");
  });

  // Red, and the chip stands alone: the sentence under it used to restate the label word for
  // word, which is the noise a chip row exists to avoid.
  it("raises a metadata address that answered once and stopped", () => {
    renderRow({
      protocol: "SAML",
      samlMetadataUrl: "https://idp.example/metadata",
      metadataReachable: false,
      metadataConfirmedAt: "2026-01-01T00:00:00Z",
    });

    const chip = screen.getByText("Metadata URL unreachable");
    expect(chip.className).toContain("text-danger");
    expect(screen.queryByText(/stopped answering/)).not.toBeInTheDocument();
  });

  // The defect the row carried too: an address whose wizard was never finished has not stopped
  // doing anything, and a row is the surface most likely to be scanned rather than read.
  it("does not claim a stop for an address that never answered", () => {
    renderRow({
      protocol: "SAML",
      samlMetadataUrl: "https://idp.example/metadata",
      metadataReachable: false,
      metadataConfirmedAt: null,
    });

    const chip = screen.getByText("Metadata URL verification pending");
    expect(chip.className).toContain("text-warning");
  });

  it("shows no warning chip for a secret with plenty of time left", () => {
    renderRow({
      oidcSecretExpiry: "DATED",
      oidcSecretExpiresAt: "2027-06-01T00:00:00Z",
    });

    expect(screen.queryByText("Secret expires soon")).not.toBeInTheDocument();
  });

  it("shows no warning chip for an ordinary healthy connection", () => {
    renderRow();

    expect(screen.queryByText("Secret expires soon")).not.toBeInTheDocument();
    expect(
      screen.queryByText("Metadata URL unreachable"),
    ).not.toBeInTheDocument();
  });
});
