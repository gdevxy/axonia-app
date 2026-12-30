import { apiFetch } from "@/lib/api-client";

import type { ReportDraft, SupportGateway } from "../domain/report";
import { submittedReportSchema } from "../domain/report";

/**
 * The page and the browser are the only facts the client contributes. Everything else a report carries - the
 * organization, the reporter, their permissions - is resolved by the backend from the token, so
 * there is nothing else here to send and nothing a caller could substitute.
 */
export const httpSupportGateway: SupportGateway = {
  async submitReport(draft: ReportDraft) {
    const data = await apiFetch<unknown>("/axonia/support/reports", {
      method: "POST",
      body: JSON.stringify({
        ...draft,
        page: window.location.pathname,
        browser: navigator.userAgent,
      }),
    });
    return submittedReportSchema.parse(data);
  },
};
