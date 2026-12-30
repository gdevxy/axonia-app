import { strandColor } from "@/components/nerve/spectrum";
import { cn } from "@/lib/cn";
import { useIsDarkTheme } from "@/theme/use-is-dark-theme";

/** The upright line that ties a row to its strand, in the strand's colour; quiet without one. */
export function StrandMark({
  strand,
  className,
}: Readonly<{
  strand: { readonly index: number; readonly count: number } | null;
  className?: string;
}>) {
  const dark = useIsDarkTheme();
  return (
    <span
      aria-hidden
      className={cn(
        "bg-border-strong w-1 shrink-0 self-stretch rounded-full",
        className,
      )}
      style={
        strand === null
          ? undefined
          : { backgroundColor: strandColor(strand.index, strand.count, dark) }
      }
    />
  );
}
