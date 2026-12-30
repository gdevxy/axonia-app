import { render, screen } from "@testing-library/react";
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
  useUpdateConnectionDetails: () => ({ mutate: vi.fn(), isPending: false }),
}));

vi.mock("@/features/admin/api/use-permissions", () => ({
  usePermissions: vi.fn(),
}));

vi.mock("@/cloud/features/sso/api/use-connection-test", () => ({
  useMintTestTicket: () => ({ mutate: vi.fn(), isPending: false }),
}));

const mockClaims = vi.mocked(useEmailDomainClaims);
const mockConnections = vi.mocked(useSsoConnections);

/** The connection this walk is for: Entra reached over SAML, on a pasted certificate. */
const entraSaml = ssoConnection({
  id: 1,
  provider: "ENTRA",
  protocol: "SAML",
  samlTrustRoot: "PASTED_CERTIFICATE",
  tenantProvedAt: null,
  emailDomains: [],
  routedDomains: [],
});

/** The one shape that can vouch: Entra over OIDC, with a directory already proved. */
const voucher = ssoConnection({
  id: 2,
  provider: "ENTRA",
  protocol: "OIDC",
  tenantProvedAt: "2026-08-01T00:00:00Z",
  routedDomains: [],
});

function claim(domain: string): EmailDomainClaim {
  return {
    domain,
    recordName: `_axonia-verification.${domain}`,
    recordValue: "axonia-domain-verification=0123456789abcdef",
    verifiedAt: null,
    proofMethod: null,
  };
}

function given(claims: EmailDomainClaim[], connections: SsoConnection[]) {
  mockClaims.mockReturnValue({ data: claims, isPending: false } as never);
  mockConnections.mockReturnValue({ data: connections } as never);
}

const SAML_LIMIT = /cannot verify an onmicrosoft\.com domain/i;
const DIRECTORY_BUTTON = /verify through microsoft/i;

beforeEach(() => {
  vi.clearAllMocks();
  vi.mocked(usePermissions).mockReturnValue(permissionState(() => true));
  vi.mocked(useVerifyEmailDomain).mockReturnValue({
    mutate: vi.fn(),
    isPending: false,
  } as never);
  vi.mocked(useVerifyDomainViaDirectory).mockReturnValue({
    mutate: vi.fn(),
    isPending: false,
  } as never);
});

describe("DomainsBlock, walked on Entra over SAML", () => {
  // A regression witness rather than a new rule: `canVouchForDomain` already requires an ENTRA
  // OIDC connection with a proved tenant, so a SAML-only Organization was never offered the
  // action. What was missing is the sentence below, not the hiding.
  //
  // Named for what it holds, not for what it looks like it holds. `canVouchForDomain` is
  // Organization-scoped and never reads the walked connection: this passes because the list holds
  // no voucher, and it would pass for a walked OIDC connection with the same list.
  it("offers no directory proof while no connection in the Organization can vouch", () => {
    given([claim("acme.onmicrosoft.com")], [entraSaml]);

    render(<DomainsBlock connection={entraSaml} testsHere />);

    expect(
      screen.queryByRole("button", { name: DIRECTORY_BUTTON }),
    ).not.toBeInTheDocument();
  });

  // The row already says DNS cannot reach a zone Microsoft operates, and that a passing sign-in
  // test opens the other proof. Neither sentence says the connection being walked is one no such
  // test can ever come through, which is the fact that leaves the domain with no route at all.
  it("says why a Microsoft-issued domain has no route left on this walk", () => {
    given([claim("acme.onmicrosoft.com")], [entraSaml]);

    render(<DomainsBlock connection={entraSaml} testsHere />);

    expect(screen.getByText(SAML_LIMIT)).toBeVisible();
  });

  it("stays silent while another connection can still vouch for the domain", () => {
    given([claim("acme.onmicrosoft.com")], [entraSaml, voucher]);

    render(<DomainsBlock connection={entraSaml} testsHere />);

    expect(screen.queryByText(SAML_LIMIT)).not.toBeInTheDocument();
    expect(
      screen.getByRole("button", { name: DIRECTORY_BUTTON }),
    ).toBeVisible();
  });

  it("stays silent on a domain whose own DNS zone can carry the record", () => {
    given([claim("acme.example")], [entraSaml]);

    render(<DomainsBlock connection={entraSaml} testsHere />);

    expect(screen.queryByText(SAML_LIMIT)).not.toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Check DNS" })).toBeVisible();
  });

  it("stays silent on a connection that is not Entra over SAML", () => {
    given([claim("acme.onmicrosoft.com")], [ssoConnection({ id: 1 })]);

    render(<DomainsBlock connection={ssoConnection({ id: 1 })} testsHere />);

    expect(screen.queryByText(SAML_LIMIT)).not.toBeInTheDocument();
  });

  /**
   * The branch `forecloseDirectoryProof` exists to separate, walked end to end.
   *
   * This connection cannot vouch today either, so a rule collapsed into `!canVouchForDomain` would
   * pass every other test in this file and fail only here. It must keep the sentence that says a
   * passing sign-in test opens the proof, because for this connection one does.
   */
  it("still promises the proof to an Entra OIDC connection awaiting its first test", () => {
    const untested = ssoConnection({
      id: 1,
      provider: "ENTRA",
      protocol: "OIDC",
      tenantProvedAt: null,
      emailDomains: [],
      routedDomains: [],
    });
    given([claim("acme.onmicrosoft.com")], [untested]);

    render(<DomainsBlock connection={untested} testsHere />);

    expect(screen.queryByText(SAML_LIMIT)).not.toBeInTheDocument();
    expect(screen.getByText(/opens the other proof/)).toBeVisible();
  });

  // The mirror of the case above: the same shut proof, and the sentence must not promise a test
  // that changes nothing. These two are the whole distinction, so they are asserted as a pair.
  it("promises no such test on the SAML walk, where none would open it", () => {
    given([claim("acme.onmicrosoft.com")], [entraSaml]);

    render(<DomainsBlock connection={entraSaml} testsHere />);

    expect(screen.getByText(SAML_LIMIT)).toBeVisible();
    expect(screen.queryByText(/opens the other proof/)).not.toBeInTheDocument();
  });

  // A SAML connection on Microsoft's own keys is one sign-in away, exactly like an untested OIDC
  // one: the trust root, not the protocol, decides whether the proof is still reachable.
  it("still promises the proof to an Entra SAML connection on Microsoft's keys", () => {
    const untested = ssoConnection({
      ...entraSaml,
      samlTrustRoot: "DESCRIPTOR_URL",
    });
    given([claim("acme.onmicrosoft.com")], [untested]);

    render(<DomainsBlock connection={untested} testsHere />);

    expect(screen.queryByText(SAML_LIMIT)).not.toBeInTheDocument();
    expect(screen.getByText(/opens the other proof/)).toBeVisible();
  });
});
