import { Button } from "@/components/ui/Button";
import { useUnskipOccurrence } from "@/features/events/api/use-sessions";
import type { Session } from "@/features/events/domain/session";

interface Props {
  slug: string;
  session: Session;
  canManage: boolean;
}

/** Marks a skipped occurrence and lets a manager restore (unskip) it. */
export function SkippedBanner({ slug, session, canManage }: Readonly<Props>) {
  const unskip = useUnskipOccurrence(slug);
  const canRestore =
    canManage && session.seriesId !== null && session.occurrenceDate !== null;

  return (
    <div className="flex flex-wrap items-center gap-x-5 gap-y-3">
      <p className="font-display text-foreground text-xl font-semibold tracking-[-0.02em]">
        This session is skipped.
      </p>
      {canRestore && (
        <Button
          variant="ghost"
          size="sm"
          isDisabled={unskip.isPending}
          onPress={() =>
            unskip.mutate({
              seriesId: session.seriesId as number,
              occurrenceDate: session.occurrenceDate as string,
            })
          }
        >
          Restore
        </Button>
      )}
    </div>
  );
}
