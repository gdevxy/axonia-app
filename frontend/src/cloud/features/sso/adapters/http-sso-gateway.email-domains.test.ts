import type { MockInstance } from "vitest";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { httpSsoGateway } from "@/cloud/features/sso/adapters/http-sso-gateway";
import { jsonResponse, urlOf } from "@/test/fetch";

const claim = {
  domain: "acme.example",
  recordName: "_axonia-verification.acme.example",
  recordValue: "axonia-domain-verification=0123456789abcdef0123456789abcdef",
  verifiedAt: null,
  proofMethod: null,
};

describe("httpSsoGateway email domain claims", () => {
  let fetchSpy: MockInstance<typeof fetch>;

  beforeEach(() => {
    fetchSpy = vi.spyOn(globalThis, "fetch");
  });

  afterEach(() => {
    vi.restoreAllMocks();
  });

  it("lists the claims and the record each one needs", async () => {
    // given
    fetchSpy.mockResolvedValue(jsonResponse([claim]));

    // when
    const actual = await httpSsoGateway.listEmailDomainClaims();

    // then
    expect(actual[0]?.recordName).toBe("_axonia-verification.acme.example");
    const [url] = fetchSpy.mock.calls[0] ?? [];
    expect(urlOf(url)).toContain("/axonia/sso/email-domains");
  });

  it("posts the domain to claim", async () => {
    // given
    fetchSpy.mockResolvedValue(jsonResponse(claim, 201));

    // when
    const actual = await httpSsoGateway.claimEmailDomain("acme.example");

    // then
    expect(actual.domain).toBe("acme.example");
    const [url, init] = fetchSpy.mock.calls[0] ?? [];
    expect(urlOf(url)).toContain("/axonia/sso/email-domains");
    expect(init?.method).toBe("POST");
    expect(init?.body).toBe('{"domain":"acme.example"}');
    // A doubled-up call-site Content-Type reads "application/json, application/json".
    expect(new Headers(init?.headers).get("Content-Type")).toBe(
      "application/json",
    );
  });

  it("reports a record that is not published yet without failing", async () => {
    // given
    fetchSpy.mockResolvedValue(jsonResponse({ verified: false }));

    // when
    const actual = await httpSsoGateway.verifyEmailDomain("acme.example");

    // then
    expect(actual.verified).toBe(false);
    const [url, init] = fetchSpy.mock.calls[0] ?? [];
    expect(urlOf(url)).toContain(
      "/axonia/sso/email-domains/acme.example/verify",
    );
    expect(init?.method).toBe("POST");
  });

  // The route the console reaches for a *.onmicrosoft.com name, where no TXT record can ever be
  // published. A body-less POST, so no call-site Content-Type: Headers appends, and the doubled
  // "application/json, application/json" answers 415.
  it("asks the directory to vouch for a domain DNS can never prove", async () => {
    // given
    fetchSpy.mockResolvedValue(jsonResponse({ verified: true }));

    // when
    const actual = await httpSsoGateway.verifyEmailDomainViaDirectory(
      "acme.onmicrosoft.com",
    );

    // then
    expect(actual.verified).toBe(true);
    const [url, init] = fetchSpy.mock.calls[0] ?? [];
    expect(urlOf(url)).toContain(
      "/axonia/sso/email-domains/acme.onmicrosoft.com/verify-via-directory",
    );
    expect(init?.method).toBe("POST");
    expect(init?.body).toBeUndefined();
  });

  // A domain the proof may not cover is refused with the same bare shape an unpropagated TXT
  // record gives. The adapter must carry it through as data, not as an error.
  it("carries a refusal through as an ordinary unverified answer", async () => {
    // given
    fetchSpy.mockResolvedValue(jsonResponse({ verified: false }));

    // when
    const actual =
      await httpSsoGateway.verifyEmailDomainViaDirectory("acme.example");

    // then
    expect(actual.verified).toBe(false);
  });

  it("deletes a claim by its domain", async () => {
    // given
    fetchSpy.mockResolvedValue(jsonResponse(null, 204));

    // when
    await httpSsoGateway.revokeEmailDomainClaim("acme.example");

    // then
    const [url, init] = fetchSpy.mock.calls[0] ?? [];
    expect(urlOf(url)).toContain("/axonia/sso/email-domains/acme.example");
    expect(init?.method).toBe("DELETE");
  });
});
