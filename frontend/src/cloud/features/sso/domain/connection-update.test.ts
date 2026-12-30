import { describe, expect, it } from "vitest";

import { carriedForward } from "@/cloud/features/sso/domain/connection-update";
import { ssoConnection } from "@/cloud/features/sso/domain/sso-connection.test-helpers";

describe("carriedForward", () => {
  // The whole point: a PUT replaces the connection, so a step editing one part must not drop the
  // rest. This assertion is exact rather than partial, so a field added to the body without being
  // carried here fails instead of quietly disappearing on the next save.
  it("carries every field an update body holds beside the provider configuration", () => {
    expect(
      carriedForward(
        ssoConnection({
          displayName: "Acme Entra",
          emailDomains: ["acme.example", "acme.test"],
          provider: "ENTRA",
          aadTenantId: "tenant-1",
        }),
      ),
    ).toEqual({
      displayName: "Acme Entra",
      emailDomains: ["acme.example", "acme.test"],
      provider: "ENTRA",
      aadTenantId: "tenant-1",
    });
  });

  // The body's field is optional, so a connection that names no directory sends none rather than
  // sending null, which is what "unchanged" means to the backend.
  it("omits the directory id a connection does not carry", () => {
    expect(
      carriedForward(ssoConnection({ aadTenantId: null })),
    ).not.toHaveProperty("aadTenantId");
  });

  it("keeps an empty domain list empty rather than inventing one", () => {
    expect(
      carriedForward(ssoConnection({ emailDomains: [] })).emailDomains,
    ).toEqual([]);
  });
});
