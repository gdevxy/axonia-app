import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { useSsoConnections } from "@/cloud/features/sso/api/use-sso-connections";
import type { SsoConnection } from "@/cloud/features/sso/domain/sso-connection";
import { ssoConnection } from "@/cloud/features/sso/domain/sso-connection.test-helpers";
import { LoginMethodsPage } from "@/cloud/features/sso/ui/LoginMethodsPage";
import { usePermissions } from "@/features/admin/api/use-permissions";
import { permissionState } from "@/test/permissions";

vi.mock("@/cloud/features/sso/api/use-sso-connections", () => ({
  useSsoConnections: vi.fn(),
}));
vi.mock("@/features/admin/api/use-permissions", () => ({
  usePermissions: vi.fn(),
}));

vi.mock("@/cloud/features/companies/ui/InviteLinksSwitch", () => ({
  InviteLinksSwitch: () => <p>invite links switch</p>,
}));

const createMutate = vi.fn();

vi.mock("@/cloud/features/sso/api/use-sso-mutations", () => ({
  useCreateSsoConnection: () => ({ mutate: createMutate, isPending: false }),
  useCheckGraphConsent: () => ({ mutate: vi.fn(), isPending: false }),
}));

const mockUseSsoConnections = vi.mocked(useSsoConnections);
const mockUsePermissions = vi.mocked(usePermissions);

const okta = ssoConnection();

// Still LIVE though DRAFT: a connection saved back into draft for editing keeps whatever
// sso_connection_domain rows it already had, so one that was tested and is still routing
// stays live - see ConnectionReadiness's javadoc on why DRAFT is not special-cased.
const azure = ssoConnection({
  id: 2,
  protocol: "SAML",
  displayName: "Acme Azure AD",
  status: "DRAFT",
  emailDomains: ["azure.example"],
  routedDomains: ["azure.example"],
  keycloakIdpAlias: "acme-azure",
});

function permissions(can: (p: string) => boolean) {
  return permissionState(can);
}

function stubConnections(data: SsoConnection[] | undefined, isPending = false) {
  mockUseSsoConnections.mockReturnValue({ data, isPending } as never);
}

/** Renders the index inside the route it actually occupies, so a row's link resolves. */
function renderPage() {
  return render(
    <MemoryRouter initialEntries={["/settings/organization/login-methods"]}>
      <Routes>
        <Route
          path="/settings/organization/login-methods"
          element={<LoginMethodsPage />}
        />
        <Route
          path="/settings/organization/login-methods/:connectionId"
          element={<p>Connection route</p>}
        />
      </Routes>
    </MemoryRouter>,
  );
}

let user: ReturnType<typeof userEvent.setup>;

beforeEach(() => {
  user = userEvent.setup({ delay: null });
  vi.clearAllMocks();
  mockUsePermissions.mockReturnValue(permissions(() => true));
  stubConnections([okta, azure]);
});

async function chooseFromCatalogue(label: string) {
  await user.click(screen.getByRole("button", { name: /add connection/i }));
  await user.click(screen.getByRole("radio", { name: new RegExp(label, "i") }));
  await user.click(screen.getByRole("button", { name: "Continue" }));
}

