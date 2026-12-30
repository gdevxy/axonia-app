import { describe, expect, it } from "vitest";

import { credentialWarningView } from "@/cloud/features/sso/domain/credential-warning";
import { ssoConnection } from "@/cloud/features/sso/domain/sso-connection.test-helpers";

const NOW = new Date("2026-09-07T00:00:00Z");
const METADATA_URL =
  "https://login.microsoftonline.com/t/federationmetadata.xml";
const MS_PER_DAY = 24 * 60 * 60 * 1000;

function daysFromNow(days: number): string {
  return new Date(NOW.getTime() + days * MS_PER_DAY).toISOString();
}

describe("credentialWarningView", () => {
  it("warns on the last day of the window", () => {
    expect(
      credentialWarningView(
        ssoConnection({
          oidcSecretExpiry: "DATED",
          oidcSecretExpiresAt: daysFromNow(30),
        }),
        NOW,
      ),
    ).toMatchObject({ tone: "warning", label: "Secret expires soon" });
  });

  it("says nothing the day after the window closes", () => {
    expect(
      credentialWarningView(
        ssoConnection({
          oidcSecretExpiry: "DATED",
          oidcSecretExpiresAt: daysFromNow(31),
        }),
        NOW,
      ),
    ).toBeNull();
  });

  // The window exists to give whoever can rotate a secret time to act before it lapses; once it
  // has, that person still needs to see it, but as a broken credential rather than an early
  // warning.
  it("reports a lapsed secret as expired, not as expiring soon", () => {
    expect(
      credentialWarningView(
        ssoConnection({
          oidcSecretExpiry: "DATED",
          oidcSecretExpiresAt: daysFromNow(-5),
        }),
        NOW,
      ),
    ).toMatchObject({ tone: "danger", label: "Secret expired" });
  });

  // A secret expiring exactly at `now` has no time left to act in, so it counts as expired
  // rather than as still inside the warning window.
  it("treats a secret expiring exactly now as expired", () => {
    expect(
      credentialWarningView(
        ssoConnection({
          oidcSecretExpiry: "DATED",
          oidcSecretExpiresAt: daysFromNow(0),
        }),
        NOW,
      ),
    ).toMatchObject({ tone: "danger", label: "Secret expired" });
  });

  // Proves the expired arm's upper edge, not only its lower one: a secret one millisecond in the
  // future still has time left, however little, so it is still expiring soon rather than expired.
  it("still warns as expiring soon a millisecond after now", () => {
    expect(
      credentialWarningView(
        ssoConnection({
          oidcSecretExpiry: "DATED",
          oidcSecretExpiresAt: new Date(NOW.getTime() + 1).toISOString(),
        }),
        NOW,
      ),
    ).toMatchObject({ tone: "warning", label: "Secret expires soon" });
  });

  it("states the lapsed date and what it costs", () => {
    expect(
      credentialWarningView(
        ssoConnection({
          oidcSecretExpiry: "DATED",
          oidcSecretExpiresAt: daysFromNow(-5),
        }),
        NOW,
      )?.detail,
    ).toBe(
      "Expired 2 September 2026. Sign-in through this connection fails until the secret is replaced.",
    );
  });

  it("states the expiry the same way the stored-secret sentence does", () => {
    expect(
      credentialWarningView(
        ssoConnection({
          oidcSecretExpiry: "DATED",
          oidcSecretExpiresAt: daysFromNow(20),
        }),
        NOW,
      )?.detail,
    ).toBe("Expires 27 September 2026");
  });

  it("says nothing for a secret that never expires", () => {
    expect(
      credentialWarningView(
        ssoConnection({ oidcSecretExpiry: "NEVER_EXPIRES" }),
        NOW,
      ),
    ).toBeNull();
  });

  // The database keeps the pair in agreement, so this shape cannot be stored; it is still the
  // branch a warning naming a date would have to invent one for.
  it("says nothing for a dated expiry that arrives without a date", () => {
    expect(
      credentialWarningView(
        ssoConnection({ oidcSecretExpiry: "DATED", oidcSecretExpiresAt: null }),
        NOW,
      ),
    ).toBeNull();
  });

  // Red, not amber: something that worked has stopped working, and nobody chose that. It also
  // carries no sentence - the label is the whole verdict, and the one thing it leaves out (that
  // sign-in continues on cached certificates) needs room a chip in a list does not have.
  it("raises an address that answered once and stopped", () => {
    expect(
      credentialWarningView(
        ssoConnection({
          samlMetadataUrl: METADATA_URL,
          metadataReachable: false,
          metadataConfirmedAt: "2026-01-01T00:00:00Z",
        }),
        NOW,
      ),
    ).toEqual({
      tone: "danger",
      cause: "metadata",
      label: "Metadata URL unreachable",
    });
  });

  // The defect: an address that has never answered has not stopped, and reporting a failure that
  // never happened at somebody who simply has not finished the wizard is worse than saying nothing.
  it("does not claim a stop for an address that never answered", () => {
    expect(
      credentialWarningView(
        ssoConnection({
          samlMetadataUrl: METADATA_URL,
          metadataReachable: false,
          metadataConfirmedAt: null,
        }),
        NOW,
      ),
    ).toMatchObject({
      tone: "warning",
      label: "Metadata URL verification pending",
    });
  });

  // `metadataReachable` is only meaningful for a connection that has an address at all; one
  // resting on a pasted document has nothing that could become unreachable.
  it("says nothing about a connection resting on a pasted document", () => {
    expect(
      credentialWarningView(
        ssoConnection({ samlMetadataUrl: null, metadataReachable: false }),
        NOW,
      ),
    ).toBeNull();
  });

  it("says nothing while metadata has never been asked", () => {
    expect(
      credentialWarningView(
        ssoConnection({
          samlMetadataUrl: METADATA_URL,
          metadataReachable: null,
        }),
        NOW,
      ),
    ).toBeNull();
  });

  it("says nothing while metadata still answers", () => {
    expect(
      credentialWarningView(
        ssoConnection({
          samlMetadataUrl: METADATA_URL,
          metadataReachable: true,
        }),
        NOW,
      ),
    ).toBeNull();
  });

  it("says nothing for a connection with neither cause", () => {
    expect(credentialWarningView(ssoConnection(), NOW)).toBeNull();
  });
});
