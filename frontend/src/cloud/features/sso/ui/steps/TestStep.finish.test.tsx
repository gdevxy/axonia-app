import { render, screen } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { useMintTestTicket } from "@/cloud/features/sso/api/use-connection-test";
import { useRefreshSsoConnection } from "@/cloud/features/sso/api/use-sso-connection";
import { ssoConnection } from "@/cloud/features/sso/domain/sso-connection.test-helpers";
import { TestStep } from "@/cloud/features/sso/ui/steps/TestStep";
import { usePermissions } from "@/features/admin/api/use-permissions";
import { permissionState } from "@/test/permissions";

// Split out of TestStep.test.tsx, which is at the 300-line cap: the footer of the last step, now
// that Domains is no longer a step after it.

vi.mock("@/cloud/features/sso/api/use-connection-test", () => ({
  useMintTestTicket: vi.fn(),
}));

vi.mock("@/features/admin/api/use-permissions", () => ({
  usePermissions: vi.fn(),
}));

vi.mock("@/cloud/features/sso/api/use-sso-connection", () => ({
  useRefreshSsoConnection: vi.fn(),
}));

const NOTHING_ROUTES_YET =
  "No domain routes through this connection yet, so there is no sign-in to prove. Add one on the Domains step.";

beforeEach(() => {
  vi.clearAllMocks();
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

describe("TestStep, finishing the walk", () => {
  // The walk finishes on something that routes, not on something merely proved: a connection
  // graduating with no routed domain signs nobody in.
  it("opens Finish once the test passed and a domain routes", () => {
    render(<TestStep connection={ssoConnection()} onContinue={vi.fn()} />);

    expect(screen.getByRole("button", { name: "Finish" })).toBeEnabled();
    expect(screen.queryByText(NOTHING_ROUTES_YET)).not.toBeInTheDocument();
  });

  // The step has no rows at all, because a route is what a row is. The sentence has to name the
  // step that fixes it, which is the one directly before this.
  it("holds Finish shut while a passed test routes nobody, and says so", () => {
    render(
      <TestStep
        connection={ssoConnection({
          lastTestOutcome: "PASSED",
          routedDomains: [],
        })}
        onContinue={vi.fn()}
      />,
    );

    expect(screen.getByRole("button", { name: "Finish" })).toBeDisabled();
    expect(screen.getByText(NOTHING_ROUTES_YET)).toBeVisible();
  });

  // Nothing routes here either, so the step reports the same absence: with no route there is no
  // row, whatever the connection's own columns last recorded.
  it("holds Finish shut while the test has not passed, and still names the missing domain", () => {
    render(
      <TestStep
        connection={ssoConnection({
          lastTestOutcome: null,
          lastTestAt: null,
          routedDomains: [],
        })}
        onContinue={vi.fn()}
      />,
    );

    expect(screen.getByRole("button", { name: "Finish" })).toBeDisabled();
    expect(screen.getByText(NOTHING_ROUTES_YET)).toBeVisible();
  });

  it("holds Finish shut on a failed test, whatever routes", () => {
    render(
      <TestStep
        connection={ssoConnection({
          lastTestOutcome: "FAILED",
          lastTestDetail: "ACCESS_DENIED",
        })}
        onContinue={vi.fn()}
      />,
    );

    expect(screen.getByRole("button", { name: "Finish" })).toBeDisabled();
    expect(screen.queryByText(NOTHING_ROUTES_YET)).not.toBeInTheDocument();
  });
});
