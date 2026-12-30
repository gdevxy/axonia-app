import { useNow } from "@/lib/use-wake-at";

/** The day a past list leads each row with, and its year once that is not this one. */
export function DateTile({ iso }: Readonly<{ iso: string }>) {
  const date = new Date(iso);
  const thisYear = useNow().getFullYear() === date.getFullYear();
  return (
    <div className="w-17 shrink-0">
      <p className="font-display text-foreground text-3xl leading-none font-semibold tracking-[-0.03em] tabular-nums">
        {date.getDate()}
      </p>
      <p className="text-muted-foreground mt-1 text-sm whitespace-nowrap">
        {date.toLocaleDateString(undefined, {
          month: "short",
          ...(thisYear ? {} : { year: "numeric" }),
        })}
      </p>
    </div>
  );
}
