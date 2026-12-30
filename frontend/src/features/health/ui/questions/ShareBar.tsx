import { formatShare } from "@/features/health/domain/health";

/** One person's share of the organizing acts against everybody else's. */
export function ShareBar({ share }: Readonly<{ share: number }>) {
  return (
    <div className="border-border mt-8 border-t pt-5">
      <div className="flex flex-wrap items-baseline justify-between gap-x-4 gap-y-1 text-xs">
        <h3 className="text-foreground font-semibold">Behind the scenes</h3>
        <span className="text-muted-foreground">
          {formatShare(share)} of ideas and Library additions by one person
        </span>
      </div>
      <div aria-hidden data-curation className="mt-3 flex h-2 gap-0.5">
        <span
          style={{ flexGrow: share }}
          className="bg-data-2 basis-0 rounded-full"
        />
        {share < 1 && (
          <span
            style={{ flexGrow: 1 - share }}
            className="bg-border-strong basis-0 rounded-full"
          />
        )}
      </div>
    </div>
  );
}
