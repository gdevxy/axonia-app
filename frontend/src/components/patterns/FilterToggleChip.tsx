import type { ReactNode } from "react";

import { Button } from "@/components/ui/Button";
import { cn } from "@/lib/cn";

interface FilterToggleChipProps {
  active: boolean;
  onToggle: () => void;
  icon?: ReactNode;
  isDisabled?: boolean | undefined;
  children: ReactNode;
}

/**
 * A pill-shaped toggle chip for a toolbar's second row (e.g. "To review", "Loved").
 * Picked it is filled with ink; else it is an outline.
 */
export function FilterToggleChip({
  active,
  onToggle,
  icon,
  isDisabled = false,
  children,
}: Readonly<FilterToggleChipProps>) {
  return (
    <Button
      variant="ghost"
      size="sm"
      aria-pressed={active}
      onPress={onToggle}
      isDisabled={isDisabled}
      className={cn(
        "min-h-10 shrink-0 gap-1.5 border px-4 text-sm font-medium",
        active
          ? "border-foreground bg-foreground text-background hover:bg-foreground"
          : "border-border-strong text-foreground hover:border-foreground bg-transparent hover:bg-transparent",
      )}
    >
      {icon}
      {children}
    </Button>
  );
}
