import { describe, expect, it } from "vitest";

import {
  derivedIssuerOf,
  entraIssuer,
} from "@/cloud/features/sso/domain/entra-issuer";

const DIRECTORY_ID = "a1b2c3d4-0000-4000-8000-0123456789ab";

describe("entraIssuer", () => {
  // Pinned literally, and pinned identically by EntraIssuerTest on the backend. The console shows
  // this string and the backend writes it; a drift between the two would show an administrator an
  // address the connection does not use.
  it("builds the address Microsoft publishes for a directory", () => {
    expect(entraIssuer(DIRECTORY_ID)).toBe(
      "https://login.microsoftonline.com/a1b2c3d4-0000-4000-8000-0123456789ab/v2.0",
    );
  });

  it("ignores whitespace around a pasted directory ID", () => {
    expect(entraIssuer(`  ${DIRECTORY_ID}  `)).toBe(entraIssuer(DIRECTORY_ID));
  });
});

describe("derivedIssuerOf", () => {
  it("answers for a directory ID that is one", () => {
    expect(derivedIssuerOf(DIRECTORY_ID)).toBe(entraIssuer(DIRECTORY_ID));
    expect(derivedIssuerOf(DIRECTORY_ID.toUpperCase())).toBe(
      entraIssuer(DIRECTORY_ID.toUpperCase()),
    );
  });

  // Showing https://login.microsoftonline.com//v2.0 to somebody mid-keystroke states an address no
  // directory answers at, which is worse than showing nothing.
  it("answers with nothing while the directory ID is still being typed", () => {
    expect(derivedIssuerOf("")).toBeNull();
    expect(derivedIssuerOf("   ")).toBeNull();
    expect(derivedIssuerOf("a1b2c3d4-0000")).toBeNull();
    expect(derivedIssuerOf(`${DIRECTORY_ID}-extra`)).toBeNull();
    expect(derivedIssuerOf("not-a-directory-id-at-all-whatsoever")).toBeNull();
  });
});
