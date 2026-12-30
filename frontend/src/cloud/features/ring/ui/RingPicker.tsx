import { Ban } from "lucide-react";
import type { KeyboardEvent } from "react";

import { cn } from "@/lib/cn";

import { type Ring, RINGS } from "../domain/ring";
import { maskedRingStyle } from "./ring-tokens";

type Choice = Ring | null;

const CHOICES: ReadonlyArray<Choice> = [null, ...RINGS];

const RING_LABELS: Record<Ring, string> = {
  GOLD: "Gold",
  VIOLET: "Violet",
  TEAL: "Teal",
  EMBER: "Ember",
  STEEL: "Steel",
  FERN: "Fern",
};

const ARROW_STEP: Partial<Record<string, number>> = {
  ArrowRight: 1,
  ArrowDown: 1,
  ArrowLeft: -1,
  ArrowUp: -1,
};

function optionId(choice: Choice): string {
  return `ring-option-${choice ?? "NONE"}`;
}

function Swatch({
  ring,
  selected,
}: Readonly<{ ring: Ring; selected: boolean }>) {
  return (
    <>
      <span
        data-testid={`ring-swatch-gradient-${ring}`}
        className="absolute inset-0 rounded-full"
        style={maskedRingStyle(ring, "3px")}
      />
      <span
        className={cn(
          "size-5 rounded-full transition-colors",
          selected ? "bg-foreground/85" : "bg-surface-sunken",
        )}
      />
    </>
  );
}

function BareSwatch({ selected }: Readonly<{ selected: boolean }>) {
  return (
    <span
      className={cn(
        "border-border-strong absolute inset-0 grid place-items-center rounded-full border border-dashed",
        selected ? "text-foreground" : "text-muted-foreground",
      )}
    >
      <Ban className="size-4" />
    </span>
  );
}

/**
 * No ring, or one of the catalogue's, each drawn in its own gradient. One tab stop, on the choice
 * made, and the arrow keys move and choose, as in a native radio group. The options stay enabled
 * while a choice is being saved: disabling the focused one would drop the keyboard's focus.
 */
export function RingPicker({
  value,
  onChoose,
}: Readonly<{ value: Choice; onChoose: (choice: Choice) => void }>) {
  function handleKeyDown(
    event: KeyboardEvent<HTMLButtonElement>,
    index: number,
  ) {
    const step = ARROW_STEP[event.key];
    if (step === undefined) return;
    event.preventDefault();
    const target = CHOICES.at((index + step) % CHOICES.length) ?? null;
    onChoose(target);
    document.getElementById(optionId(target))?.focus();
  }

  return (
    <div
      role="radiogroup"
      aria-label="Ring"
      className="flex flex-wrap justify-center gap-x-3 gap-y-4 sm:justify-start"
    >
      {CHOICES.map((choice, index) => {
        const selected = value === choice;
        return (
          <button
            key={optionId(choice)}
            id={optionId(choice)}
            type="button"
            role="radio"
            aria-checked={selected}
            tabIndex={selected ? 0 : -1}
            onClick={() => onChoose(choice)}
            onKeyDown={(event) => handleKeyDown(event, index)}
            className="focus-visible:ring-focus-ring flex w-14 cursor-pointer flex-col items-center gap-2 rounded-md py-2 focus-visible:ring-2 focus-visible:outline-none"
          >
            <span
              aria-hidden
              className={cn(
                "relative grid size-9 place-items-center rounded-full",
                selected &&
                  "outline-foreground/30 outline-2 outline-offset-[3px]",
              )}
            >
              {choice === null ? (
                <BareSwatch selected={selected} />
              ) : (
                <Swatch ring={choice} selected={selected} />
              )}
            </span>
            <span
              className={cn(
                "text-xs",
                selected
                  ? "text-foreground font-semibold"
                  : "text-muted-foreground",
              )}
            >
              {choice === null ? "None" : RING_LABELS[choice]}
            </span>
          </button>
        );
      })}
    </div>
  );
}
