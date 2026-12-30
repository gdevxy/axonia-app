import { describe, expect, it } from "vitest";
import { contentSecurityPolicy } from "./csp";
import { CLOUD_CSP_INPUT } from "./index";
import { THEME_SCRIPT_HASH } from "./theme-script";

// The exact header the customer Worker sends. Pinned whole, because a policy that drifts by one
// source is a page that silently stops loading something, or starts loading it.
const CLOUD_HEADER =
  "default-src 'none'; script-src 'self' 'sha256-zM/cJcCw8v7PchVDwEKL5RYxlo3bQ3edkfbhyP66p1c='; style-src 'self' 'unsafe-inline'; img-src 'self' blob:; font-src 'self'; connect-src 'self' https://login.axonia.dev; manifest-src 'self'; form-action 'self' https://login.axonia.dev; frame-ancestors 'none'; base-uri 'none'; object-src 'none'";

describe("the Cloud edition's policy", () => {
  it("is exactly the header the Worker sends", () => {
    expect(contentSecurityPolicy(CLOUD_CSP_INPUT)).toBe(CLOUD_HEADER);
  });

  it("admits the theme bootstrap of index.html by the digest csp-hash.test.ts recomputes", () => {
    expect(CLOUD_CSP_INPUT.themeScriptHash).toBe(THEME_SCRIPT_HASH);
  });

  it("names no media host, because images are served from this origin", () => {
    expect(CLOUD_CSP_INPUT.mediaOrigin).toBeNull();
  });
});
