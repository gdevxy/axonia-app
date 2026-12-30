import { describe, expect, it } from "vitest";

import { ApiError } from "@/lib/api-client";

import {
  classifySubmitError,
  DETAIL_MAX,
  reportDraftSchema,
  submitErrorMessage,
  SUMMARY_MAX,
} from "./report";

describe("reportDraftSchema", () => {
  const incident = {
    category: "INCIDENT" as const,
    blocking: "CRITICAL" as const,
    summary: "Publish blanks the page",
    detail: "I clicked Publish and it went blank.",
  };

  it("accepts an incident carrying a blocking level", () => {
    expect(reportDraftSchema.safeParse(incident).success).toBe(true);
  });

  it("accepts an enhancement without one", () => {
    const result = reportDraftSchema.safeParse({
      category: "ENHANCEMENT",
      summary: "Add dark mode",
      detail: "It would help at night.",
    });
    expect(result.success).toBe(true);
  });

  // The backend rejects this too. Catching it client-side means the reporter is
  // told before they lose a round trip, not instead of the server checking.
  it("rejects an enhancement carrying a blocking level", () => {
    const result = reportDraftSchema.safeParse({
      ...incident,
      category: "ENHANCEMENT",
    });
    expect(result.success).toBe(false);
  });

  it("rejects an incident missing one", () => {
    const result = reportDraftSchema.safeParse({
      category: "INCIDENT",
      summary: "It broke",
      detail: "Blank page.",
    });
    expect(result.success).toBe(false);
  });

  it("rejects a blank summary or detail", () => {
    expect(
      reportDraftSchema.safeParse({ ...incident, summary: "   " }).success,
    ).toBe(false);
    expect(
      reportDraftSchema.safeParse({ ...incident, detail: "" }).success,
    ).toBe(false);
  });

  it("caps the two text fields at the same lengths the backend does", () => {
    expect(
      reportDraftSchema.safeParse({
        ...incident,
        summary: "x".repeat(SUMMARY_MAX + 1),
      }).success,
    ).toBe(false);
    expect(
      reportDraftSchema.safeParse({
        ...incident,
        detail: "y".repeat(DETAIL_MAX + 1),
      }).success,
    ).toBe(false);
  });

  // Proves where the boundary actually sits, not just that some long string is
  // rejected: a schema capped one character short of the backend's would still
  // fail the reject-side case above while silently refusing text the server
  // would have accepted.
  it("accepts the two text fields at exactly the caps the backend allows", () => {
    expect(
      reportDraftSchema.safeParse({
        ...incident,
        summary: "x".repeat(SUMMARY_MAX),
      }).success,
    ).toBe(true);
    expect(
      reportDraftSchema.safeParse({
        ...incident,
        detail: "y".repeat(DETAIL_MAX),
      }).success,
    ).toBe(true);
  });
});

describe("classifySubmitError", () => {
  it("names an undeliverable report so the form can offer a retry", () => {
    const error = new ApiError(502, "nope", "REPORT_UNDELIVERABLE");
    expect(classifySubmitError(error)).toBe("undeliverable");
    expect(submitErrorMessage("undeliverable")).toContain("Try again");
  });

  it("names a spent budget separately, because retrying now will not help", () => {
    const error = new ApiError(429, "slow down", "REPORT_RATE_LIMITED");
    expect(classifySubmitError(error)).toBe("rate_limited");
  });

  it("falls back to unknown for anything uncoded", () => {
    expect(classifySubmitError(new Error("offline"))).toBe("unknown");
    expect(classifySubmitError(new ApiError(500, "boom"))).toBe("unknown");
  });

  // Every message must leave the member somewhere to go, since they only opened
  // this because something else had already failed them.
  it("always names the mail fallback", () => {
    for (const kind of ["undeliverable", "rate_limited", "unknown"] as const) {
      expect(submitErrorMessage(kind)).toContain("support@axonia.dev");
    }
  });
});
