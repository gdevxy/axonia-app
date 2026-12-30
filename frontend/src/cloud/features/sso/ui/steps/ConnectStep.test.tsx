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

const updateMutate = vi.fn();
const parseMutate = vi.fn();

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

// The Domains block has a file of its own (ConnectStep.domains.test.tsx); here it would only add
// five hooks to mock and push this file past the line cap.
vi.mock("@/cloud/features/sso/ui/steps/DomainsBlock", () => ({
  DomainsBlock: () => null,
}));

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
    mutate: updateMutate,
    isPending: false,
  } as never);
  vi.mocked(useParseSamlMetadata).mockReturnValue({
    mutate: parseMutate,
    isPending: false,
  } as never);
});

describe("ConnectStep, on OIDC", () => {
  it("hands over the one address a broker connection needs", () => {
    render(
      <ConnectStep
        connection={ssoConnection({
          protocol: "OIDC",
          keycloakIdpAlias: "acme-okta",
        })}
      />,
    );

    expect(
      screen.getByText(
        "https://id.axonia.dev/realms/axonia/broker/acme-okta/endpoint",
      ),
    ).toBeVisible();
    expect(
      screen.queryByText("Entity ID (Identifier)"),
    ).not.toBeInTheDocument();
  });

  // The single most important sentence in this walk. Every other tick means axonia checked
  // something; this one means an administrator said so, and the copy has to be the difference.
  /**
   * The two grounds must not read the same. Before a test the tick is an administrator's word;
   * after one it is a sign-in an identity provider would have refused had the redirect URI been
   * missing, and calling that "recorded, not verified" understates what axonia holds.
   */
  it("calls the redirect URI registered once a sign-in has come back", () => {
    render(
      <ConnectStep
        connection={ssoConnection({
          protocol: "OIDC",
          callbackHandedOver: true,
          lastTestOutcome: "PASSED",
        })}
      />,
    );

    expect(screen.getByText("Registration proved")).toBeVisible();
    expect(
      screen.queryByText("Recorded, not verified"),
    ).not.toBeInTheDocument();
  });

  // The one row shape that can still reach this: acknowledged while the button existed, and no
  // passing test since. Nothing writes that fact any more, and the chip must not upgrade it.
  it("never presents an old acknowledgement as something axonia verified", () => {
    render(
      <ConnectStep
        connection={ssoConnection({
          protocol: "OIDC",
          callbackHandedOver: true,
          lastTestOutcome: null,
        })}
      />,
    );

    expect(screen.getByText("Recorded, not verified")).toBeVisible();
    expect(screen.queryByText("Registered")).not.toBeInTheDocument();
  });

  // OIDC asks for nothing back, so the step is the addresses and the chip: no second panel, and
  // above all no button. One recording an administrator's word about work axonia cannot observe
  // bought a tick and no knowledge, one step before the test that settles the same fact for real.
  it("asks an OIDC administrator to register the address, and to press nothing", () => {
    render(
      <ConnectStep
        connection={ssoConnection({
          protocol: "OIDC",
          callbackHandedOver: false,
        })}
      />,
    );

    expect(screen.getByText("Not registered yet")).toBeVisible();
    expect(screen.queryAllByRole("button")).toHaveLength(1);
    expect(
      screen.getByRole("button", { name: "Copy the redirect URI" }),
    ).toBeVisible();
    expect(
      screen.queryByText(/confirm it was registered/i),
    ).not.toBeInTheDocument();
  });

  it("shows an administrator who may not write the same OIDC step", () => {
    vi.mocked(usePermissions).mockReturnValue(permissionState(() => false));

    render(<ConnectStep connection={ssoConnection({ protocol: "OIDC" })} />);

    expect(screen.getByText("Redirect URI")).toBeVisible();
  });

  it("shows no address it has not read yet rather than a wrong one", () => {
    vi.mocked(useSpMetadata).mockReturnValue({ data: undefined } as never);

    render(<ConnectStep connection={ssoConnection({ protocol: "SAML" })} />);

    expect(screen.getByText("Loading addresses…")).toBeVisible();
    expect(
      screen.queryByText("Entity ID (Identifier)"),
    ).not.toBeInTheDocument();
  });
});

