import { screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";

import {
  pairedWith,
  renderRow,
} from "@/cloud/features/sso/ui/ConnectionRow.test-helpers";

describe("ConnectionRow", () => {
  it("reads a live connection as live", () => {
    renderRow();
    expect(screen.getByText("Live")).toBeInTheDocument();
  });

  it("shows a not-reachable chip with the failure sentence for its reason code", () => {
    renderRow({
      readiness: "NOT_REACHABLE",
      lastTestOutcome: "FAILED",
      lastTestDetail: "ACCESS_DENIED",
    });

    expect(screen.getByText("Not reachable")).toBeInTheDocument();
    expect(
      screen.getByText(
        "Somebody declined the sign-in at the provider, or the provider refused it.",
      ),
    ).toBeInTheDocument();
  });

  it("associates the not-reachable chip with its detail text via aria-describedby", () => {
    renderRow({
      id: 42,
      readiness: "NOT_REACHABLE",
      lastTestOutcome: "FAILED",
      lastTestDetail: "ACCESS_DENIED",
    });

    const chip = screen.getByText("Not reachable");
    const detail = screen.getByText(
      "Somebody declined the sign-in at the provider, or the provider refused it.",
    );

    expect(chip).toHaveAttribute("aria-describedby", "sso-readiness-detail-42");
    expect(detail).toHaveAttribute("id", "sso-readiness-detail-42");
  });

  it("reads a connection that was never tested as untested, not as unreachable", () => {
    renderRow({ readiness: "NOT_REACHABLE", lastTestOutcome: null });

    expect(screen.getByText("Not tested yet")).toBeInTheDocument();
    expect(screen.queryByText("Not reachable")).not.toBeInTheDocument();
    expect(screen.queryByText("Live")).not.toBeInTheDocument();
  });

  it("shows one chip only, never a separate lifecycle pill", () => {
    renderRow({ status: "ENABLED", readiness: "LIVE" });

    expect(screen.queryByText("ENABLED")).not.toBeInTheDocument();
  });

  it("reads a disabled connection as disabled", () => {
    renderRow({ status: "DISABLED", readiness: "DISABLED" });

    expect(screen.getByText("Disabled")).toBeInTheDocument();
    expect(screen.queryByText("Live")).not.toBeInTheDocument();
  });

  it.each([
    ["DISABLED", "DISABLED", "Disabled"],
    ["LIVE", "ENABLED", "Live"],
  ] as const)(
    "leaves no orphaned failure text under a %s chip that never claims one",
    (readiness, status, label) => {
      renderRow({
        id: 42,
        status,
        readiness,
        lastTestOutcome: "FAILED",
        lastTestDetail: "ACCESS_DENIED",
      });

      expect(
        screen.queryByText(
          "Somebody declined the sign-in at the provider, or the provider refused it.",
        ),
      ).not.toBeInTheDocument();
      expect(screen.getByText(label)).not.toHaveAttribute("aria-describedby");
    },
  );

  it("opens the connection's own route, and offers nothing else to press", () => {
    renderRow({ id: 7, displayName: "Acme Okta" });

    expect(screen.getByRole("link", { name: /Acme Okta/ })).toHaveAttribute(
      "href",
      "/7",
    );
    expect(screen.queryAllByRole("button")).toHaveLength(0);
  });

  // Setting up a connection is the detail route's whole subject, so a second, shorter version of
  // it on the index would be a rival narrative rather than a shortcut.
  it("carries no address to copy and no draft setup block", () => {
    renderRow({ status: "DRAFT", protocol: "SAML" });

    expect(screen.queryByText("ACS URL")).not.toBeInTheDocument();
    expect(screen.queryByText(/broker\//)).not.toBeInTheDocument();
    expect(screen.queryByText(/Entity ID/)).not.toBeInTheDocument();
  });

  it("reads provider and domain as one separated sentence", () => {
    const { container } = renderRow({
      protocol: "SAML",
      emailDomains: ["contoso.onmicrosoft.com"],
      routedDomains: ["contoso.onmicrosoft.com"],
      ...pairedWith("ENTRA", "11111111-2222-3333-4444-555555555555"),
    });

    expect(container.textContent).toContain(
      "Microsoft Entra ID · SAML · contoso.onmicrosoft.com routing",
    );
  });

  it("binds each separator to the token before it so a wrap cannot strand one", () => {
    const { container } = renderRow({
      protocol: "SAML",
      emailDomains: ["acme.example", "acme.co.uk"],
      routedDomains: ["acme.example"],
      ...pairedWith("GENERIC_SAML", null),
    });

    expect(container.textContent).toContain(
      "Generic SAML · acme.example routing · acme.co.uk not routing",
    );
  });

  it("keeps the tenant GUID out of the row, it belongs to the credentials step", () => {
    renderRow(pairedWith("ENTRA", "11111111-2222-3333-4444-555555555555"));

    expect(
      screen.queryByText(/11111111-2222-3333-4444-555555555555/),
    ).not.toBeInTheDocument();
  });

  it("labels an Entra connection without a tenant and renders no parenthetical", () => {
    const { container } = renderRow(pairedWith("ENTRA", null));

    expect(screen.getByText(/Microsoft Entra ID/)).toBeInTheDocument();
    expect(container.textContent).not.toMatch(/\(/);
  });

  it("omits the domain segment when a connection claims no email domains", () => {
    renderRow({ protocol: "SAML", emailDomains: [] });

    expect(screen.getByText("Generic SAML")).toBeInTheDocument();
  });

  // The mark names the same provider the sentence does, so it goes inline beside that first
  // token rather than beside the block: the line wraps, and a block-level mark would drift away
  // from the word it belongs to.
  it("marks the provider inside the sentence that names it", () => {
    const { container } = renderRow(
      pairedWith("ENTRA", "11111111-2222-3333-4444-555555555555"),
    );

    const mark = container.querySelector("p svg");

    expect(mark).toHaveAttribute("viewBox", "0 0 23 23");
    // Decoration beside a name already written out: it must not be read a second time.
    expect(mark).toHaveAttribute("aria-hidden");
  });

  // A row stored as GENERIC_OIDC has genuinely lost the vendor - there is no front door recorded
  // to recover - so the row says what is true of it rather than inventing a vendor it never
  // recorded.
  it("does not name a vendor a generic-provider connection never recorded", () => {
    renderRow(pairedWith("GENERIC_OIDC", null));

    expect(screen.queryByText(/Microsoft Entra ID/)).not.toBeInTheDocument();
    expect(screen.getByText(/Generic OIDC/)).toBeInTheDocument();
  });

  it("names the protocol beside a vendor whose label does not", () => {
    renderRow({ provider: "ENTRA", protocol: "SAML" });

    expect(screen.getByText(/Microsoft Entra ID/)).toBeInTheDocument();
    expect(screen.getByText("SAML")).toBeInTheDocument();
  });

  it("does not repeat the protocol for an entry already named for it", () => {
    renderRow({ provider: "GENERIC_SAML", protocol: "SAML" });

    expect(screen.getByText(/Generic SAML/)).toBeInTheDocument();
    expect(screen.queryByText("SAML")).not.toBeInTheDocument();
  });
});
