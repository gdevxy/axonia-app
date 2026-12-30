import { render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";

import { ssoConnection } from "@/cloud/features/sso/domain/sso-connection.test-helpers";
import { DerivedMetadataPanel } from "@/cloud/features/sso/ui/steps/DerivedMetadataPanel";

vi.mock("@/features/admin/api/use-permissions", () => ({
  usePermissions: () => ({ can: () => true, isLoading: false }),
}));

vi.mock("@/cloud/features/sso/api/use-sso-mutations", () => ({
  useUpdateSsoConnection: () => ({ mutate: vi.fn(), isPending: false }),
  useParseSamlMetadata: () => ({ mutate: vi.fn(), isPending: false }),
}));

const PASTE_BOX = { name: "IdP metadata XML" };

const URL =
  "https://login.microsoftonline.com/1f3c/federationmetadata/2007-06/federationmetadata.xml";

describe("DerivedMetadataPanel", () => {
  it("hands over the address axonia reads, and what asking it found", () => {
    render(
      <DerivedMetadataPanel
        connection={ssoConnection({
          protocol: "SAML",
          provider: "ENTRA",
          samlMetadataUrl: URL,
          metadataReachable: true,
          metadataConfirmedAt: "2026-09-01T00:00:00Z",
        })}
      />,
    );

    expect(screen.getByText(URL)).toBeVisible();
    expect(screen.getByText("Metadata URL verified")).toBeVisible();
  });

  /**
   * The address answered, so `resolvedInto` keeps it and resolves the document as
   * `document.orElse(pasted)`: anything pasted here is parsed, previewed, saved, reported
   * successful and dropped. A box that does nothing is worse than no box.
   */
  it("offers no paste box on an address that has answered", () => {
    render(
      <DerivedMetadataPanel
        connection={ssoConnection({
          protocol: "SAML",
          provider: "ENTRA",
          samlMetadataUrl: URL,
          metadataReachable: true,
          metadataConfirmedAt: "2026-09-01T00:00:00Z",
        })}
      />,
    );

    expect(screen.queryByRole("textbox", PASTE_BOX)).not.toBeInTheDocument();
  });

  /**
   * The one state where a paste is not discarded, and where it is the only way out: an address
   * that has never answered leaves the connection a DRAFT, and a DRAFT signs nobody in.
   */
  it("offers the paste box on an address that has never answered, and names its cost", () => {
    render(
      <DerivedMetadataPanel
        connection={ssoConnection({
          protocol: "SAML",
          provider: "ENTRA",
          samlMetadataUrl: URL,
          metadataReachable: false,
          metadataConfirmedAt: null,
          metadataCheckedAt: "2026-09-01T00:00:00Z",
        })}
      />,
    );

    expect(screen.getByRole("textbox", PASTE_BOX)).toBeVisible();
    expect(
      screen.getByText(/signing certificate is then frozen/i),
    ).toBeVisible();
    expect(
      screen.getByText(/proved through the Microsoft directory/i),
    ).toBeVisible();
  });

  /**
   * A derived address is built from the directory ID and the application ID, and a connection
   * missing either has no address at all. Drawing an empty copy field there would offer a value to
   * paste into a provider that is not a value.
   */
  it("says the address is not built yet rather than offering an empty one", () => {
    render(
      <DerivedMetadataPanel
        connection={ssoConnection({
          protocol: "SAML",
          provider: "ENTRA",
          samlMetadataUrl: null,
        })}
      />,
    );

    expect(screen.getByText(/is built once the directory ID/i)).toBeVisible();
    expect(
      screen.queryByRole("button", { name: /copy/i }),
    ).not.toBeInTheDocument();
    // Nothing has ever answered, so the fallback is the only way to broker anything at all.
    expect(screen.getByRole("textbox", PASTE_BOX)).toBeVisible();
  });
});
