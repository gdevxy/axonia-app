import { ChevronLeft, ChevronRight } from "lucide-react";

import { Button } from "@/components/ui/Button";
import { IconButton } from "@/components/ui/IconButton";
import type { MonthPosition } from "@/features/events/domain/schedule-position";
import {
  currentMonth,
  nextMonth,
  previousMonth,
  sameMonth,
} from "@/features/events/domain/schedule-position";
import { MonthYearPicker } from "@/features/events/ui/MonthYearPicker";
import { useNow } from "@/lib/use-wake-at";

export function MonthNav({
  month,
  activeMonths,
  onMonthChange,
}: Readonly<{
  month: MonthPosition;
  activeMonths: string[];
  onMonthChange: (month: MonthPosition) => void;
}>) {
  const now = currentMonth(useNow());
  return (
    <div className="flex items-center justify-between">
      <div className="flex items-center gap-1">
        <IconButton
          label="Previous month"
          onPress={() => onMonthChange(previousMonth(month))}
        >
          <ChevronLeft aria-hidden />
        </IconButton>
        <MonthYearPicker
          year={month.year}
          monthIndex0={month.monthIndex0}
          activeMonths={activeMonths}
          onSelect={(year, monthIndex0) => onMonthChange({ year, monthIndex0 })}
        />
        <IconButton
          label="Next month"
          onPress={() => onMonthChange(nextMonth(month))}
        >
          <ChevronRight aria-hidden />
        </IconButton>
      </div>
      <Button
        variant="ghost"
        size="sm"
        isDisabled={sameMonth(month, now)}
        onPress={() => onMonthChange(now)}
      >
        Today
      </Button>
    </div>
  );
}
