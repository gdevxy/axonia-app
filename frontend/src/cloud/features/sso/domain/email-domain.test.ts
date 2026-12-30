import { describe, expect, it } from "vitest";

import {
  EMAIL_DOMAIN_HINT,
  validateEmailDomain,
} from "@/cloud/features/sso/domain/email-domain";

describe("validateEmailDomain", () => {
  it.each([
    "example.com",
    "sub.example.co.uk",
    "axoniadev.onmicrosoft.com",
    "ACME.Example",
    "  acme.example  ",
  ])("accepts %j", (domain) => {
    expect(validateEmailDomain(domain)).toBeNull();
  });

  it.each([
    "",
    "example",
    "acme .com",
    "user@acme.com",
    "-acme.com",
    "acme-.com",
    ".acme.com",
    "acme..com",
  ])("rejects %j", (domain) => {
    expect(validateEmailDomain(domain)).toBe(EMAIL_DOMAIN_HINT);
  });

  it("rejects a domain longer than 253 characters", () => {
    const label = "a".repeat(61);
    const domain = `${label}.${label}.${label}.${label}.example.com`;
    expect(validateEmailDomain(domain)).toBe(EMAIL_DOMAIN_HINT);
  });
});
