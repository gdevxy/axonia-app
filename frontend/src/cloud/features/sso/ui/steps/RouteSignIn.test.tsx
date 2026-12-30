import { render, screen } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { useMintTestTicket } from "@/cloud/features/sso/api/use-connection-test";
import { useRefreshSsoConnection } from "@/cloud/features/sso/api/use-sso-connection";
import type { ConnectionRoute } from "@/cloud/features/sso/domain/connection-route";
import { ssoConnection } from "@/cloud/features/sso/domain/sso-connection.test-helpers";
import {
  RouteOutcome,
  RouteSignIn,
} from "@/cloud/features/sso/ui/steps/RouteSignIn";

vi.mock("@/cloud/features/sso/api/use-connection-test", () => ({
  useMintTestTicket: vi.fn(),
}));

vi.mock("@/cloud/features/sso/api/use-sso-connection", () => ({
  useRefreshSsoConnection: vi.fn(),
}));

function route(overrides: Partial<ConnectionRoute> = {}): ConnectionRoute {
  return {
    domain: "acme.example",
    keycloakIdpAlias: "acme-okta",
    lastTestOutcome: null,
    lastTestDetail: null,
    lastTestAt: null,
    ...overrides,
  };
}

beforeEach(() => {
  vi.clearAllMocks();
  vi.mocked(useMintTestTicket).mockReturnValue({
    mutate: vi.fn(),
    isPending: false,
  } as never);
  vi.mocked(useRefreshSsoConnection).mockReturnValue({
    refresh: vi.fn(),
    isRefreshing: false,
  });
});

describe("RouteOutcome", () => {
  // The chip beside it already says a route is unproved, so a sentence repeating that would be
  // the subtitle restating the title.
  it("says nothing for a route nobody has tested", () => {
    const { container } = render(<RouteOutcome route={route()} />);

    expect(container).toBeEmptyDOMElement();
  });

  it("dates a proved sign-in", () => {
    render(
      <RouteOutcome
        route={route({
          lastTestOutcome: "PASSED",
          lastTestAt: "2026-09-01T08:00:00Z",
        })}
      />,
    );

    expect(screen.getByText(/^Sign-in proved /)).toBeVisible();
  });

  // `lastTestDetail` is a bounded reason code, never the provider's own words, so the sentence is
  // the console's and comes from the one mapping that owns it.
  it("renders a failure in the product's words rather than a code", () => {
    render(
      <RouteOutcome
        route={route({
          lastTestOutcome: "FAILED",
          lastTestDetail: "ACCESS_DENIED",
          lastTestAt: "2026-09-01T08:00:00Z",
        })}
      />,
    );

    expect(
      screen.getByText(
        "Somebody declined the sign-in at the provider, or the provider refused it.",
      ),
    ).toBeVisible();
    expect(screen.getByText(/^Last tested /)).toBeVisible();
  });
});

describe("RouteSignIn", () => {
  /**
   * Minting is a write and refreshing is not, so they are gated apart. The administrator waiting
   * on a verdict written in another browser is often not the one who minted the link, and without
   * this the step would paint an unproved route for as long as the tab stays open.
   */
  it("keeps the ask open to somebody who may not mint", () => {
    render(
      <RouteSignIn
        connection={ssoConnection()}
        route={route()}
        canMint={false}
      />,
    );

    expect(screen.getByRole("button", { name: "Refresh" })).toBeVisible();
    expect(
      screen.queryByRole("button", { name: /^Test/ }),
    ).not.toBeInTheDocument();
  });

  it("names the control for what pressing it does to a route already proved", () => {
    render(
      <RouteSignIn
        connection={ssoConnection()}
        route={route({ lastTestOutcome: "PASSED" })}
        canMint
      />,
    );

    expect(screen.getByRole("button", { name: "Test again" })).toBeVisible();
  });
});
