import { Check, ChevronRight, X } from "lucide-react";
import { Button as AriaButton } from "react-aria-components";

import type {
  ConnectionStep,
  ConnectionStepView,
  StepId,
  StepState,
} from "@/cloud/features/sso/domain/connection-steps";
import { cn } from "@/lib/cn";

interface ConnectionStepRailProps {
  steps: readonly ConnectionStepView[];
  /** The step whose card is on screen, which is what the pills mark. */
  viewing: StepId | undefined;
  onSelect: (id: StepId) => void;
}

// Every literal spelled out per state, never built from a variable: a class name
// assembled with `${}` is invisible to Tailwind's scanner and never generated.
const PILL_CLASS: Record<StepState, string> = {
  done: "border-success/40 bg-success/10",
  failed: "border-danger/40 bg-danger/10",
  unproved: "border-warning/40 bg-warning/10",
  open: "border-border bg-surface",
};

/** The accent the pill being read wears, whatever its own state says. */
const VIEWING_PILL_CLASS = "border-primary bg-primary/10";

const LABEL_CLASS: Record<StepState, string> = {
  done: "text-foreground",
  failed: "text-danger-ink",
  unproved: "text-foreground",
  open: "text-muted-foreground",
};

const MARKER_CLASS: Record<StepState, string> = {
  done: "border-success bg-success text-success-foreground",
  failed: "border-danger bg-danger text-danger-foreground",
  unproved: "border-warning bg-warning text-warning-foreground",
  open: "border-border-strong bg-surface text-muted-foreground",
};

const SEGMENT_CLASS: Record<StepState, string> = {
  done: "bg-success",
  failed: "bg-danger",
  unproved: "bg-warning",
  open: "bg-border-strong",
};

// The one sentence assistive technology gets for a step's state, since the marker beside it
// is `aria-hidden` - without this, done/failed/open all announce identically and an
// administrator using a screen reader cannot tell the sign-in test failed.
//
// "Not proved yet" rather than "Outstanding" for `unproved`, because the difference is the whole
// point of that state: axonia checked what it can see and what it saw settles nothing.
const STATE_DESCRIPTION: Record<StepState, string> = {
  done: "Completed",
  failed: "Failed",
  unproved: "Not proved yet",
  open: "Not started yet",
};

function StepMarkerIcon({
  state,
  index,
}: Readonly<{ state: StepState; index: number }>) {
  if (state === "done") return <Check size={13} />;
  if (state === "failed") return <X size={13} />;
  return <>{index + 1}</>;
}

interface StepButtonProps {
  step: ConnectionStep;
  index: number;
  state: StepState;
  isViewing: boolean;
  onSelect: (id: StepId) => void;
}

function StepButton({
  step,
  index,
  state,
  isViewing,
  onSelect,
}: Readonly<StepButtonProps>) {
  return (
    <AriaButton
      {...(isViewing ? { "aria-current": "step" as const } : {})}
      onPress={() => {
        onSelect(step.id);
      }}
      className={cn(
        "inline-flex min-h-11 cursor-pointer items-center gap-2 rounded-full border px-4 text-sm transition-colors",
        isViewing ? VIEWING_PILL_CLASS : PILL_CLASS[state],
      )}
    >
      <span
        aria-hidden
        className={cn(
          "inline-flex size-5 flex-none items-center justify-center rounded-full border text-xs font-semibold",
          MARKER_CLASS[state],
        )}
      >
        <StepMarkerIcon state={state} index={index} />
      </span>
      <span
        className={cn(
          "whitespace-nowrap",
          isViewing ? "text-foreground font-semibold" : LABEL_CLASS[state],
        )}
      >
        {step.label}
      </span>
      <span className="sr-only">{`${STATE_DESCRIPTION[state]}.`}</span>
    </AriaButton>
  );
}

/**
 * The walk's position and its checked facts, in one control, saying them with two different
 * marks. A tick means the step's own fact came back positive - never that an administrator merely
 * opened the tab - so `states` (from
 * {@link import("@/cloud/features/sso/domain/connection-steps").stepStates}) decides every marker;
 * nothing here re-derives a step's status from anything else. Nothing here is ever disabled
 * either: the one step this design used to lock is gone, and a step not reached yet is one an
 * administrator may read ahead to.
 *
 * Position is the caller's answer, not this one's, and the pill is where it is drawn. That
 * separation is why a step can be amber and read at once: an administrator standing on Connect,
 * with the metadata in and nothing proved, sees the accent for where they are and the amber for
 * what is still unsettled, rather than one mark trying to say both.
 *
 * The chevrons say the pills are an order rather than a set of tabs, which matters most on the
 * step whose own card gives no clue that three more follow it.
 *
 * Below `sm` the pills give way to a labelled progress line: four pills truncate to illegibility
 * on a phone width, where "Step 3 of 4 · Connect · Outstanding" over a segment bar says the same
 * thing - including the state, not only the position - in the space available.
 */
export function ConnectionStepRail({
  steps,
  viewing,
  onSelect,
}: Readonly<ConnectionStepRailProps>) {
  const viewedIndex = steps.findIndex((step) => step.id === viewing);
  const viewedStep = viewedIndex === -1 ? undefined : steps[viewedIndex];

  return (
    <nav aria-label="Connection setup steps">
      <ol className="hidden flex-wrap items-center gap-2 sm:flex">
        {steps.map((step, index) => (
          <li key={step.id} className="flex items-center gap-2">
            {index > 0 && (
              <ChevronRight
                size={14}
                aria-hidden
                className="text-muted-foreground/50 shrink-0"
              />
            )}
            <StepButton
              step={step}
              index={index}
              state={step.state}
              isViewing={step.id === viewing}
              onSelect={onSelect}
            />
          </li>
        ))}
      </ol>
      <div className="flex flex-col gap-2 sm:hidden">
        {viewedStep !== undefined && (
          <p className="text-muted-foreground text-sm font-medium">
            {`Step ${viewedIndex + 1} of ${steps.length} · ${viewedStep.label} · ${STATE_DESCRIPTION[viewedStep.state]}`}
          </p>
        )}
        <div className="flex gap-1">
          {steps.map((step) => (
            <span
              key={step.id}
              aria-hidden
              className={cn(
                "h-1.5 flex-1 rounded-full",
                SEGMENT_CLASS[step.state],
              )}
            />
          ))}
        </div>
      </div>
    </nav>
  );
}
