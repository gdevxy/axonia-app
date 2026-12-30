import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import type { ReactElement } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import type { SsoConnection } from "@/cloud/features/sso/domain/sso-connection";
import { ssoConnection } from "@/cloud/features/sso/domain/sso-connection.test-helpers";
import { GraphConsentStrip } from "@/cloud/features/sso/ui/GraphConsentStrip";

const checkGraphConsentMutate = vi.fn();

vi.mock("@/cloud/features/sso/api/use-sso-mutations", () => ({
  useCheckGraphConsent: () => ({
    mutate: checkGraphConsentMutate,
    isPending: false,
  }),
}));

function anEntraConnection(): SsoConnection {
  return ssoConnection({
    displayName: "Acme Entra",
    keycloakIdpAlias: "acme-entra",
    provider: "ENTRA",
    aadTenantId: "11111111-2222-3333-4444-555555555555",
    graphConsentUrl: "https://login.microsoftonline.com/consent",
  });
}

function entra(overrides: Partial<SsoConnection>): SsoConnection {
  return { ...anEntraConnection(), ...overrides };
}

function renderStrip(
  connection: SsoConnection,
  { canWrite = true }: { canWrite?: boolean } = {},
) {
  return renderWithClient(
    <GraphConsentStrip connection={connection} canWrite={canWrite} />,
  );
}

function renderWithClient(ui: ReactElement) {
  const client = new QueryClient();
  return render(
    <QueryClientProvider client={client}>{ui}</QueryClientProvider>,
  );
}

let user: ReturnType<typeof userEvent.setup>;

beforeEach(() => {
  user = userEvent.setup({ delay: null });
  checkGraphConsentMutate.mockClear();
});

describe("GraphConsentStrip", () => {
  // The whole point of the copy is that it reaches an administrator, so it is asserted where it renders and not only
  // where it is composed. Before this, both rows below drew "Graph consent check failed" and invited a retry that
  // could not help.
  it("renders why an unconfirmed SAML directory reads nothing, and offers no consent action", () => {
    renderStrip(
      entra({
        protocol: "SAML",
        samlTrustRoot: "PASTED_CERTIFICATE",
        providerClientId: "99999999-8888-7777-6666-555555555555",
        tenantProvedAt: null,
        graphConsent: "UNKNOWN",
        graphConsentCheckedAt: "2026-08-08T11:57:00Z",
      }),
    );

    expect(screen.getByText("Groups and avatars off")).toBeInTheDocument();
    expect(screen.getByText(/pasted certificate/i)).toBeInTheDocument();
    expect(
      screen.getByText(/saving the connection again/i),
    ).toBeInTheDocument();
    expect(screen.queryByText(/check failed/i)).not.toBeInTheDocument();
    expect(
      screen.queryByRole("link", { name: /grant consent/i }),
    ).not.toBeInTheDocument();
  });

  // The row the console met most often before this: an Entra SAML connection registered before the
  // trust root existed. It is told what was never recorded, not that a certificate was pasted.
  it("renders what an unrecorded trust root is waiting for", () => {
    renderStrip(
      entra({
        protocol: "SAML",
        samlTrustRoot: null,
        tenantProvedAt: null,
        graphConsent: "UNKNOWN",
      }),
    );

    expect(screen.getByText("Groups and avatars off")).toBeInTheDocument();
    expect(screen.getByText(/was not recorded/i)).toBeInTheDocument();
    expect(screen.queryByText(/pasted certificate/i)).not.toBeInTheDocument();
  });

  it("renders what turns Graph on for an OIDC connection awaiting its first sign-in", () => {
    renderStrip(
      entra({
        tenantProvedAt: null,
        graphConsent: "UNKNOWN",
        graphConsentCheckedAt: "2026-08-08T11:57:00Z",
      }),
    );

    expect(screen.getByText("Directory not confirmed yet")).toBeInTheDocument();
    expect(
      screen.getByText(/until somebody signs in through this connection/i),
    ).toBeInTheDocument();
    expect(
      screen.queryByText(/try again in a moment/i),
    ).not.toBeInTheDocument();
  });

  it("offers Grant consent linking to the composed Microsoft URL", () => {
    renderStrip(
      entra({
        graphConsent: "ABSENT",
        graphConsentUrl:
          "https://login.microsoftonline.com/t/adminconsent?client_id=c",
      }),
    );

    const link = screen.getByRole("link", { name: /grant consent/i });
    expect(link).toHaveAttribute(
      "href",
      "https://login.microsoftonline.com/t/adminconsent?client_id=c",
    );
    expect(link).toHaveAttribute("target", "_blank");
    expect(link).toHaveAttribute("rel", expect.stringContaining("noopener"));
  });

  it("does not offer the action when consent is granted", () => {
    renderStrip(entra({ graphConsent: "GRANTED" }));
    expect(screen.queryByRole("link", { name: /grant consent/i })).toBeNull();
  });

  it("renders nothing for a non-Entra connection", () => {
    const { container } = renderStrip(entra({ provider: "GENERIC_OIDC" }));
    expect(container).toBeEmptyDOMElement();
  });

  it("suppresses the action when the backend could not compose a URL", () => {
    renderStrip(entra({ graphConsent: "ABSENT", graphConsentUrl: null }));
    expect(screen.queryByRole("link", { name: /grant consent/i })).toBeNull();
  });

  it("names the connection in the link's accessible name, without changing its visible text", () => {
    renderStrip(
      entra({
        displayName: "Acme Entra",
        graphConsent: "ABSENT",
      }),
    );

    const link = screen.getByRole("link", { name: /grant consent/i });
    expect(link).toHaveAttribute("aria-label", "Grant consent for Acme Entra");
    expect(link).toHaveTextContent("Grant consent");
  });

  it("checks Graph consent again when the refresh action is pressed", async () => {
    renderStrip(entra({ id: 7, displayName: "Acme Entra" }));

    await user.click(
      screen.getByRole("button", {
        name: "Check Graph consent for Acme Entra",
      }),
    );

    expect(checkGraphConsentMutate).toHaveBeenCalledWith(7);
  });
});

describe("GraphConsentStrip without sso:write", () => {
  it("still shows the read-only status chip and message", () => {
    renderStrip(
      entra({
        graphConsent: "INCOMPLETE",
        graphConsentDetail: "not granted: ProfilePhoto.Read.All",
      }),
      { canWrite: false },
    );

    expect(screen.getByText("Permissions missing")).toBeInTheDocument();
    expect(
      screen.getByText(
        "Avatars are off. Consent again to add ProfilePhoto.Read.All.",
      ),
    ).toBeInTheDocument();
  });

  it("hides the refresh action", () => {
    renderStrip(entra({ displayName: "Acme Entra" }), { canWrite: false });

    expect(
      screen.queryByRole("button", {
        name: "Check Graph consent for Acme Entra",
      }),
    ).not.toBeInTheDocument();
  });

  it("hides the Grant consent action even when consent is absent", () => {
    renderStrip(entra({ graphConsent: "ABSENT" }), { canWrite: false });

    expect(screen.queryByRole("link", { name: /grant consent/i })).toBeNull();
  });
});
