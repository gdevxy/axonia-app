import { Calendar, CalendarClock, CalendarPlus, Check } from "lucide-react";

import { Knot } from "@/components/woven/Knot";
import { cn } from "@/lib/cn";

export type RailStop = "held" | "next" | "planned" | "projected";

const ICONS = {
  held: Check,
  next: CalendarClock,
  planned: Calendar,
  projected: CalendarPlus,
} as const;

/** Where a session stands on the thread, filled for the one that comes next. */
export function RailKnot({
  name,
  stop,
}: Readonly<{ name: string; stop: RailStop }>) {
  const Icon = ICONS[stop];
  return (
    <div aria-hidden className="flex justify-center pt-2.5">
      <Knot
        name={name}
        className={cn(
          "group-hover:border-strand size-8 transition-colors sm:size-10 [&_svg]:size-4 sm:[&_svg]:size-4.5",
          stop === "next" &&
            "border-strand bg-[color-mix(in_srgb,var(--strand)_35%,var(--background))]",
          stop === "projected" && "border-dashed shadow-none",
        )}
      >
        <Icon />
      </Knot>
    </div>
  );
}
