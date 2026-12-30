import { describe, expect, it } from "vitest";
import { contentSecurityPolicy, type CspInput, MEDIA_POLICY } from "./csp";

const directives = (policy: string): Map<string, string> =>
  new Map(
    policy.split(";").map((part) => {
      const [name, ...values] = part.trim().split(/\s+/);
      return [name ?? "", values.join(" ")];
    }),
  );

const INPUT: CspInput = {
  themeScriptHash: "sha256-abc",
  identityOrigin: "https://login.example.com",
  mediaOrigin: null,
};

const policy = (overrides: Partial<CspInput> = {}): string =>
  contentSecurityPolicy({ ...INPUT, ...overrides });

describe("content security policy", () => {
  it("denies everything by default", () => {
    expect(directives(policy()).get("default-src")).toBe("'none'");
  });

  it("allows scripts from this origin, and the pinned inline script", () => {
    expect(directives(policy()).get("script-src")).toBe("'self' 'sha256-abc'");
  });

  // The Self-hosted edition's document has no inline script, so its policy names no hash: a hash
  // for a script that does not exist reads as a requirement to the next person editing this.
  it("admits no inline script at all for a build whose documents carry none", () => {
    expect(directives(policy({ themeScriptHash: null })).get("script-src")).toBe("'self'");
  });

  it("never permits unsafe-inline for scripts", () => {
    const scriptSrc = directives(policy()).get("script-src");
    expect(scriptSrc).toBeDefined();
    expect(scriptSrc).not.toContain("'unsafe-inline'");
  });

  it("names no media host when images are served from this origin", () => {
    expect(directives(policy()).get("img-src")).toBe("'self' blob:");
  });

  it("names the media host images are served from when it is another", () => {
    expect(directives(policy({ mediaOrigin: "https://media.example.com" })).get("img-src")).toBe(
      "'self' blob: https://media.example.com",
    );
  });

  it("allows stylesheets from this origin plus inline styles, for both React's style prop and its runtime-injected <style> element", () => {
    expect(directives(policy()).get("style-src")).toBe("'self' 'unsafe-inline'");
  });

  it("allows fonts only from this origin", () => {
    expect(directives(policy()).get("font-src")).toBe("'self'");
  });

  it("allows the web app manifest only from this origin", () => {
    expect(directives(policy()).get("manifest-src")).toBe("'self'");
  });

  it("allows form submissions only to this origin and the identity provider", () => {
    expect(directives(policy()).get("form-action")).toBe("'self' https://login.example.com");
  });

  it("allows the OIDC round trip to reach the identity provider, and nothing else", () => {
    expect(directives(policy()).get("connect-src")).toBe("'self' https://login.example.com");
  });

  // frame-src falls back to default-src 'none' rather than naming a host nothing uses.
  it("frames nothing", () => {
    expect(directives(policy()).has("frame-src")).toBe(false);
  });

  it("forbids being framed", () => {
    expect(directives(policy()).get("frame-ancestors")).toBe("'none'");
  });

  it("pins the base URI and forbids plugins", () => {
    const parsed = directives(policy());
    expect(parsed.get("base-uri")).toBe("'none'");
    expect(parsed.get("object-src")).toBe("'none'");
  });
});

describe("the image policy", () => {
  it("is the one the backend serves an uploaded image under", () => {
    expect(MEDIA_POLICY).toBe("default-src 'none'; sandbox");
  });
});
