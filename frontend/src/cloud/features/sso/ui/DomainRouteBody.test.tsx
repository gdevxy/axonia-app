import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { useMintTestTicket } from "@/cloud/features/sso/api/use-connection-test";
import type { ConnectionRoute } from "@/cloud/features/sso/domain/connection-route";
import type { TestTicket } from "@/cloud/features/sso/domain/sso-connection";
import { ssoConnection } from "@/cloud/features/sso/domain/sso-connection.test-helpers";
import { DomainRouteBody } from "@/cloud/features/sso/ui/DomainRouteBody";

const mintMutate = vi.fn();

vi.mock("@/cloud/features/sso/api/use-connection-test", () => ({
  useMintTestTicket: vi.fn(),
}));

/** Its own control, proved in `DomainRouteBody.refresh.test.tsx`; here it only has to not need a client. */
vi.mock("@/cloud/features/sso/api/use-sso-connection", () => ({
  useRefreshSsoConnection: () => ({ refresh: vi.fn(), isRefreshing: false }),
}));

interface MintHandlers {
  onSuccess: (ticket: TestTicket) => void;
  onError: (error: Error) => void;
}

const ENTITY_ID = "https://id.axonia.dev/realms/axonia";

/** A SAML connection whose own alias is `acme-saml`; the derived alias below is its second domain's. */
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
    lastTestOutcome: null,
    lastTestDetail: null,
    lastTestAt: null,
    ...overrides,
  };
}

let user: ReturnType<typeof userEvent.setup>;

beforeEach(() => {
  vi.clearAllMocks();
  user = userEvent.setup({ delay: null });
  vi.mocked(useMintTestTicket).mockReturnValue({
    mutate: mintMutate,
    isPending: false,
  } as never);
});

describe("DomainRouteBody, the address", () => {
  // The defect the roadmap item is named for: the second domain answers at an endpoint the identity
  // provider was never told about. The label is the provider's own word for it, per protocol.
  it("hands over the reply URL of a derived alias, named as SAML names it", () => {
    render(
      <DomainRouteBody
        connection={saml}
        route={route()}
        entityId={ENTITY_ID}
        canTest
      />,
    );

    expect(screen.getByText("Reply URL for this domain")).toBeVisible();
    expect(
      screen.getByText(`${ENTITY_ID}/broker/acme-saml--acme-corp/endpoint`),
    ).toBeVisible();
    expect(
      screen.getByRole("button", { name: "Copy the reply URL for acme.corp" }),
    ).toBeVisible();
  });

  it("names the same address a redirect URI on OIDC", () => {
    render(
      <DomainRouteBody
        connection={ssoConnection({
          id: 4,
          protocol: "OIDC",
          keycloakIdpAlias: "acme-okta",
        })}
        route={route({ keycloakIdpAlias: "acme-okta--acme-corp" })}
        entityId={ENTITY_ID}
        canTest
      />,
    );

    expect(screen.getByText("Redirect URI for this domain")).toBeVisible();
    expect(
      screen.getByRole("button", {
        name: "Copy the redirect URI for acme.corp",
      }),
    ).toBeVisible();
  });

  // The first domain adopts the connection's own alias, whose address the top block already shows.
  // A second copy of it here would read as a second thing to paste.
  it("draws no second address for the base alias", () => {
    render(
      <DomainRouteBody
        connection={saml}
        route={route({ domain: "acme.example", keycloakIdpAlias: "acme-saml" })}
        entityId={ENTITY_ID}
        canTest
      />,
    );

    expect(screen.queryByText(/for this domain/)).not.toBeInTheDocument();
  });

  it("draws no address it has not read yet rather than a wrong one", () => {
    render(
      <DomainRouteBody
        connection={saml}
        route={route()}
        entityId={null}
        canTest
      />,
    );

    expect(screen.queryByText(/for this domain/)).not.toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Test sign-in" })).toBeVisible();
  });
});

