import { z } from "zod";

import { ApiError } from "@/lib/api-client";

/** Mirrors the backend's ReportSubmission caps, so a reporter is told before losing a round trip. */
export const SUMMARY_MAX = 120;
export const DETAIL_MAX = 4000;

export const SUPPORT_EMAIL = "support@axonia.dev";

const categorySchema = z.enum(["INCIDENT", "ENHANCEMENT"]);
export type ReportCategory = z.infer<typeof categorySchema>;

const blockingSchema = z.enum(["MINOR", "MAJOR", "CRITICAL"]);
export type Blocking = z.infer<typeof blockingSchema>;

// A blocking level belongs to an incident and only an incident: the two categories
// route to different destinations with different downstream automation, so a level
// on an enhancement is not merely unused, it is a mis-shaped report.
export const reportDraftSchema = z
  .object({
    category: categorySchema,
    blocking: blockingSchema.optional(),
    summary: z.string().trim().min(1).max(SUMMARY_MAX),
    detail: z.string().trim().min(1).max(DETAIL_MAX),
  })
  .refine(
    (draft) =>
      draft.category === "INCIDENT"
        ? draft.blocking !== undefined
        : draft.blocking === undefined,
    { message: "A blocking level belongs to an incident", path: ["blocking"] },
  );
export type ReportDraft = z.infer<typeof reportDraftSchema>;

export const submittedReportSchema = z.object({ reference: z.string() });
export type SubmittedReport = z.infer<typeof submittedReportSchema>;

export type SubmitErrorKind = "undeliverable" | "rate_limited" | "unknown";

const UNDELIVERABLE_CODE = "REPORT_UNDELIVERABLE";
const RATE_LIMITED_CODE = "REPORT_RATE_LIMITED";

export function classifySubmitError(error: unknown): SubmitErrorKind {
  if (!(error instanceof ApiError)) return "unknown";
  if (error.code === UNDELIVERABLE_CODE) return "undeliverable";
  if (error.code === RATE_LIMITED_CODE) return "rate_limited";
  return "unknown";
}

/**
 * Every message names the mail fallback: this surface is reached by people something already failed.
 * The address is left in the sentence rather than appended by the caller so the whole line reads as
 * written here; the form turns that one substring into a mailto link.
 */
export function submitErrorMessage(kind: SubmitErrorKind): string {
  if (kind === "rate_limited") {
    return `That is a lot of reports in one hour. Wait a little, or reach ${SUPPORT_EMAIL}.`;
  }
  if (kind === "undeliverable") {
    return `Could not send that. Try again, or reach ${SUPPORT_EMAIL}.`;
  }
  return `Something went wrong. Try again, or reach ${SUPPORT_EMAIL}.`;
}

export interface SupportGateway {
  /** Files a report. The page and browser are attached by the gateway, not by the caller. */
  submitReport(draft: ReportDraft): Promise<SubmittedReport>;
}
