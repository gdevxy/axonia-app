import { describe, expect, it } from "vitest";

import type { OidcCredentialInput } from "@/cloud/features/sso/domain/oidc-credential";
import { oidcCredential } from "@/cloud/features/sso/domain/oidc-credential";

const typed: OidcCredentialInput = {
  issuer: "  https://okta.example  ",
  clientId: " client-1 ",
  clientSecret: " s3cr3t ",
  scopes: "  ",
  secretExpiry: "NEVER_EXPIRES",
  secretExpiresAt: "",
};

describe("oidcCredential", () => {
  it("trims the address and the identifier", () => {
    const credential = oidcCredential(typed);

    expect(credential.issuer).toBe("https://okta.example");
    expect(credential.clientId).toBe("client-1");
  });

  it("leaves the secret exactly as it was typed", () => {
    expect(oidcCredential(typed).clientSecret).toBe(" s3cr3t ");
  });

  it("omits the scopes key rather than sending an empty one", () => {
    expect(oidcCredential(typed)).not.toHaveProperty("scopes");
  });

  it("carries trimmed scopes when some were typed", () => {
    expect(
      oidcCredential({ ...typed, scopes: " openid email " }),
    ).toHaveProperty("scopes", "openid email");
  });

  it("sends the chosen day as the instant the column holds", () => {
    expect(
      oidcCredential({
        ...typed,
        secretExpiry: "DATED",
        secretExpiresAt: "2027-03-12",
      }),
    ).toMatchObject({
      secretExpiry: "DATED",
      secretExpiresAt: "2027-03-12T00:00:00Z",
    });
  });

  // The backend refuses a date carried by a secret that was said not to expire. Dropping it here
  // is what makes flipping the choice back after picking a date a thing the form cannot get wrong.
  it("drops a date left behind by a secret that does not expire", () => {
    expect(
      oidcCredential({ ...typed, secretExpiresAt: "2027-03-12" }),
    ).not.toHaveProperty("secretExpiresAt");
  });

  // The one shape this function can still build that the backend refuses under
  // SSO_SECRET_EXPIRY_INVALID. It is unreachable through either form, because `statesTheExpiry` and
  // `hasDateIfDated` refuse first, and this pins that rather than leaving it argued in a comment: if
  // the schema rule is ever dropped, what reaches the backend is this, and it is a 400.
  it("composes the dated choice alone when no date was picked", () => {
    const credential = oidcCredential({
      ...typed,
      secretExpiry: "DATED",
      secretExpiresAt: "",
    });

    expect(credential).toHaveProperty("secretExpiry", "DATED");
    expect(credential).not.toHaveProperty("secretExpiresAt");
  });

  // The other half of that pair is refused by the form rather than composed and sent, so nothing
  // here invents a date to keep the request coherent.
  it("omits the expiry entirely while nothing has been chosen", () => {
    const credential = oidcCredential({
      ...typed,
      secretExpiry: "",
      secretExpiresAt: "2027-03-12",
    });

    expect(credential).not.toHaveProperty("secretExpiry");
    expect(credential).not.toHaveProperty("secretExpiresAt");
  });
});
