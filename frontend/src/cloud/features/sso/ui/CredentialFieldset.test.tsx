import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import type { CredentialInput } from "@/cloud/features/sso/ui/CredentialFieldset";
import {
  CredentialFieldset,
  credentialRefusals,
  unshownRefusal,
} from "@/cloud/features/sso/ui/CredentialFieldset";

const ENTRA_TENANT = "11111111-2222-3333-4444-555555555555";

const usable: CredentialInput = {
  aadTenantId: ENTRA_TENANT,
  issuer: "https://okta.example",
  clientId: "client-1",
  clientSecret: "s3cr3t",
  scopes: "",
  secretExpiry: "NEVER_EXPIRES",
  secretExpiresAt: "",
};

const blank: CredentialInput = {
  aadTenantId: "",
  issuer: "",
  clientId: "",
  clientSecret: "",
  scopes: "",
  secretExpiry: "",
  secretExpiresAt: "",
};

// The net for a schema rule added later. Nothing either form can be driven with reaches it today,
// because every rule the two schemas carry lands on a field one of them draws, so its behaviour is
// pinned here rather than left to a branch no test can enter.
describe("unshownRefusal", () => {
  it("stays silent when every refusal has a field of its own", () => {
    expect(
      unshownRefusal({
        "oidc.issuer": "Issuer URL is required.",
        aadTenantId: "A directory (tenant) ID is required for Entra.",
      }),
    ).toBeNull();
  });

  it("speaks for a refusal no field on the form is showing", () => {
    expect(
      unshownRefusal({ emailDomains: "At least one email domain is required" }),
    ).toBe("At least one email domain is required");
  });

  it("carries every unshown refusal rather than only the first", () => {
    expect(
      unshownRefusal({
        "oidc.clientId": "Client ID is required.",
        protocol: "Pick a protocol.",
        emailDomains: "At least one email domain is required",
      }),
    ).toBe("Pick a protocol. At least one email domain is required");
  });

  // A form that draws a field the fieldset does not says so, rather than reporting its own
  // refusal twice, once beside the field and once on the error line.
  it("counts a key the caller names as drawn", () => {
    const refusals = { displayName: "A name is required." };

    expect(unshownRefusal(refusals)).toBe("A name is required.");
    expect(unshownRefusal(refusals, ["displayName"])).toBeNull();
  });
});

describe("credentialRefusals", () => {
  it("names each missing OIDC field by the path its own error line reads", () => {
    expect(credentialRefusals("OIDC", "GENERIC_OIDC", blank)).toEqual({
      "oidc.issuer": "Issuer URL is required.",
      "oidc.clientId": "Client ID is required.",
      "oidc.clientSecret": "A secret is required.",
      "oidc.secretExpiry": "State whether the secret expires.",
    });
  });

  it("refuses an Entra connection with no directory", () => {
    expect(
      credentialRefusals("OIDC", "ENTRA", { ...usable, aadTenantId: "" }),
    ).toEqual({
      aadTenantId: "A directory (tenant) ID is required for Entra.",
    });
  });

  it("accepts a usable credential", () => {
    expect(credentialRefusals("OIDC", "ENTRA", usable)).toEqual({});
  });

  // An Entra connection has no issuer field, so a refusal keyed on one would land on a line the
  // administrator cannot see and turn the save button into a control that visibly does nothing.
  // This is what makes `oidc.issuer` honest in DRAWN_KEYS: the only provider that can be refused
  // for it is the one that draws it.
  it("never refuses an Entra credential for its issuer", () => {
    expect(
      credentialRefusals("OIDC", "ENTRA", { ...usable, issuer: "" }),
    ).toEqual({});
  });

  // A SAML connection has no issuer, client id or secret to check, so demanding them would refuse
  // every SAML write on fields no SAML form draws.
  it("asks a SAML connection for no credential at all", () => {
    expect(credentialRefusals("SAML", "GENERIC_SAML", blank)).toEqual({});
  });

  // A catalogue tile now pairs SAML with Entra, so this rule holds for an ordinary console
  // connection as well as for a row written through the API as provider = ENTRA, protocol = SAML.
  // This is the only test that holds it: the dialog states the same message from two sources now,
  // so a dialog test would go on passing if this branch stopped refusing anything at all.
  it("still asks a SAML connection for its directory when it has one", () => {
    expect(credentialRefusals("SAML", "ENTRA", blank)).toEqual({
      aadTenantId: "A directory (tenant) ID is required for Entra.",
    });
  });
});

