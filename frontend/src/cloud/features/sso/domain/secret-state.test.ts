import { describe, expect, it } from "vitest";

import { secretStateOf } from "@/cloud/features/sso/domain/secret-state";
import { ssoConnection } from "@/cloud/features/sso/domain/sso-connection.test-helpers";

const NOW = new Date("2026-09-07T00:00:00Z");
const MS_PER_DAY = 24 * 60 * 60 * 1000;

function daysFromNow(days: number): string {
  return new Date(NOW.getTime() + days * MS_PER_DAY).toISOString();
}

describe("secretStateOf", () => {
  // The suite runs pinned to a zone west of UTC, so an unzoned format of this instant reads as the
  // 11th. The day belongs to the provider that issued the secret, not to the reader's clock.
  it("states the stored expiry as the day it was issued for", () => {
    expect(
      secretStateOf(
        ssoConnection({
          oidcSecretExpiry: "DATED",
          oidcSecretExpiresAt: "2027-03-12T00:00:00Z",
        }),
        NOW,
      ),
    ).toBe("Set, expires 12 March 2027");
  });

  it("says so when the provider issues a secret that does not expire", () => {
    expect(
      secretStateOf(ssoConnection({ oidcSecretExpiry: "NEVER_EXPIRES" }), NOW),
    ).toBe("Set, does not expire");
  });

  it("says so when nothing was ever stated", () => {
    expect(
      secretStateOf(ssoConnection({ oidcSecretExpiry: "UNKNOWN" }), NOW),
    ).toBe("Set, expiry not recorded");
  });

  // The database keeps the pair in agreement, so this shape cannot be stored. It is still the one
  // branch a sentence naming a date would have to invent one for, so it says the true thing
  // instead.
  it("claims no date for a dated expiry that arrives without one", () => {
    expect(
      secretStateOf(
        ssoConnection({
          oidcSecretExpiry: "DATED",
          oidcSecretExpiresAt: null,
        }),
        NOW,
      ),
    ).toBe("Set, expiry not recorded");
  });

  // A SAML connection has no credential of its own rather than an empty one, and the step says so
  // in its own sentence. Describing an absent secret here would be a second, quieter answer.
  it("describes no secret for a connection that has none to describe", () => {
    expect(secretStateOf(ssoConnection({ protocol: "SAML" }), NOW)).toBeNull();
  });

  // The credential warning chip drawn above this line already says the secret has expired; this
  // line must agree with it rather than restating a past date in the present tense.
  it("reports a lapsed secret as expired rather than as currently set", () => {
    expect(
      secretStateOf(
        ssoConnection({
          oidcSecretExpiry: "DATED",
          oidcSecretExpiresAt: daysFromNow(-5),
        }),
        NOW,
      ),
    ).toBe("Expired 2 September 2026");
  });

  // The same boundary rule the credential warning uses: nothing left to work with counts as
  // expired, not as still current, so the chip and this line can never disagree about which side
  // of the boundary a connection is on.
  it("treats a secret expiring exactly now as expired", () => {
    expect(
      secretStateOf(
        ssoConnection({
          oidcSecretExpiry: "DATED",
          oidcSecretExpiresAt: daysFromNow(0),
        }),
        NOW,
      ),
    ).toBe("Expired 7 September 2026");
  });

  it("still reads as set a millisecond before the boundary", () => {
    expect(
      secretStateOf(
        ssoConnection({
          oidcSecretExpiry: "DATED",
          oidcSecretExpiresAt: new Date(NOW.getTime() + 1).toISOString(),
        }),
        NOW,
      ),
    ).toBe("Set, expires 7 September 2026");
  });
});
