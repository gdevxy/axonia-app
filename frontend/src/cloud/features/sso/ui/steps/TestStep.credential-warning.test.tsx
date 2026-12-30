import { render, screen } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { useMintTestTicket } from "@/cloud/features/sso/api/use-connection-test";
import { useRefreshSsoConnection } from "@/cloud/features/sso/api/use-sso-connection";
import { ssoConnection } from "@/cloud/features/sso/domain/sso-connection.test-helpers";
import { TestStep } from "@/cloud/features/sso/ui/steps/TestStep";
import { usePermissions } from "@/features/admin/api/use-permissions";
import { permissionState } from "@/test/permissions";

vi.mock("@/cloud/features/sso/api/use-connection-test", () => ({
  useMintTestTicket: vi.fn(),
}));

vi.mock("@/features/admin/api/use-permissions", () => ({
  usePermissions: vi.fn(),
}));

vi.mock("@/cloud/features/sso/api/use-sso-connection", () => ({
  useRefreshSsoConnection: vi.fn(),
}));

beforeEach(() => {
  vi.clearAllMocks();
  vi.useFakeTimers({ toFake: ["Date"] });
  vi.setSystemTime(new Date("2026-09-07T00:00:00Z"));
  vi.mocked(usePermissions).mockReturnValue(permissionState(() => true));
  vi.mocked(useMintTestTicket).mockReturnValue({
    mutate: vi.fn(),
    isPending: false,
  } as never);
  vi.mocked(useRefreshSsoConnection).mockReturnValue({
    refresh: vi.fn(),
    isRefreshing: false,
  });
});

afterEach(() => vi.useRealTimers());

/**
 * The one added clause `TestStep` draws beside the expired-secret chip when a verdict exists to
 * predate. Kept as a literal here rather than imported, the same way this suite already asserts
 * on the chip's own literal label and detail text.
 */
const VERDICT_MAY_PREDATE_THE_LAPSE =
  "A sign-in test run against a refused credential records no result at all, so the verdict above may predate the lapse.";

/** What the step says instead once the recorded verdict postdates the recorded expiry. */
const RECORDED_EXPIRY_IS_IN_DOUBT =
  "A sign-in test passed on or after the recorded expiry date, so the date on record is what is in doubt rather than the connection.";

/**
 * The claim `credentialWarningView` ends its expired detail with, which every other surface draws
 * and which this step takes out beside a verdict that refutes it.
 */
const SIGN_IN_FAILS =
  "Expired 1 August 2026. Sign-in through this connection fails until the secret is replaced.";

