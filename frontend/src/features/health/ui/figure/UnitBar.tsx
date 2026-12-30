import { cn } from "@/lib/cn";

const COUNTABLE = 12;
const SMALLEST_SCALE = 5;

/**
 * A count as a bar: one piece per unit while the pieces can be counted, one solid bar beyond.
 * `top` is the lane's largest count, so every bar of a lane stands on one scale.
 */
export function UnitBar({
  name,
  count,
  top,
  at,
  tone,
  rising = false,
}: Readonly<{
  name: string;
  count: number;
  top: number;
  /** Where it stands, 0 to 1 across the window. */
  at: number;
  tone: string;
  rising?: boolean;
}>) {
  if (count === 0) return null;
  const pieces = top <= COUNTABLE ? count : 1;
  return (
    <span
      data-mark={name}
      style={{
        left: `${at * 100}%`,
        height: `${(count / Math.max(top, SMALLEST_SCALE)) * 100}%`,
      }}
      className={cn(
        "absolute flex w-2 -translate-x-1/2 flex-col gap-0.5 md:w-3",
        rising ? "bottom-0" : "top-0",
      )}
    >
      {Array.from({ length: pieces }, (_, piece) => (
        <span
          key={piece}
          className={cn("min-h-0 flex-1 rounded-[4px]", tone)}
        />
      ))}
    </span>
  );
}
