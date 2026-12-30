import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import {
  useEmailDomainClaims,
  useVerifyEmailDomain,
} from "@/cloud/features/sso/api/use-email-domain-claims";
import { useSsoConnections } from "@/cloud/features/sso/api/use-sso-connections";
import { useVerifyDomainViaDirectory } from "@/cloud/features/sso/api/use-verify-domain-via-directory";
import type { EmailDomainClaim } from "@/cloud/features/sso/domain/email-domain-claim";
import type { SsoConnection } from "@/cloud/features/sso/domain/sso-connection";
import { ssoConnection } from "@/cloud/features/sso/domain/sso-connection.test-helpers";
import { DomainsBlock } from "@/cloud/features/sso/ui/steps/DomainsBlock";
import { usePermissions } from "@/features/admin/api/use-permissions";
import { permissionState } from "@/test/permissions";

const dnsMutate = vi.fn();
const directoryMutate = vi.fn();
const declareMutate = vi.fn();

vi.mock("@/cloud/features/sso/api/use-email-domain-claims", () => ({
  useEmailDomainClaims: vi.fn(),
  useClaimEmailDomain: () => ({ mutate: vi.fn(), isPending: false }),
  useVerifyEmailDomain: vi.fn(),
  useRevokeEmailDomainClaim: () => ({ mutate: vi.fn(), isPending: false }),
}));

vi.mock("@/cloud/features/sso/api/use-verify-domain-via-directory", () => ({
  useVerifyDomainViaDirectory: vi.fn(),
}));

vi.mock("@/cloud/features/sso/api/use-sso-connections", () => ({
  useSsoConnections: vi.fn(),
  useSpMetadata: () => ({ data: undefined }),
}));

vi.mock("@/cloud/features/sso/api/use-sso-mutations", () => ({
  useUpdateConnectionDetails: () => ({
    mutate: declareMutate,
    isPending: false,
  }),
}));

vi.mock("@/features/admin/api/use-permissions", () => ({
  usePermissions: vi.fn(),
}));

vi.mock("@/cloud/features/sso/api/use-connection-test", () => ({
  useMintTestTicket: () => ({ mutate: vi.fn(), isPending: false }),
}));

/** What a check hands back, which is the only thing standing between a proof and a declaration. */
type Checked = { onSuccess: (r: { verified: boolean }) => void };

function claim(overrides: Partial<EmailDomainClaim> = {}): EmailDomainClaim {
  return {
    domain: "acme.example",
    recordName: "_axonia-verification.acme.example",
    recordValue: "axonia-domain-verification=0123456789abcdef",
    verifiedAt: null,
    proofMethod: null,
    ...overrides,
  };
}

function given(claims: EmailDomainClaim[], connections: SsoConnection[] = []) {
  vi.mocked(useEmailDomainClaims).mockReturnValue({
    data: claims,
    isPending: false,
  } as never);
  vi.mocked(useSsoConnections).mockReturnValue({
    data: connections,
  } as never);
}

/** A connection whose directory a real sign-in proved, which is what opens the Microsoft proof. */
const voucher = ssoConnection({
  provider: "ENTRA",
  protocol: "OIDC",
  tenantProvedAt: "2026-08-01T00:00:00Z",
  routedDomains: [],
});

function found(verified: boolean) {
  return (_domain: string, handlers: Checked) => {
    handlers.onSuccess({ verified });
  };
}

let user: ReturnType<typeof userEvent.setup>;

beforeEach(() => {
  vi.clearAllMocks();
  user = userEvent.setup({ delay: null });
  vi.mocked(usePermissions).mockReturnValue(permissionState(() => true));
  vi.mocked(useVerifyEmailDomain).mockReturnValue({
    mutate: dnsMutate,
    isPending: false,
  } as never);
  vi.mocked(useVerifyDomainViaDirectory).mockReturnValue({
    mutate: directoryMutate,
    isPending: false,
  } as never);
});

/**
 * Proving a domain from inside a connection's own step declares it there, so the walk is one act
 * rather than two. The row's declaration action stays where it is for every domain proved
 * elsewhere; what this file measures is only the case where the console already knows the answer.
 */
describe("DomainsBlock - a domain proved here routes here", () => {
  it("declares a domain the moment its record is found", async () => {
    const connection = ssoConnection({ id: 1, emailDomains: [] });
    given([claim()]);
    dnsMutate.mockImplementation(found(true));

    render(<DomainsBlock connection={connection} testsHere />);
    await user.click(screen.getByRole("button", { name: "Check DNS" }));

    expect(declareMutate).toHaveBeenCalledWith(
      {
        id: 1,
        body: {
          displayName: connection.displayName,
          emailDomains: ["acme.example"],
        },
      },
      expect.any(Object),
    );
  });

  it("declares a domain Microsoft vouched for", async () => {
    const connection = ssoConnection({
      id: 1,
      provider: "ENTRA",
      protocol: "OIDC",
      emailDomains: [],
      tenantProvedAt: "2026-08-01T00:00:00Z",
    });
    given([claim({ domain: "acme.onmicrosoft.com" })], [voucher]);
    directoryMutate.mockImplementation(found(true));

    render(<DomainsBlock connection={connection} testsHere />);
    await user.click(
      screen.getByRole("button", { name: "Verify through Microsoft" }),
    );

    expect(declareMutate).toHaveBeenCalledWith(
      {
        id: 1,
        body: {
          displayName: connection.displayName,
          emailDomains: ["acme.onmicrosoft.com"],
        },
      },
      expect.any(Object),
    );
  });

  // The refusal is the whole of the answer here. A declaration written beside it would tell the
  // connection to route a domain the Organization has not proved, which Keycloak is never told
  // about, so the row would read as settled while nothing had changed.
  it("declares nothing when no record is found", async () => {
    given([claim()]);
    dnsMutate.mockImplementation(found(false));

    render(
      <DomainsBlock
        connection={ssoConnection({ id: 1, emailDomains: [] })}
        testsHere
      />,
    );
    await user.click(screen.getByRole("button", { name: "Check DNS" }));

    expect(declareMutate).not.toHaveBeenCalled();
    expect(screen.getByRole("status")).toBeVisible();
  });

  /**
   * An OIDC connection's second domain needs a registration of its own, and creating one means
   * copying a client secret Keycloak answers with a mask. The write would be refused, so declaring
   * on its behalf would turn a proof that worked into an error nobody asked for. The sentence
   * standing above the list is the better answer, and it is already there.
   */
  it("declares nothing on an OIDC connection that already routes one", async () => {
    given([claim({ domain: "acme.corp" }), claim()]);
    dnsMutate.mockImplementation(found(true));

    render(
      <DomainsBlock
        connection={ssoConnection({
          id: 1,
          protocol: "OIDC",
          emailDomains: ["acme.corp"],
        })}
        testsHere
      />,
    );
    await user.click(screen.getAllByRole("button", { name: "Check DNS" })[0]!);

    expect(declareMutate).not.toHaveBeenCalled();
  });

  // Re-running the check on a domain already declared is an ordinary thing to do, and the write
  // replaces the whole list rather than patching it, so a second declaration would send the domain
  // twice.
  it("declares nothing twice for a domain it already declares", async () => {
    given([claim()]);
    dnsMutate.mockImplementation(found(true));

    render(
      <DomainsBlock
        connection={ssoConnection({
          id: 1,
          protocol: "SAML",
          emailDomains: ["acme.example"],
        })}
        testsHere
      />,
    );
    await user.click(screen.getByRole("button", { name: "Check DNS" }));

    expect(declareMutate).not.toHaveBeenCalled();
  });
});
