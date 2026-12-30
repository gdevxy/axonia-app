import type { MockInstance } from "vitest";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { httpSsoGateway } from "@/cloud/features/sso/adapters/http-sso-gateway";
import { bodyOf, jsonResponse, urlOf } from "@/test/fetch";

function methodOf(init: RequestInit | undefined): string {
  return init?.method ?? "GET";
}

describe("httpSsoGateway.parseSamlMetadata", () => {
  let fetchSpy: MockInstance<typeof fetch>;

  beforeEach(() => {
    fetchSpy = vi.spyOn(globalThis, "fetch");
  });

  afterEach(() => {
    vi.restoreAllMocks();
  });

  it("POSTs the pasted xml and parses all three fields the backend returns", async () => {
    // given
    fetchSpy.mockResolvedValue(
      jsonResponse({
        entityId: "https://sts.windows.net/a1b2c3d4/",
        ssoUrl: "https://login.microsoftonline.com/a1b2c3d4/saml2",
        signingCertificates: ["MIICertBase64"],
      }),
    );

    // when
    const actual = await httpSsoGateway.parseSamlMetadata(
      "<EntityDescriptor/>",
    );

    // then
    expect(actual.entityId).toBe("https://sts.windows.net/a1b2c3d4/");
    expect(actual.ssoUrl).toBe(
      "https://login.microsoftonline.com/a1b2c3d4/saml2",
    );
    expect(actual.signingCertificates).toEqual(["MIICertBase64"]);
    const [url, init] = fetchSpy.mock.calls[0] ?? [];
    expect(urlOf(url)).toContain("/axonia/sso/connections/parse-metadata");
    expect(methodOf(init)).toBe("POST");
    expect(bodyOf<{ xml: string }>(fetchSpy).xml).toBe("<EntityDescriptor/>");
  });

  it("rejects when the response is missing a required field", async () => {
    // given - a stored response missing signingCertificates must not silently pre-fill a blank one
    fetchSpy.mockResolvedValue(
      jsonResponse({
        entityId: "https://sts.windows.net/a1b2c3d4/",
        ssoUrl: "https://login.microsoftonline.com/a1b2c3d4/saml2",
      }),
    );

    // when / then
    await expect(
      httpSsoGateway.parseSamlMetadata("<EntityDescriptor/>"),
    ).rejects.toThrow();
  });
});