describe("DomainRouteBody, the proof", () => {
  it("says nothing under a route nobody has tested, and offers the test", () => {
    render(
      <DomainRouteBody
        connection={saml}
        route={route()}
        entityId={ENTITY_ID}
        canTest
      />,
    );

    expect(screen.queryByText(/sign-in proved/i)).not.toBeInTheDocument();
    expect(screen.queryByText(/^Last tested /)).not.toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Test sign-in" })).toBeVisible();
  });

  // `lastTestDetail` is a bounded reason code, never the provider's words, so the sentence is the
  // console's and comes from the one mapping that owns it.
  it("names the failure and when it was measured, under a failed route", () => {
    render(
      <DomainRouteBody
        connection={saml}
        route={route({
          lastTestOutcome: "FAILED",
          lastTestDetail: "NOT_THIS_ROUTE",
          lastTestAt: "2026-09-08T09:00:00Z",
        })}
        entityId={ENTITY_ID}
        canTest
      />,
    );

    expect(
      screen.getByText(
        "The sign-in came back through another of this connection's routes.",
      ),
    ).toBeVisible();
    expect(screen.getByText(/^Last tested /)).toBeVisible();
    expect(screen.getByRole("button", { name: "Test sign-in" })).toBeVisible();
  });

  it("says when the sign-in was proved, and offers to test again", () => {
    render(
      <DomainRouteBody
        connection={saml}
        route={route({
          lastTestOutcome: "PASSED",
          lastTestAt: "2026-09-08T09:00:00Z",
        })}
        entityId={ENTITY_ID}
        canTest
      />,
    );

    expect(screen.getByText(/^Sign-in proved /)).toBeVisible();
    expect(screen.getByRole("button", { name: "Test again" })).toBeVisible();
  });
});

describe("DomainRouteBody, the test", () => {
  // The whole reason the ticket names a route: a link minted for the base alias would walk the
  // sign-in through the first domain's provider and prove nothing about this one.
  it("mints the ticket for the route's own alias, never the connection's", async () => {
    render(
      <DomainRouteBody
        connection={saml}
        route={route()}
        entityId={ENTITY_ID}
        canTest
      />,
    );

    await user.click(screen.getByRole("button", { name: "Test sign-in" }));

    expect(mintMutate).toHaveBeenCalledWith(
      { id: 4, alias: "acme-saml--acme-corp" },
      expect.anything(),
    );
  });

  it("opens the link panel for that alias inside the row", async () => {
    mintMutate.mockImplementation(
      (_input: { id: number; alias: string }, handlers: MintHandlers) => {
        handlers.onSuccess({
          ticket: "axt_route",
          expiresAt: "2026-09-08T10:30:00Z",
        });
      },
    );
    render(
      <DomainRouteBody
        connection={saml}
        route={route()}
        entityId={ENTITY_ID}
        canTest
      />,
    );

    await user.click(screen.getByRole("button", { name: "Test sign-in" }));

    const href = screen
      .getByRole("link", { name: "Open it here anyway" })
      .getAttribute("href");
    const url = new URL(href ?? "", "http://localhost");
    expect(url.searchParams.get("alias")).toBe("acme-saml--acme-corp");
    expect(url.searchParams.get("ticket")).toBe("axt_route");
    expect(url.searchParams.get("connectionId")).toBe("4");
  });

  it("reports a ticket that could not be minted", async () => {
    mintMutate.mockImplementation(
      (_input: { id: number; alias: string }, handlers: MintHandlers) => {
        handlers.onError(new Error("Too many requests. Try again later."));
      },
    );
    render(
      <DomainRouteBody
        connection={saml}
        route={route()}
        entityId={ENTITY_ID}
        canTest
      />,
    );

    await user.click(screen.getByRole("button", { name: "Test sign-in" }));

    expect(screen.getByRole("alert")).toHaveTextContent(/too many requests/i);
  });

  it("offers no test to an administrator who may not write, but still shows the address", () => {
    render(
      <DomainRouteBody
        connection={saml}
        route={route()}
        entityId={ENTITY_ID}
        canTest={false}
      />,
    );

    expect(
      screen.queryByRole("button", { name: /test sign-in|test again/i }),
    ).not.toBeInTheDocument();
    expect(screen.getByText("Reply URL for this domain")).toBeVisible();
  });
});
