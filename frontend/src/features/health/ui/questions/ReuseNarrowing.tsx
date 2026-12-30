import type { HealthSnapshot, Trend } from "@/features/health/domain/health";
import { TrendNote } from "@/features/health/ui/TrendNote";

type Reuse = HealthSnapshot["reuse"];

const WIDTH = 1200;
const HEIGHT = 160;
const MIDDLE = HEIGHT / 2;
const STATION = WIDTH / 3;
const HOLD = STATION * 0.42;
const FIBRES = 15;
const SMALLEST_VISIBLE = 0.05;

interface Step {
  readonly label: string;
  readonly count: number;
  readonly trend?: Trend;
}

/** Confirmed helpful has no trend: it is the claim the others narrow to, not a flow. */
function stepsOf(reuse: Reuse): Step[] {
  return [
    {
      label: "opened from the Library",
      count: reuse.opened,
      trend: reuse.openingsTrend,
    },
    {
      label: "saved to come back to",
      count: reuse.saves,
      trend: reuse.savesTrend,
    },
    { label: "confirmed it helped", count: reuse.helped },
  ];
}

/** One line of the bundle at `side`, -1 its upper edge and 1 its lower, through every width. */
function edge(widths: readonly number[], side: number): string {
  const y = (width: number) => MIDDLE + side * width * (MIDDLE - 4);
  return widths
    .map((width, index) => {
      const start = index * STATION;
      const level = `${start + HOLD},${y(width)}`;
      if (index === 0) return `M0,${y(width)} L${level}`;
      const previous = y(widths[index - 1] ?? 0);
      const bend = start - (STATION - HOLD) / 2;
      return `C${bend},${previous} ${bend},${y(width)} ${start},${y(width)} L${level}`;
    })
    .concat(`L${WIDTH},${y(widths.at(-1) ?? 0)}`)
    .join(" ");
}

/**
 * Three readings, widest first, as one bundle that narrows from one to the next, sized against the
 * widest of them. They stay apart and are never summed: opened says the knowledge was reached for,
 * and only helped says it was applied.
 */
export function ReuseNarrowing({ reuse }: Readonly<{ reuse: Reuse }>) {
  const steps = stepsOf(reuse);
  const widest = Math.max(1, ...steps.map((step) => step.count));
  const widths = steps.map(({ count }) =>
    count === 0 ? 0 : Math.max(count / widest, SMALLEST_VISIBLE),
  );
  return (
    <>
      <svg
        aria-hidden
        viewBox={`0 0 ${WIDTH} ${HEIGHT}`}
        preserveAspectRatio="none"
        className="mt-5 h-24 w-full overflow-visible md:h-32"
      >
        <line
          x1="0"
          y1={MIDDLE}
          x2={WIDTH}
          y2={MIDDLE}
          strokeWidth="2"
          strokeDasharray="1 7"
          strokeLinecap="round"
          className="stroke-control-edge"
          vectorEffect="non-scaling-stroke"
        />
        {widths.some((width) => width > 0) &&
          Array.from({ length: FIBRES }, (_, fibre) => {
            const side = (fibre / (FIBRES - 1)) * 2 - 1;
            const outer = Math.abs(side) === 1;
            return (
              <path
                key={fibre}
                data-narrowing={outer ? "edge" : "fibre"}
                d={edge(widths, side)}
                fill="none"
                strokeWidth={outer ? 2.5 : 1}
                opacity={outer ? 1 : 0.45}
                className="stroke-data-1"
                vectorEffect="non-scaling-stroke"
              />
            );
          })}
      </svg>
      <ol className="mt-4 grid grid-cols-3 gap-x-4">
        {steps.map(({ label, count, trend }) => (
          <li key={label} className="min-w-0">
            <span className="flex flex-wrap items-baseline gap-x-2">
              <span className="font-display text-foreground text-[1.75rem] leading-none font-semibold tracking-[-0.03em] tabular-nums">
                {count}
              </span>{" "}
              {trend && <TrendNote current={count} trend={trend} />}
            </span>{" "}
            <span className="text-muted-foreground mt-1.5 block text-xs">
              {label}
            </span>
          </li>
        ))}
      </ol>
    </>
  );
}
