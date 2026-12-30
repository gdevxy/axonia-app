import { render, screen } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";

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

/**
 * What the Credentials step's own chip says, split out of `CredentialsStep.test.tsx` when that
 * file crossed the 300-line cap. Everything here renders and reads; nothing here types or presses,
 * which is why this half needs no user-event setup and no form helper.
 */
describe("CredentialsStep, the credentials verdict", () => {
  // The three states of issuerReachable are three different things, and the one that must never
  // read as a failure is the one every pre-existing connection carries.
  it("reports a connection nobody has asked about as unchecked, not failed", () => {
    render(
      <CredentialsStep
        connection={ssoConnection({
          issuerReachable: null,
          issuerCheckedAt: null,
        })}
      />,
    );

    expect(screen.getByText("Not checked yet")).toBeVisible();
  });

  it("reports a refused check as refused, with when it ran", () => {
    render(
      <CredentialsStep
        connection={ssoConnection({
          issuerReachable: false,
          issuerCheckedAt: "2026-09-05T09:00:00Z",
        })}
      />,
    );

    expect(screen.getByText("Issuer unreachable")).toBeVisible();
    expect(screen.getByText(/^Checked /)).toBeVisible();
  });

  // The check fetches a discovery document. It never presents the client ID or secret, so a
  // passing one says the credentials are stored and the chip says exactly that, alone.
  it("bounds what a passing check proves rather than calling the connection ready", () => {
    render(
      <CredentialsStep
        connection={ssoConnection({
          issuerReachable: true,
          lastTestOutcome: null,
        })}
      />,
    );

    expect(screen.getByText("Saved")).toBeVisible();
    expect(screen.queryByText("Validated")).not.toBeInTheDocument();
  });

  it("upgrades the chip once a sign-in has actually used the credentials", () => {
    render(
      <CredentialsStep
        connection={ssoConnection({
          issuerReachable: true,
          lastTestOutcome: "PASSED",
        })}
      />,
    );

    expect(screen.getByText("Validated")).toBeVisible();
  });
});
