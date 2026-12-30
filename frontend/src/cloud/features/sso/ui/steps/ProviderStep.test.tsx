import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { useVerifySsoConnection } from "@/cloud/features/sso/api/use-sso-mutations";
import { ssoConnection } from "@/cloud/features/sso/domain/sso-connection.test-helpers";
import { ProviderStep } from "@/cloud/features/sso/ui/steps/ProviderStep";
import { usePermissions } from "@/features/admin/api/use-permissions";
import { permissionState } from "@/test/permissions";

const verifyMutate = vi.fn();
const renameMutate = vi.fn();

vi.mock("@/cloud/features/sso/api/use-sso-mutations", () => ({
  useVerifySsoConnection: vi.fn(),
  useUpdateConnectionDetails: () => ({
    mutate: renameMutate,
    isPending: false,
  }),
}));

vi.mock("@/features/admin/api/use-permissions", () => ({
  usePermissions: vi.fn(),
}));

let user: ReturnType<typeof userEvent.setup>;

beforeEach(() => {
  vi.clearAllMocks();
  user = userEvent.setup({ delay: null });
  vi.mocked(usePermissions).mockReturnValue(permissionState(() => true));
  vi.mocked(useVerifySsoConnection).mockReturnValue({
    mutate: verifyMutate,
    isPending: false,
  } as never);
});

