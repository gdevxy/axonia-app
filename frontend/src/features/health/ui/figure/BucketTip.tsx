import { dayRange } from "@/features/health/domain/window";
import type { Bucket } from "@/features/health/domain/window-figure";
import { BUCKETS } from "@/features/health/domain/window-figure";
import { cn } from "@/lib/cn";
import { plural, pluralWord } from "@/lib/plural";

/** What one stretch of the window holds, in the order it is always read. */
export function bucketText(bucket: Bucket): string {
  return [
    plural(bucket.talks, "talk"),
    `${plural(bucket.people, "person")} involved`,
    `${bucket.attended} attended`,
    plural(bucket.joins, "new member"),
  ].join(", ");
}

function rowsOf(bucket: Bucket) {
  return [
    {
      count: bucket.talks,
      label: pluralWord(bucket.talks, "talk"),
      mark: "bg-data-1",
    },
    {
      count: bucket.people,
      label: `${pluralWord(bucket.people, "person")} involved`,
      mark: "bg-data-2",
    },
    { count: bucket.attended, label: "attended", mark: "bg-transparent" },
    {
      count: bucket.joins,
      label: pluralWord(bucket.joins, "new member"),
      mark: "bg-data-3",
    },
  ];
}

export function BucketTip({
  bucket,
  index,
}: Readonly<{ bucket: Bucket; index: number }>) {
  const early = index < BUCKETS / 2;
  return (
    <div
      aria-hidden
      data-tip
      style={{ left: `${((early ? index + 1 : index) / BUCKETS) * 100}%` }}
      className={cn(
        "bg-surface border-border-strong text-foreground pointer-events-none absolute top-0 z-10 rounded-md border px-4 py-3 whitespace-nowrap shadow-md",
        early ? "ml-1.5" : "-ml-1.5 -translate-x-full",
      )}
    >
      <p className="font-display text-base font-semibold tracking-tight">
        {dayRange(bucket.span)}
      </p>
      <ul className="mt-1.5 grid grid-cols-[auto_auto_minmax(0,1fr)] items-center gap-x-2.5 gap-y-0.5 text-xs">
        {rowsOf(bucket).map(({ count, label, mark }) => (
          <li
            key={mark}
            className="col-span-3 grid grid-cols-subgrid items-center"
          >
            <span className={cn("h-3 w-1 rounded-full", mark)} />
            <span className="text-right font-semibold tabular-nums">
              {count}
            </span>
            <span className="text-muted-foreground">{label}</span>
          </li>
        ))}
      </ul>
    </div>
  );
}
