import { describe, expect, it } from "vitest";

import {
  canVouchForDomain,
  forecloseDirectoryProof,
  isMicrosoftIssuedDomain,
  pastedRootLimit,
  whyTheKeysAreNotMicrosofts,
} from "@/cloud/features/sso/domain/directory-proof";
import type { SsoConnection } from "@/cloud/features/sso/domain/sso-connection";
import { ssoConnection } from "@/cloud/features/sso/domain/sso-connection.test-helpers";

const voucher = ssoConnection({
  provider: "ENTRA",
  protocol: "OIDC",
  tenantProvedAt: "2026-08-01T00:00:00Z",
});

describe("isMicrosoftIssuedDomain", () => {
  it("accepts a tenant's initial name", () => {
    expect(isMicrosoftIssuedDomain("acme.onmicrosoft.com")).toBe(true);
  });

  // The whole reason the suffix carries its leading dot. A bare endsWith accepts this name,
  // and the backend would then answer a bare "not verified" that reads as a DNS check that
  // has not propagated yet.
  it("refuses a lookalike registered outside the zone", () => {
    expect(isMicrosoftIssuedDomain("notonmicrosoft.com")).toBe(false);
  });

  it("refuses the apex, which belongs to no tenant", () => {
    expect(isMicrosoftIssuedDomain("onmicrosoft.com")).toBe(false);
  });

  it("refuses a name that only carries the zone in the middle", () => {
    expect(isMicrosoftIssuedDomain("onmicrosoft.com.attacker.example")).toBe(
      false,
    );
  });

  it("reads a name typed in mixed case or padded as the same name", () => {
    expect(isMicrosoftIssuedDomain(" Acme.OnMicrosoft.com ")).toBe(true);
  });
});

describe("canVouchForDomain", () => {
  it("offers the proof when a proved directory can vouch for the name", () => {
    expect(canVouchForDomain("acme.onmicrosoft.com", [voucher])).toBe(true);
  });

  it("refuses a real domain however many directories are proved", () => {
    expect(canVouchForDomain("acme.example", [voucher])).toBe(false);
  });

  it("refuses while no directory has been proved", () => {
    const untested = ssoConnection({
      provider: "ENTRA",
      protocol: "OIDC",
      tenantProvedAt: null,
    });

    expect(canVouchForDomain("acme.onmicrosoft.com", [untested])).toBe(false);
  });

  it("accepts a SAML connection on Microsoft's keys that has proved its tenant", () => {
    const saml = ssoConnection({
      provider: "ENTRA",
      protocol: "SAML",
      samlTrustRoot: "DESCRIPTOR_URL",
      tenantProvedAt: "2026-08-01T00:00:00Z",
    });

    expect(canVouchForDomain("acme.onmicrosoft.com", [saml])).toBe(true);
  });

  it("refuses a SAML connection on a pasted certificate, however it is stamped", () => {
    const saml = ssoConnection({
      provider: "ENTRA",
      protocol: "SAML",
      samlTrustRoot: "PASTED_CERTIFICATE",
      tenantProvedAt: "2026-08-01T00:00:00Z",
    });

    expect(canVouchForDomain("acme.onmicrosoft.com", [saml])).toBe(false);
  });

  // A row written before the trust root was recorded claims nothing about which keys it rests on,
  // and a stamp it earned before that is read under the same rule: refused rather than guessed at.
  it("refuses a SAML connection whose trust root was never recorded, stamp and all", () => {
    const saml = ssoConnection({
      provider: "ENTRA",
      protocol: "SAML",
      samlTrustRoot: null,
      tenantProvedAt: "2026-08-01T00:00:00Z",
    });

    expect(canVouchForDomain("acme.onmicrosoft.com", [saml])).toBe(false);
  });

  it("refuses a connection that names no Microsoft directory", () => {
    const genericOidc = ssoConnection({
      provider: "GENERIC_OIDC",
      protocol: "OIDC",
    });

    expect(canVouchForDomain("acme.onmicrosoft.com", [genericOidc])).toBe(
      false,
    );
  });

  // The rule is the Organization's, not this connection's: the backend looks through every
  // connection the Organization holds for one that proved the directory Microsoft names.
  it("accepts a voucher that is not the connection being set up", () => {
    const other = ssoConnection({ id: 2, provider: "GENERIC_OIDC" });

    expect(canVouchForDomain("acme.onmicrosoft.com", [other, voucher])).toBe(
      true,
    );
  });
});

