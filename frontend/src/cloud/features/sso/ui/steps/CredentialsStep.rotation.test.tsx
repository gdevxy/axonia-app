import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import {
  useCheckIssuer,
  useUpdateSsoConnection,
} from "@/cloud/features/sso/api/use-sso-mutations";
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

function renderStep() {
  render(<CredentialsStep connection={ssoConnection()} />);
}

function savesSuccessfully() {
  updateMutate.mockImplementation(
    (_args: unknown, handlers: { onSuccess: () => void }) => {
      handlers.onSuccess();
    },
  );
}

async function fillTheRotation() {
  await user.type(
    screen.getByLabelText("Issuer URL"),
    "https://acme.okta.example",
  );
  await user.type(screen.getByLabelText("Client ID"), "cid");
  await user.type(screen.getByLabelText("New client secret"), "s3cr3t");
  await chooseSecretExpiry(user, "Does not expire");
}

function press(name: string) {
  return user.click(screen.getByRole("button", { name }));
}

/**
 * What rotating a secret costs, and what it must leave behind: nothing.
 *
 * Split from `CredentialsStep.secret.test.tsx`, which states what the panel says axonia holds and
 * was already at the 300-line cap. This half is about the gesture rather than the statement.
 */
describe("CredentialsStep, rotating the secret", () => {
  // The box is legible to anyone in the room, in a screen share, and in every screenshot of the
  // page. Masking it costs nothing, because its only content is characters typed a moment ago.
  // This is not a masked placeholder over a stored secret: nothing renders one, and
  // `CredentialsStep.secret.test.tsx` is what holds that.
  it("masks the secret being typed", () => {
    renderStep();

    expect(screen.getByLabelText("New client secret")).toHaveAttribute(
      "type",
      "password",
    );
  });

  // "Stored secret" carried the whole distinction on one adjective two rows up. Named here, the
  // column reads without anything having to be generalised from it.
  it("names the write controls for the secret they write", () => {
    renderStep();

    expect(screen.getByLabelText("New client secret")).toBeVisible();
    expect(
      screen.getByRole("button", { name: /new secret expiry/i }),
    ).toBeVisible();
  });

  // Left in state, the plaintext sat in a visible box for the rest of the visit, directly under
  // the sentence saying axonia now holds it.
  it("empties the secret box once the secret has been written", async () => {
    savesSuccessfully();
    renderStep();
    await fillTheRotation();

    await press("Save and check");

    expect(screen.getByLabelText("New client secret")).toHaveValue("");
  });

  // The choice describes the secret that was just written, which the stored statement above now
  // states on its own. Left standing under an empty box it restates an expiry about a secret
  // nobody is writing.
  it("unstates the expiry with it, rather than leaving it under an empty box", async () => {
    savesSuccessfully();
    renderStep();
    await fillTheRotation();

    await press("Save and check");

    expect(
      screen.getByRole("button", { name: /new secret expiry/i }),
    ).toHaveTextContent("Not stated yet");
  });

  // The prefilled client id is a stored fact rather than a gesture, and the connection was just
  // rewritten with it.
  it("keeps the client id, which is not part of the gesture", async () => {
    savesSuccessfully();
    render(
      <CredentialsStep
        connection={ssoConnection({ providerClientId: "cid" })}
      />,
    );
    await user.type(screen.getByLabelText("New client secret"), "s3cr3t");
    await user.type(
      screen.getByLabelText("Issuer URL"),
      "https://acme.okta.example",
    );
    await chooseSecretExpiry(user, "Does not expire");

    await press("Save and check");

    expect(screen.getByLabelText("Client ID")).toHaveValue("cid");
  });

  /**
   * A refusal is a statement about what was typed, so it stops being true the moment that field is
   * typed into again. Written only on a press, all three survived being fixed and stood there
   * contradicting the form until a second press.
   */
  describe("a refusal that has been answered", () => {
    async function refuseEverything() {
      renderStep();
      await press("Save and check");
      expect(screen.getAllByRole("alert")).toHaveLength(4);
    }

    it("goes as soon as its own field is corrected", async () => {
      await refuseEverything();

      await user.type(
        screen.getByLabelText("Issuer URL"),
        "https://acme.okta.example",
      );

      expect(screen.queryByText("Issuer URL is required.")).toBeNull();
      expect(screen.getAllByRole("alert")).toHaveLength(3);
    });

    it("leaves the fields nobody has touched still refused", async () => {
      await refuseEverything();

      await user.type(screen.getByLabelText("New client secret"), "s3cr3t");

      expect(screen.queryByText("A secret is required.")).toBeNull();
      expect(screen.getByText("Client ID is required.")).toBeVisible();
    });

    // The only one that used to clear itself, and only because switching the choice unmounts the
    // date field. Stating the expiry is a change to that field like any other.
    it("goes for the expiry as soon as one is stated", async () => {
      await refuseEverything();

      await chooseSecretExpiry(user, "Does not expire");

      expect(
        screen.queryByText("State whether the secret expires."),
      ).toBeNull();
    });
  });
});
