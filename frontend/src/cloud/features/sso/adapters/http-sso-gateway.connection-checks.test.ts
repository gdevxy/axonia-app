import type { MockInstance } from "vitest";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { httpSsoGateway } from "@/cloud/features/sso/adapters/http-sso-gateway";
import { bodyOf, jsonResponse, urlOf } from "@/test/fetch";

const oidcConnectionWithoutRoutes = {
  id: 1,
  organizationId: "acme",
  protocol: "OIDC",
  displayName: "Acme Okta",
  status: "ENABLED",
  emailDomains: ["acme.example"],
  routedDomains: ["acme.example"],
  keycloakIdpAlias: "acme-okta",
  provider: "GENERIC_OIDC" as const,
  aadTenantId: null,
  health: "HEALTHY" as const,
  healthDetail: null,
  healthCheckedAt: "2026-07-17T00:00:00Z",
  graphConsent: null,
  graphConsentDetail: null,
  graphConsentCheckedAt: null,
  graphConsentUrl: null,
  tenantProvedAt: "2026-08-01T00:00:00Z",
  readiness: "LIVE",
  lastTestOutcome: "PASSED",
  lastTestDetail: null,
  lastTestAt: "2026-08-01T00:00:00Z",
  issuerReachable: true,
  issuerCheckedAt: "2026-07-20T00:00:00Z",
  callbackHandedOver: true,
  samlMetadataUrl: null,
  metadataReachable: null,
  metadataConfirmedAt: null,
  metadataCheckedAt: null,
  providerClientId: null,
  oidcSecretExpiry: "UNKNOWN",
  oidcSecretExpiresAt: null,
  samlTrustRoot: null,
  succession: null,
};

const oidcConnection = {
  ...oidcConnectionWithoutRoutes,
  routes: [
    {
      domain: "acme.example",
      keycloakIdpAlias: "acme-okta",
      lastTestOutcome: "PASSED",
      lastTestDetail: null,
      lastTestAt: "2026-08-01T00:00:00Z",
    },
  ],
};

const samlConnection = {
  id: 2,
  organizationId: "acme",
  protocol: "SAML",
  displayName: "Acme SAML",
  status: "DRAFT",
  emailDomains: ["saml.example"],
  routedDomains: [],
  routes: [],
  keycloakIdpAlias: "acme-saml",
  provider: "GENERIC_SAML" as const,
  aadTenantId: null,
  health: "HEALTHY" as const,
  healthDetail: null,
  healthCheckedAt: "2026-07-17T00:00:00Z",
  graphConsent: null,
  graphConsentDetail: null,
  graphConsentCheckedAt: null,
  graphConsentUrl: null,
  tenantProvedAt: "2026-08-01T00:00:00Z",
  readiness: "NOT_REACHABLE",
  lastTestOutcome: null,
  lastTestDetail: null,
  lastTestAt: null,
  issuerReachable: null,
  issuerCheckedAt: null,
  callbackHandedOver: false,
  samlMetadataUrl: null,
  metadataReachable: null,
  metadataConfirmedAt: null,
  metadataCheckedAt: null,
  providerClientId: null,
  oidcSecretExpiry: "UNKNOWN",
  oidcSecretExpiresAt: null,
  samlTrustRoot: null,
  succession: null,
};

