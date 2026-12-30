import type { MockInstance } from "vitest";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { httpSsoGateway } from "@/cloud/features/sso/adapters/http-sso-gateway";
import { jsonResponse, urlOf } from "@/test/fetch";

function voidResponse(status = 204): Response {
  return new Response(null, { status });
}

function methodOf(init: RequestInit | undefined): string {
  return init?.method ?? "GET";
}

function bodyOf(init: RequestInit | undefined): string {
  return typeof init?.body === "string" ? init.body : "";
}

const oidcConnection = {
  id: 1,
  organizationId: "acme",
  protocol: "OIDC",
  displayName: "Acme Okta",
  status: "ENABLED",
  emailDomains: ["acme.example"],
  routedDomains: ["acme.example"],
  routes: [
    {
      domain: "acme.example",
      keycloakIdpAlias: "acme-okta",
      lastTestOutcome: "PASSED",
      lastTestDetail: null,
      lastTestAt: "2026-08-01T00:00:00Z",
    },
  ],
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

const spMetadata = {
  entityId: "https://keycloak/realms/axonia",
  metadataUrl: "https://keycloak/realms/axonia/protocol/saml/descriptor",
};

describe("httpSsoGateway", () => {
  let fetchSpy: MockInstance<typeof fetch>;

  beforeEach(() => {
    fetchSpy = vi.spyOn(globalThis, "fetch");
  });

  afterEach(() => {
    vi.restoreAllMocks();
  });

  describe("listConnections", () => {
    it("fetches /axonia/sso/connections and parses the result", async () => {
      // given
      fetchSpy.mockResolvedValue(jsonResponse([oidcConnection]));

      // when
      const actual = await httpSsoGateway.listConnections();

      // then
      expect(actual[0]?.displayName).toBe("Acme Okta");
      expect(actual[0]?.protocol).toBe("OIDC");
      const [url] = fetchSpy.mock.calls[0] ?? [];
      expect(urlOf(url)).toContain("/axonia/sso/connections");
    });

    it("parses every provider the wire schema can carry", async () => {
      // given - a stored row carries one of five vendors, and a schema that knows fewer of them
      // turns the whole page into a parse failure for every connection created before it. Two of
      // the five have no catalogue tile, but the API still accepts and returns them.
      const stored = [
        "ENTRA",
        "OKTA",
        "GOOGLE",
        "GENERIC_OIDC",
        "GENERIC_SAML",
      ] as const;
      fetchSpy.mockResolvedValue(
        jsonResponse(
          stored.map((provider, index) => ({
            ...oidcConnection,
            id: index + 1,
            provider,
          })),
        ),
      );

      // when
      const actual = await httpSsoGateway.listConnections();

      // then
      expect(actual.map((connection) => connection.provider)).toEqual([
        ...stored,
      ]);
    });

    it("preserves the Entra pairing", async () => {
      // given
      fetchSpy.mockResolvedValue(
        jsonResponse([
          {
            ...oidcConnection,
            displayName: "Acme Entra",
            provider: "ENTRA",
            aadTenantId: "11111111-2222-3333-4444-555555555555",
          },
        ]),
      );

      // when
      const actual = await httpSsoGateway.listConnections();

      // then
      expect(actual[0]?.provider).toBe("ENTRA");
      expect(actual[0]?.aadTenantId).toBe(
        "11111111-2222-3333-4444-555555555555",
      );
    });

    it("rejects when the response is missing required fields", async () => {
      // given
      fetchSpy.mockResolvedValue(jsonResponse([{ id: 1 }]));

      // when / then
      await expect(httpSsoGateway.listConnections()).rejects.toThrow();
    });
  });

  describe("getConnection", () => {
    it("reads one connection", async () => {
      // given
      fetchSpy.mockResolvedValue(jsonResponse({ ...oidcConnection, id: 7 }));

      // when
      const actual = await httpSsoGateway.getConnection(7);

      // then
      expect(actual.id).toBe(7);
      const [url, init] = fetchSpy.mock.calls[0] ?? [];
      expect(urlOf(url)).toContain("/axonia/sso/connections/7");
      expect(methodOf(init)).toBe("GET");
    });
  });

  describe("createConnection", () => {
    it("POSTs to /axonia/sso/connections and parses the result", async () => {
      // given
      fetchSpy.mockResolvedValue(jsonResponse(oidcConnection, 201));
      const body = {
        protocol: "OIDC" as const,
        displayName: "Acme Okta",
        emailDomains: ["acme.example"],
        provider: "GENERIC_OIDC" as const,
        providerConfig: {
          oidc: {
            issuer: "https://okta.example",
            clientId: "client-1",
            clientSecret: "secret",
          },
        },
      };

      // when
      const actual = await httpSsoGateway.createConnection(body);

      // then
      expect(actual.id).toBe(1);
      const [url, init] = fetchSpy.mock.calls[0] ?? [];
      expect(urlOf(url)).toContain("/axonia/sso/connections");
      expect(methodOf(init)).toBe("POST");
      expect(bodyOf(init)).toContain("Acme Okta");
    });
  });

  describe("updateConnection", () => {
    it("PUTs to /axonia/sso/connections/{id} and parses the result", async () => {
      // given
      fetchSpy.mockResolvedValue(
        jsonResponse({ ...oidcConnection, displayName: "Acme Okta v2" }),
      );
      const body = {
        displayName: "Acme Okta v2",
        emailDomains: ["acme.example"],
        provider: "GENERIC_OIDC" as const,
        providerConfig: {
          oidc: {
            issuer: "https://okta.example",
            clientId: "client-1",
            clientSecret: "secret",
          },
        },
      };

      // when
      const actual = await httpSsoGateway.updateConnection(1, body);

      // then
      expect(actual.displayName).toBe("Acme Okta v2");
      const [url, init] = fetchSpy.mock.calls[0] ?? [];
      expect(urlOf(url)).toContain("/axonia/sso/connections/1");
      expect(methodOf(init)).toBe("PUT");
    });
  });

  describe("updateConnectionDetails", () => {
    // The route that carries no credential. Its body is asserted key by key, because a
    // providerConfig reaching it would be the console replacing a stored secret with nothing.
    it("PUTs only the name and the domains to the details route", async () => {
      // given
      fetchSpy.mockResolvedValue(
        jsonResponse({ ...oidcConnection, displayName: "Acme Okta v2" }),
      );

      // when
      const actual = await httpSsoGateway.updateConnectionDetails(1, {
        displayName: "Acme Okta v2",
        emailDomains: ["acme.example"],
      });

      // then
      expect(actual.displayName).toBe("Acme Okta v2");
      const [url, init] = fetchSpy.mock.calls[0] ?? [];
      expect(urlOf(url)).toContain("/axonia/sso/connections/1/details");
      expect(methodOf(init)).toBe("PUT");
      expect(JSON.parse(bodyOf(init))).toEqual({
        displayName: "Acme Okta v2",
        emailDomains: ["acme.example"],
      });
    });
  });

  describe("deleteConnection", () => {
    it("DELETEs /axonia/sso/connections/{id}", async () => {
      // given
      fetchSpy.mockResolvedValue(voidResponse());

      // when
      await httpSsoGateway.deleteConnection(2);

      // then
      const [url, init] = fetchSpy.mock.calls[0] ?? [];
      expect(urlOf(url)).toContain("/axonia/sso/connections/2");
      expect(methodOf(init)).toBe("DELETE");
    });
  });

  describe("getSpMetadata", () => {
    it("fetches /axonia/sso/sp-metadata and parses the result", async () => {
      // given
      fetchSpy.mockResolvedValue(jsonResponse(spMetadata));

      // when
      const actual = await httpSsoGateway.getSpMetadata();

      // then
      expect(actual.entityId).toBe("https://keycloak/realms/axonia");
      expect(actual.metadataUrl).toContain("/protocol/saml/descriptor");
      const [url] = fetchSpy.mock.calls[0] ?? [];
      expect(urlOf(url)).toContain("/axonia/sso/sp-metadata");
    });
  });
});
