import { z } from "zod";

import type { ScheduleEntry } from "@/features/events/domain/schedule";
import { scheduleEntrySchema } from "@/features/events/domain/schedule";

const memoryTracesSchema = z.object({
  loves: z.number(),
  recorded: z.boolean(),
  artifacts: z.number(),
});
const memoryCursorSchema = z.object({ at: z.string(), id: z.number() });
const memorySchema = z.object({
  entry: scheduleEntrySchema,
  traces: memoryTracesSchema,
});
export const memoryPageSchema = z.object({
  items: z.array(memorySchema),
  next: memoryCursorSchema.nullable(),
});

export type MemoryTraces = z.infer<typeof memoryTracesSchema>;
export type MemoryCursor = z.infer<typeof memoryCursorSchema>;
export type Memory = z.infer<typeof memorySchema>;
export type MemoryPage = z.infer<typeof memoryPageSchema>;

export const NO_TRACES: MemoryTraces = {
  loves: 0,
  recorded: false,
  artifacts: 0,
};

const DAY_MS = 86_400_000;
const WEEKS_UNTIL_MONTHS_DAYS = 35;
const MONTHS_PER_YEAR = 12;
const YEARS_FROM_MONTHS = 24;

/** A past session nobody has closed yet: it still owes an answer on whether it was held. */
export function isAwaitingAnswer(entry: ScheduleEntry): boolean {
  return entry.status === "SCHEDULED";
}

function daysBetween(dayIso: string, todayIso: string): number {
  return Math.floor(
    (new Date(todayIso).getTime() - new Date(dayIso).getTime()) / DAY_MS,
  );
}

function wholeMonthsBetween(dayIso: string, todayIso: string): number {
  const day = new Date(dayIso);
  const today = new Date(todayIso);
  const months =
    (today.getUTCFullYear() - day.getUTCFullYear()) * MONTHS_PER_YEAR +
    today.getUTCMonth() -
    day.getUTCMonth();
  return today.getUTCDate() < day.getUTCDate() ? months - 1 : months;
}

function plural(count: number, unit: string): string {
  return `${count} ${unit}${count === 1 ? "" : "s"} ago`;
}

/** The same said in the width of a phone's date column: "2w". */
export function shortAgoLabel(label: string): string {
  if (label === "earlier today") return "today";
  if (label === "yesterday") return "1d";
  return label.replace(
    /^(\d+) (day|week|month|year)s? ago$/,
    (_, count, unit) =>
      `${count}${unit === "month" ? "mo" : String(unit).charAt(0)}`,
  );
}

export function agoLabel(dayIso: string, todayIso: string): string {
  const days = daysBetween(dayIso, todayIso);
  if (days < 1) return "earlier today";
  if (days === 1) return "yesterday";
  if (days < 7) return `${days} days ago`;
  if (days < WEEKS_UNTIL_MONTHS_DAYS)
    return plural(Math.floor(days / 7), "week");
  const months = wholeMonthsBetween(dayIso, todayIso);
  if (months < YEARS_FROM_MONTHS) return plural(months, "month");
  return plural(Math.floor(months / MONTHS_PER_YEAR), "year");
}
