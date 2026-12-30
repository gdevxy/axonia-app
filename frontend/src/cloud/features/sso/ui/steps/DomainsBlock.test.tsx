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
import type { Handlers } from "@/cloud/features/sso/ui/domain-claim.test-helpers";
import { DomainsBlock } from "@/cloud/features/sso/ui/steps/DomainsBlock";
import { usePermissions } from "@/features/admin/api/use-permissions";
import { permissionState } from "@/test/permissions";

const dnsMutate = vi.fn();
const declareMutate = vi.fn();
const directoryMutate = vi.fn();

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

const mockClaims = vi.mocked(useEmailDomainClaims);
const mockConnections = vi.mocked(useSsoConnections);
const mockPermissions = vi.mocked(usePermissions);

type Checked = Handlers<{ verified: boolean }>;

/** The connection the step is being walked for, declaring the domain every case below claims. */
// Declares nothing of its own, so each case below shows exactly the claims it was given. A
// connection declaring a domain the Organization never claimed is its own case, at the end.
const underSetup = ssoConnection({
  id: 1,
  emailDomains: [],
  routedDomains: [],
});

const voucher = ssoConnection({
  provider: "ENTRA",
  protocol: "OIDC",
  tenantProvedAt: "2026-08-01T00:00:00Z",
  routedDomains: [],
});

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
  mockClaims.mockReturnValue({ data: claims, isPending: false } as never);
  mockConnections.mockReturnValue({ data: connections } as never);
}

let user: ReturnType<typeof userEvent.setup>;

beforeEach(() => {
  vi.clearAllMocks();
  user = userEvent.setup({ delay: null });
  mockPermissions.mockReturnValue(permissionState(() => true));
  vi.mocked(useVerifyEmailDomain).mockReturnValue({
    mutate: dnsMutate,
    isPending: false,
  } as never);
  vi.mocked(useVerifyDomainViaDirectory).mockReturnValue({
    mutate: directoryMutate,
    isPending: false,
  } as never);
});