describe("httpSsoGateway connection checks", () => {
  let fetchSpy: MockInstance<typeof fetch>;

  beforeEach(() => {
    fetchSpy = vi.spyOn(globalThis, "fetch");
  });

  afterEach(() => {
    vi.restoreAllMocks();
  });

  describe("verifyConnection", () => {
    it("POSTs to /axonia/sso/connections/{id}/verify and parses the refreshed connection", async () => {
      // given
      fetchSpy.mockResolvedValue(
        jsonResponse({
          ...oidcConnection,
          health: "UNHEALTHY",
          healthDetail: "IdP metadata unreachable",
        }),
      );

      // when
      const actual = await httpSsoGateway.verifyConnection(1);

      // then
      expect(actual.health).toBe("UNHEALTHY");
      const [url, init] = fetchSpy.mock.calls[0] ?? [];
      expect(urlOf(url)).toContain("/axonia/sso/connections/1/verify");
      expect(init?.method).toBe("POST");
    });
  });

  describe("checkGraphConsent", () => {
    it("POSTs to /axonia/sso/connections/{id}/graph-consent/check without a Content-Type header and parses the refreshed connection", async () => {
      // given
      fetchSpy.mockResolvedValue(
        jsonResponse({
          ...oidcConnection,
          provider: "ENTRA",
          graphConsent: "GRANTED",
          graphConsentCheckedAt: "2026-08-08T12:00:00Z",
        }),
      );

      // when
      const actual = await httpSsoGateway.checkGraphConsent(7);

      // then
      expect(actual.graphConsent).toBe("GRANTED");
      const [url, init] = fetchSpy.mock.calls[0] ?? [];
      expect(urlOf(url)).toContain(
        "/axonia/sso/connections/7/graph-consent/check",
      );
      expect(init?.method).toBe("POST");
      // A doubled-up call-site Content-Type reads "application/json, application/json".
      expect(new Headers(init?.headers).get("Content-Type")).toBe(
        "application/json",
      );
    });
  });

  describe("checkIssuer", () => {
    it("POSTs to /axonia/sso/connections/{id}/check-issuer and parses the refreshed connection", async () => {
      // given
      fetchSpy.mockResolvedValue(
        jsonResponse({
          ...oidcConnection,
          issuerReachable: false,
          issuerCheckedAt: "2026-09-05T09:00:00Z",
        }),
      );

      // when
      const actual = await httpSsoGateway.checkIssuer(1);

      // then
      expect(actual.issuerReachable).toBe(false);
      const [url, init] = fetchSpy.mock.calls[0] ?? [];
      expect(urlOf(url)).toContain("/axonia/sso/connections/1/check-issuer");
      expect(init?.method).toBe("POST");
      // A doubled-up call-site Content-Type reads "application/json, application/json".
      expect(new Headers(init?.headers).get("Content-Type")).toBe(
        "application/json",
      );
    });

    // null and false are different answers, and the whole walk rests on telling them apart.
    it("keeps a connection nobody has asked about at null rather than false", async () => {
      // given
      fetchSpy.mockResolvedValue(jsonResponse(samlConnection));

      // when
      const actual = await httpSsoGateway.checkIssuer(2);

      // then
      expect(actual.issuerReachable).toBeNull();
    });
  });

  describe("mintTestTicket", () => {
    it("POSTs the alias to /axonia/sso/connections/{id}/test-ticket and parses the minted ticket", async () => {
      // given
      fetchSpy.mockResolvedValue(
        jsonResponse(
          { ticket: "axt_0123456789", expiresAt: "2026-09-05T10:30:00Z" },
          201,
        ),
      );

      // when
      const actual = await httpSsoGateway.mintTestTicket(
        3,
        "acme-okta--acme-corp",
      );

      // then
      expect(actual).toEqual({
        ticket: "axt_0123456789",
        expiresAt: "2026-09-05T10:30:00Z",
      });
      const [url, init] = fetchSpy.mock.calls[0] ?? [];
      expect(urlOf(url)).toContain("/axonia/sso/connections/3/test-ticket");
      expect(init?.method).toBe("POST");
      expect(new Headers(init?.headers).get("Content-Type")).toBe(
        "application/json",
      );
      // The alias names the route under test, and it is the whole body: the base alias is what
      // the backend assumes when nothing is sent, so a derived one has to be spelled out.
      expect(bodyOf(fetchSpy)).toEqual({ alias: "acme-okta--acme-corp" });
    });

    it("refuses a body that carries no ticket rather than handing back a link to nowhere", async () => {
      // given
      fetchSpy.mockResolvedValue(
        jsonResponse({ expiresAt: "2026-09-05T10:30:00Z" }, 201),
      );

      // when / then
      await expect(
        httpSsoGateway.mintTestTicket(3, "acme-okta"),
      ).rejects.toThrow();
    });
  });

  describe("edge cases", () => {
    it("parses a SAML connection correctly", async () => {
      // given
      fetchSpy.mockResolvedValue(jsonResponse([samlConnection]));

      // when
      const actual = await httpSsoGateway.listConnections();

      // then
      expect(actual[0]?.protocol).toBe("SAML");
      expect(actual[0]?.status).toBe("DRAFT");
    });

    // Deliberately not defaulted, like `routedDomains`: a default would draw every routed domain
    // as unproved on every connection at once the day a backend without the field serves it.
    it("refuses a connection that carries no routes rather than drawing every domain unproved", async () => {
      // given
      fetchSpy.mockResolvedValue(jsonResponse([oidcConnectionWithoutRoutes]));

      // when / then
      await expect(httpSsoGateway.listConnections()).rejects.toThrow();
    });
  });
});
