import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import {
  useCheckIssuer,
  useUpdateSsoConnection,
} from "@/cloud/features/sso/api/use-sso-mutations";
import type { UpdateSsoConnectionBody } from "@/cloud/features/sso/domain/sso-connection";
import { ssoConnection } from "@/cloud/features/sso/domain/sso-connection.test-helpers";
import { chooseSecretExpiry } from "@/cloud/features/sso/ui/CredentialFieldset.test-helpers";
import { CredentialsStep } from "@/cloud/features/sso/ui/steps/CredentialsStep";
import { usePermissions } from "@/features/admin/api/use-permissions";
import { permissionState } from "@/test/permissions";

const checkMutate = vi.fn();
const updateMutate = vi.fn();

vi.mock("@/cloud/features/sso/api/use-sso-mutations", () => ({
  useCheckIssuer: vi.fn(),
  useUpdateSsoConnection: vi.fn(),
}));

vi.mock("@/features/admin/api/use-permissions", () => ({
  usePermissions: vi.fn(),
}));

interface UpdateArgs {
  id: number;
  body: UpdateSsoConnectionBody;
}

const ENTRA_TENANT = "11111111-2222-3333-4444-555555555555";

let user: ReturnType<typeof userEvent.setup>;

beforeEach(() => {
  vi.resetAllMocks();
  user = userEvent.setup({ delay: null });
  vi.mocked(usePermissions).mockReturnValue(permissionState(() => true));
  vi.mocked(useCheckIssuer).mockReturnValue({
    mutate: checkMutate,
    isPending: false,
  } as never);
  vi.mocked(useUpdateSsoConnection).mockReturnValue({
    mutate: updateMutate,
    isPending: false,
  } as never);
});

async function fillOidc() {
  await user.type(
    screen.getByRole("textbox", { name: "Issuer URL" }),
    "https://acme.okta.example",
  );
  await user.type(screen.getByRole("textbox", { name: "Client ID" }), "cid");
  await user.type(screen.getByLabelText("New client secret"), "shh");
  await chooseSecretExpiry(user, "Does not expire");
}

