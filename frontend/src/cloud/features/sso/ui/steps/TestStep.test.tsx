import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { useMintTestTicket } from "@/cloud/features/sso/api/use-connection-test";
import { useRefreshSsoConnection } from "@/cloud/features/sso/api/use-sso-connection";
import type { TestTicket } from "@/cloud/features/sso/domain/sso-connection";
import { ssoConnection } from "@/cloud/features/sso/domain/sso-connection.test-helpers";
import { TestStep } from "@/cloud/features/sso/ui/steps/TestStep";
import {
  CANNOT_RUN_HERE,
  REFUSED_ATTEMPT_LEAVES_A_USER,
  SESSION_LOSS_VOCABULARY,
} from "@/cloud/features/sso/ui/steps/TestStep.test-helpers";
import { usePermissions } from "@/features/admin/api/use-permissions";
import { permissionState } from "@/test/permissions";

const mintMutate = vi.fn();
const refresh = vi.fn();

vi.mock("@/cloud/features/sso/api/use-connection-test", () => ({
  useMintTestTicket: vi.fn(),
}));

vi.mock("@/features/admin/api/use-permissions", () => ({
  usePermissions: vi.fn(),
}));

vi.mock("@/cloud/features/sso/api/use-sso-connection", () => ({
  useRefreshSsoConnection: vi.fn(),
}));

interface MintHandlers {
  onSuccess: (ticket: TestTicket) => void;
  onError: (error: Error) => void;
}

let user: ReturnType<typeof userEvent.setup>;

function mintsSuccessfully(ticket = "axt_0123456789") {
  mintMutate.mockImplementation(
    (_input: { id: number; alias: string }, handlers: MintHandlers) => {
      handlers.onSuccess({ ticket, expiresAt: "2026-09-05T10:30:00Z" });
    },
  );
}

beforeEach(() => {
  vi.clearAllMocks();
  user = userEvent.setup({ delay: null });
  vi.mocked(usePermissions).mockReturnValue(permissionState(() => true));
  vi.mocked(useMintTestTicket).mockReturnValue({
    mutate: mintMutate,
    isPending: false,
  } as never);
  vi.mocked(useRefreshSsoConnection).mockReturnValue({
    refresh,
    isRefreshing: false,
  });
});

