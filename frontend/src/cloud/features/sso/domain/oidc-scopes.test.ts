import { describe, expect, it } from "vitest";

import {
  CHOOSABLE_SCOPES,
  choosableScopes,
  DEFAULT_SCOPES,
  IMPLIED_SCOPE,
  toScopeString,
} from "@/cloud/features/sso/domain/oidc-scopes";

describe("oidc scopes", () => {
  it("defaults to the three the attribute mappers actually read", () => {
    expect(DEFAULT_SCOPES).toBe("openid email profile");
  });

  it("offers email and profile back, and never the implied scope", () => {
    expect(CHOOSABLE_SCOPES.map((scope) => scope.name)).toEqual([
      "email",
      "profile",
    ]);
    expect(CHOOSABLE_SCOPES.map((scope) => scope.name)).not.toContain(
      IMPLIED_SCOPE,
    );
  });

  it("reads a value however it was spaced", () => {
    expect(choosableScopes("  openid   email \n profile ")).toEqual([
      "email",
      "profile",
    ]);
  });

  it("reads an empty field as no scopes rather than one blank scope", () => {
    expect(choosableScopes("   ")).toEqual([]);
  });

  it("counts a scope once however many times it was typed", () => {
    expect(choosableScopes("openid email openid email")).toEqual(["email"]);
  });

  // openid is drawn as a fact about the request rather than as an entry to remove, so it never
  // reaches the badges that can be.
  it("keeps the implied scope out of what can be removed", () => {
    expect(choosableScopes("openid email")).not.toContain(IMPLIED_SCOPE);
  });

  it("keeps a scope the catalogue never named, after the ones it did", () => {
    expect(choosableScopes("openid custom.read email")).toEqual([
      "email",
      "custom.read",
    ]);
  });

  it("sends the implied scope even when nothing else is chosen", () => {
    expect(toScopeString([])).toBe("openid");
  });

  it("writes the implied scope first, whatever order the badges are in", () => {
    expect(toScopeString(["profile", "email"])).toBe("openid email profile");
  });

  it("writes a scope back where it belongs rather than at the end", () => {
    expect(toScopeString(["profile", "custom.read", "email"])).toBe(
      "openid email profile custom.read",
    );
  });

  it("writes the implied scope once when a badge names it too", () => {
    expect(toScopeString(["openid", "email"])).toBe("openid email");
  });
});
