import { Knot } from "@/components/woven/Knot";
import { useStrandPaint } from "@/components/woven/strand-paint";
import type { SpokenSubject } from "@/features/community/domain/people";
import { subjectKnot } from "@/features/community/ui/people/person-knots";
import { cn } from "@/lib/cn";

/** More subjects than this stand closer, so that the column still fits a laptop. */
const ROOMY = 10;

/** The subjects people spoke on. Pointing at one follows its threads, pressing it keeps only its people. */
export function SubjectKnots({
  subjects,
  count,
  picked,
  onPick,
  onPoint,
}: Readonly<{
  subjects: readonly SpokenSubject[];
  /** How many subjects there are in all, which the colours are shared out over. */
  count: number;
  picked: number | null;
  onPick: (strand: number | null) => void;
  onPoint: (strand: number | null) => void;
}>) {
  const paint = useStrandPaint();
  const isCrowded = subjects.length > ROOMY;
  return (
    <div
      role="group"
      aria-label="Spoke on"
      className={cn(
        "flex flex-wrap gap-2 lg:sticky lg:top-24 lg:h-[min(100%,calc(100dvh-10rem))] lg:flex-col lg:flex-nowrap lg:self-start",
        isCrowded
          ? "relative lg:[scrollbar-width:none] lg:gap-1 lg:overflow-y-auto lg:p-2"
          : "lg:gap-3",
      )}
    >
      {subjects.map(({ index, strand, people }) => (
        <button
          key={strand.key}
          type="button"
          aria-pressed={picked === index}
          style={paint({ index, count }).style}
          onClick={() => onPick(picked === index ? null : index)}
          onPointerEnter={() => onPoint(index)}
          onPointerLeave={() => onPoint(null)}
          onFocus={() => onPoint(index)}
          onBlur={() => onPoint(null)}
          className={cn(
            "group focus-visible:ring-focus-ring flex min-h-11 min-w-0 cursor-pointer items-center gap-2.5 rounded-full text-left outline-none focus-visible:ring-2",
            "max-lg:border-strand/50 max-lg:border max-lg:py-1 max-lg:pr-4 max-lg:pl-1.5",
            "lg:my-auto lg:shrink-0 lg:flex-row-reverse lg:gap-3.5 lg:text-right",
            isCrowded && "lg:min-h-8",
            picked === index && "max-lg:bg-strand/20",
          )}
        >
          <Knot
            name={subjectKnot(index)}
            className={cn(
              "group-hover:border-strand transition-colors max-lg:size-8 max-lg:text-sm max-lg:shadow-none",
              isCrowded && "size-8 text-sm shadow-none",
              picked === index &&
                "border-strand bg-[color-mix(in_srgb,var(--strand)_30%,var(--background))]",
            )}
          >
            {people}
          </Knot>
          <span
            className={cn(
              "text-foreground font-display min-w-0 leading-snug font-semibold wrap-anywhere max-lg:text-sm",
              isCrowded ? "lg:text-base" : "lg:text-lg",
            )}
          >
            {strand.name}
          </span>
        </button>
      ))}
    </div>
  );
}
