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
import { confirmRemoval } from "@/cloud/features/sso/ui/domain-claim.test-helpers";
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

/** A routed domain's row carries its own refresh; this file has no client for it to read. */
vi.mock("@/cloud/features/sso/api/use-sso-connection", () => ({
  useRefreshSsoConnection: () => ({ refresh: vi.fn(), isRefreshing: false }),
}));

const mockClaims = vi.mocked(useEmailDomainClaims);
const mockConnections = vi.mocked(useSsoConnections);
const mockPermissions = vi.mocked(usePermissions);

/** The connection the step is being walked for, declaring the domain every case below claims. */
const underSetup = ssoConnection({
  id: 1,
  emailDomains: ["acme.example"],
  routedDomains: [],
});

/**
 * A SAML connection already serving a domain, which is now a state that can take on another.
 *
 * SAML on purpose. A SAML registration carries no masked key, so the credential-less write copies
 * it whole; an OIDC one carries a client secret Keycloak will not read back, and
 * {@link routingOverOidc} below is that case.
 */
const alreadyRouting = ssoConnection({
  id: 1,
  protocol: "SAML",
  provider: "GENERIC_SAML",
  emailDomains: ["acme.example"],
  routedDomains: ["acme.example"],
});

/** The same connection reached over OIDC, whose stored client secret cannot be copied. */
const routingOverOidc = ssoConnection({
  id: 1,
  protocol: "OIDC",
  emailDomains: ["acme.example"],
  routedDomains: ["acme.example"],
});

/** A connection declaring nothing at all, whose first domain takes the base alias. */
const declaringNothing = ssoConnection({
  id: 1,
  emailDomains: [],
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

describe("DomainsBlock - declaring a domain on the connection", () => {
  /**
   * The half of routing the connection owns, and the one nothing in the console had. Proving a
   * domain stamps a claim against the Organization; only declaring it on a connection makes that
   * connection route it, and a step that could do the first and not the second could never make
   * anything route at all.
   *
   * {@link declaringNothing} is OIDC, which is the point: a connection's first domain takes the
   * registration it already owns, so nothing is copied and the masked-secret limit below never
   * applies to it.
   */
  it("declares a proved domain on the connection being set up", async () => {
    given([claim({ domain: "acme.corp", verifiedAt: "2026-09-01T10:00:00Z" })]);

    render(<DomainsBlock connection={declaringNothing} testsHere />);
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

  it("takes a declared domain back off the connection", async () => {
    given([claim({ verifiedAt: "2026-09-01T10:00:00Z" })]);

    render(<DomainsBlock connection={underSetup} testsHere />);
    await user.click(screen.getByRole("button", { name: "Stop routing here" }));

    expect(declareMutate).toHaveBeenCalledWith(
      {
        id: 1,
        body: { displayName: underSetup.displayName, emailDomains: [] },
      },
      expect.any(Object),
    );
  });

  // Declaring an unproved domain is accepted and changes nothing an administrator can see, because
  // Keycloak is only ever told about proved names. An action there would read as a broken product.
  it("offers no declaration on a domain nobody has proved", () => {
    given([claim({ domain: "acme.corp" })]);

    render(<DomainsBlock connection={underSetup} testsHere />);

    expect(
      screen.queryByRole("button", { name: "Route through this connection" }),
    ).not.toBeInTheDocument();
  });

  /**
   * Roadmap 0077. This used to assert the opposite, because the backend refused every domain past
   * the first: a second one derives an alias no provider exists under, and the credential-less
   * write could not create one. It can now, by copying the connection's own provider, so the
   * action belongs on every proved row the connection does not already declare.
   *
   * The alternative on offer was a second connection, which is worse than the missing button it
   * replaced: a separate connection carries a different `axonia.connection` marker, so the sibling
   * linking that keeps a renamed member one person cannot fire between the two.
   */
  it("offers a second domain on a connection that already routes one", () => {
    given([
      claim({ verifiedAt: "2026-09-01T10:00:00Z" }),
      claim({ domain: "acme.corp", verifiedAt: "2026-09-01T10:00:00Z" }),
    ]);

    render(<DomainsBlock connection={alreadyRouting} testsHere />);

    expect(
      screen.getByRole("button", { name: "Route through this connection" }),
    ).toBeVisible();
  });

  it("declares the second domain beside the one already declared", async () => {
    given([
      claim({ verifiedAt: "2026-09-01T10:00:00Z" }),
      claim({ domain: "acme.corp", verifiedAt: "2026-09-01T10:00:00Z" }),
    ]);

    render(<DomainsBlock connection={alreadyRouting} testsHere />);
    await user.click(
      screen.getByRole("button", { name: "Route through this connection" }),
    );

    expect(declareMutate).toHaveBeenCalledWith(
      {
        id: 1,
        body: {
          displayName: alreadyRouting.displayName,
          emailDomains: ["acme.example", "acme.corp"],
        },
      },
      expect.anything(),
    );
  });

  /** Nothing states a per-connection limit on a connection that has none. */
  it("states no limit on a SAML connection that already routes one", () => {
    given([claim({ domain: "acme.corp", verifiedAt: "2026-09-01T10:00:00Z" })]);

    render(<DomainsBlock connection={alreadyRouting} testsHere />);

    expect(screen.queryByText(/credentials/i)).not.toBeInTheDocument();
  });

  /**
   * The limit that survives, and the only one left. Keycloak answers a mask rather than the stored
   * client secret and restores it only when written back to the same registration, so the copy that
   * serves a SAML connection would give an OIDC one a registration whose credential is the mask.
   */
  it("offers no second domain on an OIDC connection that already routes one", () => {
    given([
      claim({ verifiedAt: "2026-09-01T10:00:00Z" }),
      claim({ domain: "acme.corp", verifiedAt: "2026-09-01T10:00:00Z" }),
    ]);

    render(<DomainsBlock connection={routingOverOidc} testsHere />);

    expect(
      screen.queryByRole("button", { name: "Route through this connection" }),
    ).not.toBeInTheDocument();
    expect(
      screen.getByText(/needs the connection's credentials/i),
    ).toBeVisible();
  });

  /**
   * A domain the connection declares that the Organization never claimed. Remove used to target
   * the claim alone, an orphan has none, so the write removed nothing and the row was redrawn
   * from the connection's own declarations on every refetch: the domain could be added and never
   * taken off, and it went on holding the base alias while it sat there, which is what made every
   * later domain derive an alias no provider exists under.
   */
  it("takes a declared domain nobody claimed off the connection", async () => {
    given([]);

    render(<DomainsBlock connection={underSetup} testsHere />);
    await user.click(screen.getByRole("button", { name: "Remove" }));
    await user.click(confirmRemoval());

    expect(declareMutate).toHaveBeenCalledWith(
      {
        id: 1,
        body: { displayName: underSetup.displayName, emailDomains: [] },
      },
      expect.any(Object),
    );
  });

  it("still lets a routed domain be taken back off", () => {
    given([claim({ verifiedAt: "2026-09-01T10:00:00Z" })]);

    render(<DomainsBlock connection={alreadyRouting} testsHere />);

    expect(
      screen.getByRole("button", { name: "Stop routing here" }),
    ).toBeVisible();
  });
});
