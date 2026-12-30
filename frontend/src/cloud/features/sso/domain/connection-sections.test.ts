import { describe, expect, it } from "vitest";

import { connectionSections } from "@/cloud/features/sso/domain/connection-sections";
import { ssoConnection } from "@/cloud/features/sso/domain/sso-connection.test-helpers";

function idsFor(
  connection: Parameters<typeof connectionSections>[0],
  hasOtherConnections = true,
) {
  return connectionSections(connection, hasOtherConnections).map(
    (section) => section.id,
  );
}

describe("connectionSections", () => {
  it("opens on the provider facts, then what a return visit changes", () => {
    expect(idsFor(ssoConnection({ provider: "ENTRA" }))).toEqual([
      "provider",
      "domains",
      "connect",
      "credentials",
      "directory",
      "continuity",
    ]);
  });

  // Every connection can be asked about, including one that never needed a succession: the section
  // is where the case that needs none is answered, and a filtered-out section answers nothing.
  it("offers continuity on every connection, whichever protocol it speaks", () => {
    expect(idsFor(ssoConnection({ protocol: "SAML" }))).toContain("continuity");
    expect(idsFor(ssoConnection({ protocol: "OIDC" }))).toContain("continuity");
  });

  // Nothing to succeed, so the section could only ever say so.
  it("leaves continuity off the only connection an organization has", () => {
    expect(idsFor(ssoConnection({ succession: null }), false)).not.toContain(
      "continuity",
    );
  });

  // A deleted predecessor takes the count back to one and leaves a window only this section closes.
  it("keeps continuity wherever a declaration still stands", () => {
    const declared = ssoConnection({
      succession: {
        predecessorConnectionId: 2,
        predecessorDisplayName: null,
        closesAt: "2026-12-09T23:59:59Z",
        closedAt: null,
        open: false,
        rewrites: {},
        matchedCount: 3,
        matchesPurged: false,
      },
    });

    expect(idsFor(declared, false)).toContain("continuity");
  });

  // An empty section reads as a broken one, and no other provider has a directory axonia reads.
  it("leaves directory access off a connection with no directory", () => {
    expect(idsFor(ssoConnection({ provider: "GENERIC_OIDC" }))).not.toContain(
      "directory",
    );
  });

  // SAML has no credential at all: no client id, no secret, no expiry, nothing to rotate. The
  // section it used to get held a verdict restating a fact reported elsewhere and a sentence
  // saying the panel was empty.
  it("leaves credentials off a SAML connection, which has none", () => {
    const saml = idsFor(ssoConnection({ protocol: "SAML", provider: "ENTRA" }));

    expect(saml).not.toContain("credentials");
    // Only that one section goes. Connect has to survive because it is where the metadata verdict
    // and the domains both live now, and Provider because it is where the rest of the facts are.
    expect(saml).toContain("connect");
    expect(saml).toContain("provider");
  });

  it("keeps credentials on an OIDC connection, which really has one", () => {
    expect(idsFor(ssoConnection({ protocol: "OIDC" }))).toContain(
      "credentials",
    );
  });
});