/** Every console path drawn on the step, in the order the step draws them. */
function paths(): string[][] {
  return screen
    .queryAllByRole("list", {
      name: "Where to find this in the provider console",
    })
    .map((list) =>
      [...list.querySelectorAll("li")].map((step) => step.textContent ?? ""),
    );
}

/** The single path on a step that draws exactly one. */
function pathOnScreen(): string[] {
  const [only] = paths();
  return only ?? [];
}

describe("ConnectStep, naming the provider's own console", () => {
  it("sends an Entra OIDC administrator to App registrations", () => {
    render(
      <ConnectStep
        connection={ssoConnection({ provider: "ENTRA", protocol: "OIDC" })}
      />,
    );

    expect(pathOnScreen()).toEqual([
      "Entra portal",
      "App registrations",
      "Authentication",
      "Redirect URIs",
    ]);
  });

  // Two paths on one screen, and they differ from the third segment on: the document is
  // downloaded from a card the addresses are not typed into, so asserting on either alone would
  // pass while the other named the wrong place.
  /**
   * One path, not two, once the address has answered, and that is a defect fix rather than a loss.
   *
   * The second path led to Federation Metadata XML, for a box that cannot work on such a
   * connection: `SamlMetadataUrlSource.resolvedInto` resolves the document as
   * `document.orElse(pasted)`, so where the derived address answers, a paste is parsed, previewed,
   * saved, reported successful, and discarded. Sending somebody to fetch a document for that is
   * worse than not offering it. An address that has never answered keeps both, which
   * `DerivedMetadataPanel` owns.
   */
  it("names the one Entra place a value actually goes", () => {
    render(
      <ConnectStep
        connection={ssoConnection({
          provider: "ENTRA",
          protocol: "SAML",
          samlMetadataUrl: "https://login.microsoftonline.com/1f3c/meta.xml",
          metadataReachable: true,
          metadataConfirmedAt: "2026-09-01T00:00:00Z",
        })}
      />,
    );

    expect(paths()).toEqual([
      [
        "Entra portal",
        "Enterprise applications",
        "Single sign-on",
        "Basic SAML Configuration",
      ],
    ]);
    expect(
      screen.queryByRole("textbox", { name: "IdP metadata XML" }),
    ).not.toBeInTheDocument();
  });

  // What replaces it: the address axonia built and reads for itself.
  it("shows the derived address instead of a box that would discard a paste", () => {
    render(
      <ConnectStep
        connection={ssoConnection({
          provider: "ENTRA",
          protocol: "SAML",
          samlMetadataUrl:
            "https://login.microsoftonline.com/1f3c/federationmetadata.xml",
        })}
      />,
    );

    expect(
      screen.getByRole("heading", { name: "What axonia reads back" }),
    ).toBeVisible();
    expect(
      screen.getByText(
        "https://login.microsoftonline.com/1f3c/federationmetadata.xml",
      ),
    ).toBeVisible();
  });

  // The one that matters: axonia knows where the value goes in Entra and nowhere else, and
  // inventing a location for a generic provider would send somebody looking for a blade that
  // does not exist.
  it("says nothing about a portal it does not know", () => {
    render(
      <ConnectStep
        connection={ssoConnection({
          provider: "GENERIC_OIDC",
          protocol: "OIDC",
        })}
      />,
    );

    expect(paths()).toEqual([]);
  });

  // A generic SAML connection hands over the very same addresses, and axonia knows nothing about
  // the console they are typed into. Silence is the only honest answer there.
  it("names no place for the addresses of a provider it does not know", () => {
    render(
      <ConnectStep
        connection={ssoConnection({
          provider: "GENERIC_SAML",
          protocol: "SAML",
        })}
      />,
    );

    expect(screen.getByText("Entity ID (Identifier)")).toBeVisible();
    expect(paths()).toEqual([]);
  });
});
