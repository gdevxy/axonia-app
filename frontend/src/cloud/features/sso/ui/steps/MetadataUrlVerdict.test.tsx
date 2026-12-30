import { render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";

import { ssoConnection } from "@/cloud/features/sso/domain/sso-connection.test-helpers";
import { ConnectStep } from "@/cloud/features/sso/ui/steps/ConnectStep";
import { MetadataUrlVerdict } from "@/cloud/features/sso/ui/steps/MetadataUrlVerdict";

// ConnectStep renders MetadataHandback, which reaches for both mutations; nothing here asserts on
// them, so they get inert factories rather than module-scope handles.
vi.mock("@/cloud/features/sso/api/use-sso-mutations", () => ({
  useUpdateSsoConnection: vi.fn(() => ({ mutate: vi.fn(), isPending: false })),
  useParseSamlMetadata: vi.fn(() => ({ mutate: vi.fn(), isPending: false })),
}));

vi.mock("@/cloud/features/sso/api/use-sso-connections", () => ({
  useSpMetadata: vi.fn(() => ({
    data: {
      entityId: "https://id.axonia.dev/realms/axonia",
      metadataUrl:
        "https://id.axonia.dev/realms/axonia/protocol/saml/descriptor",
    },
  })),
}));

vi.mock("@/features/admin/api/use-permissions", () => ({
  usePermissions: vi.fn(() => ({ can: () => true, isLoading: false })),
}));

const URL = "https://idp.example/metadata";

describe("MetadataUrlVerdict", () => {
  // A connection resting on a pasted document has no address that could be verified, so nothing
  // here should invent a verdict for a check that never had anything to run.
  it("says nothing for a connection with no metadata URL", () => {
    const { container } = render(
      <MetadataUrlVerdict
        connection={ssoConnection({
          protocol: "SAML",
          samlMetadataUrl: null,
          metadataReachable: null,
        })}
      />,
    );

    expect(container).toBeEmptyDOMElement();
  });

  // Null means never asked, which is not a verdict and must not be drawn as one.
  it("says nothing for a URL that has never been asked", () => {
    const { container } = render(
      <MetadataUrlVerdict
        connection={ssoConnection({
          protocol: "SAML",
          samlMetadataUrl: URL,
          metadataReachable: null,
        })}
      />,
    );

    expect(container).toBeEmptyDOMElement();
  });

  it("keeps the sentence only on the case whose label leaves something out", () => {
    render(
      <MetadataUrlVerdict
        connection={ssoConnection({
          protocol: "SAML",
          samlMetadataUrl: URL,
          metadataReachable: false,
          metadataConfirmedAt: "2026-09-01T00:00:00Z",
        })}
      />,
    );

    expect(screen.getByText("Metadata URL unreachable")).toBeVisible();
    expect(
      screen.getByText(
        "Sign-in continues on the certificates last fetched from it.",
      ),
    ).toBeVisible();
  });

  // The control it used to carry was gated to DRAFT, and this is drawn only on a live connection
  // now, so the gate could never open. A branch nothing can reach is worse than no branch.
  it("offers no control, on a verdict nothing here can change", () => {
    render(
      <MetadataUrlVerdict
        connection={ssoConnection({
          protocol: "SAML",
          status: "DRAFT",
          samlMetadataUrl: URL,
          metadataReachable: false,
          metadataConfirmedAt: null,
        })}
      />,
    );

    expect(screen.queryByRole("button")).not.toBeInTheDocument();
  });
});

describe("ConnectStep, no longer arguing with itself", () => {
  /**
   * Two verdicts both opening with the word "metadata", both amber on a fresh draft, and neither
   * actionable in the walk read as one fact contradicting itself. The step carries the verdict
   * about the document; the URL belongs to the live connection, where what it decides plays out.
   */
  it("draws one verdict, about the document and not the URL", () => {
    render(
      <ConnectStep
        connection={ssoConnection({
          protocol: "SAML",
          callbackHandedOver: true,
          lastTestOutcome: null,
          samlMetadataUrl: URL,
          metadataReachable: false,
          metadataConfirmedAt: null,
        })}
      />,
    );

    expect(
      screen.getByText("Metadata saved, registration not proved"),
    ).toBeVisible();
    expect(screen.queryByText(/Metadata URL/)).not.toBeInTheDocument();
  });
});