describe("ProviderStep", () => {
  it("names what the connection was created as", () => {
    render(
      <ProviderStep
        connection={ssoConnection({
          displayName: "Acme Entra",
          provider: "ENTRA",
          protocol: "OIDC",
          aadTenantId: "11111111-2222-3333-4444-555555555555",
        })}
      />,
    );

    expect(screen.getByRole("textbox", { name: "Name" })).toHaveValue(
      "Acme Entra",
    );
    expect(screen.getByText("Microsoft Entra ID")).toBeVisible();
    expect(
      screen.getByText("11111111-2222-3333-4444-555555555555"),
    ).toBeVisible();
  });

  // The mark sits beside the provider fact and nowhere else on the step. Every other fact here is
  // a value axonia checked rather than a vendor, and a glyph on those would mark nothing.
  it("marks the provider fact, and only that one", () => {
    const { container } = render(
      <ProviderStep
        connection={ssoConnection({
          provider: "ENTRA",
          protocol: "OIDC",
          aadTenantId: "11111111-2222-3333-4444-555555555555",
        })}
      />,
    );

    const marks = [...container.querySelectorAll("dd svg")];

    expect(marks).toHaveLength(1);
    expect(marks[0]).toHaveAttribute("viewBox", "0 0 23 23");
  });

  it("leaves the directory row off a connection that names no directory", () => {
    render(<ProviderStep connection={ssoConnection({ aadTenantId: null })} />);

    expect(screen.queryByText("Directory (tenant) ID")).not.toBeInTheDocument();
  });

  // The whole reason health lost the headline: it passes on a connection nobody can sign in
  // through. The label is what keeps that honest now - it names the two things compared, so it
  // cannot be read as a statement about signing in, and needs no sentence disclaiming one.
  it("names what a passing broker check compared, and claims nothing beyond it", () => {
    render(<ProviderStep connection={ssoConnection({ health: "HEALTHY" })} />);

    expect(screen.getByText("Broker in sync")).toBeVisible();
    expect(screen.queryByText(/sign in/i)).not.toBeInTheDocument();
  });

  // A reachable instance, not one merely shaped like the backend's: BrokerConfigAssertions.
  // samlConfig asks requireConfig for `validateSignature` = true, and this is what that emits
  // when Keycloak has left it at its default. `healthDetail` is non-null exactly when health is
  // UNHEALTHY, so putting it in the detail slot made the step's own sentence, which carries the
  // only remedy on offer, unreachable in practice - and made this the one place in the feature
  // rendering a backend string as copy, on a page where lastTestDetail is a bounded reason code
  // for precisely that reason.
  it("keeps its own sentence and its remedy when the broker reports a diagnostic", () => {
    render(
      <ProviderStep
        connection={ssoConnection({
          protocol: "SAML",
          health: "UNHEALTHY",
          healthDetail:
            "identity provider acme-saml config validateSignature is not set, expected true",
        })}
      />,
    );

    expect(
      screen.getByText(/Saving the connection again rewrites it/),
    ).toBeVisible();
    expect(
      screen.getByText(
        "identity provider acme-saml config validateSignature is not set, expected true",
      ),
    ).toBeVisible();
  });

  // organizationDomains' placeholder branch, which is the one a `.hub.invalid` member reaches:
  // the generic missing-domain message is unreachable for that input. Long and sentence-shaped
  // on purpose, since that is the case the diagnostic block has to wrap legibly.
  it("marks the broker's own string as a diagnostic rather than as copy", () => {
    render(
      <ProviderStep
        connection={ssoConnection({
          health: "UNHEALTHY",
          healthDetail:
            "organization acme still carries the provisioning placeholder domain acme.hub.invalid instead of acme.example; Keycloak cannot route by email domain",
        })}
      />,
    );

    expect(screen.getByText("Diagnostic")).toBeVisible();
    expect(
      screen.getByText(
        "organization acme still carries the provisioning placeholder domain acme.hub.invalid instead of acme.example; Keycloak cannot route by email domain",
      ).tagName,
    ).toBe("CODE");
  });

  it("shows no diagnostic slot for a broker that reported none", () => {
    render(<ProviderStep connection={ssoConnection({ health: "HEALTHY" })} />);

    expect(screen.queryByText("Diagnostic")).not.toBeInTheDocument();
  });

  // Never checked is not a failure, and a connection created before this check existed carries
  // exactly that.
  it("reports a broker nobody has compared as unchecked, not unhealthy", () => {
    render(
      <ProviderStep
        connection={ssoConnection({
          health: "UNKNOWN",
          healthDetail: null,
          healthCheckedAt: null,
        })}
      />,
    );

    expect(screen.getByText("Not checked yet")).toBeVisible();
    expect(screen.queryByText(/^Checked /)).not.toBeInTheDocument();
  });

  // The row's Verify action refreshed only `health`, which the readiness rewrite stopped
  // rendering anywhere, so pressing it had no visible effect in the product at all.
  it("gives the broker check somewhere its result actually shows", async () => {
    render(<ProviderStep connection={ssoConnection({ id: 9 })} />);

    await user.click(screen.getByRole("button", { name: "Refresh" }));

    expect(verifyMutate).toHaveBeenCalledWith(9, expect.anything());
  });

  it("reports a check that could not be run without claiming one failed", async () => {
    verifyMutate.mockImplementation(
      (_id: number, handlers: { onError: (e: Error) => void }) => {
        handlers.onError(new Error("Too many requests. Try again later."));
      },
    );

    render(<ProviderStep connection={ssoConnection({ health: "HEALTHY" })} />);
    await user.click(screen.getByRole("button", { name: "Refresh" }));

    expect(screen.getByRole("alert")).toHaveTextContent(/too many requests/i);
    expect(screen.getByText("Broker in sync")).toBeVisible();
  });

  it("asks nothing of an administrator who may not write", () => {
    vi.mocked(usePermissions).mockReturnValue(permissionState(() => false));

    render(<ProviderStep connection={ssoConnection()} />);

    expect(
      screen.queryByRole("button", { name: "Refresh" }),
    ).not.toBeInTheDocument();
  });

  it("offers no retreat from the first step", () => {
    render(<ProviderStep connection={ssoConnection()} onContinue={vi.fn()} />);

    expect(screen.getByRole("button", { name: "Continue" })).toBeVisible();
    expect(
      screen.queryByRole("button", { name: "Back" }),
    ).not.toBeInTheDocument();
  });

  /**
   * The name is the one field on this page an administrator can change without holding the
   * provider credential, which is why it lives here rather than beside the credential itself: the
   * details route carries no `providerConfig` at all.
   */
  it("renames the connection without asking for a credential", async () => {
    const user = userEvent.setup({ delay: null });
    render(
      <ProviderStep
        connection={ssoConnection({
          id: 4,
          displayName: "Acme Otka",
          emailDomains: ["acme.example"],
        })}
      />,
    );

    await user.clear(screen.getByRole("textbox", { name: "Name" }));
    await user.type(screen.getByRole("textbox", { name: "Name" }), "Acme Okta");
    await user.click(screen.getByRole("button", { name: "Save name" }));

    expect(renameMutate).toHaveBeenCalledWith(
      {
        id: 4,
        body: { displayName: "Acme Okta", emailDomains: ["acme.example"] },
      },
      expect.any(Object),
    );
  });

  it("holds the rename shut while the name is unchanged", () => {
    render(<ProviderStep connection={ssoConnection()} />);

    expect(screen.getByRole("button", { name: "Save name" })).toBeDisabled();
  });

  it("refuses a name emptied to nothing", async () => {
    const user = userEvent.setup({ delay: null });
    render(<ProviderStep connection={ssoConnection()} />);

    await user.clear(screen.getByRole("textbox", { name: "Name" }));
    await user.click(screen.getByRole("button", { name: "Save name" }));

    expect(renameMutate).not.toHaveBeenCalled();
    expect(screen.getByText("A name is required.")).toBeVisible();
  });
});
