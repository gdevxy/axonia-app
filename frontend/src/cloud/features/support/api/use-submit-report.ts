import { useMutation } from "@tanstack/react-query";

import { httpSupportGateway } from "@/cloud/features/support/adapters/http-support-gateway";
import type {
  ReportDraft,
  SubmittedReport,
} from "@/cloud/features/support/domain/report";

/**
 * Files a report. Nothing is invalidated on success: a report is not part of any view the app renders, and the
 * reference the dialog shows comes straight from the response.
 */
export function useSubmitReport() {
  return useMutation({
    mutationFn: (draft: ReportDraft): Promise<SubmittedReport> =>
      httpSupportGateway.submitReport(draft),
  });
}