// A refused client credential ends at Keycloak's own broker error page and never redirects to
// the edge callback, so no verdict is ever recorded for it. The step can sit on a passing or
// untested verdict for a connection whose secret has lapsed, so the fact travels through
// `oidcSecretExpiresAt` instead, the same source the credential panel already reads.
describe("TestStep - the expired secret warning", () => {
  it("says the secret expired, and names the date, beside a verdict recorded before the lapse", () => {
    render(
      <TestStep
        connection={ssoConnection({
          protocol: "OIDC",
          oidcSecretExpiry: "DATED",
          oidcSecretExpiresAt: "2026-08-01T00:00:00Z",
          lastTestOutcome: "PASSED",
          lastTestAt: "2026-06-01T00:00:00Z",
        })}
      />,
    );

    const chip = screen.getByText("Secret expired");
    expect(chip).toBeVisible();
    expect(chip.className).toContain("text-danger");
    expect(screen.getByText(SIGN_IN_FAILS)).toBeVisible();
    expect(screen.getByText(VERDICT_MAY_PREDATE_THE_LAPSE)).toBeVisible();
  });

  // A route nobody has tested has no verdict to predate the lapse, and the expired chip already
  // carries the whole fact on its own, so the added clause would be a claim about a verdict that
  // does not exist.
  it("says nothing about a stale verdict for a connection nobody has tested", () => {
    render(
      <TestStep
        connection={ssoConnection({
          protocol: "OIDC",
          oidcSecretExpiry: "DATED",
          oidcSecretExpiresAt: "2026-08-01T00:00:00Z",
          lastTestOutcome: null,
          lastTestAt: null,
        })}
      />,
    );

    expect(screen.getByText("Secret expired")).toBeVisible();
    expect(screen.getByText("Sign-in not proved")).toBeVisible();
    expect(screen.getByText(SIGN_IN_FAILS)).toBeVisible();
    expect(
      screen.queryByText(VERDICT_MAY_PREDATE_THE_LAPSE),
    ).not.toBeInTheDocument();
    expect(
      screen.queryByText(RECORDED_EXPIRY_IS_IN_DOUBT),
    ).not.toBeInTheDocument();
  });

  // A refused credential records no verdict at all, so a pass stamped after the recorded expiry
  // is proof the provider still accepted the secret then. The date is what is wrong, and the
  // green "Passed" three lines above would otherwise be visible evidence against the sentence
  // under the chip.
  it("puts the recorded date in doubt when the verdict postdates it", () => {
    render(
      <TestStep
        connection={ssoConnection({
          protocol: "OIDC",
          oidcSecretExpiry: "DATED",
          oidcSecretExpiresAt: "2026-08-01T00:00:00Z",
          lastTestOutcome: "PASSED",
          lastTestAt: "2026-09-01T00:00:00Z",
        })}
      />,
    );

    expect(screen.getByText("Secret expired")).toBeVisible();
    // The date survives, because it is the fact somebody has to go and correct.
    expect(screen.getByText("Expired 1 August 2026.")).toBeVisible();
    expect(screen.getByText(RECORDED_EXPIRY_IS_IN_DOUBT)).toBeVisible();
    // ... but not the claim the "Passed" three lines above refutes.
    expect(screen.queryByText(SIGN_IN_FAILS)).not.toBeInTheDocument();
    expect(
      screen.queryByText(VERDICT_MAY_PREDATE_THE_LAPSE),
    ).not.toBeInTheDocument();
  });

  // A failed verdict agrees with the expired chip. Hedging the one recorded fact that
  // corroborates it invites the reader to discount it.
  it("hedges neither way beside a failed verdict", () => {
    render(
      <TestStep
        connection={ssoConnection({
          protocol: "OIDC",
          oidcSecretExpiry: "DATED",
          oidcSecretExpiresAt: "2026-08-01T00:00:00Z",
          lastTestOutcome: "FAILED",
          lastTestAt: "2026-09-01T00:00:00Z",
        })}
      />,
    );

    expect(screen.getByText("Secret expired")).toBeVisible();
    // Nothing refutes the claim here, so the detail is the domain module's own, whole.
    expect(screen.getByText(SIGN_IN_FAILS)).toBeVisible();
    expect(
      screen.queryByText(VERDICT_MAY_PREDATE_THE_LAPSE),
    ).not.toBeInTheDocument();
    expect(
      screen.queryByText(RECORDED_EXPIRY_IS_IN_DOUBT),
    ).not.toBeInTheDocument();
  });

  // The amber state belongs to the credential panel, not to this step: a secret with time left
  // on it says nothing about whether today's sign-in works.
  it("says nothing for a secret inside its warning window but still in the future", () => {
    render(
      <TestStep
        connection={ssoConnection({
          protocol: "OIDC",
          oidcSecretExpiry: "DATED",
          oidcSecretExpiresAt: "2026-09-20T00:00:00Z",
        })}
      />,
    );

    expect(screen.queryByText("Secret expires soon")).not.toBeInTheDocument();
    expect(screen.queryByText("Secret expired")).not.toBeInTheDocument();
  });

  it("says nothing for a connection with no dated secret", () => {
    render(
      <TestStep
        connection={ssoConnection({
          protocol: "OIDC",
          oidcSecretExpiry: "NEVER_EXPIRES",
        })}
      />,
    );

    expect(screen.queryByText("Secret expired")).not.toBeInTheDocument();
  });

  it("still shows the expired state to an administrator who may not write", () => {
    vi.mocked(usePermissions).mockReturnValue(permissionState(() => false));

    render(
      <TestStep
        connection={ssoConnection({
          protocol: "OIDC",
          oidcSecretExpiry: "DATED",
          oidcSecretExpiresAt: "2026-08-01T00:00:00Z",
        })}
      />,
    );

    expect(screen.getByText("Secret expired")).toBeVisible();
  });
});
