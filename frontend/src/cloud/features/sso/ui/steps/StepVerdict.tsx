import { RefreshCw } from "lucide-react";
import type { ReactNode } from "react";

import { Button } from "@/components/ui/Button";
import type { StatusTone } from "@/components/ui/StatusChip";
import { StatusChip } from "@/components/ui/StatusChip";

/**
 * When something was last looked at, in words rather than as an ISO stamp.
 *
 * Exported because the sign-in test's link carries an expiry that has to read the same way as
 * every other stamp on the walk: two formats for the same kind of fact, on the same page, is a
 * reader's problem rather than a developer's.
 */
export function formatStamp(iso: string): string {
  const at = new Date(iso);
  if (Number.isNaN(at.getTime())) {
    return iso;
  }
  return new Intl.DateTimeFormat("en-GB", {
    dateStyle: "medium",
    timeStyle: "short",
  }).format(at);
}

interface StepVerdictProps {
  tone: StatusTone;
  /** Two or three words naming the state, never a sentence. */
  label: string;
  /** What the label leaves out. Omitted wherever the label already says the whole thing. */
  detail?: string | undefined;
  /** When the fact was established, and null while it never was. */
  stampedAt: string | null;
  /** The word before the stamp: "Checked", "Last tested", "Recorded". */
  stampLabel?: string;
  /**
   * A machine-written string from whatever ran the check, shown verbatim and marked as such.
   *
   * Never a substitute for `detail`. A diagnostic names an alias, a config key or a set of
   * domains, so it is the fastest way to find the fault and the worst possible way to say what
   * the fault is; the step's own sentence, which is the only place a remedy is offered, has to
   * survive beside it rather than be replaced by it.
   */
  diagnostic?: string | null;
  /**
   * A control belonging to this fact, drawn at the end of the chip's own line.
   *
   * Here rather than in the step's button row because a control that changes a verdict has to sit
   * on the verdict: the sign-in test's refresh used to be a second full-size button beside "Create
   * a test link", equal in weight to the step's real action and four lines away from the thing it
   * updates. Whatever a caller passes is expected to be quiet - the stamp beside it is 12px muted
   * text, and this row is not a place for a second primary.
   */
  action?: ReactNode;
}

/**
 * One step's own fact, drawn the same way in every step of the walk.
 *
 * Shared rather than repeated because the whole design rests on a tick meaning the same thing
 * everywhere: five steps each growing their own chip would let one of them drift into looking
 * more certain than its fact is. The words are the caller's, since only the caller knows what
 * its check consists of; the shape is not.
 */
export function StepVerdict({
  tone,
  label,
  detail,
  stampedAt,
  stampLabel = "Checked",
  diagnostic = null,
  action,
}: Readonly<StepVerdictProps>) {
  return (
    <div className="bg-surface-sunken flex flex-col gap-2 rounded-lg p-5">
      <div className="flex flex-wrap items-center gap-2">
        <StatusChip tone={tone} label={label} />
        {stampedAt !== null && (
          <span className="text-muted-foreground text-xs">
            {`${stampLabel} ${formatStamp(stampedAt)}`}
          </span>
        )}
        {action !== undefined && <div className="ml-auto">{action}</div>}
      </div>
      {detail !== undefined && (
        <p className="text-muted-foreground text-sm">{detail}</p>
      )}
      {diagnostic !== null && (
        <div className="flex flex-col gap-1">
          <span className="text-muted-foreground text-sm">Diagnostic</span>
          {/* break-words, not break-all: these are sentences with a long alias in them, so
              splitting mid-word where a space would do costs legibility for nothing. The alias
              itself still breaks when it has to. */}
          <code className="text-muted-foreground font-mono text-xs break-words">
            {diagnostic}
          </code>
        </div>
      )}
    </div>
  );
}

interface VerdictRefreshProps {
  isBusy: boolean;
  onPress: () => void;
}

/**
 * One word for every verdict that can be brought up to date, and no prop to vary it.
 *
 * The two steps that carry this control do different things behind it - the sign-in test re-reads
 * a verdict another browser wrote, the provider step re-runs the comparison and writes a new one -
 * and that difference is invisible to whoever presses it. Both mean "this may be stale, ask
 * again", which is what "Refresh" means.
 *
 * It is deliberately not "Resync". Nothing here syncs: `verifyConnection` only reads Keycloak's
 * installed mappers and compares them, and axonia holds no client secret to re-push with - there
 * is no column for one, because the secret lives only inside Keycloak. A button promising a repair
 * it cannot perform would send an administrator staring at an unchanged red chip, which is the
 * defect roadmap 0075 exists to prevent. The repair is re-saving the connection, and the failing
 * verdict says so.
 */
const LABEL = "Refresh";

/**
 * The control the {@link StepVerdict} `action` slot is shaped for, shared by every step that has
 * one.
 *
 * Ghost, small, and muted rather than primary: it sits on the same line as a 12px timestamp, and
 * two steps each growing their own would be how one of them ends up reading as the step's real
 * action. Which is what both of these were before - a second full-size button in the step's button
 * row, equal in weight to the one control that does the work.
 *
 * The spinner is gated through `motion-safe:`, as every animation in this codebase is.
 */
export function VerdictRefresh({
  isBusy,
  onPress,
}: Readonly<VerdictRefreshProps>) {
  return (
    <Button
      variant="ghost"
      size="sm"
      className="text-muted-foreground hover:text-foreground hover:bg-surface"
      onPress={onPress}
      isDisabled={isBusy}
    >
      <RefreshCw
        size={14}
        aria-hidden
        className={isBusy ? "motion-safe:animate-spin" : undefined}
      />
      {LABEL}
    </Button>
  );
}
