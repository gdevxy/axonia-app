import { useAuth } from "@/auth/session";
import { useSubmitReport } from "@/cloud/features/support/api/use-submit-report";
import type {
  Blocking,
  ReportCategory,
} from "@/cloud/features/support/domain/report";
import {
  DETAIL_MAX,
  reportDraftSchema,
  SUMMARY_MAX,
} from "@/cloud/features/support/domain/report";
import { Button } from "@/components/ui/Button";
import { DialogFooter } from "@/components/ui/DialogFooter";
import { TextArea } from "@/components/ui/TextArea";
import { TextInput } from "@/components/ui/TextInput";
import { useMe } from "@/features/identity/api/use-me";
import { resolveAccountEmail } from "@/features/identity/ui/account-identity";

import { BlockingChoice } from "./BlockingChoice";
import { SubmitError } from "./SubmitError";

const REPLY_TO_SUFFIX =
  "Leave out passwords and anything that does not belong in a ticket.";

/**
 * Extracted so the component body carries one ternary less: every `?.`/`??` counts toward the
 * gate's cyclomatic-complexity cap, and this is the one branch the brief calls out by name.
 */
function replyToNotice(replyTo: string | undefined): string {
  if (replyTo === undefined) return REPLY_TO_SUFFIX;
  return `A reply will go to ${replyTo}. ${REPLY_TO_SUFFIX}`;
}

function buildDraft(
  category: ReportCategory,
  summary: string,
  detail: string,
  blocking: Blocking | undefined,
) {
  if (category === "INCIDENT" && blocking !== undefined) {
    return { category, summary, detail, blocking };
  }
  return { category, summary, detail };
}

/**
 * The form for both automated routes. An incident carries a blocking level and an enhancement does not, which is the
 * only difference between them, so one component serves both rather than two near-copies drifting apart.
 *
 * The single rule worth protecting in review: a failed send NEVER clears this form. Losing somebody's bug report while
 * telling them the bug reporter is broken is the worst available first impression of the feature.
 *
 * {@code summary}, {@code detail} and {@code blocking} are all owned by the caller rather than local state, so an
 * accidental dismissal of the dialog around this form (Escape, a backdrop click) does not lose any of them - the
 * caller decides when they are safe to clear.
 */
export function ReportForm({
  category,
  summary,
  detail,
  blocking,
  onSummaryChange,
  onDetailChange,
  onBlockingChange,
  onSent,
  onCancel,
}: Readonly<{
  category: ReportCategory;
  summary: string;
  detail: string;
  blocking: Blocking | undefined;
  onSummaryChange: (value: string) => void;
  onDetailChange: (value: string) => void;
  onBlockingChange: (value: Blocking) => void;
  onSent: (reference: string) => void;
  onCancel: () => void;
}>) {
  const auth = useAuth();
  const me = useMe();
  const submit = useSubmitReport();

  const replyTo = resolveAccountEmail(me.data, auth.user?.profile);
  const draft = buildDraft(category, summary, detail, blocking);
  const isValid = reportDraftSchema.safeParse(draft).success;

  function send() {
    submit.mutate(reportDraftSchema.parse(draft), {
      onSuccess: (sent) => onSent(sent.reference),
    });
  }

  return (
    <>
      <TextInput
        label="In one line, what is this about?"
        value={summary}
        onChange={onSummaryChange}
        isRequired
        maxLength={SUMMARY_MAX}
        placeholder="Publish button blanks the page"
      />
      {category === "INCIDENT" && (
        <BlockingChoice value={blocking} onChange={onBlockingChange} />
      )}
      <TextArea
        label="What happened?"
        value={detail}
        onChange={onDetailChange}
        isRequired
        rows={4}
        maxLength={DETAIL_MAX}
        placeholder="I clicked Publish on the session and the page went blank. Tried twice."
      />
      <p className="text-muted-foreground text-xs">{replyToNotice(replyTo)}</p>
      {submit.isError && <SubmitError error={submit.error} />}
      <DialogFooter>
        <Button variant="secondary" onPress={onCancel}>
          Cancel
        </Button>
        <Button onPress={send} isDisabled={!isValid || submit.isPending}>
          {submit.isError ? "Try again" : "Send report"}
        </Button>
      </DialogFooter>
    </>
  );
}