describe("CredentialsStep", () => {
  // A stored credential is write-only on the backend, so there is nothing to prefill with.
  it("starts the credential fields empty, whatever the connection already holds", () => {
    render(
      <CredentialsStep connection={ssoConnection({ protocol: "OIDC" })} />,
    );

    expect(screen.getByRole("textbox", { name: "Issuer URL" })).toHaveValue("");
    expect(screen.getByRole("textbox", { name: "Client ID" })).toHaveValue("");
  });

  it("saves the credentials and checks the issuer in one action", async () => {
    updateMutate.mockImplementation(
      (_args: UpdateArgs, handlers: { onSuccess: () => void }) => {
        handlers.onSuccess();
      },
    );

    render(
      <CredentialsStep
        connection={ssoConnection({ id: 4, protocol: "OIDC" })}
      />,
    );
    await fillOidc();
    await user.click(screen.getByRole("button", { name: "Save and check" }));

    expect(updateMutate.mock.calls[0]?.[0]).toMatchObject({
      id: 4,
      body: {
        providerConfig: {
          oidc: { issuer: "https://acme.okta.example", clientId: "cid" },
        },
      },
    });
    expect(checkMutate).toHaveBeenCalledWith(4, expect.anything());
  });

  // The bug the create-shaped schema caused. Domains moved to their own step and the backend
  // asks for none, so a connection made from the catalogue picker plausibly carries none - and
  // validating that here set an error no field on this step draws, leaving the button doing
  // visibly nothing.
  it("saves a connection that carries no email domain yet", async () => {
    render(
      <CredentialsStep
        connection={ssoConnection({
          id: 4,
          protocol: "OIDC",
          emailDomains: [],
          routedDomains: [],
        })}
      />,
    );
    await fillOidc();
    await user.click(screen.getByRole("button", { name: "Save and check" }));

    expect(updateMutate).toHaveBeenCalled();
    expect(screen.queryByRole("alert")).not.toBeInTheDocument();
  });

  it("refuses an incomplete credential before it reaches the backend", async () => {
    render(
      <CredentialsStep connection={ssoConnection({ protocol: "OIDC" })} />,
    );

    await user.click(screen.getByRole("button", { name: "Save and check" }));

    expect(updateMutate).not.toHaveBeenCalled();
    expect(screen.getByText("Issuer URL is required.")).toBeVisible();
  });

  it("asks Entra for the directory it is pointed at", () => {
    render(
      <CredentialsStep
        connection={ssoConnection({
          protocol: "OIDC",
          provider: "ENTRA",
          aadTenantId: "tenant-1",
        })}
      />,
    );

    expect(
      screen.getByRole("textbox", { name: "Directory (tenant) ID" }),
    ).toHaveValue("tenant-1");
  });

  // The step's cost for an Entra connection: the directory ID it already carries, the client
  // credential, and nothing about where its users are sent. The backend derives that and refuses a
  // body that supplies it, so a save that carried one would be a 400 the console asked for.
  it("asks Entra for no issuer and sends none", async () => {
    render(
      <CredentialsStep
        connection={ssoConnection({
          id: 4,
          protocol: "OIDC",
          provider: "ENTRA",
          aadTenantId: ENTRA_TENANT,
        })}
      />,
    );

    expect(
      screen.queryByRole("textbox", { name: "Issuer URL" }),
    ).not.toBeInTheDocument();
    expect(
      screen.getByText(
        `https://login.microsoftonline.com/${ENTRA_TENANT}/v2.0`,
      ),
    ).toBeVisible();

    await user.type(screen.getByRole("textbox", { name: "Client ID" }), "cid");
    await user.type(screen.getByLabelText("New client secret"), "shh");
    await chooseSecretExpiry(user, "Does not expire");
    await user.click(screen.getByRole("button", { name: "Save and check" }));

    const args = updateMutate.mock.calls[0]?.[0] as UpdateArgs;
    expect(args.body.aadTenantId).toBe(ENTRA_TENANT);
    expect(args.body.providerConfig.oidc?.issuer).toBe("");
  });

  // The check reads the stored connection and ignores the fields, so it saves nothing and its
  // old label named that absence. On the verdict it is the same gesture the other two steps
  // carry, and one step's real action is left alone in the button row.
  it("re-checks the stored connection without saving what is typed", async () => {
    render(<CredentialsStep connection={ssoConnection({ id: 6 })} />);

    await user.click(screen.getByRole("button", { name: "Refresh" }));

    expect(updateMutate).not.toHaveBeenCalled();
    expect(checkMutate).toHaveBeenCalledWith(6, expect.anything());
  });

  // A refusal is not a verdict: drawing one as a failed check would report a working connection
  // as broken.
  it("reports a check that could not be run without moving the verdict", async () => {
    checkMutate.mockImplementation(
      (_id: number, handlers: { onError: (e: Error) => void }) => {
        handlers.onError(new Error("Too many requests. Try again later."));
      },
    );

    render(
      <CredentialsStep connection={ssoConnection({ issuerReachable: true })} />,
    );
    await user.click(screen.getByRole("button", { name: "Refresh" }));

    expect(screen.getByRole("alert")).toHaveTextContent(/too many requests/i);
    expect(screen.getByText("Validated")).toBeVisible();
  });

  it("asks nothing of an administrator who may not write", () => {
    vi.mocked(usePermissions).mockReturnValue(permissionState(() => false));

    render(
      <CredentialsStep connection={ssoConnection({ protocol: "OIDC" })} />,
    );

    expect(
      screen.queryByRole("textbox", { name: "Issuer URL" }),
    ).not.toBeInTheDocument();
    expect(
      screen.queryByRole("button", { name: "Save and check" }),
    ).not.toBeInTheDocument();
    // Unlike the sign-in test's, this refresh is a write: check-issuer rewrites issuerReachable
    // and issuerCheckedAt, and the backend gates it.
    expect(
      screen.queryByRole("button", { name: "Refresh" }),
    ).not.toBeInTheDocument();
    expect(screen.getByText("Validated")).toBeVisible();
  });
});
