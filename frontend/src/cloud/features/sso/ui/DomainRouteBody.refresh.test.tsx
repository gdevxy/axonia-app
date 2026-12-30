import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { useMintTestTicket } from "@/cloud/features/sso/api/use-connection-test";
import { useRefreshSsoConnection } from "@/cloud/features/sso/api/use-sso-connection";
import type { ConnectionRoute } from "@/cloud/features/sso/domain/connection-route";
import { ssoConnection } from "@/cloud/features/sso/domain/sso-connection.test-helpers";
import { DomainRouteBody } from "@/cloud/features/sso/ui/DomainRouteBody";

vi.mock("@/cloud/features/sso/api/use-connection-test", () => ({
  useMintTestTicket: vi.fn(),
}));

vi.mock("@/cloud/features/sso/api/use-sso-connection", () => ({
  useRefreshSsoConnection: vi.fn(),
}));

const ENTITY_ID = "https://id.axonia.dev/realms/axonia";

const refresh = vi.fn();

const saml = ssoConnection({
  id: 4,
  protocol: "SAML",
  provider: "GENERIC_SAML",
  keycloakIdpAlias: "acme-saml",
});

function route(overrides: Partial<ConnectionRoute> = {}): ConnectionRoute {
  return {
    domain: "acme.corp",
    keycloakIdpAlias: "acme-saml--acme-corp",
    lastTestOutcome: "PASSED",
    lastTestDetail: null,
    lastTestAt: "2026-09-08T09:00:00Z",
    ...overrides,
  };
}

function renderBody(canTest = true) {
  render(
    <DomainRouteBody
      connection={saml}
      route={route()}
      entityId={ENTITY_ID}
      canTest={canTest}
    />,
  );
}

let user: ReturnType<typeof userEvent.setup>;

beforeEach(() => {
  vi.clearAllMocks();
  user = userEvent.setup({ delay: null });
  vi.mocked(useMintTestTicket).mockReturnValue({
    mutate: vi.fn(),
    isPending: false,
  } as never);
  vi.mocked(useRefreshSsoConnection).mockReturnValue({
    refresh,
    isRefreshing: false,
  });
});

/**
 * The verdict on this row is written by whoever opened the test link, in a browser this page
 * cannot hear from. Nothing polls and nothing refetches on focus, so without this control the only
 * way to learn how the test went is reloading the page.
 */
describe("DomainRouteBody, re-reading the verdict", () => {
  it("asks for the connection the route belongs to", async () => {
    renderBody();

    await user.click(screen.getByRole("button", { name: "Refresh" }));

    expect(useRefreshSsoConnection).toHaveBeenCalledWith(4);
    expect(refresh).toHaveBeenCalledTimes(1);
  });

  it("refuses a second ask while the read is in flight", () => {
    vi.mocked(useRefreshSsoConnection).mockReturnValue({
      refresh,
      isRefreshing: true,
    });

    renderBody();

    expect(screen.getByRole("button", { name: "Refresh" })).toBeDisabled();
  });

  // It belongs to the test it re-reads: an administrator who cannot run one has nothing to wait for.
  it("offers nothing to an administrator who may not test", () => {
    renderBody(false);

    expect(
      screen.queryByRole("button", { name: "Refresh" }),
    ).not.toBeInTheDocument();
  });
});
