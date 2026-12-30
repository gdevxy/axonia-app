import { describe, expect, it } from "vitest";

import { graphConsentView } from "@/cloud/features/sso/domain/graph-consent";
import type { SsoConnection } from "@/cloud/features/sso/domain/sso-connection";
import { ssoConnection } from "@/cloud/features/sso/domain/sso-connection.test-helpers";

const NOW = new Date("2026-08-08T12:00:00Z");

function anEntraConnection(): SsoConnection {
  return ssoConnection({
    displayName: "Acme Entra",
    keycloakIdpAlias: "acme-entra",
    provider: "ENTRA",
    aadTenantId: "11111111-2222-3333-4444-555555555555",
    graphConsentUrl: "https://login.microsoftonline.com/consent",
  });
}

function entra(overrides: Partial<SsoConnection>): SsoConnection {
  return { ...anEntraConnection(), ...overrides };
}

describe("graphConsentView", () => {
  it("offers the grant action when consent is absent", () => {
    const view = graphConsentView(entra({ graphConsent: "ABSENT" }), NOW);
    expect(view).toEqual({
      tone: "warning",
      label: "Consent needed",
      message: "Groups and avatars are off. Sign-in still works.",
      showsGrantAction: true,
    });
  });

  it("names the missing permission when the grant is incomplete", () => {
    const view = graphConsentView(
      entra({
        graphConsent: "INCOMPLETE",
        graphConsentDetail: "not granted: ProfilePhoto.Read.All",
      }),
      NOW,
    );
    expect(view?.label).toBe("Permissions missing");
    expect(view?.message).toContain("ProfilePhoto.Read.All");
    expect(view?.showsGrantAction).toBe(true);
  });

  it("names avatars as broken when only ProfilePhoto.Read.All is missing", () => {
    const view = graphConsentView(
      entra({
        graphConsent: "INCOMPLETE",
        graphConsentDetail: "not granted: ProfilePhoto.Read.All",
      }),
      NOW,
    );
    expect(view?.message).toBe(
      "Avatars are off. Consent again to add ProfilePhoto.Read.All.",
    );
  });

  it("names groups as broken when only GroupMember.Read.All is missing", () => {
    const view = graphConsentView(
      entra({
        graphConsent: "INCOMPLETE",
        graphConsentDetail: "not granted: GroupMember.Read.All",
      }),
      NOW,
    );
    expect(view?.message).toBe(
      "Groups are not syncing. Consent again to add GroupMember.Read.All.",
    );
  });

  it("names both as broken when both permissions are missing", () => {
    const view = graphConsentView(
      entra({
        graphConsent: "INCOMPLETE",
        graphConsentDetail:
          "not granted: GroupMember.Read.All, ProfilePhoto.Read.All",
      }),
      NOW,
    );
    expect(view?.message).toBe(
      "Groups and avatars are off. Consent again to add the missing permissions.",
    );
  });

  it("falls back to the both-missing message when the detail is null", () => {
    const view = graphConsentView(
      entra({ graphConsent: "INCOMPLETE", graphConsentDetail: null }),
      NOW,
    );
    expect(view?.message).toBe(
      "Groups and avatars are off. Consent again to add the missing permissions.",
    );
  });

  it("falls back to the both-missing message when the detail names neither known permission", () => {
    const view = graphConsentView(
      entra({
        graphConsent: "INCOMPLETE",
        graphConsentDetail: "not granted: Sites.Read.All",
      }),
      NOW,
    );
    expect(view?.message).toBe(
      "Groups and avatars are off. Consent again to add the missing permissions.",
    );
  });

  it("stays quiet when consent is granted", () => {
    const view = graphConsentView(
      entra({
        graphConsent: "GRANTED",
        graphConsentCheckedAt: "2026-08-08T11:57:00Z",
      }),
      NOW,
    );
    expect(view?.tone).toBe("success");
    expect(view?.showsGrantAction).toBe(false);
    expect(view?.message).toContain("3 minutes ago");
  });

  it("shows no check timestamp when a granted connection has never been checked", () => {
    const view = graphConsentView(
      entra({ graphConsent: "GRANTED", graphConsentCheckedAt: null }),
      NOW,
    );
    expect(view?.tone).toBe("success");
    expect(view?.message).toBeNull();
  });

  it("renders nothing for a non-Entra connection", () => {
    expect(
      graphConsentView(entra({ provider: "GENERIC_OIDC" }), NOW),
    ).toBeNull();
  });

  it("treats a null consent as not checked", () => {
    const view = graphConsentView(entra({ graphConsent: null }), NOW);
    expect(view?.tone).toBe("neutral");
    expect(view?.label).toBe("Graph consent not checked");
    expect(view?.message).toBeNull();
    expect(view?.showsGrantAction).toBe(false);
  });

  it("treats an unknown consent that was never checked as not checked, never rendering the detail", () => {
    const view = graphConsentView(
      entra({
        graphConsent: "UNKNOWN",
        graphConsentCheckedAt: null,
        graphConsentDetail: "axonia.idp.entra.client-secret is not configured",
      }),
      NOW,
    );
    expect(view?.tone).toBe("neutral");
    expect(view?.label).toBe("Graph consent not checked");
    expect(view?.message).toBeNull();
    expect(view?.showsGrantAction).toBe(false);
  });

  // ── an unproved directory is not a consent verdict at all ────────

  it("tells an OIDC connection awaiting its first sign-in what turns Graph on, not that a check failed", () => {
    const view = graphConsentView(
      entra({
        protocol: "OIDC",
        tenantProvedAt: null,
        // the backend stamps checkedAt on every pass, so this is the state that used to render as a failure
        graphConsentCheckedAt: "2026-08-08T11:57:00Z",
        graphConsent: "UNKNOWN",
      }),
      NOW,
    );
    expect(view?.tone).toBe("neutral");
    expect(view?.label).toBe("Directory not confirmed yet");
    expect(view?.message).toBe(
      "Groups and avatars stay off until somebody signs in through this connection.",
    );
    expect(view?.showsGrantAction).toBe(false);
  });

  it("tells a pasted certificate carrying an application ID the state is permanent, and what changes it", () => {
    const view = graphConsentView(
      entra({
        protocol: "SAML",
        samlTrustRoot: "PASTED_CERTIFICATE",
        providerClientId: "99999999-8888-7777-6666-555555555555",
        tenantProvedAt: null,
        graphConsentCheckedAt: "2026-08-08T11:57:00Z",
        graphConsent: "UNKNOWN",
      }),
      NOW,
    );
    expect(view?.tone).toBe("neutral");
    expect(view?.label).toBe("Groups and avatars off");
    expect(view?.message).toBe(
      "Sign-in keys come from a pasted certificate, so the directory cannot be confirmed. Once Microsoft's metadata address answers, saving the connection again takes the keys from Microsoft.",
    );
    expect(view?.showsGrantAction).toBe(false);
  });

  // The population the old single sentence was false for. A connection created without an
  // application ID cannot be given one from the console, so promising it a save would promise work
  // that changes nothing.
  it("tells a pasted certificate with no application ID that a save cannot supply one", () => {
    const view = graphConsentView(
      entra({
        protocol: "SAML",
        samlTrustRoot: "PASTED_CERTIFICATE",
        providerClientId: null,
        tenantProvedAt: null,
      }),
      NOW,
    );
    expect(view?.label).toBe("Groups and avatars off");
    expect(view?.message).toBe(
      "Sign-in keys come from a pasted certificate, so the directory cannot be confirmed. Taking the keys from Microsoft needs the application ID, which only a connection created with it carries.",
    );
  });

  // A row written before the trust root was recorded claims nothing, and the state it is in is not
  // a pasted certificate: naming one would assert a key nobody recorded.
  it("tells an unrecorded SAML trust root that nothing about its keys was written down", () => {
    const view = graphConsentView(
      entra({ protocol: "SAML", samlTrustRoot: null, tenantProvedAt: null }),
      NOW,
    );
    expect(view?.label).toBe("Groups and avatars off");
    expect(view?.message).toBe(
      "Which keys sign-ins are validated against was not recorded. Saving the connection again records it.",
    );
  });

  it("tells a SAML connection on Microsoft's keys the same thing as an OIDC one", () => {
    const view = graphConsentView(
      entra({
        protocol: "SAML",
        samlTrustRoot: "DESCRIPTOR_URL",
        tenantProvedAt: null,
      }),
      NOW,
    );
    expect(view?.label).toBe("Directory not confirmed yet");
    expect(view?.message).toBe(
      "Groups and avatars stay off until somebody signs in through this connection.",
    );
  });

  it("never reports a consent verdict for a directory that was never read", () => {
    // GRANTED is what the row would carry from a check made before the tenant was ever proved; the probe does not
    // run while the directory is unconfirmed, so rendering that verdict would assert something nobody checked
    const view = graphConsentView(
      entra({ tenantProvedAt: null, graphConsent: "GRANTED" }),
      NOW,
    );
    expect(view?.label).toBe("Directory not confirmed yet");
  });

  it("reports a failed check without leaking the raw upstream detail", () => {
    const view = graphConsentView(
      entra({
        graphConsent: "UNKNOWN",
        graphConsentCheckedAt: "2026-08-08T11:57:00Z",
        graphConsentDetail:
          "AADSTS500011: resource principal not found. Trace ID: abc. Correlation ID: def.",
      }),
      NOW,
    );
    expect(view?.tone).toBe("neutral");
    expect(view?.label).toBe("Graph consent check failed");
    expect(view?.message).toBe(
      "Could not reach Microsoft to check. Try again in a moment.",
    );
    expect(view?.showsGrantAction).toBe(false);
  });
});
