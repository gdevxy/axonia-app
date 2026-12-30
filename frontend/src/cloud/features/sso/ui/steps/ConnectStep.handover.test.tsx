import { render, screen } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { useSpMetadata } from "@/cloud/features/sso/api/use-sso-connections";
import {
  useParseSamlMetadata,
  useUpdateSsoConnection,
} from "@/cloud/features/sso/api/use-sso-mutations";
import { ssoConnection } from "@/cloud/features/sso/domain/sso-connection.test-helpers";
import { ConnectStep } from "@/cloud/features/sso/ui/steps/ConnectStep";
import { usePermissions } from "@/features/admin/api/use-permissions";
import { permissionState } from "@/test/permissions";

// Split out of ConnectStep.test.tsx, which is already at the 300-line cap: the three grounds the
// handover verdict can rest on, and above all the middle one, which used to be drawn green.
//
// The mock scaffolding is restated rather than imported. `vi.mock` is hoisted above the imports and
// has to be declared in the file that needs it.

vi.mock("@/cloud/features/sso/api/use-sso-mutations", () => ({
  useUpdateSsoConnection: vi.fn(),
  useParseSamlMetadata: vi.fn(),
}));

vi.mock("@/cloud/features/sso/api/use-sso-connections", () => ({
  useSpMetadata: vi.fn(),
}));

vi.mock("@/features/admin/api/use-permissions", () => ({
  usePermissions: vi.fn(),
}));

const SAVED_NOT_PROVED = "Metadata saved, registration not proved";
const READ_NOT_PROVED = "Registration not proved";
const PROVED = "Registration proved";

beforeEach(() => {
  vi.clearAllMocks();
  vi.mocked(usePermissions).mockReturnValue(permissionState(() => true));
  vi.mocked(useSpMetadata).mockReturnValue({
    data: {
      entityId: "https://id.axonia.dev/realms/axonia",
      metadataUrl:
        "https://id.axonia.dev/realms/axonia/protocol/saml/descriptor",
    },
  } as never);
  vi.mocked(useUpdateSsoConnection).mockReturnValue({
    mutate: vi.fn(),
    isPending: false,
  } as never);
  vi.mocked(useParseSamlMetadata).mockReturnValue({
    mutate: vi.fn(),
    isPending: false,
  } as never);
});

describe("ConnectStep, what the SAML handover verdict rests on", () => {
  it("says nothing has come back before a document has", () => {
    render(
      <ConnectStep
        connection={ssoConnection({
          protocol: "SAML",
          callbackHandedOver: false,
          lastTestOutcome: null,
        })}
      />,
    );

    expect(screen.getByText("No metadata yet")).toBeVisible();
  });

  /**
   * The defect this ladder exists for. A parsed document was drawn green whether or not anybody
   * had ever signed in through it, so the step showed a tick beside a page header reading "Not
   * tested yet" - a green mark for something never proved, which is the one claim this walk is
   * built not to make.
   */
  it("holds a parsed document short of green until a sign-in has gone through it", () => {
    render(
      <ConnectStep
        connection={ssoConnection({
          protocol: "SAML",
          callbackHandedOver: true,
          lastTestOutcome: null,
        })}
      />,
    );

    const chip = screen.getByText(SAVED_NOT_PROVED);
    expect(chip).toBeVisible();
    expect(chip.className).toContain("text-warning");
    expect(screen.queryByText(PROVED)).not.toBeInTheDocument();
  });

  it("keeps a document short of green while the one test it had failed", () => {
    render(
      <ConnectStep
        connection={ssoConnection({
          protocol: "SAML",
          callbackHandedOver: true,
          lastTestOutcome: "FAILED",
        })}
      />,
    );

    expect(screen.getByText(SAVED_NOT_PROVED).className).toContain(
      "text-warning",
    );
  });

  // A real identity came back through this document, which is the first evidence in the walk that
  // anybody can actually get in.
  it("calls the registration proved once a sign-in has come back through it", () => {
    render(
      <ConnectStep
        connection={ssoConnection({
          protocol: "SAML",
          callbackHandedOver: true,
          lastTestOutcome: "PASSED",
        })}
      />,
    );

    const chip = screen.getByText(PROVED);
    expect(chip).toBeVisible();
    expect(chip.className).toContain("text-success");
  });

  // The step used to explain itself by pointing at a step SAML no longer has.
  it("names no Credentials step, which a SAML connection does not have", () => {
    render(
      <ConnectStep
        connection={ssoConnection({
          protocol: "SAML",
          callbackHandedOver: true,
        })}
      />,
    );

    expect(screen.queryByText(/Credentials step/i)).not.toBeInTheDocument();
  });

  /**
   * The reported defect, at the surface that showed it. An Entra SAML connection derives its
   * metadata address from the application ID typed in the create dialog, so axonia has a parsed
   * document seconds after the row exists, having observed nothing about the enterprise
   * application. The verdict names the registration and nothing else: the panel beside it draws a
   * verdict about the address, and two chips reporting one fetch is the pair that was pulled apart
   * when the URL verdict left this step.
   */
  it("names no metadata where the panel beside it reports the address itself", () => {
    render(
      <ConnectStep
        connection={ssoConnection({
          protocol: "SAML",
          provider: "ENTRA",
          callbackHandedOver: true,
          lastTestOutcome: null,
        })}
      />,
    );

    const chip = screen.getByText(READ_NOT_PROVED);
    expect(chip).toBeVisible();
    expect(chip.className).toContain("text-warning");
    expect(screen.queryByText(SAVED_NOT_PROVED)).not.toBeInTheDocument();
  });

  // One label for both protocols, because there is one fact underneath it: an identity provider
  // refuses an unregistered reply URL, so a sign-in coming back is the same evidence either way.
  it("names the proved ground the same way on OIDC", () => {
    render(
      <ConnectStep
        connection={ssoConnection({
          protocol: "OIDC",
          callbackHandedOver: true,
          lastTestOutcome: "PASSED",
        })}
      />,
    );

    expect(screen.getByText(PROVED).className).toContain("text-success");
  });
});
