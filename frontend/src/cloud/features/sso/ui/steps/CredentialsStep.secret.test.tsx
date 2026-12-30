import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import {
  useCheckIssuer,
  useUpdateSsoConnection,
} from "@/cloud/features/sso/api/use-sso-mutations";
import type {
  SsoConnection,
  UpdateSsoConnectionBody,
} from "@/cloud/features/sso/domain/sso-connection";
import { ssoConnection } from "@/cloud/features/sso/domain/sso-connection.test-helpers";
import { chooseSecretExpiry } from "@/cloud/features/sso/ui/CredentialFieldset.test-helpers";
import { CredentialsStep } from "@/cloud/features/sso/ui/steps/CredentialsStep";
import { usePermissions } from "@/features/admin/api/use-permissions";
import { permissionState } from "@/test/permissions";

const updateMutate = vi.fn();

vi.mock("@/cloud/features/sso/api/use-sso-mutations", () => ({
  useCheckIssuer: vi.fn(),
  useUpdateSsoConnection: vi.fn(),
}));

vi.mock("@/features/admin/api/use-permissions", () => ({
  usePermissions: vi.fn(),
}));

let user: ReturnType<typeof userEvent.setup>;

beforeEach(() => {
  vi.clearAllMocks();
  // Pinned so `secretStateOf`'s `new Date()` cannot age the fixture dates below into the
  // expired arm out from under these assertions: this suite's stored-secret fixtures all sit
  // in 2027, safely on the "still current" side of the pin.
  vi.useFakeTimers({ toFake: ["Date"] });
  vi.setSystemTime(new Date("2026-09-07T00:00:00Z"));
  user = userEvent.setup({ delay: null });
  vi.mocked(usePermissions).mockReturnValue(permissionState(() => true));
  vi.mocked(useCheckIssuer).mockReturnValue({
    mutate: vi.fn(),
    isPending: false,
  } as never);
  vi.mocked(useUpdateSsoConnection).mockReturnValue({
    mutate: updateMutate,
    isPending: false,
  } as never);
});

afterEach(() => vi.useRealTimers());

function renderCredentialsStep(connection: SsoConnection) {
  return render(<CredentialsStep connection={connection} />);
}

function sentBody(): UpdateSsoConnectionBody {
  const [args] = updateMutate.mock.calls[0] as [
    { body: UpdateSsoConnectionBody },
  ];
  return args.body;
}

async function fillClient() {
  await user.type(
    screen.getByRole("textbox", { name: "Issuer URL" }),
    "https://okta.example",
  );
  await user.type(screen.getByRole("textbox", { name: "Client ID" }), "cid");
  await user.type(screen.getByLabelText("New client secret"), "shh");
}

/**
 * What the panel says axonia holds, and what it costs to replace it.
 *
 * Split out of `CredentialsStep.test.tsx`, which was already near the 300-line cap, following the
 * same seam as `CredentialsStep.verdict.test.tsx`: one file per thing the step is about.
 */
