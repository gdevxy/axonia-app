import { render, screen } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import {
  useCheckIssuer,
  useUpdateSsoConnection,
} from "@/cloud/features/sso/api/use-sso-mutations";
import { ssoConnection } from "@/cloud/features/sso/domain/sso-connection.test-helpers";
import { CredentialsStep } from "@/cloud/features/sso/ui/steps/CredentialsStep";
import { usePermissions } from "@/features/admin/api/use-permissions";
import { permissionState } from "@/test/permissions";

vi.mock("@/cloud/features/sso/api/use-sso-mutations", () => ({
  useCheckIssuer: vi.fn(),
  useUpdateSsoConnection: vi.fn(),
}));

vi.mock("@/features/admin/api/use-permissions", () => ({
  usePermissions: vi.fn(),
}));

beforeEach(() => {
  vi.clearAllMocks();
  vi.mocked(usePermissions).mockReturnValue(permissionState(() => true));
  vi.mocked(useCheckIssuer).mockReturnValue({
    mutate: vi.fn(),
    isPending: false,
  } as never);
  vi.mocked(useUpdateSsoConnection).mockReturnValue({
    mutate: vi.fn(),
    isPending: false,
  } as never);
});

describe("CredentialsStep - the credential warning", () => {
  beforeEach(() => {
    vi.useFakeTimers({ toFake: ["Date"] });
    vi.setSystemTime(new Date("2026-09-07T00:00:00Z"));
  });

  afterEach(() => vi.useRealTimers());

  it("draws a lapsing OIDC secret as a warning beside the issuer verdict", () => {
    render(
      <CredentialsStep
        connection={ssoConnection({
          protocol: "OIDC",
          oidcSecretExpiry: "DATED",
          oidcSecretExpiresAt: "2026-09-20T00:00:00Z",
        })}
      />,
    );

    const chip = screen.getByText("Secret expires soon");
    expect(chip).toBeVisible();
    expect(chip.className).toContain("text-warning");
    expect(screen.getByText("Expires 20 September 2026")).toBeVisible();
  });

  it("draws it whether or not this administrator may write", () => {
    vi.mocked(usePermissions).mockReturnValue(permissionState(() => false));

    render(
      <CredentialsStep
        connection={ssoConnection({
          protocol: "OIDC",
          oidcSecretExpiry: "DATED",
          oidcSecretExpiresAt: "2026-09-20T00:00:00Z",
        })}
      />,
    );

    expect(screen.getByText("Secret expires soon")).toBeVisible();
  });

  it("draws a lapsed OIDC secret as expired, in danger, with what it costs", () => {
    render(
      <CredentialsStep
        connection={ssoConnection({
          protocol: "OIDC",
          oidcSecretExpiry: "DATED",
          oidcSecretExpiresAt: "2026-08-01T00:00:00Z",
        })}
      />,
    );

    const chip = screen.getByText("Secret expired");
    expect(chip).toBeVisible();
    expect(chip.className).toContain("text-danger");
    const detail = screen.getByText(
      "Expired 1 August 2026. Sign-in through this connection fails until the secret is replaced.",
    );
    expect(detail.className).toContain("text-danger");
  });

  it("shows no warning for a connection with time on its secret", () => {
    render(
      <CredentialsStep
        connection={ssoConnection({
          protocol: "OIDC",
          oidcSecretExpiry: "DATED",
          oidcSecretExpiresAt: "2027-06-01T00:00:00Z",
        })}
      />,
    );

    expect(screen.queryByText("Secret expires soon")).not.toBeInTheDocument();
  });
});
