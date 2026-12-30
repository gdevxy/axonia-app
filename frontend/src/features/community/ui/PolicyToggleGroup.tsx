import { useId, useState } from "react";
import { SwitchButton, SwitchField, Text } from "react-aria-components";

import { SectionTitle } from "@/components/ui/SectionTitle";
import { SWITCH_CONTROL_INDENT } from "@/components/ui/Switch";
import { cn } from "@/lib/cn";

interface PolicyAxis<K extends string> {
  key: K;
  label: string;
  note?: string;
}

interface AxisRowProps {
  label: string;
  note: string | undefined;
  selected: boolean;
  danger: boolean;
  onChange: (next: boolean) => void;
}

/**
 * One switch row. Beyond toggling, it tells the truth about the current state —
 * "Organizers only" when closed, "All members" when open — and, on opening,
 * radiates a short glow ring from the track. Danger-zone rows glow amber.
 */
function AxisRow({
  label,
  note,
  selected,
  danger,
  onChange,
}: Readonly<AxisRowProps>) {
  const [pulsing, setPulsing] = useState(false);

  function handleChange(next: boolean) {
    onChange(next);
    if (next) setPulsing(true);
  }

  return (
    <SwitchField
      isSelected={selected}
      onChange={handleChange}
      className="flex flex-col gap-0.5"
    >
      <SwitchButton className="group flex flex-1 cursor-pointer items-center gap-3">
        <span
          aria-hidden="true"
          onAnimationEnd={() => setPulsing(false)}
          className={cn(
            "border-control-edge bg-surface-sunken group-data-[focus-visible]:ring-focus-ring flex h-6 w-11 shrink-0 rounded-full border p-0.5 transition-colors group-data-[focus-visible]:ring-2",
            danger
              ? "group-data-[selected]:border-warning group-data-[selected]:bg-warning [--policy-pulse-color:var(--warning)]"
              : "group-data-[selected]:border-primary group-data-[selected]:bg-primary",
            pulsing && "motion-safe:animate-[policy-pulse_500ms_ease-out]",
          )}
        >
          <span className="bg-muted-foreground group-data-[selected]:bg-primary-foreground size-4.5 rounded-full transition-transform group-data-[selected]:translate-x-5" />
        </span>
        <span className="text-foreground flex-1 text-left font-medium">
          {label}
        </span>
        <span
          aria-hidden="true"
          className="relative shrink-0 text-right text-sm"
        >
          <span className="text-muted-foreground transition-opacity group-data-[selected]:opacity-0">
            Organizers only
          </span>
          <span
            className={cn(
              "absolute top-0 right-0 opacity-0 transition-opacity group-data-[selected]:opacity-100",
              danger ? "text-warning-ink" : "text-success-ink",
            )}
          >
            All members
          </span>
        </span>
      </SwitchButton>
      {note !== undefined && (
        <Text
          slot="description"
          className={cn("text-muted-foreground text-sm", SWITCH_CONTROL_INDENT)}
        >
          {note}
        </Text>
      )}
    </SwitchField>
  );
}

function pillClass(hasOpen: boolean, danger: boolean): string {
  if (!hasOpen) return "text-muted-foreground bg-surface-sunken";
  return danger
    ? "bg-warning/15 text-warning-ink"
    : "bg-success/15 text-success-ink";
}

interface PolicyToggleGroupProps<K extends string> {
  title: string;
  danger?: boolean;
  axes: ReadonlyArray<PolicyAxis<K>>;
  value: Record<K, boolean>;
  onToggle: (key: K, next: boolean) => void;
}

/**
 * One area of the Community policy room: a titled cluster of switches over a
 * subset of a policy's axes. The header carries a live counter of how many axes
 * are open to members. The page owns the policy state; this component only
 * renders and reports a single toggle.
 */
export function PolicyToggleGroup<K extends string>({
  title,
  danger = false,
  axes,
  value,
  onToggle,
}: Readonly<PolicyToggleGroupProps<K>>) {
  const openCount = axes.filter(({ key }) => value[key]).length;
  const hasOpen = openCount > 0;
  const titleId = useId();

  return (
    // Named by its own heading, so each area is a landmark a screen reader can jump between and
    // every switch is reachable through the group that governs it rather than as one long list.
    <section
      aria-labelledby={titleId}
      className="border-border flex flex-col gap-5 border-t pt-8"
    >
      <div className="flex items-baseline justify-between gap-3">
        <SectionTitle id={titleId} tone={danger ? "danger" : "default"}>
          {title}
        </SectionTitle>
        <span
          className={cn(
            "rounded-full px-3 py-1 text-xs whitespace-nowrap tabular-nums transition-colors",
            pillClass(hasOpen, danger),
          )}
        >
          {openCount} / {axes.length} open
        </span>
      </div>
      <div className="flex flex-col gap-5">
        {axes.map(({ key, label, note }) => (
          <AxisRow
            key={key}
            label={label}
            note={note}
            selected={value[key]}
            danger={danger}
            onChange={(next) => onToggle(key, next)}
          />
        ))}
      </div>
    </section>
  );
}