describe("TestStep", () => {
  // The measured constraint, and the one sentence this step must always carry. The earlier
  // draft warned that a test ends the administrator's own session; Keycloak refuses the second
  // sign-in instead, so that warning would have sent people to a private window to protect
  // something that was never at risk.
  it("says the test cannot run here, and never that it would end the current sign-in", async () => {
    // With a ticket minted, so the copy beside "Open it here anyway" is in scope too. That panel
    // is exactly where a future author would put a session warning back.
    mintsSuccessfully();
    const { container } = render(<TestStep connection={ssoConnection()} />);
    await user.click(screen.getByRole("button", { name: "Test again" }));

    expect(screen.getByText(CANNOT_RUN_HERE)).toBeVisible();
    expect(screen.getByText(REFUSED_ATTEMPT_LEAVES_A_USER)).toBeVisible();

    const rest = (container.textContent ?? "")
      .replace(CANNOT_RUN_HERE, " ")
      .replace(REFUSED_ATTEMPT_LEAVES_A_USER, " ");
    for (const claim of SESSION_LOSS_VOCABULARY) {
      expect(rest).not.toMatch(claim);
    }
  });

  it("leads with the copyable link and demotes the button that opens it here", async () => {
    mintsSuccessfully();

    render(
      <TestStep
        connection={ssoConnection({ id: 7, keycloakIdpAlias: "acme-okta" })}
      />,
    );
    await user.click(screen.getByRole("button", { name: "Test again" }));

    const link = screen.getByRole("link", { name: "Open it here anyway" });
    const copyable = screen.getByText(/\/auth\/sso-test\?/);
    expect(copyable).toBeVisible();
    // The link the administrator copies comes first in reading order; the control that cannot
    // work in this browser comes after it.
    expect(
      copyable.compareDocumentPosition(link) & Node.DOCUMENT_POSITION_FOLLOWING,
    ).toBeTruthy();
  });

  // The edge refuses an incomplete link outright, before it walks anybody out to the provider.
  it("carries the alias, the ticket and the connection id the edge route demands", async () => {
    mintsSuccessfully("axt_abcdef");

    render(
      <TestStep
        connection={ssoConnection({ id: 7, keycloakIdpAlias: "acme-okta" })}
      />,
    );
    await user.click(screen.getByRole("button", { name: "Test again" }));

    const href = screen
      .getByRole("link", { name: "Open it here anyway" })
      .getAttribute("href");
    const url = new URL(href ?? "", "http://localhost");
    expect(url.pathname).toBe("/auth/sso-test");
    expect(url.searchParams.get("alias")).toBe("acme-okta");
    expect(url.searchParams.get("ticket")).toBe("axt_abcdef");
    expect(url.searchParams.get("connectionId")).toBe("7");
  });

  it("says the link is single use and when it stops working", async () => {
    mintsSuccessfully();

    render(<TestStep connection={ssoConnection()} />);
    await user.click(screen.getByRole("button", { name: "Test again" }));

    expect(screen.getByText(/^One use, until /)).toBeVisible();
  });

  // The consequence belongs in the step rather than in a support ticket: Keycloak runs
  // Create User If Unique before it refuses, so a refused attempt leaves a row behind.
  it("names what a refused attempt leaves behind in the realm", async () => {
    mintsSuccessfully();

    render(<TestStep connection={ssoConnection()} />);
    await user.click(screen.getByRole("button", { name: "Test again" }));

    expect(screen.getByText(/account-linking screen/i)).toBeVisible();
  });

  it("offers no link before one has been minted", () => {
    render(<TestStep connection={ssoConnection()} />);

    expect(
      screen.queryByRole("link", { name: "Open it here anyway" }),
    ).not.toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Test again" })).toBeVisible();
  });

  // One row per route, and each mints against its own alias. The step used to mint against the
  // connection's alias under a label of its own, which is the first declared domain's route
  // wearing a second name: one fact, two controls, two chips.
  it("mints the ticket against the route's own alias", async () => {
    render(
      <TestStep
        connection={ssoConnection({ id: 12, keycloakIdpAlias: "acme-okta" })}
      />,
    );

    await user.click(screen.getByRole("button", { name: "Test again" }));

    expect(mintMutate).toHaveBeenCalledWith(
      { id: 12, alias: "acme-okta" },
      expect.anything(),
    );
  });

  it("reports a ticket that could not be minted", async () => {
    mintMutate.mockImplementation(
      (_input: { id: number; alias: string }, handlers: MintHandlers) => {
        handlers.onError(new Error("Too many requests. Try again later."));
      },
    );

    render(<TestStep connection={ssoConnection()} />);
    await user.click(screen.getByRole("button", { name: "Test again" }));

    expect(screen.getByRole("alert")).toHaveTextContent(/too many requests/i);
    expect(
      screen.queryByRole("link", { name: "Open it here anyway" }),
    ).not.toBeInTheDocument();
  });

  it("reports a route nobody has tested as unproved", () => {
    render(
      <TestStep
        connection={ssoConnection({ lastTestOutcome: null, lastTestAt: null })}
      />,
    );

    expect(screen.getByText("Sign-in not proved")).toBeVisible();
  });

  // The domain is what tells two rows apart, so it has to be on the row rather than only in the
  // ticket the button mints.
  it("names the domain each route answers for", () => {
    render(
      <TestStep
        connection={ssoConnection({
          emailDomains: ["acme.example", "acme.test"],
          routedDomains: ["acme.example", "acme.test"],
        })}
      />,
    );

    expect(screen.getByText("acme.example")).toBeVisible();
    expect(screen.getByText("acme.test")).toBeVisible();
  });

  // `lastTestDetail` is a bounded reason code, never the provider's own words, so the sentence
  // is the console's and comes from the one mapping that owns it.
  it("renders a failure in the product's words rather than a code", () => {
    render(
      <TestStep
        connection={ssoConnection({
          lastTestOutcome: "FAILED",
          lastTestDetail: "ACCESS_DENIED",
          lastTestAt: "2026-09-01T08:00:00Z",
        })}
      />,
    );

    expect(screen.getByText("Sign-in failed")).toBeVisible();
    expect(
      screen.getByText(
        "Somebody declined the sign-in at the provider, or the provider refused it.",
      ),
    ).toBeVisible();
  });

  // Reading a stale verdict is not a write, and the administrator waiting on an answer is often
  // not the one who minted the link. So exactly one of the two controls survives here.
  it("asks nothing of an administrator who may not write, but still lets them look", () => {
    vi.mocked(usePermissions).mockReturnValue(permissionState(() => false));

    render(<TestStep connection={ssoConnection()} />);

    expect(
      screen.queryByRole("button", { name: "Test again" }),
    ).not.toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Refresh" })).toBeVisible();
  });

  // The verdict arrives from a browser this page never hears from - a private window, or a
  // colleague in the customer's directory - and the shared query client disables refetch on
  // focus, so without an ask the step paints "Not tested yet" for as long as the tab stays open.
  it("offers a way to ask whether the verdict has landed", async () => {
    render(<TestStep connection={ssoConnection()} />);

    await user.click(screen.getByRole("button", { name: "Refresh" }));

    expect(refresh).toHaveBeenCalledTimes(1);
  });

  it("refuses a second ask while one is in flight", () => {
    vi.mocked(useRefreshSsoConnection).mockReturnValue({
      refresh,
      isRefreshing: true,
    });

    render(<TestStep connection={ssoConnection()} />);

    expect(screen.getByRole("button", { name: "Refresh" })).toBeDisabled();
  });
});
