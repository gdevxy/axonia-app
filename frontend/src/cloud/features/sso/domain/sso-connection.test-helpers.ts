import type { ConnectionRoute } from "@/cloud/features/sso/domain/connection-route";
import type { SsoConnection } from "@/cloud/features/sso/domain/sso-connection";

/**
 * One fully-populated connection for tests to vary. Shared rather than re-declared per file: the
 * schema has grown five fields in this slice alone, and a per-file copy is a per-file thing to
 * forget.
 */
export const baseSsoConnection: SsoConnection = {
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
  provider: "GENERIC_OIDC",
  aadTenantId: null,
  health: "HEALTHY",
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

/**
 * `routes` mirrors `routedDomains` on the wire: the backend derives the second from the first. A
 * test that overrides `routedDomains`, `keycloakIdpAlias` or any `lastTest*` field without also
 * overriding `routes` itself gets `routes` re-derived here, one base-alias route per domain
 * carrying the connection's own test, so the two never disagree in a fixture. With no overrides at
 * all this reproduces `baseSsoConnection.routes` exactly. A test that overrides `routes` itself is
 * describing derived aliases and keeps what it wrote.
 */
export function ssoConnection(
  overrides: Partial<SsoConnection> = {},
): SsoConnection {
  const merged = { ...baseSsoConnection, ...overrides };
  if (overrides.routes !== undefined) {
    return merged;
  }
  return {
    ...merged,
    routes: merged.routedDomains.map((domain): ConnectionRoute => ({
      domain,
      keycloakIdpAlias: merged.keycloakIdpAlias,
      lastTestOutcome: merged.lastTestOutcome,
      lastTestDetail: merged.lastTestDetail,
      lastTestAt: merged.lastTestAt,
    })),
  };
}
