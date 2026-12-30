import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { useEmailDomainClaims } from "@/cloud/features/sso/api/use-email-domain-claims";
import type { EmailDomainClaim } from "@/cloud/features/sso/domain/email-domain-claim";
import { ssoConnection } from "@/cloud/features/sso/domain/sso-connection.test-helpers";
import { DomainsStep } from "@/cloud/features/sso/ui/steps/DomainsStep";

// The step that mounts the real Domains block, which is what the block was moved out of the
// Connect card to become: a sign-in cannot pass before a domain routes, so the order the walk asks
// in has to be the order the work depends on.

const declareMutate = vi.fn();

vi.mock("@/features/admin/api/use-permissions", () => ({
  usePermissions: () => ({ can: () => true, isLoading: false }),
}));

vi.mock("@/cloud/features/sso/api/use-sso-connections", () => ({
  useSsoConnections: () => ({ data: [] }),
  useSpMetadata: () => ({
    data: {
      entityId: "https://id.axonia.dev/realms/axonia",
      metadataUrl:
        "https://id.axonia.dev/realms/axonia/protocol/saml/descriptor",
    },
  }),
}));

vi.mock("@/cloud/features/sso/api/use-sso-mutations", () => ({
  useUpdateSsoConnection: () => ({ mutate: vi.fn(), isPending: false }),
  useParseSamlMetadata: () => ({ mutate: vi.fn(), isPending: false }),
  useUpdateConnectionDetails: () => ({
    mutate: declareMutate,
    isPending: false,
  }),
}));

vi.mock("@/cloud/features/sso/api/use-email-domain-claims", () => ({
  useEmailDomainClaims: vi.fn(),
  useClaimEmailDomain: () => ({ mutate: vi.fn(), isPending: false }),
  useVerifyEmailDomain: () => ({ mutate: vi.fn(), isPending: false }),
  useRevokeEmailDomainClaim: () => ({ mutate: vi.fn(), isPending: false }),
}));

vi.mock("@/cloud/features/sso/api/use-verify-domain-via-directory", () => ({
  useVerifyDomainViaDirectory: () => ({ mutate: vi.fn(), isPending: false }),
}));

vi.mock("@/cloud/features/sso/api/use-connection-test", () => ({
  useMintTestTicket: () => ({ mutate: vi.fn(), isPending: false }),
}));

const provedClaim: EmailDomainClaim = {
  domain: "acme.corp",
  recordName: "_axonia-verification.acme.corp",
  recordValue: "axonia-domain-verification=0123456789abcdef",
  verifiedAt: "2026-09-01T10:00:00Z",
  proofMethod: "DNS_TXT",
};

/** An OIDC connection declaring nothing yet, so its first domain takes the base alias. */
const declaringNothing = ssoConnection({
  id: 1,
  protocol: "OIDC",
  emailDomains: [],
  routedDomains: [],
});

let user: ReturnType<typeof userEvent.setup>;

beforeEach(() => {
  vi.clearAllMocks();
  user = userEvent.setup({ delay: null });
  vi.mocked(useEmailDomainClaims).mockReturnValue({
    data: [provedClaim],
    isPending: false,
  } as never);
});

describe("DomainsStep", () => {
  it("carries the Organization's claims under a card of its own", () => {
    render(<DomainsStep connection={declaringNothing} />);

    expect(
      screen.getByRole("heading", { level: 2, name: "Domains" }),
    ).toBeVisible();
    expect(screen.getByText("acme.corp")).toBeVisible();
    // The handover left with the Connect card it belongs to.
    expect(
      screen.queryByRole("heading", {
        name: "Copy into the identity provider",
      }),
    ).not.toBeInTheDocument();
  });

  // A domain is declared where its address is, through the one route that carries no credential.
  it("declares a proved domain through the details route", async () => {
    render(<DomainsStep connection={declaringNothing} />);

    await user.click(
      screen.getByRole("button", { name: "Route through this connection" }),
    );

    expect(declareMutate).toHaveBeenCalledWith(
      {
        id: 1,
        body: {
          displayName: declaringNothing.displayName,
          emailDomains: ["acme.corp"],
        },
      },
      expect.any(Object),
    );
  });

  /**
   * The other half of moving Domains out of Connect. The walk proves sign-ins one step later, one
   * row per route, so a test control here would put one fact under two buttons in the same walk -
   * which is exactly what the connection-level test link and the per-row test link already were.
   */
  it("offers no sign-in test, which the step after this one owns", () => {
    render(
      <DomainsStep
        connection={ssoConnection({
          id: 1,
          emailDomains: ["acme.corp"],
          routedDomains: ["acme.corp"],
        })}
      />,
    );

    expect(screen.getByText("acme.corp")).toBeVisible();
    expect(
      screen.queryByRole("button", { name: /^Test/ }),
    ).not.toBeInTheDocument();
  });
});
