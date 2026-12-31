import { useStrandPaint } from "@/components/woven/strand-paint";
import { knotOf } from "@/features/expertise/ui/map/map-choice";
import {
  type DrawnGroup,
  groupNames,
} from "@/features/expertise/ui/named-area-grouping";
import { cn } from "@/lib/cn";

/** The subjects by their colour, each a way to its knot. */
export function MapLegend({
  groups,
  chosen,
  onChoose,
  asks,
}: Readonly<{
  groups: readonly DrawnGroup[];
  chosen: string | null;
  onChoose: (knot: string | null) => void;
  /** Whether anybody takes questions, which the picture says with a dashed ring. */
  asks: boolean;
}>) {
  const paintOf = useStrandPaint();
  return (
    <div className="flex flex-col gap-3">
      {groups.length > 0 && (
        <ul
          aria-label="Subjects"
          className="flex flex-wrap gap-x-1 xl:-ml-3 xl:flex-col xl:items-start"
        >
          {groups.map((group) => {
            const knot = knotOf(group);
            const picked = knot === chosen;
            return (
              <li key={knot} style={paintOf(group.strand).style}>
                <button
                  type="button"
                  aria-label={groupNames(group).accessible}
                  aria-pressed={picked}
                  onClick={() => onChoose(picked ? null : knot)}
                  className={cn(
                    "hover:bg-surface-sunken focus-visible:ring-focus-ring flex min-h-9 cursor-pointer items-center gap-2.5 rounded-full px-3 text-left text-base outline-none focus-visible:ring-2",
                    picked && "bg-surface-sunken font-medium",
                  )}
                >
                  <span
                    aria-hidden
                    className="bg-strand h-1 w-5 shrink-0 rounded-full"
                  />
                  {groupNames(group).list}
                  <span className="text-muted-foreground tabular-nums">
                    {group.tags.length}
                  </span>
                </button>
              </li>
            );
          })}
        </ul>
      )}
      {asks && (
        <p className="text-muted-foreground flex items-center gap-2.5 text-sm">
          <span
            aria-hidden
            className="border-muted-foreground size-4 shrink-0 rounded-full border-[1.5px] border-dashed"
          />
          Somebody takes questions
        </p>
      )}
    </div>
  );
}
