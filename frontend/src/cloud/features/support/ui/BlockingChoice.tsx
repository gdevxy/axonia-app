import {
  Label,
  RadioButton,
  RadioField,
  RadioGroup,
} from "react-aria-components";

import type { Blocking } from "@/cloud/features/support/domain/report";
import { cn } from "@/lib/cn";

const OPTIONS = [
  {
    id: "MINOR",
    label: "Minor",
    description: "It is wrong, but I can carry on.",
    level: 1,
    tone: "bg-muted-foreground",
  },
  {
    id: "MAJOR",
    label: "Major",
    description: "I have a workaround, and it costs me time.",
    level: 2,
    tone: "bg-warning",
  },
  {
    id: "CRITICAL",
    label: "Critical",
    description: "I cannot do what I came here to do.",
    level: 3,
    tone: "bg-danger",
  },
] as const;

const BARS = [
  { bar: 1, height: "h-1.5" },
  { bar: 2, height: "h-2.5" },
  { bar: 3, height: "h-3.5" },
] as const;

/**
 * Three rising bars, filled up to this option's level. Drawn here rather than taken from the icon set because the
 * unfilled bars have to stay visible: an icon that shows only the filled ones renders the lowest level as almost
 * nothing, and a scale you cannot see the top of is not a scale.
 */
function SeverityMeter({
  level,
  tone,
}: Readonly<{ level: number; tone: string }>) {
  return (
    <span
      aria-hidden
      className="mt-0.5 flex h-4 w-4 shrink-0 items-end gap-0.5"
    >
      {BARS.map(({ bar, height }) => (
        <span
          key={bar}
          className={cn(
            "w-1 rounded-xs",
            height,
            bar <= level ? tone : "bg-border-strong",
          )}
        />
      ))}
    </span>
  );
}

/**
 * A severity scale rather than three cards of prose. The rising bars and the grey-amber-red run carry the order of
 * magnitude before any word is read, which is the whole job here: somebody reporting a broken page should not have to
 * compare two paragraphs to place their own problem.
 *
 * Its own rows rather than ChoiceCards, which is a two-column grid shared with another feature: three options in two
 * columns wrap to 2 + 1, and that ragged gap destroys exactly the ordering this control exists to show.
 *
 * The label travels into the mail subject and becomes the issue's label, so these words are the words a triager reads.
 * The severity name is the scale everybody already knows; the sentence beside it keeps the choice grounded in what the
 * reporter can actually judge, which is their own morning, not our priority queue.
 */
export function BlockingChoice({
  value,
  onChange,
}: Readonly<{
  value: Blocking | undefined;
  onChange: (value: Blocking) => void;
}>) {
  return (
    <RadioGroup
      value={value ?? ""}
      onChange={(next) => onChange(next as Blocking)}
      className="flex flex-col gap-1.5"
    >
      <Label className="text-foreground text-sm font-medium">
        How much is this issue blocking?
      </Label>
      <div className="flex flex-col gap-2">
        {OPTIONS.map(({ id, label, description, level, tone }) => (
          <RadioField
            key={id}
            value={id}
            className={({ isSelected }) =>
              cn(
                "border-border rounded-md border transition-colors",
                isSelected
                  ? "border-primary bg-[color-mix(in_srgb,var(--primary)_8%,var(--surface))]"
                  : "hover:bg-surface-sunken",
              )
            }
          >
            <RadioButton
              className={({ isFocusVisible }) =>
                cn(
                  "flex cursor-pointer items-start gap-3 rounded-md px-3 py-2.5 outline-none",
                  isFocusVisible && "ring-focus-ring ring-2",
                )
              }
            >
              <SeverityMeter level={level} tone={tone} />
              <span className="flex flex-wrap items-baseline gap-x-2">
                <span className="text-foreground text-sm font-medium">
                  {label}
                </span>
                <span className="text-muted-foreground text-xs">
                  {description}
                </span>
              </span>
            </RadioButton>
          </RadioField>
        ))}
      </div>
    </RadioGroup>
  );
}
