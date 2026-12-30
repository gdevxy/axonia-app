import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";

import type { TestTicket } from "@/cloud/features/sso/domain/sso-connection";
import { ssoConnection } from "@/cloud/features/sso/domain/sso-connection.test-helpers";
import {
  testLink,
  TestLinkPanel,
} from "@/cloud/features/sso/ui/steps/TestLinkPanel";

const TICKET: TestTicket = {
  ticket: "axt_abcdef",
  expiresAt: "2026-09-05T10:30:00Z",
};

/** A connection whose own alias differs from the route under test, so the two cannot be confused. */
const connection = ssoConnection({ id: 7, keycloakIdpAlias: "acme-okta" });

function hrefOnScreen(): URL {
  const href = screen
    .getByRole("link", { name: "Open it here anyway" })
    .getAttribute("href");
  return new URL(href ?? "", "http://localhost");
}

describe("TestLinkPanel", () => {
  // The edge hands the alias to Keycloak as `kc_idp_hint`, so the alias in the link is the one
  // provider the sign-in is walked through. A row testing its own route must never mint a link
  // that quietly tests the connection's base alias instead.
  it("carries the alias it was given, not the connection's own", () => {
    render(
      <TestLinkPanel
        connection={connection}
        ticket={TICKET}
        alias="acme-okta--acme-corp"
      />,
    );

    const url = hrefOnScreen();
    expect(url.pathname).toBe("/auth/sso-test");
    expect(url.searchParams.get("alias")).toBe("acme-okta--acme-corp");
    expect(url.searchParams.get("ticket")).toBe("axt_abcdef");
    expect(url.searchParams.get("connectionId")).toBe("7");
  });

  it("shows the same link in the copyable field", () => {
    render(
      <TestLinkPanel
        connection={connection}
        ticket={TICKET}
        alias="acme-okta"
      />,
    );

    expect(
      screen.getByText(testLink(connection, "axt_abcdef", "acme-okta")),
    ).toBeVisible();
    expect(screen.getByText(/^One use, until /)).toBeVisible();
  });

  it("builds the whole link the edge route demands", () => {
    const url = new URL(testLink(connection, "axt_1", "acme-okta--acme-corp"));

    expect(url.pathname).toBe("/auth/sso-test");
    expect(
      [...url.searchParams.keys()].sort((a, b) => a.localeCompare(b)),
    ).toEqual(["alias", "connectionId", "ticket"]);
  });
});