describe("forecloseDirectoryProof", () => {
  it("forecloses the proof on a SAML connection resting on a pasted certificate", () => {
    expect(
      forecloseDirectoryProof(
        ssoConnection({
          provider: "ENTRA",
          protocol: "SAML",
          samlTrustRoot: "PASTED_CERTIFICATE",
        }),
      ),
    ).toBe(true);
  });

  it("forecloses the proof on a SAML connection whose trust root was never recorded", () => {
    expect(
      forecloseDirectoryProof(
        ssoConnection({
          provider: "ENTRA",
          protocol: "SAML",
          samlTrustRoot: null,
        }),
      ),
    ).toBe(true);
  });

  it("leaves the proof open to a SAML connection resting on Microsoft's own keys", () => {
    expect(
      forecloseDirectoryProof(
        ssoConnection({
          provider: "ENTRA",
          protocol: "SAML",
          samlTrustRoot: "DESCRIPTOR_URL",
        }),
      ),
    ).toBe(false);
  });

  /**
   * The distinction the predicate exists for, and the one a regression would erase.
   *
   * This connection cannot vouch either: `canVouchForDomain` is false for it until a sign-in test
   * proves the tenant. But a passing test really does open the proof, so it is not foreclosed, and
   * collapsing the two into `!canVouchForDomain` would put a categorical "cannot verify" in front
   * of an administrator one sign-in away from success.
   */
  it("leaves the proof open to an Entra OIDC connection that has not proved a tenant yet", () => {
    const untested = ssoConnection({
      provider: "ENTRA",
      protocol: "OIDC",
      tenantProvedAt: null,
    });

    expect(canVouchForDomain("acme.onmicrosoft.com", [untested])).toBe(false);
    expect(forecloseDirectoryProof(untested)).toBe(false);
  });

  it("leaves the proof open to an Entra OIDC connection that has proved one", () => {
    expect(forecloseDirectoryProof(voucher)).toBe(false);
  });

  // Nothing about a provider axonia never brokers a Microsoft directory through is foreclosed by
  // this rule: those domains were never within reach of the directory proof to begin with, and
  // saying a SAML connection costs them the proof would name a cost they never had.
  it("says nothing of a connection that names no Microsoft directory", () => {
    expect(
      forecloseDirectoryProof(
        ssoConnection({ provider: "GENERIC_SAML", protocol: "SAML" }),
      ),
    ).toBe(false);
    expect(
      forecloseDirectoryProof(
        ssoConnection({ provider: "GENERIC_OIDC", protocol: "OIDC" }),
      ),
    ).toBe(false);
    expect(
      forecloseDirectoryProof(
        ssoConnection({ provider: "OKTA", protocol: "SAML" }),
      ),
    ).toBe(false);
    expect(
      forecloseDirectoryProof(
        ssoConnection({ provider: "GOOGLE", protocol: "SAML" }),
      ),
    ).toBe(false);
  });
});

describe("the sentence naming what unconfirmed keys cost", () => {
  function entraSaml(overrides: Partial<SsoConnection>): SsoConnection {
    return ssoConnection({ provider: "ENTRA", protocol: "SAML", ...overrides });
  }

  it("names the limit, not a missing claim", () => {
    const limit = pastedRootLimit(
      entraSaml({ samlTrustRoot: "PASTED_CERTIFICATE" }),
    );

    expect(limit).toMatch(/not confirmed to be Microsoft's/i);
    expect(limit).toMatch(/cannot verify an onmicrosoft\.com domain/i);
    expect(limit).not.toMatch(/reads no tenant claim/);
  });

  // The three populations the second sentence has to be true of. A row that never recorded a root
  // is told what recording it takes; one on a pasted certificate is told whether the application ID
  // it needs is already on the connection, because the console offers no way to add one later.
  it("tells an unrecorded root that saving records it", () => {
    expect(whyTheKeysAreNotMicrosofts(entraSaml({ samlTrustRoot: null }))).toBe(
      "Saving the connection again records it.",
    );
  });

  it("tells a pasted root carrying an application ID to save again", () => {
    expect(
      whyTheKeysAreNotMicrosofts(
        entraSaml({
          samlTrustRoot: "PASTED_CERTIFICATE",
          providerClientId: "11111111-2222-3333-4444-555555555555",
        }),
      ),
    ).toBe(
      "Once Microsoft's metadata address answers, saving the connection again takes the keys from Microsoft.",
    );
  });

  it("tells a pasted root with no application ID that saving cannot supply one", () => {
    const why = whyTheKeysAreNotMicrosofts(
      entraSaml({
        samlTrustRoot: "PASTED_CERTIFICATE",
        providerClientId: null,
      }),
    );

    expect(why).toMatch(/needs the application ID/i);
    expect(why).not.toMatch(/saving the connection again/i);
  });
});
