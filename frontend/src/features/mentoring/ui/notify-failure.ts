import { notifyError } from "@/components/ui/notice-queue";
import { mentoringErrorMessage } from "@/features/mentoring/mentoring-errors";

export function onFailure(error: unknown): void {
  notifyError(mentoringErrorMessage(error));
}
