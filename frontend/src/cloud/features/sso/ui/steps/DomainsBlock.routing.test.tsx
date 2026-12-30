import { render, screen } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { useEmailDomainClaims } from "@/cloud/features/sso/api/use-email-domain-claims";
import { useSsoConnections } from "@/cloud/features/sso/api/use-sso-connections";
import type { EmailDomainClaim } from "@/cloud/features/sso/domain/email-domain-claim";
import type { SsoConnection } from "@/cloud/features/sso/domain/sso-connection";
import { ssoConnection } from "@/cloud/features/sso/domain/sso-connection.test-helpers";
import { DomainsBlock } from "@/cloud/features/sso/ui/steps/DomainsBlock";
import { usePermissions } from "@/features/admin/api/use-permissions";
import { permissionState } from "@/test/permissions";

vi.mock("@/cloud/features/sso/api/use-email-domain-claims", () => ({
  useEmailDomainClaims: vi.fn(),
  useClaimEmailDomain: () => ({ mutate: vi.fn(), isPending: false }),
  useVerifyEmailDomain: () => ({ mutate: vi.fn(), isPending: false }),
  useRevokeEmailDomainClaim: () => ({ mutate: vi.fn(), isPending: false }),
}));

vi.mock("@/cloud/features/sso/api/use-verify-domain-via-directory", () => ({
  useVerifyDomainViaDirectory: () => ({ mutate: vi.fn(), isPending: false }),
}));

