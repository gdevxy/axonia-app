import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import {
  credentialsStepSchema,
  entraSamlSchema,
  refusalsOf,
} from "@/cloud/features/sso/domain/sso-connection-form";

const DIRECTORY = "a1b2c3d4-0000-4000-8000-0123456789ab";
const APPLICATION = "d4c3b2a1-0000-4000-8000-ba9876543210";

describe("entraSamlSchema", () => {
  it("requires both identifiers, because the metadata address is built from the pair", () => {
    const result = entraSamlSchema.safeParse({
      provider: "ENTRA",
      aadTenantId: DIRECTORY,
      samlApplicationId: "",
    });

    expect(result.success).toBe(false);
  });

  it("accepts a directory and an application", () => {
    const result = entraSamlSchema.safeParse({
      provider: "ENTRA",
      aadTenantId: DIRECTORY,
      samlApplicationId: APPLICATION,
    });

    expect(result.success).toBe(true);
  });

  // Both refinements run on one parse rather than the second waiting on the first, so an
  // administrator who typed neither identifier is told about both at once rather than one save
  // apart. Pinned rather than assumed: it is the whole reason the two rules can be stated
  // separately at all.
  it("names both identifiers at once when neither was typed", () => {
    const refusals = refusalsOf(
      entraSamlSchema.safeParse({
        provider: "ENTRA",
        aadTenantId: "",
        samlApplicationId: "",
      }),
    );

    expect(refusals).toEqual({
      aadTenantId: "A directory (tenant) ID is required for Entra.",
      samlApplicationId:
        "An application (client) ID is required for Entra over SAML.",
    });
  });

  // Both rules are keyed on the provider, so a provider that publishes its own metadata address is
  // asked for neither identifier: it has no directory to name and no application registration the
  // address could be built from. An unconditional rule here would refuse a form that draws no such
  // field, which is the dead save button `unshownRefusal` exists to prevent.
  it("asks a provider that publishes its own metadata address for neither identifier", () => {
    const result = entraSamlSchema.safeParse({
      provider: "GENERIC_SAML",
      aadTenantId: "",
      samlApplicationId: "",
    });

    expect(result.success).toBe(true);
  });
});

// The calendar's `minValue` disables past days in the popover alone: the date segments still take
// a typed year. Without a rule carrying the same floor, a mistyped 2025 parsed, validated and was
// sent, and the row it wrote is one the expiry warning fires on the moment it is saved. Only Date
// is faked, so `todayIso()` and the assertions agree on which day today is.
describe("credentialsStepSchema, the earliest expiry it will take", () => {
  const credential = {
    issuer: "https://okta.example",
    clientId: "client-1",
    clientSecret: "s3cr3t",
    secretExpiry: "DATED",
  };

  function parse(secretExpiresAt: string) {
    return credentialsStepSchema.safeParse({
      provider: "GENERIC_OIDC",
      aadTenantId: "",
      oidc: { ...credential, secretExpiresAt },
    });
  }

  beforeEach(() => {
    vi.useFakeTimers({ toFake: ["Date"] });
    vi.setSystemTime(new Date("2026-09-15T12:00:00Z"));
  });

  afterEach(() => vi.useRealTimers());

  it("refuses a date typed past the day the calendar would offer", () => {
    expect(refusalsOf(parse("2025-09-20T00:00:00Z"))).toEqual({
      "oidc.secretExpiresAt": "An expiry date cannot be in the past.",
    });
  });

  // The two bounds share `todayIso()`, so the day the calendar leaves enabled is a day the rule
  // takes. A floor that disagreed with the calendar by one day would refuse a date an
  // administrator was offered.
  it("takes today, which is the earliest day the calendar leaves enabled", () => {
    expect(parse("2026-09-15T00:00:00Z").success).toBe(true);
  });
});