describe("CredentialFieldset", () => {
  function renderFieldset(
    props: Partial<Parameters<typeof CredentialFieldset>[0]> = {},
  ) {
    return render(
      <CredentialFieldset
        protocol="OIDC"
        provider="GENERIC_OIDC"
        input={blank}
        fieldErrors={{}}
        onChange={() => undefined}
        {...props}
      />,
    );
  }

  it("asks a generic OIDC connection for no directory", () => {
    renderFieldset();

    expect(screen.getByLabelText("Issuer URL")).toBeVisible();
    expect(
      screen.queryByLabelText("Directory (tenant) ID"),
    ).not.toBeInTheDocument();
  });

  it("asks an Entra connection for its directory", () => {
    renderFieldset({ provider: "ENTRA" });

    expect(screen.getByLabelText("Directory (tenant) ID")).toBeVisible();
  });

  it("asks a SAML connection for no credential", () => {
    renderFieldset({ protocol: "SAML" });

    expect(screen.queryByLabelText("Issuer URL")).not.toBeInTheDocument();
  });

  // The whole point of the change: an Entra connection costs the directory ID and the client
  // credential, and no issuer at all.
  it("asks an Entra connection for no issuer", () => {
    renderFieldset({ provider: "ENTRA", input: usable });

    expect(
      screen.queryByRole("textbox", { name: "Issuer URL" }),
    ).not.toBeInTheDocument();
  });

  it("shows an Entra connection the address derived from its directory", () => {
    renderFieldset({ provider: "ENTRA", input: usable });

    expect(
      screen.getByText(
        `https://login.microsoftonline.com/${ENTRA_TENANT}/v2.0`,
      ),
    ).toBeVisible();
  });

  // Half a directory ID derives half an address, which no directory answers at.
  it("shows nothing while the directory ID is still being typed", () => {
    renderFieldset({
      provider: "ENTRA",
      input: { ...blank, aadTenantId: "1111" },
    });

    expect(screen.queryByText(/login\.microsoftonline\.com/)).toBeNull();
  });

  it("draws each refusal beside the field it belongs to", () => {
    renderFieldset({
      fieldErrors: {
        "oidc.issuer": "Issuer URL is required.",
        "oidc.clientId": "Client ID is required.",
        "oidc.clientSecret": "A secret is required.",
      },
    });

    expect(screen.getAllByRole("alert")).toHaveLength(3);
  });

  // The expiry keys are the newest members of DRAWN_KEYS, and a key listed there that nothing draws
  // is the failure this file exists to catch: the refusal lands nowhere and the save button
  // visibly does nothing.
  it("draws both expiry refusals, each in the order of the field it belongs to", () => {
    renderFieldset({
      input: { ...blank, secretExpiry: "DATED" },
      fieldErrors: {
        "oidc.secretExpiry": "State whether the secret expires.",
        "oidc.secretExpiresAt": "An expiry date is required.",
      },
    });

    expect(screen.getAllByRole("alert").map((el) => el.textContent)).toEqual([
      "State whether the secret expires.",
      "An expiry date is required.",
    ]);
  });

  // A date the form cannot show is a date it could still send, which is the shape the backend
  // refuses outright.
  it("offers no date until the secret is said to expire on one", () => {
    renderFieldset();

    expect(
      screen.queryByRole("spinbutton", { name: /day/i }),
    ).not.toBeInTheDocument();
  });

  it("asks a SAML connection nothing about a secret it does not have", () => {
    renderFieldset({ protocol: "SAML" });

    expect(
      screen.queryByRole("button", { name: /secret expiry/i }),
    ).not.toBeInTheDocument();
  });

  // minValue is the mechanism `CreateTokenDialog` and `DirectorySyncPage` already rely on: a date
  // that cannot be right is not offerable, rather than refused after the fact. Only Date is faked,
  // so `todayIso()` and the calendar agree without touching user-event's own timers.
  describe("the earliest expiry it will take", () => {
    beforeEach(() => {
      vi.useFakeTimers({ toFake: ["Date"] });
      vi.setSystemTime(new Date("2026-09-15T12:00:00Z"));
    });

    afterEach(() => vi.useRealTimers());

    it("offers no day before today", async () => {
      const user = userEvent.setup({ delay: null });
      renderFieldset({
        input: {
          ...blank,
          secretExpiry: "DATED",
          secretExpiresAt: "2026-09-20",
        },
      });

      await user.click(screen.getByRole("button", { name: /open calendar/i }));
      const dayCell = (day: string) =>
        screen.getAllByRole("button").find((cell) => cell.textContent === day);

      expect(dayCell("10")).toHaveAttribute("aria-disabled", "true");
      expect(dayCell("20")).not.toHaveAttribute("aria-disabled");
    });
  });

  it("draws an Entra refusal beside the directory field", () => {
    renderFieldset({
      provider: "ENTRA",
      fieldErrors: {
        aadTenantId: "A directory (tenant) ID is required for Entra.",
        "oidc.clientId": "Client ID is required.",
        "oidc.clientSecret": "A secret is required.",
      },
    });

    expect(screen.getAllByRole("alert")).toHaveLength(3);
  });
});