describe("CredentialsStep, the stored credential", () => {
  it("shows the client id rather than an empty box", () => {
    renderCredentialsStep(ssoConnection({ providerClientId: "client-1" }));

    expect(screen.getByDisplayValue("client-1")).toBeInTheDocument();
  });

  it("states the secret's expiry instead of a masked placeholder", () => {
    renderCredentialsStep(
      ssoConnection({
        oidcSecretExpiry: "DATED",
        oidcSecretExpiresAt: "2027-03-12T00:00:00Z",
      }),
    );

    expect(screen.getByText("Set, expires 12 March 2027")).toBeInTheDocument();
    expect(screen.queryByDisplayValue(/\*+/)).not.toBeInTheDocument();
  });

  // The drawn order is half of the fix, and it is a fact about the panel rather than about the
  // fieldset, so it is pinned where the connection is real. Below the box instead, the stated
  // expiry sat one line above a trigger reading "Not stated yet" with nothing saying the two were
  // about different secrets.
  it("states what is stored above the controls that replace it", () => {
    renderCredentialsStep(
      ssoConnection({
        oidcSecretExpiry: "DATED",
        oidcSecretExpiresAt: "2027-03-12T00:00:00Z",
      }),
    );

    const stated = screen.getByText("Set, expires 12 March 2027");
    const box = screen.getByLabelText("New client secret");
    const expiry = screen.getByRole("button", { name: /secret expiry/i });

    expect(stated.compareDocumentPosition(box)).toBe(
      Node.DOCUMENT_POSITION_FOLLOWING,
    );
    expect(box.compareDocumentPosition(expiry)).toBe(
      Node.DOCUMENT_POSITION_FOLLOWING,
    );
  });

  // Two sentences a line apart describe two different secrets: what axonia holds, and what the
  // empty box below is about to replace it with. Sighted readers get that from the label and the
  // drawn order; somebody hearing the box gets it only from this tie, and would otherwise reach an
  // empty required field with nothing said about what filling it costs.
  it("ties what is stored to the box that replaces it", () => {
    renderCredentialsStep(ssoConnection({ oidcSecretExpiry: "NEVER_EXPIRES" }));

    const box = screen.getByLabelText("New client secret");
    const stated = document.getElementById(
      box.getAttribute("aria-describedby") ?? "",
    );

    expect(stated).toHaveTextContent("Stored secret");
    expect(stated).toHaveTextContent("Set, does not expire");
  });

  it("says so when nothing was ever stated", () => {
    renderCredentialsStep(ssoConnection({ oidcSecretExpiry: "UNKNOWN" }));

    expect(screen.getByText("Set, expiry not recorded")).toBeInTheDocument();
  });

  it("says so when the provider issues a secret that does not expire", () => {
    renderCredentialsStep(ssoConnection({ oidcSecretExpiry: "NEVER_EXPIRES" }));

    expect(screen.getByText("Set, does not expire")).toBeInTheDocument();
  });

  // The secret is write-only, so filling the box is the whole of the rotate gesture. An empty box
  // leaves nothing alone: the form refuses the save outright, and no path through this panel writes
  // without replacing the stored secret. A box that means "leave it alone when empty" would need
  // the broker write to stop being a full replace, which is not what shipped.
  it("keeps the secret box empty whatever the connection already holds", () => {
    renderCredentialsStep(
      ssoConnection({
        providerClientId: "client-1",
        oidcSecretExpiry: "DATED",
        oidcSecretExpiresAt: "2027-03-12T00:00:00Z",
      }),
    );

    expect(screen.getByLabelText("New client secret")).toHaveValue("");
  });

  // The stored date describes the secret being replaced. Carrying it forward is the one claim the
  // row must never make, which is why the backend clears it when a write restates nothing.
  it("carries no date forward from the secret being replaced", () => {
    renderCredentialsStep(
      ssoConnection({
        oidcSecretExpiry: "DATED",
        oidcSecretExpiresAt: "2027-03-12T00:00:00Z",
      }),
    );

    expect(
      screen.getByRole("button", { name: /secret expiry/i }),
    ).toHaveTextContent("Not stated yet");
    expect(
      screen.queryByRole("spinbutton", { name: /day/i }),
    ).not.toBeInTheDocument();
  });

  // The backend accepts a write that says nothing and records it as unknown, so this form is the
  // only thing between an administrator and a credential nothing can ever warn about.
  it("refuses to write a secret with nothing said about it", async () => {
    renderCredentialsStep(ssoConnection({ providerClientId: "client-1" }));
    await fillClient();
    await user.click(screen.getByRole("button", { name: "Save and check" }));

    expect(updateMutate).not.toHaveBeenCalled();
    expect(screen.getByText("State whether the secret expires.")).toBeVisible();
  });

  it("refuses a dated expiry with no date rather than sending the shape the backend rejects", async () => {
    renderCredentialsStep(ssoConnection({ providerClientId: "client-1" }));
    await fillClient();
    await chooseSecretExpiry(user, "Expires on a date");
    await user.click(screen.getByRole("button", { name: "Save and check" }));

    expect(updateMutate).not.toHaveBeenCalled();
    expect(screen.getByText("An expiry date is required.")).toBeVisible();
  });

  it("sends the chosen day as the instant the column holds", async () => {
    renderCredentialsStep(ssoConnection({ providerClientId: "client-1" }));
    await fillClient();
    await chooseSecretExpiry(user, "Expires on a date");
    await user.click(screen.getByRole("spinbutton", { name: /day/i }));
    await user.keyboard("12");
    await user.click(screen.getByRole("spinbutton", { name: /month/i }));
    await user.keyboard("3");
    await user.click(screen.getByRole("spinbutton", { name: /year/i }));
    await user.keyboard("2027");
    await user.click(screen.getByRole("button", { name: "Save and check" }));

    expect(sentBody().providerConfig.oidc).toMatchObject({
      secretExpiry: "DATED",
      secretExpiresAt: "2027-03-12T00:00:00Z",
    });
  });

  // Reading when a credential lapses is not a write, and the person who cannot rotate it is often
  // the one who has to ask somebody else to.
  it("states what is held to an administrator who may not rotate it", () => {
    vi.mocked(usePermissions).mockReturnValue(permissionState(() => false));

    renderCredentialsStep(
      ssoConnection({
        oidcSecretExpiry: "DATED",
        oidcSecretExpiresAt: "2027-03-12T00:00:00Z",
      }),
    );

    expect(screen.getByText("Set, expires 12 March 2027")).toBeVisible();
    expect(
      screen.queryByLabelText("New client secret"),
    ).not.toBeInTheDocument();
  });

  it("sends the settled answer for a secret that does not expire, and no date", async () => {
    renderCredentialsStep(ssoConnection({ providerClientId: "client-1" }));
    await fillClient();
    await chooseSecretExpiry(user, "Does not expire");
    await user.click(screen.getByRole("button", { name: "Save and check" }));

    expect(sentBody().providerConfig.oidc).toMatchObject({
      secretExpiry: "NEVER_EXPIRES",
    });
    expect(sentBody().providerConfig.oidc).not.toHaveProperty(
      "secretExpiresAt",
    );
  });
});