vi.mock("@/cloud/features/sso/api/use-sso-connections", () => ({
  useSsoConnections: vi.fn(),
  useSpMetadata: () => ({
    data: {
      entityId: "https://id.axonia.dev/realms/axonia",
      metadataUrl:
        "https://id.axonia.dev/realms/axonia/protocol/saml/descriptor",
    },
  }),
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

/** A routed domain's row carries its own refresh; this file has no client for it to read. */
vi.mock("@/cloud/features/sso/api/use-sso-connection", () => ({
  useRefreshSsoConnection: () => ({ refresh: vi.fn(), isRefreshing: false }),
}));

/** The connection the card is being walked for, declaring the domain every case below claims and routing nothing yet. */
const underSetup = ssoConnection({
  id: 1,
  emailDomains: ["acme.example"],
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

function given(claims: EmailDomainClaim[], connections: SsoConnection[]) {
  vi.mocked(useEmailDomainClaims).mockReturnValue({
    data: claims,
    isPending: false,
  } as never);
  vi.mocked(useSsoConnections).mockReturnValue({
    data: connections,
  } as never);
}

beforeEach(() => {
  vi.clearAllMocks();
  vi.mocked(usePermissions).mockReturnValue(permissionState(() => true));
});

/** Who routes a proved domain, which is a stricter fact than who claimed it. */
describe("DomainsBlock - what routes a proved domain", () => {
  // Proved and routing are two different facts. The claim is proved; no connection is routing it
  // until the next connection write reconciles it.
  it("shows a proved domain that no connection routes as proved and not routing", () => {
    given(
      [
        claim({
          verifiedAt: "2026-09-01T10:00:00Z",
          proofMethod: "MICROSOFT_DIRECTORY",
        }),
      ],
      [voucher],
    );

    render(<DomainsBlock connection={underSetup} testsHere />);

    expect(screen.getByText("Not routing yet")).toBeVisible();
    expect(screen.getByText("Microsoft")).toBeVisible();
  });

  it("shows a domain a connection routes as routing", () => {
    given(
      [claim({ verifiedAt: "2026-09-01T10:00:00Z", proofMethod: "DNS_TXT" })],
      [ssoConnection({ id: 8, routedDomains: ["acme.example"] })],
    );

    render(<DomainsBlock connection={underSetup} testsHere />);

    expect(screen.getByText("Routing sign-in")).toBeVisible();
  });

  // The list and the detail are two queries, and the list is the older one: after a withdrawal it
  // still carries the domain on this very connection, whose fresher detail no longer routes it.
  // Reading the list for the walked connection would print "Routes through" the page it is on, over
  // a route row the detail says is gone.
  it("does not name this connection as the holder while the list is still stale", () => {
    given(
      [claim({ verifiedAt: "2026-09-01T10:00:00Z", proofMethod: "DNS_TXT" })],
      [ssoConnection({ id: 1, displayName: "Acme Okta" })],
    );

    render(<DomainsBlock connection={underSetup} testsHere />);

    expect(screen.getByText("Not routing yet")).toBeVisible();
    expect(screen.queryByText(/routes through/i)).not.toBeInTheDocument();
  });

  // The step is Organization-wide by design, so a domain can be held by a connection other than
  // the one being set up. Naming the holder is what tells the two apart; a bare "routing" would
  // read as "this connection is live for it" and hide the reason it is not.
  it("names the connection that holds a routed domain", () => {
    given(
      [claim({ verifiedAt: "2026-09-01T10:00:00Z", proofMethod: "DNS_TXT" })],
      [
        ssoConnection({ id: 7, displayName: "Acme SAML", routedDomains: [] }),
        ssoConnection({
          id: 8,
          displayName: "Acme Entra",
          routedDomains: ["acme.example"],
        }),
      ],
    );

    render(<DomainsBlock connection={underSetup} testsHere />);

    expect(screen.getByText("Routes through “Acme Entra”.")).toBeVisible();
  });

  // The read schema puts no floor under displayName, so a row written outside the console reaches
  // this with an empty one, and naming it would render the sentence with an empty pair of quotes.
  // The chip is the holder's route's and says what is true; only the sentence goes.
  it("does not name a holder whose display name is empty", () => {
    given(
      [claim({ verifiedAt: "2026-09-01T10:00:00Z", proofMethod: "DNS_TXT" })],
      [
        ssoConnection({
          id: 8,
          displayName: "",
          routedDomains: ["acme.example"],
        }),
      ],
    );

    render(<DomainsBlock connection={underSetup} testsHere />);

    expect(screen.queryByText(/routes through/i)).not.toBeInTheDocument();
    expect(screen.getByText("Routing sign-in")).toBeVisible();
  });

  // Routed here: the body is the route's own, and the sentence that would name the holder would
  // name this very page. The first domain adopts the base alias, so no second address is drawn.
  it("draws this connection's own route on a domain it routes, with no sentence naming itself", () => {
    const routing = ssoConnection({ id: 1, emailDomains: ["acme.example"] });
    given(
      [claim({ verifiedAt: "2026-09-01T10:00:00Z", proofMethod: "DNS_TXT" })],
      [routing],
    );

    render(<DomainsBlock connection={routing} testsHere />);

    expect(screen.getByText("Routing sign-in")).toBeVisible();
    expect(screen.getByRole("button", { name: "Test again" })).toBeVisible();
    expect(screen.queryByText(/routes through/i)).not.toBeInTheDocument();
    expect(screen.queryByText(/for this domain/)).not.toBeInTheDocument();
  });

  // The second domain: its own alias, its own address, and no proof yet.
  it("shows the reply URL of a domain routed through an alias of its own", () => {
    const twoDomains = ssoConnection({
      id: 1,
      protocol: "SAML",
      provider: "GENERIC_SAML",
      emailDomains: ["acme.example", "acme.corp"],
      routedDomains: ["acme.example", "acme.corp"],
      routes: [
        {
          domain: "acme.example",
          keycloakIdpAlias: "acme-okta",
          lastTestOutcome: "PASSED",
          lastTestDetail: null,
          lastTestAt: "2026-08-01T00:00:00Z",
        },
        {
          domain: "acme.corp",
          keycloakIdpAlias: "acme-okta--acme-corp",
          lastTestOutcome: null,
          lastTestDetail: null,
          lastTestAt: null,
        },
      ],
    });
    given(
      [
        claim({ verifiedAt: "2026-09-01T10:00:00Z", proofMethod: "DNS_TXT" }),
        claim({
          domain: "acme.corp",
          verifiedAt: "2026-09-01T10:00:00Z",
          proofMethod: "DNS_TXT",
        }),
      ],
      [twoDomains],
    );

    render(<DomainsBlock connection={twoDomains} testsHere />);

    expect(
      screen.getByText(
        "https://id.axonia.dev/realms/axonia/broker/acme-okta--acme-corp/endpoint",
      ),
    ).toBeVisible();
    expect(screen.getByText("Sign-in not proved")).toBeVisible();
    expect(screen.getByText("Routing sign-in")).toBeVisible();
  });
});
