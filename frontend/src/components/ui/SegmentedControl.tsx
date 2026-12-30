import { useId } from "react";
import { Label, ToggleButton, ToggleButtonGroup } from "react-aria-components";

import {
  segmentedGroupClass,
  segmentedItemClass,
  segmentedPickedClass,
} from "@/components/ui/segmented-styles";
import { cn } from "@/lib/cn";

interface SegmentedOption {
  id: string;
  label: string;
  /** Live item count rendered after the label; lighter than the label. */
  count?: number;
}

interface SegmentedControlProps {
  /** Accessible name for the group; rendered visibly unless `hideLabel`. */
  label: string;
  value: string;
  options: ReadonlyArray<SegmentedOption>;
  onChange: (value: string) => void;
  hideLabel?: boolean;
  /** `sm` tightens each option for a control that sits inside a card. */
  size?: "md" | "sm";
  className?: string;
}

const groupClass = cn(
  segmentedGroupClass,
  "ring-border-strong ring-1 ring-inset",
);

const buttonClass = cn(segmentedItemClass, segmentedPickedClass);

/**
 * A pill-style single-choice segmented control over a small fixed set of
 * options. Single selection that can never be empty, so `value` is always one of
 * the option ids. Used where a toggle reads better than a dropdown (e.g. picking
 * the source of a new slot: backlog vs. a brand-new topic).
 */
export function SegmentedControl({
  label,
  value,
  options,
  onChange,
  hideLabel,
  size = "md",
  className,
}: Readonly<SegmentedControlProps>) {
  const labelId = useId();
  return (
    // `min-w-0`: this wrapper, not the track, is the flex item when a caller sets a control
    // beside the group, so it is the one that has to be allowed to shrink for the track
    // inside it to wrap rather than push that control off a phone.
    <div className={cn("flex min-w-0 flex-col gap-1.5", className)}>
      <Label
        id={labelId}
        className={cn(
          "text-foreground text-sm font-semibold",
          hideLabel && "sr-only",
        )}
      >
        {label}
      </Label>
      <ToggleButtonGroup
        selectionMode="single"
        disallowEmptySelection
        selectedKeys={[value]}
        onSelectionChange={(keys) => {
          const next = [...keys][0];
          if (next != null) {
            onChange(String(next));
          }
        }}
        aria-labelledby={labelId}
        className={groupClass}
      >
        {options.map((option) => (
          <ToggleButton
            key={option.id}
            id={option.id}
            className={cn(
              buttonClass,
              size === "sm" && "min-h-8 px-3 py-1 text-xs",
            )}
          >
            {option.label}
            {option.count !== undefined && (
              <span className="ml-1.5 font-normal tabular-nums">
                {option.count}
              </span>
            )}
          </ToggleButton>
        ))}
      </ToggleButtonGroup>
    </div>
  );
}
