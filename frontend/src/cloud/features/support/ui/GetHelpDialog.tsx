import { useState } from "react";

import type {
  Blocking,
  ReportCategory,
} from "@/cloud/features/support/domain/report";
import { Dialog } from "@/components/ui/Dialog";

import { HelpRouteChooser } from "./HelpRouteChooser";
import { ReportForm } from "./ReportForm";
import { ReportSent } from "./ReportSent";

type Stage =
  | { kind: "chooser" }
  | { kind: "form"; category: ReportCategory }
  | { kind: "sent"; reference: string };

const CHOOSER: Stage = { kind: "chooser" };

/**
 * Extracted so the component body carries one `||`/`&&` less: every one of them counts toward
 * the gate's cyclomatic-complexity cap, on top of the three already spent choosing which stage
 * to render. Empty means every draft field is still at its starting value - `blocking` included,
 * so pre-selecting a level without typing anything still counts as "started".
 */
function shouldClearDraftOnClose(
  stage: Stage,
  summary: string,
  detail: string,
  blocking: Blocking | undefined,
): boolean {
  if (stage.kind === "sent") return true;
  return summary === "" && detail === "" && blocking === undefined;
}

/**
 * One dialog, three stages. The stage resets to the chooser whenever the dialog closes, so reopening always starts
 * from the same two routes rather than resuming whatever stage an earlier visit left off on.
 *
 * The typed draft (`summary`/`detail`/`blocking`) is separate state that survives that reset on purpose: `Dialog`
 * stays dismissable (Escape, a backdrop click), and a member holding a report they have not sent yet is one stray
 * click away from losing it. The draft is cleared only once a report is actually sent, or if it was never started -
 * never merely because the dialog closed.
 *
 * `blocking` is only ever read by `ReportForm` when `category === "INCIDENT"` - `buildDraft` there omits it entirely
 * for an enhancement - so a restored level surviving a route switch from incident to enhancement cannot make its way
 * into a mis-shaped enhancement report; it is simply inert until the member switches back.
 *
 * The reset is adjusted state during render (comparing against a tracked previous `isOpen`) rather than an effect:
 * the effect form would set state synchronously on the very render that just closed the dialog, forcing an extra
 * cascading render for no visible benefit.
 */
export function GetHelpDialog({
  isOpen,
  onOpenChange,
}: Readonly<{ isOpen: boolean; onOpenChange: (isOpen: boolean) => void }>) {
  const [stage, setStage] = useState<Stage>(CHOOSER);
  const [wasOpen, setWasOpen] = useState(isOpen);
  const [summary, setSummary] = useState("");
  const [detail, setDetail] = useState("");
  const [blocking, setBlocking] = useState<Blocking | undefined>(undefined);

  if (isOpen !== wasOpen) {
    setWasOpen(isOpen);
    if (!isOpen) {
      if (shouldClearDraftOnClose(stage, summary, detail, blocking)) {
        setSummary("");
        setDetail("");
        setBlocking(undefined);
      }
      setStage(CHOOSER);
    }
  }

  const close = () => onOpenChange(false);

  return (
    <Dialog isOpen={isOpen} onOpenChange={onOpenChange} title="Get help">
      {stage.kind === "chooser" && (
        <HelpRouteChooser
          onChoose={(category) => setStage({ kind: "form", category })}
          onClose={close}
        />
      )}
      {stage.kind === "form" && (
        <ReportForm
          category={stage.category}
          summary={summary}
          detail={detail}
          blocking={blocking}
          onSummaryChange={setSummary}
          onDetailChange={setDetail}
          onBlockingChange={setBlocking}
          onSent={(reference) => setStage({ kind: "sent", reference })}
          onCancel={close}
        />
      )}
      {stage.kind === "sent" && (
        <ReportSent reference={stage.reference} onDone={close} />
      )}
    </Dialog>
  );
}