describe("DomainsBlock", () => {
  it("offers Microsoft's proof for a name whose zone can carry no record", () => {
    given([claim({ domain: "acme.onmicrosoft.com" })], [voucher]);

    render(<DomainsBlock connection={underSetup} testsHere />);

    expect(
      screen.getByRole("button", { name: /verify through microsoft/i }),
    ).toBeVisible();
    expect(
      screen.queryByRole("button", { name: "Check DNS" }),
    ).not.toBeInTheDocument();
  });

  // The whole point of matching on a label boundary. This name is registrable by anybody, the
  // backend refuses it, and its refusal is shaped exactly like an unpropagated TXT record.
  it("keeps Microsoft's proof off a lookalike registered outside the zone", () => {
    given([claim({ domain: "notonmicrosoft.com" })], [voucher]);

    render(<DomainsBlock connection={underSetup} testsHere />);

    expect(
      screen.queryByRole("button", { name: /verify through microsoft/i }),
    ).not.toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Check DNS" })).toBeVisible();
  });

  it("keeps Microsoft's proof off every domain while no directory is proved", () => {
    given(
      [claim({ domain: "acme.onmicrosoft.com" })],
      [
        ssoConnection({
          provider: "ENTRA",
          protocol: "OIDC",
          tenantProvedAt: null,
        }),
      ],
    );

    render(<DomainsBlock connection={underSetup} testsHere />);

    expect(
      screen.queryByRole("button", { name: /verify through microsoft/i }),
    ).not.toBeInTheDocument();
  });

  // The one thing that must not be got wrong: a directory refusal and an unpropagated TXT record
  // are the same bare answer, so the refusal must never be reported as a DNS check.
  it("reports a directory refusal in its own words, never as a DNS check", async () => {
    given([claim({ domain: "acme.onmicrosoft.com" })], [voucher]);
    directoryMutate.mockImplementation((_domain: string, handlers: Checked) => {
      handlers.onSuccess({ verified: false });
    });

    render(<DomainsBlock connection={underSetup} testsHere />);
    await user.click(
      screen.getByRole("button", { name: /verify through microsoft/i }),
    );

    const status = screen.getByRole("status");
    expect(status).toHaveTextContent(/microsoft does not place this domain/i);
    expect(status).not.toHaveTextContent(/DNS/);
    expect(status).not.toHaveTextContent(/not visible yet/);
  });

  // The refusal names what was queried. It used to assert propagation, which the check never
  // establishes: a record published under the wrong name resolves at once and answers exactly as
  // an absent one does, so the old sentence sent an administrator to wait on a live record.
  it("names the record a failed check looked for", async () => {
    given([claim()], [voucher]);
    dnsMutate.mockImplementation((_domain: string, handlers: Checked) => {
      handlers.onSuccess({ verified: false });
    });

    render(<DomainsBlock connection={underSetup} testsHere />);
    await user.click(screen.getByRole("button", { name: "Check DNS" }));

    expect(screen.getByRole("status")).toHaveTextContent(
      "No TXT record at _axonia-verification.acme.example.",
    );
  });

  it("runs the directory proof against the domain of the row it was pressed on", async () => {
    given([claim({ domain: "acme.onmicrosoft.com" })], [voucher]);

    render(<DomainsBlock connection={underSetup} testsHere />);
    await user.click(
      screen.getByRole("button", { name: /verify through microsoft/i }),
    );

    expect(directoryMutate).toHaveBeenCalledWith(
      "acme.onmicrosoft.com",
      expect.anything(),
    );
  });

  it("asks nothing of an administrator who may not write", () => {
    mockPermissions.mockReturnValue(permissionState(() => false));
    given([claim()], [voucher]);

    render(<DomainsBlock connection={underSetup} testsHere />);

    expect(
      screen.queryByRole("button", { name: "Check DNS" }),
    ).not.toBeInTheDocument();
    expect(
      screen.queryByRole("button", { name: "Add domain" }),
    ).not.toBeInTheDocument();
    expect(
      screen.queryByRole("button", { name: "Remove" }),
    ).not.toBeInTheDocument();
  });

  it("surfaces a check that could not be run at all", async () => {
    given([claim()], [voucher]);
    dnsMutate.mockImplementation((_domain: string, handlers: Checked) => {
      handlers.onError(new Error("Too many checks for now."));
    });

    render(<DomainsBlock connection={underSetup} testsHere />);
    await user.click(screen.getByRole("button", { name: "Check DNS" }));

    expect(screen.getByRole("alert")).toHaveTextContent(
      "Too many checks for now.",
    );
  });

  it("says nothing extra when the record is found", async () => {
    given([claim()], [voucher]);
    dnsMutate.mockImplementation((_domain: string, handlers: Checked) => {
      handlers.onSuccess({ verified: true });
    });

    render(<DomainsBlock connection={underSetup} testsHere />);
    await user.click(screen.getByRole("button", { name: "Check DNS" }));

    expect(screen.queryByRole("status")).not.toBeInTheDocument();
  });

  it("shows a loading line while the claims are pending", () => {
    mockClaims.mockReturnValue({ data: undefined, isPending: true } as never);
    mockConnections.mockReturnValue({ data: [] } as never);

    render(<DomainsBlock connection={underSetup} testsHere />);

    expect(screen.getByText(/Loading domains/)).toBeInTheDocument();
  });

  // It must not assert that nothing is routing: an Organization whose connections predate the
  // claim list is still routing from Keycloak's existing configuration at that moment.
  it("states only what it knows while the list is empty", () => {
    given([]);

    render(<DomainsBlock connection={underSetup} testsHere />);

    expect(screen.getByText("No domain is claimed yet.")).toBeInTheDocument();
    expect(screen.queryByText(/routes anyone/)).not.toBeInTheDocument();
  });

  /**
   * A domain the connection declares that the Organization never claimed. The old form wrote the
   * two independently, so this shape exists in the wild; listing only claims left it invisible
   * here while the index marked it "not routing", with nothing anywhere able to take it off.
   */
  it("shows a domain the connection declares but nobody claimed", () => {
    given([], [voucher]);

    render(
      <DomainsBlock
        connection={ssoConnection({ id: 1, emailDomains: ["legacy.example"] })}
        testsHere
      />,
    );

    expect(screen.getByText("legacy.example")).toBeVisible();
    expect(screen.getByText("Not proved")).toBeVisible();
  });
});
