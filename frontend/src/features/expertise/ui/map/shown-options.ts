import { READING_OPTIONS } from "@/features/expertise/ui/expertise-readings";

/** What the map can show: all of it, or what one reading picks out. */
export const SHOWN = [
  { id: "everything" as const, label: "Everything" },
  ...READING_OPTIONS,
];