describe("LoginMethodsPage", () => {
  it("shows the invite links switch below the connections", () => {
    // given
    mockUsePermissions.mockReturnValue(permissions(() => true));
    stubConnections([okta]);

    // when
    renderPage();

    // then
    expect(screen.getByText("invite links switch")).toBeInTheDocument();
  });

  it("lists SSO connections with display name, provider and readiness", () => {
    renderPage();

    expect(screen.getByText("Acme Okta")).toBeInTheDocument();
    expect(screen.getByText("Acme Azure AD")).toBeInTheDocument();
    // Both are Live: the second is a DRAFT connection that is still routing, which
    // demonstrates status never drives this label.
    expect(screen.getAllByText("Live")).toHaveLength(2);
  });

  it("shows the page heading", () => {
    renderPage();
    expect(
      screen.getByRole("heading", { name: "Company login" }),
    ).toBeInTheDocument();
  });

  // The three panels this page used to stack above the list are gone: the SP addresses and the
  // domains both live on the Connect card of a connection's own walk or live summary.
  it("carries no metadata card and no domains card of its own", () => {
    renderPage();

    expect(screen.queryByText(/SP metadata/i)).not.toBeInTheDocument();
    expect(
      screen.queryByRole("button", { name: /add domain/i }),
    ).not.toBeInTheDocument();
  });

  it("shows Add connection button when the user has sso:write", () => {
    mockUsePermissions.mockReturnValue(
      permissions((p) => p === "sso:write" || p === "sso:read"),
    );
    renderPage();
    expect(
      screen.getByRole("button", { name: /Add connection/i }),
    ).toBeInTheDocument();
  });

  it("hides Add connection button without sso:write", () => {
    mockUsePermissions.mockReturnValue(permissions((p) => p === "sso:read"));
    renderPage();
    expect(
      screen.queryByRole("button", { name: /Add connection/i }),
    ).not.toBeInTheDocument();
  });

  it("blocks access when the user lacks sso:read", () => {
    mockUsePermissions.mockReturnValue(permissions(() => false));
    renderPage();
    expect(screen.getByRole("alert")).toHaveTextContent("No access to this.");
    expect(screen.queryByText("Acme Okta")).not.toBeInTheDocument();
  });

  it("shows an empty state when no connections exist", () => {
    stubConnections([]);
    renderPage();
    expect(screen.getByText("No SSO connections")).toBeInTheDocument();
  });

  it("shows loading indicator while fetching", () => {
    stubConnections(undefined, true);
    renderPage();
    expect(screen.getByText(/Loading…/)).toBeInTheDocument();
  });

  it("opens a connection's own route from its row", async () => {
    stubConnections([ssoConnection({ id: 9, displayName: "Acme Okta" })]);
    renderPage();

    await user.click(screen.getByRole("link", { name: /Acme Okta/ }));

    expect(screen.getByText("Connection route")).toBeInTheDocument();
  });
});

describe("LoginMethodsPage - adding a connection", () => {
  it("asks which provider is on the other end before anything else", async () => {
    renderPage();

    await user.click(screen.getByRole("button", { name: /add connection/i }));

    expect(
      screen.getByRole("dialog", { name: "Add a login method" }),
    ).toBeInTheDocument();
    expect(screen.queryByLabelText("Name")).not.toBeInTheDocument();
  });

  it("carries the chosen entry into the create dialog", async () => {
    renderPage();

    await chooseFromCatalogue("Generic SAML");

    expect(
      screen.getByRole("dialog", { name: "Add Generic SAML" }),
    ).toBeInTheDocument();
    expect(screen.getByLabelText(/IdP metadata XML/i)).toBeInTheDocument();
  });

  it("creates the connection the catalogue was answered for", async () => {
    renderPage();
    await chooseFromCatalogue("Generic SAML");

    await user.type(screen.getByLabelText("Name"), "Acme SAML");
    await user.click(screen.getByRole("button", { name: "Add" }));

    expect(createMutate).toHaveBeenCalledWith(
      expect.objectContaining({
        protocol: "SAML",
        provider: "GENERIC_SAML",
        displayName: "Acme SAML",
        emailDomains: [],
      }),
      expect.any(Object),
    );
  });

  it("opens the new connection's walk once it exists", async () => {
    createMutate.mockImplementation(
      (
        _body: unknown,
        { onSuccess }: { onSuccess: (c: SsoConnection) => void },
      ) => {
        onSuccess(ssoConnection({ id: 12 }));
      },
    );
    renderPage();
    await chooseFromCatalogue("Generic SAML");

    await user.type(screen.getByLabelText("Name"), "Acme SAML");
    await user.click(screen.getByRole("button", { name: "Add" }));

    expect(screen.getByText("Connection route")).toBeInTheDocument();
  });

  // A dialog left mounted keeps the abandoned attempt's fields, and the next administrator to
  // open it would be typing over somebody else's half-filled connection.
  it("forgets an abandoned attempt rather than reopening on it", async () => {
    renderPage();
    await chooseFromCatalogue("Generic SAML");
    await user.type(screen.getByLabelText("Name"), "Abandoned");
    await user.keyboard("{Escape}");

    await chooseFromCatalogue("Generic SAML");

    expect(screen.getByLabelText("Name")).toHaveValue("");
  });
});
